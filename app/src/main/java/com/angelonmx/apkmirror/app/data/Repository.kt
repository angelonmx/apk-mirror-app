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

/** Reads pages only; never touches /download.php (disallowed by robots.txt). Nothing is cached: every screen reads the page again. */
class Repository(private val fetcher: Fetcher, private val base: String = "https://www.apkmirror.com") {

    /** Reads the page; an empty or half-loaded page ([valid] false) is an error so Retry reads it again. [ttlMs] is unused (no caching). */
    private suspend fun page(url: String, ttlMs: Long, expect: String? = null, valid: (String) -> Boolean = { true }): String {
        val html = fetcher.get(url, expect)
        if (!valid(html)) throw EmptyPageException()
        return html
    }

    private fun searchUrl(query: String, page: Int): String {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        return "$base/?post_type=app_release&searchtype=apk&s=$q" + if (page > 1) "&page=$page" else ""
    }

    suspend fun search(query: String): List<AppResult> = searchPage(query, 1).rows

    suspend fun searchPage(query: String, page: Int): SearchPage =
        Parser.parseSearchPage(page(searchUrl(query, page), 10 * 60_000L, ".appRow"))

    /** The site's home page "Latest Uploads", grouped one entry per app. One request. */
    suspend fun home(): List<AppEntry> = Parser.groupByApp(uploadsPage(null, 1).rows)

    /** One page of recent uploads: the site's own /uploads/ list, 30 uploads per page. One request each. */
    suspend fun homePage(n: Int): UploadsPage = uploadsPage(null, n)

    /**
     * One page of the uploads list, optionally for a single app ([appCategory] is the value of the site's own
     * "See more uploads" link). Page 1 has no page number in the address.
     */
    suspend fun uploadsPage(appCategory: String?, n: Int): UploadsPage {
        val url = (if (n <= 1) "$base/uploads/" else "$base/uploads/page/$n/") +
            (appCategory?.let { "?appcategory=" + it } ?: "")
        return Parser.parseUploads(page(url, 0, ".appRow") { Parser.parseUploads(it).rows.isNotEmpty() })
    }

    /** The app page: its facts and the newest versions it shows, from one request. */
    suspend fun appPage(appPath: String): AppPage {
        val html = page(base + appPath, 0, ".appRow") { Parser.parseReleases(it).isNotEmpty() }
        val rel = Parser.parseReleases(html)
        return AppPage(Parser.parseAppInfo(html, rel), rel, Parser.appCategory(html))
    }

    /** The facts shown on one variant page. One request. */
    suspend fun variantDetails(variantPath: String): List<String> =
        Parser.parseVariantDetails(page(base + variantPath, 0, ".appspec-row") { Parser.parseVariantDetails(it).isNotEmpty() })

    suspend fun releases(appPath: String) = appPage(appPath).releases    /** Reads the variant page and returns the URL of the site's own download page (the page behind its button). */
    suspend fun downloadPageUrl(variantPath: String): String? =
        Parser.parseDownloadPageUrl(page(base + variantPath, 60 * 60_000L, ".variants-table .table-row a[href*=download]"), base)

    suspend fun variants(releasePath: String) =
        Parser.parseVariantsPage(page(base + releasePath, 60 * 60_000L, ".variants-table .table-row a[href*=download]") { Parser.parseVariants(it).isNotEmpty() }, releasePath)
}
