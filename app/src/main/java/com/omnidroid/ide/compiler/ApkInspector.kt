package com.omnidroid.ide.compiler

import com.android.apksig.ApkVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.DigestInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ApkEntryDetail(
    val path: String,
    val compressedSize: Long,
    val uncompressedSize: Long
)

data class ApkSignatureReport(
    val hasManifestMf: Boolean,
    val hasCertSf: Boolean,
    val hasCertRsaOrDsa: Boolean,
    val schemeLabel: String,
    val signerSubject: String?,
    val certSha1: String?,
    val certSha256: String?,
    val signatureVerifiedWithCert: Boolean
)

data class ApkInspectionReport(
    val archiveName: String,
    val format: String,
    val totalFileSizeBytes: Long,
    val packageSha256: String,
    val entryCount: Int,
    val totalUncompressedBytes: Long,
    val dexFilesCount: Int,
    val dexVersionLabel: String?,
    val hasResourcesArscOrPb: Boolean,
    val manifestStrings: List<String>,
    val detectedPermissions: List<String>,
    val signatureReport: ApkSignatureReport,
    val entries: List<ApkEntryDetail>
)

/**
 * Real Android Archive & Cryptographic Signature Inspector powered by `com.android.apksig.ApkVerifier`.
 */
object ApkInspector {

