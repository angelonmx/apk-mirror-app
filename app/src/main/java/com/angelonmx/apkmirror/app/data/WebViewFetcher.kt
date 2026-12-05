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

    private fun decode(raw: String): String =
        (JSONTokener(raw).nextValue() as? String).orEmpty()

    override suspend fun get(url: String): String = limiter.run {
        withContext(Dispatchers.Main) {
            val w = view()
            finishedUrl = null
            w.loadUrl(url)
            var html = ""
            // Wait up to ~30 s for the load, and for a browser-check page to clear itself.
            var tries = 0
            while (html.isEmpty() && tries++ < 60) {
                delay(500)
                if (finishedUrl != null) {
                    val title = decode(js(w, "document.title"))
                    if (!title.contains("Just a moment", true) && !title.contains("Attention Required", true)) {
                        html = decode(js(w, "document.documentElement.outerHTML"))
                    }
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
