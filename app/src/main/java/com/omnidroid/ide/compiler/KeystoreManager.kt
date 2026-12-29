package com.omnidroid.ide.compiler

import android.content.Context
import android.content.SharedPreferences
import com.omnidroid.ide.security.SecureCryptoBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ReleaseKeystoreInfo(
    val id: String,
    val fileName: String,
    val filePath: String,
    val alias: String,
    val subjectDn: String,
    val sha1Fingerprint: String,
    val sha256Fingerprint: String,
    val validFromMillis: Long,
    val validUntilMillis: Long,
    val isActive: Boolean
)

data class ActiveSigningMaterial(
    val keystoreInfo: ReleaseKeystoreInfo,
    val privateKey: PrivateKey,
    val certificate: X509Certificate
)

object KeystoreManager {

    private const val PREFS_NAME = "omnidroid_keystores"
    private const val KEY_ALIAS_CRYPTO = "omnidroid_keystore_creds_aes_key"
    private const val KEY_ACTIVE_FILE = "active_keystore_file"
    private const val KEY_ACTIVE_ALIAS = "active_keystore_alias"
    private const val KEY_PASS_PREFIX = "store_pass_"
    private const val KEY_ALIAS_PREFIX = "store_alias_"
    private const val KEY_KEYPASS_PREFIX = "key_pass_"

    private fun keystoresDir(context: Context): File {
        return File(context.filesDir, "keystores").apply { if (!exists()) mkdirs() }
    }

    private fun resolveSafeKeystoreFile(context: Context, fileName: String): File {
        val dir = keystoresDir(context)
        val cleanName = fileName.trim()
        require(cleanName.isNotBlank() && !cleanName.contains('/') && !cleanName.contains('\\') && !cleanName.contains("..")) {
            "اسم ملف Keystore غير صالح."
        }
        val candidate = File(dir, cleanName)
        val rootCanonical = dir.canonicalPath + File.separator
        val candidateCanonical = candidate.canonicalPath
        if (!candidateCanonical.startsWith(rootCanonical)) {
            throw SecurityException("تم رفض مسار Keystore غير آمن.")
        }
        return candidate
    }

    private fun prefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun putSecret(editor: SharedPreferences.Editor, key: String, value: String) {
        editor.putString(key, SecureCryptoBox.encrypt(KEY_ALIAS_CRYPTO, value))
    }

    private fun getSecret(p: SharedPreferences, key: String): String? {
        val raw = p.getString(key, null) ?: return null
        if (SecureCryptoBox.isEncrypted(raw) || raw.startsWith("v0:")) {
            return SecureCryptoBox.decrypt(KEY_ALIAS_CRYPTO, raw)
        }
        // Transparent migration from legacy plaintext SharedPreferences entry
        runCatching {
            val encrypted = SecureCryptoBox.encrypt(KEY_ALIAS_CRYPTO, raw)
            p.edit().putString(key, encrypted).apply()
        }
        return raw
    }

    suspend fun createReleaseKeystore(
        context: Context,
        keystoreFileName: String,
        alias: String,
        storePassword: String,
        keyPassword: String,
        commonName: String,
        organization: String,
        countryCode: String = "EG",
        validityYears: Int = 25,
        setAsActive: Boolean = true
    ): Result<ReleaseKeystoreInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAlias = alias.trim().ifBlank { throw IllegalArgumentException("اسم المفتاح (Alias) مطلوب.") }
            val safeStorePass = storePassword.trim()
            val safeKeyPass = keyPassword.trim().ifBlank { safeStorePass }
            if (safeStorePass.length < 6) {
                throw IllegalArgumentException("كلمة مرور المستودع يجب أن تكون 6 أحرف على الأقل.")
            }
            if (safeKeyPass.length < 6) {
                throw IllegalArgumentException("كلمة مرور المفتاح يجب أن تكون 6 أحرف على الأقل.")
            }

            val sanitizedName = keystoreFileName.trim()
                .replace(Regex("[^A-Za-z0-9._\\-]"), "_")
                .trim('_')
                .ifBlank { "omnidroid-release" }
            val finalName = if (sanitizedName.endsWith(".p12") || sanitizedName.endsWith(".jks")) {
                sanitizedName
            } else {
                "$sanitizedName.p12"
            }

