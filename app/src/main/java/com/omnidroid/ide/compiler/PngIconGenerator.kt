package com.omnidroid.ide.compiler

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * Pure-Kotlin genuine RGBA PNG generator & binary decoder for APK launcher icons and drawables.
 * Produces real `89 50 4E 47` PNG archives decodable by Android AssetManager / BitmapFactory
 * instead of placeholder ASCII text files.
 */
object PngIconGenerator {

    private const val BASE64_PNG_PREFIX = "BASE64_PNG:"
    private const val BASE64_BIN_PREFIX = "BASE64_BIN:"

    fun encodeAsIdeContent(pngBytes: ByteArray): String {
        return BASE64_PNG_PREFIX + pngBytes.toByteString().base64()
    }

    fun isBase64BinaryContent(content: String): Boolean {
        return content.startsWith(BASE64_PNG_PREFIX) || content.startsWith(BASE64_BIN_PREFIX)
    }

    /**
     * Decodes a binary resource (`BASE64_PNG:` / `BASE64_BIN:`), or if an older saved project
     * contains placeholder ASCII bytes (e.g. `RIFF\u0000[WEBP_IMAGE_PLACEHOLDER]`), transparently
     * emits a valid crisp launcher PNG so built APKs never crash decoding mipmap icons.
     */
    fun decodeOrGenerateBinaryResource(
        entryPath: String,
        content: String
    ): ByteArray {
        if (content.startsWith(BASE64_PNG_PREFIX)) {
            return content.removePrefix(BASE64_PNG_PREFIX).trim()
                .decodeBase64()?.toByteArray()
                ?: generateLauncherIconPng(96, isRound = entryPath.contains("round"))
        }
        if (content.startsWith(BASE64_BIN_PREFIX)) {
            return content.removePrefix(BASE64_BIN_PREFIX).trim()
                .decodeBase64()?.toByteArray()
                ?: ByteArray(0)
        }
        if (content.contains("PLACEHOLDER", ignoreCase = true) &&
            (entryPath.endsWith(".png", true) || entryPath.endsWith(".webp", true) || entryPath.endsWith(".jpg", true))
        ) {
            val size = when {
                entryPath.contains("xxxhdpi") -> 192
                entryPath.contains("xxhdpi") -> 144
                entryPath.contains("xhdpi") -> 96
                entryPath.contains("hdpi") -> 72
                else -> 48
            }
            return generateLauncherIconPng(size, isRound = entryPath.contains("round"))
        }
        return content.toByteArray(Charsets.ISO_8859_1)
    }

    fun generateLauncherIconPng(
        size: Int,
        isRound: Boolean = false,
        accentColorArgb: Int = 0xFF3DDC84.toInt(),
        darkColorArgb: Int = 0xFF0F3D3E.toInt()
    ): ByteArray {
        val w = size.coerceIn(24, 256)
        val h = w
        val raw = ByteArray((1 + w * 4) * h)

        val bgA = (accentColorArgb ushr 24) and 0xFF
        val bgR1 = (accentColorArgb ushr 16) and 0xFF
        val bgG1 = (accentColorArgb ushr 8) and 0xFF
        val bgB1 = accentColorArgb and 0xFF

        val bgR2 = (darkColorArgb ushr 16) and 0xFF
        val bgG2 = (darkColorArgb ushr 8) and 0xFF
        val bgB2 = darkColorArgb and 0xFF

        val half = w / 2.0f
        val cornerRadius = if (isRound) half else w * 0.22f
        val margin = w * 0.06f

        for (y in 0 until h) {
            val rowStart = y * (1 + w * 4)
            raw[rowStart] = 0 // Filter type None
            val fy = y + 0.5f
            for (x in 0 until w) {
                val fx = x + 0.5f
                val alphaFactor = signedRoundedRectCoverage(
                    fx = fx,
                    fy = fy,
                    left = margin,
                    top = margin,
                    right = w - margin,
                    bottom = h - margin,
                    radius = cornerRadius
                )
                val off = rowStart + 1 + x * 4
                if (alphaFactor <= 0f) {
                    raw[off] = 0
                    raw[off + 1] = 0
                    raw[off + 2] = 0
                    raw[off + 3] = 0
                    continue
                }

                val t = ((fx / w) * 0.55f + (fy / h) * 0.45f).coerceIn(0f, 1f)
                var r = (bgR2 + (bgR1 - bgR2) * (1f - t)).toInt().coerceIn(0, 255)
                var g = (bgG2 + (bgG1 - bgG2) * (1f - t)).toInt().coerceIn(0, 255)
                var b = (bgB2 + (bgB1 - bgB2) * (1f - t)).toInt().coerceIn(0, 255)

                // Draw crisp stylized geometric monogram / Android emblem in center
                val dx = (fx - half) / w
                val dy = (fy - half) / h
                val distCenter = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val inRing = distCenter in 0.20f..0.28f
                val inCore = distCenter <= 0.11f
                if (inRing || inCore) {
                    r = 255
                    g = 255
                    b = 255
                }

                raw[off] = r.toByte()
                raw[off + 1] = g.toByte()
                raw[off + 2] = b.toByte()
                raw[off + 3] = (bgA * alphaFactor).toInt().coerceIn(0, 255).toByte()
            }
        }

        val compressed = deflateBytes(raw)
        val out = ByteArrayOutputStream()
        // PNG Signature
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        // IHDR
        val ihdr = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(w)
            putInt(h)
            put(8.toByte()) // bit depth
            put(6.toByte()) // RGBA color type
            put(0.toByte()) // compression
            put(0.toByte()) // filter
            put(0.toByte()) // interlace
        }.array()
        writePngChunk(out, "IHDR", ihdr)
        writePngChunk(out, "IDAT", compressed)
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun signedRoundedRectCoverage(
        fx: Float,
        fy: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float
    ): Float {
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val halfW = (right - left) / 2f - radius
        val halfH = (bottom - top) / 2f - radius
        val qx = kotlin.math.max(kotlin.math.abs(fx - cx) - halfW, 0f)
        val qy = kotlin.math.max(kotlin.math.abs(fy - cy) - halfH, 0f)
        val dist = kotlin.math.hypot(qx.toDouble(), qy.toDouble()).toFloat() - radius
        return when {
            dist <= -0.75f -> 1f
            dist >= 0.75f -> 0f
            else -> (0.75f - dist) / 1.5f
        }
    }

    private fun deflateBytes(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size / 2 + 64)
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            if (count > 0) out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(data.size).array()
        out.write(lenBuf)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(crc).array())
    }
}
