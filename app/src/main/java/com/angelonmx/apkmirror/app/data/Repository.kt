package com.angelonmx.apkmirror.app.data

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

interface Fetcher { suspend fun get(url: String): String }

class HttpFetcher(
    private val client: OkHttpClient = OkHttpClient(),
    private val limiter: RateLimiter = RateLimiter(),
) : Fetcher {
    override suspend fun get(url: String): String = limiter.run {
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url)
                .header("User-Agent", "APKMirrorAccesible/0.1 (open-source accessibility client; personal use)")
                .build()
            client.newCall(req).execute().use { r ->
                val body = r.body?.string().orEmpty()
                when {
                    r.code == 429 -> throw RateLimitedException()
                    r.code == 403 && Parser.isChallenge(body) -> throw ChallengeException()
                    r.code == 403 -> throw RateLimitedException()
                    !r.isSuccessful -> throw java.io.IOException("HTTP ${r.code}")
                }
                body
            }
        }
    }
}

/** Reads pages only; never touches /download.php (disallowed by robots.txt). Caches for the session. */
class Repository(private val fetcher: Fetcher, private val base: String = "https://www.apkmirror.com") {
    private class Entry(val at: Long, val html: String)
    private val cache = HashMap<String, Entry>()

    private suspend fun page(url: String, ttlMs: Long): String {
        cache[url]?.let { if (System.currentTimeMillis() - it.at < ttlMs) return it.html }
        val html = fetcher.get(url)
        cache[url] = Entry(System.currentTimeMillis(), html)
        return html
    }

    suspend fun search(query: String): List<AppResult> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        return Parser.parseSearch(page("$base/?post_type=app_release&searchtype=apk&s=$q", 10 * 60_000L))
    }
    suspend fun releases(appPath: String) = Parser.parseReleases(page(base + appPath, 60 * 60_000L))
    /** Reads the variant page and returns the URL of the site's own download page (the page behind its button). */
    suspend fun downloadPageUrl(variantPath: String): String? =
        Parser.parseDownloadPageUrl(page(base + variantPath, 60 * 60_000L), base)

    suspend fun variants(releasePath: String) = Parser.parseVariantsPage(page(base + releasePath, 60 * 60_000L), releasePath)
}
