package com.omnidroid.ide.ai

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class WebSearchHit(
    val title: String,
    val url: String,
    val snippet: String
)

/**
 * Real web search & page reader backed by OkHttp + DuckDuckGo HTML,
 * plus a hidden headless Android WebView fallback for JS-heavy documentation pages.
 */
class AiWebSearchEngine(
    private val context: Context? = null,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    suspend fun searchWeb(query: String, maxResults: Int = 5): Result<List<WebSearchHit>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("استعلام البحث فارغ."))
        }
        runCatching {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val ddgUrl = "https://html.duckduckgo.com/html/?q=$encoded"
            val req = Request.Builder()
                .url(ddgUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9,ar;q=0.8")
                .get()
                .build()

            var html = httpClient.newCall(req).execute().use { resp ->
                resp.body?.string().orEmpty()
            }

            var hits = parseDuckDuckGoHtml(html, maxResults)
            if (hits.isEmpty() && context != null) {
                // Hidden headless WebView fallback when DuckDuckGo serves a JS/challenge page
                val renderedHtml = fetchViaHiddenBrowser("https://duckduckgo.com/?q=$encoded")
                if (!renderedHtml.isNullOrBlank()) {
                    hits = parseDuckDuckGoHtml(renderedHtml, maxResults)
                }
            }
            hits
        }
    }

    suspend fun fetchUrlText(rawUrl: String, maxChars: Int = 6000): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        if (!isSafePublicHttpUrl(cleanUrl)) {
            return@withContext Result.failure(IllegalArgumentException("تم رفض الرابط غير الآمن (يجب أن يكون رابط http/https عاماً)."))
        }
        runCatching {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            val rawHtml = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }

            var plainText = stripHtmlToReadableText(rawHtml)
            if (plainText.length < 180 && context != null) {
                val rendered = fetchViaHiddenBrowser(cleanUrl)
                if (!rendered.isNullOrBlank()) {
                    plainText = rendered.trim()
                }
            }
            if (plainText.isBlank()) {
                throw IllegalStateException("تعذر استخراج محتوى نصي من الرابط: $cleanUrl")
            }
            plainText.take(maxChars)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun fetchViaHiddenBrowser(url: String): String? {
        if (!isSafePublicHttpUrl(url)) return null
        val appCtx = context?.applicationContext ?: return null
        return withTimeoutOrNull(9_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    var webView: WebView? = null
                    val cleanup = {
                        Handler(Looper.getMainLooper()).post {
                            runCatching {
                                webView?.stopLoading()
                                webView?.destroy()
                            }
                            webView = null
                        }
                    }
                    runCatching {
                        val wv = WebView(appCtx)
                        webView = wv
                        wv.settings.javaScriptEnabled = true
                        wv.settings.domStorageEnabled = false
                        wv.settings.databaseEnabled = false
                        wv.settings.allowFileAccess = false
                        wv.settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        wv.settings.allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        wv.settings.allowUniversalAccessFromFileURLs = false
                        wv.settings.javaScriptCanOpenWindowsAutomatically = false
                        wv.settings.setSupportMultipleWindows(false)
                        wv.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        wv.settings.loadsImagesAutomatically = false
                        wv.settings.blockNetworkImage = true
                        wv.settings.userAgentString = USER_AGENT
                        wv.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString().orEmpty()
                                return !isSafePublicHttpUrl(nextUrl)
                            }

                            override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                if (!cont.isActive) return
                                wv.evaluateJavascript("(document.body && document.body.innerText) ? document.body.innerText : document.documentElement.outerHTML") { raw ->
                                    val unquoted = decodeJsString(raw.orEmpty())
                                    cleanup()
                                    if (cont.isActive) cont.resume(unquoted)
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true && cont.isActive) {
                                    cleanup()
                                    cont.resume(null)
                                }
                            }
                        }
                        wv.loadUrl(url)
                        cont.invokeOnCancellation { cleanup() }
                    }.onFailure {
                        cleanup()
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun isSafePublicHttpUrl(rawUrl: String): Boolean {
            val uri = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.lowercase()?.trim('[', ']') ?: return false
            if (host.isBlank() || host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
                return false
            }
            if (host == "0.0.0.0" || host == "::1" || host.startsWith("fe80:") ||
                host.startsWith("fc") || host.startsWith("fd")
            ) {
                return false
            }
            val ipv4Match = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(host)
            if (ipv4Match != null) {
                val o1 = ipv4Match.groupValues[1].toIntOrNull() ?: return false
                val o2 = ipv4Match.groupValues[2].toIntOrNull() ?: return false
                if (o1 == 127 || o1 == 10 || o1 == 0) return false
                if (o1 == 169 && o2 == 254) return false
                if (o1 == 192 && o2 == 168) return false
                if (o1 == 172 && o2 in 16..31) return false
            }
            return true
        }

        fun defaultHttpClient(): OkHttpClient = IdeNetworkTrafficRecorder.client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun parseDuckDuckGoHtml(html: String, maxResults: Int = 5): List<WebSearchHit> {
            if (html.isBlank()) return emptyList()
            val hits = mutableListOf<WebSearchHit>()
            val anchorRegex = Regex(
                """<a[^>]*class=["'][^"']*result__a[^"']*["'][^>]*href=["']([^"']+)["'][^>]*>([\s\S]*?)</a>""",
                RegexOption.IGNORE_CASE
            )
            val snippetRegex = Regex(
                """<(?:a|div|span)[^>]*class=["'][^"']*result__snippet[^"']*["'][^>]*>([\s\S]*?)</(?:a|div|span)>""",
                RegexOption.IGNORE_CASE
            )
            val anchors = anchorRegex.findAll(html).toList()
            val snippets = snippetRegex.findAll(html).toList()

            anchors.take(maxResults).forEachIndexed { idx, match ->
                val rawHref = decodeHtmlEntities(match.groupValues[1])
                val resolvedUrl = resolveDuckDuckGoRedirect(rawHref)
                val title = stripTags(decodeHtmlEntities(match.groupValues[2])).trim()
                val snippet = snippets.getOrNull(idx)?.let {
                    stripTags(decodeHtmlEntities(it.groupValues[1])).trim()
                }.orEmpty()
                if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                    hits.add(WebSearchHit(title = title, url = resolvedUrl, snippet = snippet))
                }
            }
            return hits
        }

        private fun resolveDuckDuckGoRedirect(href: String): String {
            if (href.contains("uddg=")) {
                val encoded = href.substringAfter("uddg=").substringBefore("&")
                return runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(href)
            }
            return if (href.startsWith("//")) "https:$href" else href
        }

        fun stripHtmlToReadableText(html: String): String {
            if (html.isBlank()) return ""
            val noScripts = html
                .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""<nav[\s\S]*?</nav>""", RegexOption.IGNORE_CASE), " ")
            return stripTags(decodeHtmlEntities(noScripts))
                .replace(Regex("""[ \t]+"""), " ")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
        }

        private fun stripTags(input: String): String =
            input.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""</p>|</div>|</li>|</h[1-6]>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""<[^>]+>"""), " ")
                .replace(Regex("""\s+\n"""), "\n")
                .trim()

        private fun decodeHtmlEntities(input: String): String =
            input.replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")

        private fun decodeJsString(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed == "null" || trimmed.isBlank()) return ""
            return runCatching {
                org.json.JSONTokener(trimmed).nextValue()?.toString().orEmpty()
            }.getOrDefault(trimmed.trim('"'))
        }
    }
}
