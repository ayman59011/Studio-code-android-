package com.omnidroid.ide.network

import android.content.Context
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Real OkHttp EventListener + Interceptor capturing live DNS, TCP, TLS, TTFB,
 * download timings, headers, payloads, and errors for the IDE Network Inspector,
 * backed by a shared 16 MB disk HTTP cache.
 */
object IdeNetworkTrafficRecorder {

    private const val HTTP_CACHE_DIR_NAME = "http_cache"
    const val HTTP_CACHE_MAX_BYTES = 16L * 1024L * 1024L

    private val _traffic = MutableStateFlow<List<NetworkTrafficItem>>(emptyList())
    val traffic: StateFlow<List<NetworkTrafficItem>> = _traffic.asStateFlow()

    @Volatile
    var isRecording: Boolean = true

    @Volatile
    private var httpCacheDir: File? = null

    private val clientRef = AtomicReference<OkHttpClient?>()

    private class TimingAccumulator {
        var callStartNs: Long = System.nanoTime()
        var dnsStartNs: Long = 0L
        var dnsEndNs: Long = 0L
        var connectStartNs: Long = 0L
        var secureConnectStartNs: Long = 0L
        var secureConnectEndNs: Long = 0L
        var connectEndNs: Long = 0L
        var requestEndNs: Long = 0L
        var responseHeadersStartNs: Long = 0L
        var responseBodyEndNs: Long = 0L
    }

    private val callTimings = ConcurrentHashMap<Call, TimingAccumulator>()

    private val eventListenerFactory = EventListener.Factory { call ->
        val acc = TimingAccumulator()
        callTimings[call] = acc
        object : EventListener() {
            override fun dnsStart(call: Call, domainName: String) {
                acc.dnsStartNs = System.nanoTime()
            }

            override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
                acc.dnsEndNs = System.nanoTime()
            }

            override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                acc.connectStartNs = System.nanoTime()
            }

            override fun secureConnectStart(call: Call) {
                acc.secureConnectStartNs = System.nanoTime()
            }

            override fun secureConnectEnd(call: Call, handshake: okhttp3.Handshake?) {
                acc.secureConnectEndNs = System.nanoTime()
            }

            override fun connectEnd(
                call: Call,
                inetSocketAddress: InetSocketAddress,
                proxy: Proxy,
                protocol: Protocol?
            ) {
                acc.connectEndNs = System.nanoTime()
            }

            override fun requestHeadersEnd(call: Call, request: Request) {
                acc.requestEndNs = System.nanoTime()
            }

            override fun requestBodyEnd(call: Call, byteCount: Long) {
                acc.requestEndNs = System.nanoTime()
            }

            override fun responseHeadersStart(call: Call) {
                acc.responseHeadersStartNs = System.nanoTime()
            }

            override fun responseBodyEnd(call: Call, byteCount: Long) {
                acc.responseBodyEndNs = System.nanoTime()
            }

            override fun callEnd(call: Call) {
                callTimings.remove(call)
            }

