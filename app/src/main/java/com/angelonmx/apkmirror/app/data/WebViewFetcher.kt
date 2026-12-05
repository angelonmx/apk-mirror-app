package com.angelonmx.apkmirror.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Loads pages in a hidden WebView (a real browser engine, so the site's browser check passes like in Chrome)
 * and returns the page HTML. Requests go through the same [RateLimiter] (3 s apart, one at a time).
 * The WebView is never shown and never taps anything on the site.
 */
class WebViewFetcher(context: Context, private val limiter: RateLimiter = RateLimiter()) : Fetcher {
    private val app = context.applicationContext
    private var webView: WebView? = null
    @Volatile private var finishedUrl: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    private fun view(): WebView = webView ?: WebView(app).also { w ->
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.blockNetworkImage = true
        w.settings.userAgentString = w.settings.userAgentString + " APKMirrorAccesible/0.1"
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, url: String) { finishedUrl = url }
        }
        webView = w
    }

    private suspend fun js(w: WebView, script: String): String = suspendCancellableCoroutine { c ->
        w.evaluateJavascript(script) { c.resume(it ?: "null") }
    }

    /** Forget the browser engine's cached pages and history. Cookies stay so the site's browser check is not repeated every time. */
    fun clearCaches() { view().apply { clearCache(true); clearHistory() }; android.webkit.WebStorage.getInstance().deleteAllData() }

    private fun decode(raw: String): String =
        (JSONTokener(raw).nextValue() as? String).orEmpty()

    override suspend fun get(url: String): String = get(url, null)

    /**
     * Loads [url], waits for the browser check to clear, and for the page to really be this page (not the previous one)
     * and, when [expect] is given, for that element to exist (up to about 20 s more). Returns the HTML as it is then.
     */
    override suspend fun get(url: String, expect: String?): String = limiter.run {
        withContext(Dispatchers.Main) {
            val w = view()
            finishedUrl = null
            w.loadUrl(url)
            val wantPath = url.substringBefore('?').substringBefore('#').trimEnd('/').substringAfter("://")
            var html = ""
            var tries = 0
            var readyAt = -1
            while (tries++ < 100) {
                delay(500)
                val fin = finishedUrl ?: continue
                if (fin.startsWith("about:")) continue
                val title = decode(js(w, "document.title"))
                if (title.contains("Just a moment", true) || title.contains("Attention Required", true)) continue
                val here = decode(js(w, "location.href")).substringBefore('?').substringBefore('#').trimEnd('/').substringAfter("://")
                // After a redirect the path can differ; do not wait forever for an exact match.
                if (here != wantPath && tries < 40) continue
                if (readyAt < 0) readyAt = tries
                val present = expect == null || js(w, "document.querySelector(${JSONObject.quote(expect)}) !== null") == "true"
                if (present || tries - readyAt >= 40) {
                    html = decode(js(w, "document.documentElement.outerHTML"))
                    break
                }
            }
            if (html.isEmpty()) {
                val t = decode(js(w, "document.title"))
                if (t.contains("Just a moment", true) || t.contains("Attention", true)) throw ChallengeException()
                throw java.io.IOException("Timeout")
            }
            if (Parser.isChallenge(html)) throw ChallengeException()
            if (Parser.isBlocked(html)) throw RateLimitedException()
            html
        }
    }

    /**
     * One user-initiated download. Opens the site's own download page in the hidden WebView, as a browser would.
     * The page's own script starts the file download after the site's own wait; the WebView hands that request
     * to us instead of saving it, and we return it. We never request download.php ourselves.
     * Returns null when the page did not start a download in [waitMs] (caller offers the open-in-site fallback).
     */
    suspend fun captureDownload(downloadPageUrl: String, waitMs: Long = 25_000): DownloadRequest? = limiter.run {
        withContext(Dispatchers.Main) {
            val w = view()
            val got = CompletableDeferred<DownloadRequest>()
            w.setDownloadListener { url, ua, disp, mime, _ ->
                got.complete(DownloadRequest(url, ua, CookieManager.getInstance().getCookie(url).orEmpty(), disp, mime))
            }
            finishedUrl = null
            w.loadUrl(downloadPageUrl)
            var waited = 0L
            while (!got.isCompleted && waited < waitMs) { delay(250); waited += 250 }
            w.setDownloadListener(null)
            w.stopLoading()
            w.loadUrl("about:blank")
            if (got.isCompleted) got.await() else null
        }
    }
}
