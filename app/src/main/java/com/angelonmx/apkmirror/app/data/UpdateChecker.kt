package com.angelonmx.apkmirror.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class LatestRelease(val version: String, val url: String, val apkUrl: String? = null, val apkName: String? = null, val notes: String = "", val published: String = "")

class UpdateCheckException(val reason: String) : Exception(reason)

/**
 * Reads the project's GitHub releases and says if one is newer. Pre-releases count: this project publishes them as pre-releases,
 * and GitHub's "/releases/latest" ignores those (it answers 404), so the list endpoint is used instead.
 * Checking never downloads or installs anything; that happens only when the user taps.
 */
object UpdateChecker {
    /** Repo that publishes the releases. Change here if the repo name changes. */
    const val REPO = "angelonmx/apk-mirror-app"

    fun parse(json: String): LatestRelease? = runCatching {
        val o = JSONObject(json)
        val tag = o.optString("tag_name").ifEmpty { return null }
        val url = o.optString("html_url").ifEmpty { return null }
        LatestRelease(tag.removePrefix("v"), url)
    }.getOrNull()

    /** "1.10.0" > "1.9.2"; non-numeric parts (like "-rc1") are ignored. */
    fun isNewer(latest: String, current: String): Boolean {
        fun nums(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = nums(latest); val b = nums(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** The release list of the repo: newest non-draft release by version, or null when there is none. */
    fun parseList(json: String): LatestRelease? {
        val arr = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return null
        var best: LatestRelease? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optBoolean("draft")) continue
            val tag = o.optString("tag_name"); val url = o.optString("html_url")
            if (tag.isEmpty() || url.isEmpty()) continue
            var apkUrl: String? = null; var apkName: String? = null
            val assets = o.optJSONArray("assets")
            if (assets != null) for (j in 0 until assets.length()) {
                val a = assets.optJSONObject(j) ?: continue
                val n = a.optString("name")
                if (n.endsWith(".apk", true) && !n.contains("debug", true)) { apkUrl = a.optString("browser_download_url").ifEmpty { null }; apkName = n; break }
            }
            val r = LatestRelease(tag.removePrefix("v"), url, apkUrl, apkName, o.optString("body").trim(), o.optString("published_at"))
            if (best == null || isNewer(r.version, best.version)) best = r
        }
        return best
    }

    /** One request. Returns null when the repo has no release. Throws [UpdateCheckException] with a reason on failure. */
    suspend fun fetch(client: OkHttpClient = OkHttpClient(), base: String = "https://api.github.com"): LatestRelease? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$base/repos/$REPO/releases?per_page=20")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "APKMirrorApp (update check)").build()
        try {
            client.newCall(req).execute().use { r ->
                if (r.code == 403 || r.code == 429) throw UpdateCheckException("GitHub is limiting requests (HTTP ${r.code}). Try later.")
                if (!r.isSuccessful) throw UpdateCheckException("GitHub answered HTTP ${r.code}.")
                parseList(r.body?.string().orEmpty())
            }
        } catch (e: UpdateCheckException) { throw e
        } catch (e: java.io.IOException) { throw UpdateCheckException(e.message ?: "No connection.") }
    }
}