            override fun callFailed(call: Call, ioe: IOException) {
                callTimings.remove(call)
            }
        }
    }

    private val interceptor = Interceptor { chain ->
        val request = chain.request()
        val call = chain.call()
        val startMs = System.currentTimeMillis()
        val startNs = System.nanoTime()

        val reqMethod = runCatching { HttpMethod.valueOf(request.method.uppercase()) }
            .getOrDefault(HttpMethod.GET)
        val reqHeaders = (0 until request.headers.size).map { idx ->
            val headerName = request.headers.name(idx)
            val rawVal = request.headers.value(idx)
            HttpHeader(headerName, if (isSensitiveHeader(headerName)) "[REDACTED]" else rawVal)
        }
        val reqContentType = request.body?.contentType()?.toString()
            ?: request.header("Content-Type")
            ?: "text/plain"
        val isReqTextual = reqContentType.contains("json", true) ||
            reqContentType.contains("xml", true) ||
            reqContentType.contains("text", true) ||
            reqContentType.contains("x-www-form-urlencoded", true)
        val declaredReqLen = runCatching { request.body?.contentLength() ?: -1L }.getOrDefault(-1L)
        val reqBodyStr = request.body?.takeIf {
            isRecording && !it.isOneShot() && !it.isDuplex() && isReqTextual && declaredReqLen in 1L..16_384L
        }?.let { body ->
            runCatching {
                val buf = okio.Buffer()
                body.writeTo(buf)
                redactSensitiveBody(buf.readUtf8().take(16_384))
            }.getOrNull()
        }
        val reqSize = declaredReqLen.coerceAtLeast(0L)
            .coerceAtLeast(reqBodyStr?.toByteArray()?.size?.toLong() ?: 0L)
        val safeUrl = redactSensitiveUrl(request.url.toString())
        val safeQuery = redactSensitiveQuery(request.url.encodedQuery)

        try {
            val response = chain.proceed(request)
            val endNs = System.nanoTime()
            val acc = callTimings[call]

            val totalMs = ((endNs - startNs) / 1_000_000L).coerceAtLeast(1L)
            val dnsMs = if (acc != null && acc.dnsEndNs > acc.dnsStartNs) {
                (acc.dnsEndNs - acc.dnsStartNs) / 1_000_000L
            } else 0L
            val sslMs = if (acc != null && acc.secureConnectEndNs > acc.secureConnectStartNs) {
                (acc.secureConnectEndNs - acc.secureConnectStartNs) / 1_000_000L
            } else 0L
            val connectTotalMs = if (acc != null && acc.connectEndNs > acc.connectStartNs) {
                (acc.connectEndNs - acc.connectStartNs) / 1_000_000L
            } else 0L
            val tcpMs = (connectTotalMs - sslMs).coerceAtLeast(0L)
            val ttfbMs = if (acc != null && acc.responseHeadersStartNs > acc.requestEndNs && acc.requestEndNs > 0L) {
                (acc.responseHeadersStartNs - acc.requestEndNs) / 1_000_000L
            } else {
                (totalMs - dnsMs - connectTotalMs).coerceAtLeast(0L)
            }

            val respHeaders = (0 until response.headers.size).map { idx ->
                val headerName = response.headers.name(idx)
                val rawVal = response.headers.value(idx)
                HttpHeader(headerName, if (isSensitiveHeader(headerName)) "[REDACTED]" else rawVal)
            }
            val contentType = response.header("Content-Type") ?: "application/octet-stream"
            val isTextual = contentType.contains("json", true) ||
                contentType.contains("xml", true) ||
                contentType.contains("text", true) ||
                contentType.contains("yaml", true) ||
                contentType.contains("javascript", true)

            var respBodyPreview: String? = null
            var respSize = response.header("Content-Length")?.toLongOrNull() ?: -1L

            if (isTextual && isRecording) {
                val peekText = runCatching { response.peekBody(32_768L).string() }.getOrNull()
                if (peekText != null) {
                    respBodyPreview = redactSensitiveBody(peekText)
                    if (respSize < 0L) respSize = peekText.toByteArray(Charsets.UTF_8).size.toLong()
                }
            } else if (respSize < 0L) {
                respSize = 0L
            }

            val finalTotalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(totalMs)
            val downloadMs = (finalTotalMs - dnsMs - tcpMs - sslMs - ttfbMs).coerceAtLeast(0L)

            if (isRecording) {
                val item = NetworkTrafficItem(
                    timestamp = startMs,
                    method = reqMethod,
                    url = safeUrl,
                    host = request.url.host,
                    path = request.url.encodedPath.ifBlank { "/" } +
                        (safeQuery?.let { "?$it" } ?: ""),
                    statusCode = response.code,
                    statusMessage = response.message.ifBlank { "HTTP ${response.code}" },
                    requestHeaders = reqHeaders,
                    responseHeaders = respHeaders,
                    requestBody = reqBodyStr,
                    responseBody = if (isTextual) respBodyPreview else "<binary payload: ${respSize} bytes ($contentType)>",
                    requestContentType = reqContentType,
                    responseContentType = contentType,
                    requestSize = reqSize,
                    responseSize = respSize.coerceAtLeast(0L),
                    timing = NetworkTiming(
                        dnsMs = dnsMs,
                        connectMs = tcpMs,
                        sslMs = sslMs,
                        ttfbMs = ttfbMs,
                        downloadMs = downloadMs,
                        totalDurationMs = finalTotalMs
                    ),
                    error = if (response.code >= 400) "HTTP ${response.code} ${response.message}" else null
                )
                recordItem(item)
            }

            IdeLogBus.log(
                level = if (response.code >= 400) LogLevel.WARN else LogLevel.INFO,
                tag = "OkHttp",
                message = "${reqMethod.name} $safeUrl -> ${response.code} (${finalTotalMs}ms)"
            )

            response
        } catch (ioe: IOException) {
            val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            if (isRecording) {
                recordItem(
                    NetworkTrafficItem(
                        timestamp = startMs,
                        method = reqMethod,
                        url = request.url.toString(),
                        host = request.url.host,
                        path = request.url.encodedPath.ifBlank { "/" },
                        statusCode = 0,
                        statusMessage = ioe::class.java.simpleName,
                        requestHeaders = reqHeaders,
                        responseHeaders = emptyList(),
                        requestBody = reqBodyStr,
                        responseBody = "Network Error: ${ioe.message ?: ioe::class.java.simpleName}",
                        requestContentType = reqContentType,
                        responseContentType = "text/plain",
                        requestSize = reqSize,
                        responseSize = 0L,
                        timing = NetworkTiming(totalDurationMs = totalMs),
                        error = ioe.message ?: ioe::class.java.simpleName
                    )
                )
            }
            IdeLogBus.log(
                level = LogLevel.ERROR,
                tag = "OkHttp",
                message = "${reqMethod.name} ${request.url} FAILED: ${ioe.message}"
            )
            throw ioe
        }
    }

    private fun buildClient(cacheDir: File?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .eventListenerFactory(eventListenerFactory)
            .addInterceptor(interceptor)
        if (cacheDir != null) {
            runCatching {
                cacheDir.mkdirs()
                builder.cache(Cache(cacheDir, HTTP_CACHE_MAX_BYTES))
            }
        }
        return builder.build()
    }

    fun init(context: Context) {
        val targetDir = File(context.applicationContext.cacheDir, HTTP_CACHE_DIR_NAME)
        val existing = clientRef.get()
        if (existing != null && existing.cache != null && httpCacheDir?.absolutePath == targetDir.absolutePath) {
            return
        }
        synchronized(this) {
            val current = clientRef.get()
            if (current != null && current.cache != null && httpCacheDir?.absolutePath == targetDir.absolutePath) {
                return
            }
            httpCacheDir = targetDir
            clientRef.set(buildClient(targetDir))
        }
    }

    val client: OkHttpClient
        get() = clientRef.get() ?: synchronized(this) {
            clientRef.get() ?: buildClient(httpCacheDir).also { clientRef.set(it) }
        }

    fun getHttpCacheSizeBytes(context: Context? = null): Long {
        val dir = httpCacheDir ?: context?.let { File(it.applicationContext.cacheDir, HTTP_CACHE_DIR_NAME) }
        val activeCacheSize = runCatching { clientRef.get()?.cache?.size() }.getOrNull()
        if (activeCacheSize != null && activeCacheSize >= 0L) return activeCacheSize
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun clearHttpCache(context: Context? = null): Boolean {
        return runCatching {
            clientRef.get()?.cache?.evictAll()
            val dir = httpCacheDir ?: context?.let { File(it.applicationContext.cacheDir, HTTP_CACHE_DIR_NAME) }
            if (dir != null && dir.exists()) {
                dir.listFiles()?.forEach { child ->
                    if (child.isDirectory) child.deleteRecursively() else child.delete()
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun recordItem(item: NetworkTrafficItem) {
        synchronized(this) {
            _traffic.value = (listOf(item) + _traffic.value).take(200)
        }
    }

    fun clear() {
        synchronized(this) {
            _traffic.value = emptyList()
        }
    }

    private val SENSITIVE_HEADERS = setOf(
        "authorization",
        "proxy-authorization",
        "cookie",
        "set-cookie",
        "x-auth-token",
        "x-api-key",
        "api-key",
        "x-github-token"
    )

    private val SENSITIVE_QUERY_KEYS = setOf(
        "token", "access_token", "refresh_token", "api_key", "apikey",
        "key", "secret", "client_secret", "code", "password"
    )

    private val SENSITIVE_JSON_FIELD_REGEX = Regex(
        """("(?:access_token|refresh_token|id_token|client_secret|api_key|apiKey|token|password|secret)"\s*:\s*")([^"]+)(")""",
        RegexOption.IGNORE_CASE
    )

    private fun isSensitiveHeader(name: String): Boolean =
        name.lowercase() in SENSITIVE_HEADERS

    private fun redactSensitiveQuery(encodedQuery: String?): String? {
        if (encodedQuery.isNullOrBlank()) return encodedQuery
        return encodedQuery.split('&').joinToString("&") { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) return@joinToString pair
            val k = pair.substring(0, eqIdx)
            if (k.lowercase() in SENSITIVE_QUERY_KEYS) "$k=[REDACTED]" else pair
        }
    }

    private fun redactSensitiveUrl(rawUrl: String): String {
        val qIdx = rawUrl.indexOf('?')
        if (qIdx < 0) return rawUrl
        val hashIdx = rawUrl.indexOf('#', startIndex = qIdx)
        val base = rawUrl.substring(0, qIdx)
        val query = if (hashIdx >= 0) rawUrl.substring(qIdx + 1, hashIdx) else rawUrl.substring(qIdx + 1)
        val fragment = if (hashIdx >= 0) rawUrl.substring(hashIdx) else ""
        val safeQuery = redactSensitiveQuery(query)
        return "$base?$safeQuery$fragment"
    }

    private fun redactSensitiveBody(body: String): String {
        return SENSITIVE_JSON_FIELD_REGEX.replace(body) { m ->
            "${m.groupValues[1]}[REDACTED]${m.groupValues[3]}"
        }
    }

    suspend fun executeLiveRequest(
        method: HttpMethod,
        url: String,
        body: String? = null,
        contentType: String = "application/json; charset=utf-8"
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val trimmed = url.trim()
            require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                "URL must start with http:// or https://"
            }
            val reqBody = if (method == HttpMethod.GET || method == HttpMethod.HEAD || method == HttpMethod.OPTIONS) {
                null
            } else {
                (body ?: "").toRequestBody(contentType.toMediaTypeOrNull())
            }
            val request = Request.Builder()
                .url(trimmed)
                .method(method.name, reqBody)
                .header("User-Agent", "OmniDroid-Studio/${com.example.BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { resp ->
                Result.success(resp.code)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