    suspend fun inspectFile(file: File): Result<ApkInspectionReport> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || !file.canRead()) {
                throw IllegalArgumentException("ملف الحزمة غير موجود أو تعذر الوصول إليه.")
            }
            val shaDigest = MessageDigest.getInstance("SHA-256")
            val rawBytes = FileInputStream(file).use { fis ->
                DigestInputStream(fis, shaDigest).readBytes()
            }
            val shaHex = shaDigest.digest().joinToString("") { "%02x".format(it) }
            parseArchiveBytes(
                archiveName = file.name,
                archiveBytes = rawBytes,
                sha256Hex = shaHex,
                backingFile = file
            )
        }
    }

    suspend fun inspectStream(archiveName: String, inputStream: InputStream): Result<ApkInspectionReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val shaDigest = MessageDigest.getInstance("SHA-256")
                val rawBytes = DigestInputStream(inputStream, shaDigest).readBytes()
                val shaHex = shaDigest.digest().joinToString("") { "%02x".format(it) }
                val tempFile = File.createTempFile("inspect_", ".pkg")
                try {
                    tempFile.writeBytes(rawBytes)
                    parseArchiveBytes(
                        archiveName = archiveName.ifBlank { "package.apk" },
                        archiveBytes = rawBytes,
                        sha256Hex = shaHex,
                        backingFile = tempFile
                    )
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
        }

    internal fun parseArchiveBytes(
        archiveName: String,
        archiveBytes: ByteArray,
        sha256Hex: String,
        backingFile: File? = null
    ): ApkInspectionReport {
        val entries = mutableListOf<ApkEntryDetail>()
        var dexCount = 0
        var dexVersionLabel: String? = null
        var hasResources = false
        var manifestBytes: ByteArray? = null
        var hasManifestMf = false
        var certSfBytes: ByteArray? = null
        var certRsaBytes: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(archiveBytes)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                val content = if (!entry.isDirectory) zis.readBytes() else ByteArray(0)
                if (!entry.isDirectory) {
                    val comp = entry.compressedSize.takeIf { it >= 0 } ?: content.size.toLong()
                    val uncomp = entry.size.takeIf { it >= 0 } ?: content.size.toLong()
                    entries.add(ApkEntryDetail(name, comp, uncomp))

                    when {
                        name.endsWith(".dex", ignoreCase = true) -> {
                            dexCount++
                            if (dexVersionLabel == null && content.size >= 8) {
                                dexVersionLabel = parseDexMagic(content)
                            }
                        }
                        name == "resources.arsc" || name.endsWith("resources.pb") -> {
                            hasResources = true
                        }
                        name == "AndroidManifest.xml" || name == "base/manifest/AndroidManifest.xml" -> {
                            manifestBytes = content
                        }
                        name == "META-INF/MANIFEST.MF" -> hasManifestMf = true
                        name.startsWith("META-INF/") && name.endsWith(".SF", ignoreCase = true) -> {
                            certSfBytes = content
                        }
                        name.startsWith("META-INF/") &&
                            (name.endsWith(".RSA", ignoreCase = true) ||
                                name.endsWith(".DSA", ignoreCase = true) ||
                                name.endsWith(".EC", ignoreCase = true)) -> {
                            certRsaBytes = content
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val format = when {
            archiveName.endsWith(".aar", ignoreCase = true) ||
                (entries.any { it.path == "classes.jar" } && entries.any { it.path == "AndroidManifest.xml" }) -> "AAR"
            archiveName.endsWith(".jar", ignoreCase = true) -> "JAR"
            archiveName.endsWith("-flutter.zip", ignoreCase = true) ||
                entries.any { it.path == "pubspec.yaml" } -> "FLUTTER_BUNDLE"
            archiveName.endsWith("-rust.zip", ignoreCase = true) ||
                entries.any { it.path == "Cargo.toml" } -> "CARGO_BUNDLE"
            archiveName.endsWith(".aab", ignoreCase = true) || entries.any { it.path == "BundleConfig.pb" } -> "AAB"
            else -> "APK"
        }

        val decodedStrings = manifestBytes?.let { extractStringsFromManifest(it) } ?: emptyList()
        val permissions = decodedStrings
            .filter { it.startsWith("android.permission.") || it.contains(".permission.") }
            .distinct()

        val sigReport = inspectSignatureWithApkVerifier(
            format = format,
            hasManifestMf = hasManifestMf,
            certSfBytes = certSfBytes,
            certRsaBytes = certRsaBytes,
            archiveBytes = archiveBytes,
            backingFile = backingFile
        )

        return ApkInspectionReport(
            archiveName = archiveName,
            format = format,
            totalFileSizeBytes = archiveBytes.size.toLong(),
            packageSha256 = sha256Hex,
            entryCount = entries.size,
            totalUncompressedBytes = entries.sumOf { it.uncompressedSize },
            dexFilesCount = dexCount,
            dexVersionLabel = dexVersionLabel,
            hasResourcesArscOrPb = hasResources,
            manifestStrings = decodedStrings.take(50),
            detectedPermissions = permissions,
            signatureReport = sigReport,
            entries = entries.sortedByDescending { it.uncompressedSize }
        )
    }

    private fun parseDexMagic(bytes: ByteArray): String? {
        if (bytes.size < 8) return null
        if (bytes[0] == 'd'.code.toByte() &&
            bytes[1] == 'e'.code.toByte() &&
            bytes[2] == 'x'.code.toByte() &&
            bytes[3] == '\n'.code.toByte()
        ) {
            val ver = String(bytes.copyOfRange(4, 7), Charsets.US_ASCII)
            return "DEX $ver"
        }
        return null
    }

    private fun extractStringsFromManifest(bytes: ByteArray): List<String> {
        if (bytes.size < 16) return emptyList()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.short.toInt() and 0xFFFF
        if (rootType != 0x0003) {
            val text = String(bytes, Charsets.UTF_8)
            val regex = Regex(""""([^"]{2,120})"""")
            return regex.findAll(text).map { it.groupValues[1] }.distinct().toList()
        }

        buf.position(8)
        if (buf.remaining() < 28) return emptyList()
        val poolType = buf.short.toInt() and 0xFFFF
        if (poolType != 0x0001) return emptyList()
        buf.short // poolHeaderSize
        val poolChunkSize = buf.int
        val stringCount = buf.int
        buf.int // styleCount
        val flags = buf.int
        val stringsStart = buf.int
        buf.int // stylesStart
        val isUtf8 = (flags and (1 shl 8)) != 0

        if (stringCount <= 0 || stringCount > 5000 || 8 + poolChunkSize > bytes.size) {
            return emptyList()
        }

        val offsets = IntArray(stringCount) { buf.int }
        val poolBase = 8
        val dataBase = poolBase + stringsStart
        val results = mutableListOf<String>()

        for (offset in offsets) {
            val pos = dataBase + offset
            if (pos < 0 || pos >= bytes.size) continue
            if (isUtf8) {
                var p = pos
                if (p >= bytes.size) continue
                val u16 = bytes[p++].toInt() and 0xFF
                if ((u16 and 0x80) != 0 && p < bytes.size) p++
                if (p >= bytes.size) continue
                var byteLen = bytes[p++].toInt() and 0xFF
                if ((byteLen and 0x80) != 0 && p < bytes.size) {
                    val low = bytes[p++].toInt() and 0xFF
                    byteLen = ((byteLen and 0x7F) shl 8) or low
                }
                if (byteLen > 0 && p + byteLen <= bytes.size) {
                    results.add(String(bytes, p, byteLen, Charsets.UTF_8))
                }
            } else {
                if (pos + 2 > bytes.size) continue
                val charLen = ByteBuffer.wrap(bytes, pos, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0x7FFF
                val byteLen = charLen * 2
                if (byteLen > 0 && pos + 2 + byteLen <= bytes.size) {
                    results.add(String(bytes, pos + 2, byteLen, Charsets.UTF_16LE))
                }
            }
        }
        return results
    }

    private fun inspectSignatureWithApkVerifier(
        format: String,
        hasManifestMf: Boolean,
        certSfBytes: ByteArray?,
        certRsaBytes: ByteArray?,
        archiveBytes: ByteArray,
        backingFile: File?
    ): ApkSignatureReport {
        if (format == "AAR" || format == "JAR" || format == "FLUTTER_BUNDLE") {
            val fallbackCert = extractFallbackCertificate(certRsaBytes)
            val label = when {
                hasManifestMf && certSfBytes != null && certRsaBytes != null -> "v1 (JAR)"
                else -> "غير موقّعة ($format)"
            }
            return ApkSignatureReport(
                hasManifestMf = hasManifestMf,
                hasCertSf = certSfBytes != null,
                hasCertRsaOrDsa = certRsaBytes != null,
                schemeLabel = label,
                signerSubject = fallbackCert?.subjectX500Principal?.name,
                certSha1 = fallbackCert?.let { KeystoreManager.fingerprintHex(it.encoded, "SHA-1") },
                certSha256 = fallbackCert?.let { KeystoreManager.fingerprintHex(it.encoded, "SHA-256") },
                signatureVerifiedWithCert = false
            )
        }

        val tempCreated = if (backingFile == null) {
            File.createTempFile("apksig_verify_", ".apk").apply {
                writeBytes(archiveBytes)
            }
        } else null
        val targetFile = backingFile ?: tempCreated!!

        try {
            val verifierResult = runCatching {
                ApkVerifier.Builder(targetFile).build().verify()
            }.getOrNull()

            if (verifierResult != null) {
                val schemes = buildList {
                    if (verifierResult.isVerifiedUsingV1Scheme) add("v1 (JAR)")
                    if (verifierResult.isVerifiedUsingV2Scheme) add("v2")
                    if (verifierResult.isVerifiedUsingV3Scheme) add("v3")
                    if (verifierResult.isVerifiedUsingV4Scheme) add("v4")
                }
                val cert = verifierResult.signerCertificates.firstOrNull()
                    ?: extractFallbackCertificate(certRsaBytes)
                val verified = if (format == "AAB") {
                    verifierResult.isVerifiedUsingV1Scheme || (hasManifestMf && certSfBytes != null && certRsaBytes != null)
                } else {
                    verifierResult.isVerified
                }
                return ApkSignatureReport(
                    hasManifestMf = hasManifestMf,
                    hasCertSf = certSfBytes != null,
                    hasCertRsaOrDsa = certRsaBytes != null,
                    schemeLabel = schemes.joinToString(" + ").ifBlank {
                        if (hasManifestMf && certSfBytes != null && certRsaBytes != null) "v1 (JAR)" else "غير موقّعة"
                    },
                    signerSubject = cert?.subjectX500Principal?.name,
                    certSha1 = cert?.let { KeystoreManager.fingerprintHex(it.encoded, "SHA-1") },
                    certSha256 = cert?.let { KeystoreManager.fingerprintHex(it.encoded, "SHA-256") },
                    signatureVerifiedWithCert = verified
                )
            }

            val fallbackCert = extractFallbackCertificate(certRsaBytes)
            val fallbackScheme = if (hasManifestMf && certSfBytes != null && certRsaBytes != null) "v1 (JAR)" else "غير موقّعة"
            return ApkSignatureReport(
                hasManifestMf = hasManifestMf,
                hasCertSf = certSfBytes != null,
                hasCertRsaOrDsa = certRsaBytes != null,
                schemeLabel = fallbackScheme,
                signerSubject = fallbackCert?.subjectX500Principal?.name,
                certSha1 = fallbackCert?.let { KeystoreManager.fingerprintHex(it.encoded, "SHA-1") },
                certSha256 = fallbackCert?.let { KeystoreManager.fingerprintHex(it.encoded, "SHA-256") },
                signatureVerifiedWithCert = false
            )
        } finally {
            tempCreated?.let { runCatching { it.delete() } }
        }
    }

    private fun extractFallbackCertificate(certRsaBytes: ByteArray?): X509Certificate? {
        if (certRsaBytes == null) return null
        return runCatching {
            val cf = CertificateFactory.getInstance("X.509")
            cf.generateCertificates(ByteArrayInputStream(certRsaBytes))
                .filterIsInstance<X509Certificate>()
                .firstOrNull()
        }.getOrNull()
    }
}