            val targetFile = resolveSafeKeystoreFile(context, finalName)

            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048, SecureRandom())
            val keyPair = kpg.generateKeyPair()

            val now = Date()
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                time = now
                add(Calendar.YEAR, validityYears.coerceIn(1, 50))
            }
            val notAfter = cal.time

            val cert = generateSelfSignedX509Certificate(
                keyPair = keyPair,
                commonName = commonName.ifBlank { "OmniDroid Developer" },
                organization = organization.ifBlank { "OmniDroid Studio" },
                country = countryCode.ifBlank { "EG" }.take(2).uppercase(Locale.US),
                notBefore = now,
                notAfter = notAfter
            )

            val ks = KeyStore.getInstance("PKCS12")
            ks.load(null, null)
            ks.setKeyEntry(cleanAlias, keyPair.private, safeKeyPass.toCharArray(), arrayOf(cert))
            FileOutputStream(targetFile).use { fos ->
                ks.store(fos, safeStorePass.toCharArray())
            }

            prefs(context).edit().apply {
                putSecret(this, "$KEY_PASS_PREFIX${targetFile.name}", safeStorePass)
                putSecret(this, "$KEY_KEYPASS_PREFIX${targetFile.name}", safeKeyPass)
                putString("$KEY_ALIAS_PREFIX${targetFile.name}", cleanAlias)
            }.apply()

            if (setAsActive) {
                setActiveKeystore(context, targetFile.name, cleanAlias, safeStorePass, safeKeyPass)
            }

            buildKeystoreInfo(targetFile, cleanAlias, cert, isActive = setAsActive)
        }
    }

    fun setActiveKeystore(
        context: Context,
        fileName: String,
        alias: String,
        storePassword: String,
        keyPassword: String = storePassword
    ) {
        val safeFile = resolveSafeKeystoreFile(context, fileName)
        prefs(context).edit().apply {
            putString(KEY_ACTIVE_FILE, safeFile.name)
            putString(KEY_ACTIVE_ALIAS, alias)
            putSecret(this, "$KEY_PASS_PREFIX${safeFile.name}", storePassword)
            putSecret(this, "$KEY_KEYPASS_PREFIX${safeFile.name}", keyPassword)
            putString("$KEY_ALIAS_PREFIX${safeFile.name}", alias)
        }.apply()
    }

    fun activateExistingKeystore(context: Context, fileName: String, alias: String): Boolean {
        val safeFile = runCatching { resolveSafeKeystoreFile(context, fileName) }.getOrNull() ?: return false
        if (!safeFile.exists()) return false
        val p = prefs(context)
        val sp = getSecret(p, "$KEY_PASS_PREFIX${safeFile.name}") ?: return false
        val kp = getSecret(p, "$KEY_KEYPASS_PREFIX${safeFile.name}") ?: sp
        setActiveKeystore(context, safeFile.name, alias, sp, kp)
        return true
    }

    suspend fun listKeystores(context: Context): List<ReleaseKeystoreInfo> = withContext(Dispatchers.IO) {
        val dir = keystoresDir(context)
        val p = prefs(context)
        val activeFileName = p.getString(KEY_ACTIVE_FILE, null)
        val files = dir.listFiles { f -> f.isFile && (f.extension == "p12" || f.extension == "jks" || f.extension == "keystore") }
            ?.sortedByDescending { it.lastModified() }
            ?: return@withContext emptyList()

        files.mapNotNull { file ->
            val storePass = getSecret(p, "$KEY_PASS_PREFIX${file.name}") ?: return@mapNotNull null
            val preferredAlias = p.getString("$KEY_ALIAS_PREFIX${file.name}", null)
            runCatching {
                val ks = KeyStore.getInstance("PKCS12")
                FileInputStream(file).use { fis -> ks.load(fis, storePass.toCharArray()) }
                val alias = preferredAlias?.takeIf { ks.containsAlias(it) }
                    ?: ks.aliases().toList().firstOrNull()
                    ?: return@mapNotNull null
                val cert = ks.getCertificate(alias) as? X509Certificate ?: return@mapNotNull null
                buildKeystoreInfo(file, alias, cert, isActive = file.name == activeFileName)
            }.getOrNull()
        }
    }

    suspend fun verifyKeystoreCredentials(
        context: Context,
        fileName: String,
        alias: String,
        storePassword: String,
        keyPassword: String
    ): Result<ReleaseKeystoreInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveSafeKeystoreFile(context, fileName)
            if (!file.exists()) throw IllegalStateException("ملف Keystore غير موجود.")
            val ks = KeyStore.getInstance("PKCS12")
            FileInputStream(file).use { fis -> ks.load(fis, storePassword.toCharArray()) }
            if (!ks.containsAlias(alias)) {
                throw IllegalArgumentException("الاسم المستعار '$alias' غير موجود داخل المستودع.")
            }
            val key = ks.getKey(alias, keyPassword.toCharArray()) as? PrivateKey
                ?: throw IllegalStateException("تعذر استخراج المفتاح الخاص بكلمة المرور المدخلة.")
            val cert = ks.getCertificate(alias) as? X509Certificate
                ?: throw IllegalStateException("تعذر قراءة شهادة X.509 للمفتاح.")
            // Smoke test sign/verify
            val testPayload = "omnidroid-keystore-verify".toByteArray()
            val sigBytes = Signature.getInstance("SHA256withRSA").run {
                initSign(key)
                update(testPayload)
                sign()
            }
            val verified = Signature.getInstance("SHA256withRSA").run {
                initVerify(cert.publicKey)
                update(testPayload)
                verify(sigBytes)
            }
            if (!verified) throw IllegalStateException("فشل اختبار المطابقة التشفيرية بين المفتاح الخاص والشهادة.")
            val activeName = prefs(context).getString(KEY_ACTIVE_FILE, null)
            buildKeystoreInfo(file, alias, cert, isActive = file.name == activeName)
        }
    }

    fun loadActiveSigningMaterial(context: Context): ActiveSigningMaterial? {
        val p = prefs(context)
        val fileName = p.getString(KEY_ACTIVE_FILE, null) ?: return null
        val alias = p.getString(KEY_ACTIVE_ALIAS, null) ?: return null
        val storePass = getSecret(p, "$KEY_PASS_PREFIX$fileName") ?: return null
        val keyPass = getSecret(p, "$KEY_KEYPASS_PREFIX$fileName") ?: storePass
        val file = runCatching { resolveSafeKeystoreFile(context, fileName) }.getOrNull() ?: return null
        if (!file.exists()) return null

        return runCatching {
            val ks = KeyStore.getInstance("PKCS12")
            FileInputStream(file).use { fis -> ks.load(fis, storePass.toCharArray()) }
            val privateKey = ks.getKey(alias, keyPass.toCharArray()) as? PrivateKey ?: return null
            val cert = ks.getCertificate(alias) as? X509Certificate ?: return null
            val info = buildKeystoreInfo(file, alias, cert, isActive = true)
            ActiveSigningMaterial(info, privateKey, cert)
        }.getOrNull()
    }

    /**
     * Loads or generates a persistent PKCS#12 RSA-2048 debug keystore (`debug.p12`)
     * for genuine ApkSigner v1/v2/v3 signing on Debug builds.
     */
    fun loadOrCreateDebugSigningMaterial(context: Context): ActiveSigningMaterial {
        val debugFile = File(keystoresDir(context), "omnidroid-debug.p12")
        val debugAlias = "androiddebugkey"
        val debugPass = "android".toCharArray()

        if (debugFile.exists()) {
            val loaded = runCatching {
                val ks = KeyStore.getInstance("PKCS12")
                FileInputStream(debugFile).use { fis -> ks.load(fis, debugPass) }
                val key = ks.getKey(debugAlias, debugPass) as? PrivateKey
                val cert = ks.getCertificate(debugAlias) as? X509Certificate
                if (key != null && cert != null) {
                    val info = buildKeystoreInfo(debugFile, debugAlias, cert, isActive = false)
                    ActiveSigningMaterial(info, key, cert)
                } else null
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val keyPair = kpg.generateKeyPair()
        val now = Date()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            time = now
            add(Calendar.YEAR, 30)
        }
        val cert = generateSelfSignedX509Certificate(
            keyPair = keyPair,
            commonName = "Android Debug",
            organization = "OmniDroid Studio",
            country = "US",
            notBefore = now,
            notAfter = cal.time
        )
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(debugAlias, keyPair.private, debugPass, arrayOf(cert))
        FileOutputStream(debugFile).use { fos -> ks.store(fos, debugPass) }

        val info = buildKeystoreInfo(debugFile, debugAlias, cert, isActive = false)
        return ActiveSigningMaterial(info, keyPair.private, cert)
    }

    fun deleteKeystore(context: Context, fileName: String): Boolean {
        val file = runCatching { resolveSafeKeystoreFile(context, fileName) }.getOrNull() ?: return false
        val p = prefs(context)
        val activeName = p.getString(KEY_ACTIVE_FILE, null)
        p.edit().apply {
            remove("$KEY_PASS_PREFIX${file.name}")
            remove("$KEY_KEYPASS_PREFIX${file.name}")
            remove("$KEY_ALIAS_PREFIX${file.name}")
            if (activeName == file.name) {
                remove(KEY_ACTIVE_FILE)
                remove(KEY_ACTIVE_ALIAS)
            }
        }.apply()
        return if (file.exists()) file.delete() else false
    }

    fun fingerprintHex(bytes: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    private fun buildKeystoreInfo(
        file: File,
        alias: String,
        cert: X509Certificate,
        isActive: Boolean
    ): ReleaseKeystoreInfo {
        val encoded = cert.encoded
        return ReleaseKeystoreInfo(
            id = file.name,
            fileName = file.name,
            filePath = file.absolutePath,
            alias = alias,
            subjectDn = cert.subjectX500Principal.name,
            sha1Fingerprint = fingerprintHex(encoded, "SHA-1"),
            sha256Fingerprint = fingerprintHex(encoded, "SHA-256"),
            validFromMillis = cert.notBefore.time,
            validUntilMillis = cert.notAfter.time,
            isActive = isActive
        )
    }

    /**
     * Generates a valid RFC 5280 DER-encoded X.509 v3 self-signed certificate using pure Java/Android
     * security primitives without depending on internal `sun.security.*` APIs.
     */
    internal fun generateSelfSignedX509Certificate(
        keyPair: java.security.KeyPair,
        commonName: String,
        organization: String,
        country: String,
        notBefore: Date,
        notAfter: Date
    ): X509Certificate {
        // sha256WithRSAEncryption OID: 1.2.840.113549.1.1.11
        val sha256RsaAlgId = derSequence(
            derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
            byteArrayOf(0x05, 0x00) // NULL
        )

        val nameDer = derX500Name(
            commonName = commonName,
            organization = organization,
            country = country
        )

        val serialBytes = BigInteger(63, SecureRandom()).abs().max(BigInteger.ONE).toByteArray()
        val versionField = derExplicitTag(0, derInteger(byteArrayOf(0x02))) // v3 = 2
        val serialField = derInteger(serialBytes)
        val validityField = derSequence(derTime(notBefore), derTime(notAfter))
        val spkiField = keyPair.public.encoded // Already DER SubjectPublicKeyInfo

        val tbsCert = derSequence(
            versionField,
            serialField,
            sha256RsaAlgId,
            nameDer,
            validityField,
            nameDer,
            spkiField
        )

        val signatureBytes = Signature.getInstance("SHA256withRSA").run {
            initSign(keyPair.private)
            update(tbsCert)
            sign()
        }

        val fullCertDer = derSequence(
            tbsCert,
            sha256RsaAlgId,
            derBitString(signatureBytes)
        )

        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(fullCertDer)) as X509Certificate
    }

    private fun derX500Name(commonName: String, organization: String, country: String): ByteArray {
        val rdns = listOf(
            // C = country (2.5.4.6 PrintableString)
            derSet(derSequence(derOid(byteArrayOf(0x55, 0x04, 0x06)), derTag(0x13, country.toByteArray(Charsets.US_ASCII)))),
            // O = organization (2.5.4.10 UTF8String)
            derSet(derSequence(derOid(byteArrayOf(0x55, 0x04, 0x0A)), derTag(0x0C, organization.toByteArray(Charsets.UTF_8)))),
            // CN = commonName (2.5.4.3 UTF8String)
            derSet(derSequence(derOid(byteArrayOf(0x55, 0x04, 0x03)), derTag(0x0C, commonName.toByteArray(Charsets.UTF_8))))
        )
        return derSequence(*rdns.toTypedArray())
    }

    private fun derTime(date: Date): ByteArray {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = date }
        val year = cal.get(Calendar.YEAR)
        return if (year in 1950..2049) {
            val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            derTag(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII)) // UTCTime
        } else {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            derTag(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII)) // GeneralizedTime
        }
    }

    private fun derSequence(vararg elements: ByteArray): ByteArray {
        val body = concat(*elements)
        return derTag(0x30, body)
    }

    private fun derSet(vararg elements: ByteArray): ByteArray {
        val body = concat(*elements)
        return derTag(0x31, body)
    }

    private fun derOid(oidBytes: ByteArray): ByteArray = derTag(0x06, oidBytes)

    private fun derInteger(positiveBytes: ByteArray): ByteArray {
        val normalized = if (positiveBytes.isNotEmpty() && (positiveBytes[0].toInt() and 0x80) != 0) {
            byteArrayOf(0x00) + positiveBytes
        } else {
            positiveBytes
        }
        return derTag(0x02, normalized)
    }

    private fun derBitString(bytes: ByteArray): ByteArray {
        return derTag(0x03, byteArrayOf(0x00) + bytes)
    }

    private fun derExplicitTag(tagNumber: Int, inner: ByteArray): ByteArray {
        return derTag(0xA0 or (tagNumber and 0x1F), inner)
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            len <= 0xFFFF -> {
                out.write(0x82)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }
}
