package com.angelonmx.apkmirror.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class LatestRelease(val version: String, val url: String)

/**
 * Only looks. Reads the latest GitHub release of the project and says if it is newer.
 * It never downloads or installs anything: the user opens the release page if they want it.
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

    /** One request. Returns null when the repo has no release yet (404). Throws on network errors. */
    suspend fun fetch(client: OkHttpClient = OkHttpClient()): LatestRelease? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "APKMirrorApp/1.0 (update check, once a day)").build()
        client.newCall(req).execute().use { r ->
            if (r.code == 404) return@use null
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            parse(r.body?.string().orEmpty())
        }
    }
}
