package com.angelonmx.apkmirror.app.data

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

interface Fetcher {
    suspend fun get(url: String): String
    /** [expect] is a CSS selector that must be on the page before it counts as loaded (browser-based fetchers wait for it). */
    suspend fun get(url: String, expect: String?): String = get(url)
}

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

    /** A page is cached only after it passed [valid], so an empty or half-loaded page is never kept and retry really re-loads. */
    private suspend fun page(url: String, ttlMs: Long, expect: String? = null, valid: (String) -> Boolean = { true }): String {
        cache[url]?.let { if (System.currentTimeMillis() - it.at < ttlMs) return it.html }
        val html = fetcher.get(url, expect)
        if (!valid(html)) throw EmptyPageException()
        cache[url] = Entry(System.currentTimeMillis(), html)
        return html
    }

    private fun searchUrl(query: String, page: Int): String {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        return "$base/?post_type=app_release&searchtype=apk&s=$q" + if (page > 1) "&page=$page" else ""
    }

    suspend fun search(query: String): List<AppResult> = searchPage(query, 1).rows

    suspend fun searchPage(query: String, page: Int): SearchPage =
        Parser.parseSearchPage(page(searchUrl(query, page), 10 * 60_000L, ".appRow"))

    suspend fun releases(appPath: String) =
        Parser.parseReleases(page(base + appPath, 60 * 60_000L, ".listWidget .appRow") { Parser.parseReleases(it).isNotEmpty() })
    /** Reads the variant page and returns the URL of the site's own download page (the page behind its button). */
    suspend fun downloadPageUrl(variantPath: String): String? =
        Parser.parseDownloadPageUrl(page(base + variantPath, 60 * 60_000L, ".variants-table .table-row a[href*=download]"), base)

    suspend fun variants(releasePath: String) =
        Parser.parseVariantsPage(page(base + releasePath, 60 * 60_000L, ".variants-table .table-row a[href*=download]") { Parser.parseVariants(it).isNotEmpty() }, releasePath)
}
