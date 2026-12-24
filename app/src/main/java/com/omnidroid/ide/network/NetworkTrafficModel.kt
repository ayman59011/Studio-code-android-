package com.omnidroid.ide.network

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class HttpMethod {
    GET, POST, PUT, DELETE, PATCH, HEAD, OPTIONS
}

enum class HttpStatusCategory {
    INFO_1XX,
    SUCCESS_2XX,
    REDIRECT_3XX,
    CLIENT_ERR_4XX,
    SERVER_ERR_5XX,
    FAILED
}

data class HttpHeader(
    val name: String,
    val value: String
)

data class NetworkTiming(
    val dnsMs: Long = 12,
    val connectMs: Long = 24,
    val sslMs: Long = 38,
    val ttfbMs: Long = 85,
    val downloadMs: Long = 45,
    val totalDurationMs: Long = 204
)

data class NetworkTrafficItem(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val method: HttpMethod = HttpMethod.GET,
    val url: String,
    val host: String,
    val path: String,
    val statusCode: Int = 200,
    val statusMessage: String = "OK",
    val requestHeaders: List<HttpHeader> = emptyList(),
    val responseHeaders: List<HttpHeader> = emptyList(),
    val requestBody: String? = null,
    val responseBody: String? = null,
    val requestContentType: String = "application/json",
    val responseContentType: String = "application/json",
    val requestSize: Long = 0L,
    val responseSize: Long = 0L,
    val timing: NetworkTiming = NetworkTiming(),
    val error: String? = null
) {
    val statusCategory: HttpStatusCategory
        get() = when (statusCode) {
            in 100..199 -> HttpStatusCategory.INFO_1XX
            in 200..299 -> HttpStatusCategory.SUCCESS_2XX
            in 300..399 -> HttpStatusCategory.REDIRECT_3XX
            in 400..499 -> HttpStatusCategory.CLIENT_ERR_4XX
            in 500..599 -> HttpStatusCategory.SERVER_ERR_5XX
            else -> HttpStatusCategory.FAILED
        }

    val formattedTime: String
        get() {
            val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }

    fun toCurlCommand(): String {
        val sb = StringBuilder("curl -X ${method.name} '$url'")
        requestHeaders.forEach { header ->
            sb.append(" \\\n  -H '${header.name}: ${header.value}'")
        }
        if (!requestBody.isNullOrBlank()) {
            val escapedBody = requestBody.replace("'", "'\\''")
            sb.append(" \\\n  --data '$escapedBody'")
        }
        return sb.toString()
    }
}
