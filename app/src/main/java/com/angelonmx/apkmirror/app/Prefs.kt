package com.angelonmx.apkmirror.app

import android.content.Context

/** Other saved choices. The search list keeps loading pages for as long as the user asks, so it has no limit of its own. */
object SearchPrefs {
    /** Check for updates when the app opens. On by default. */
    fun autoUpdate(c: Context): Boolean = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("auto_update", true)
    fun saveAutoUpdate(c: Context, on: Boolean) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putBoolean("auto_update", on).apply() }
}

/** How many recent apps the Explore tab lists. Each page of the site's list is 30 uploads, one request, 3 seconds apart. */
object HomePrefs {
    val options = listOf(25, 50, 100, 200)
    const val DEFAULT = 25
    fun count(c: Context): Int = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("home_count", DEFAULT).takeIf { it in options } ?: DEFAULT
    fun save(c: Context, n: Int) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putInt("home_count", n).apply() }
}

/** How many versions one page of an app's version list shows. */
object VersionsPrefs {
    val options = listOf(10, 20, 30, 50)
    const val DEFAULT = 20
    fun perPage(c: Context): Int = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("versions_per_page", DEFAULT).takeIf { it in options } ?: DEFAULT
    fun save(c: Context, n: Int) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putInt("versions_per_page", n).apply() }
}

/** Appearance choices. Saved as plain preferences. */
object Appearance {
    val accents = listOf("violet", "blue", "green", "orange", "red", "pink")
    val modes = listOf("system", "light", "dark")
    private fun p(c: Context) = c.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    fun mode(c: Context) = p(c).getString("theme_mode", "system")?.takeIf { it in modes } ?: "system"
    fun accent(c: Context) = p(c).getString("theme_accent", "violet")?.takeIf { it in accents } ?: "violet"
    fun contrast(c: Context) = p(c).getBoolean("theme_contrast", false)
    fun save(c: Context, mode: String, accent: String, contrast: Boolean) { p(c).edit().putString("theme_mode", mode).putString("theme_accent", accent).putBoolean("theme_contrast", contrast).apply() }
}

/** Other small saved choices: the download folder (a folder the user picked) and the update version the user chose to ignore. */
object Misc {
    private fun p(c: Context) = c.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    fun downloadTree(c: Context): String? = p(c).getString("download_tree", null)
    fun saveDownloadTree(c: Context, uri: String?) { p(c).edit().apply { if (uri == null) remove("download_tree") else putString("download_tree", uri) }.apply() }
    fun ignoredUpdate(c: Context): String? = p(c).getString("ignored_update", null)
    fun saveIgnoredUpdate(c: Context, v: String?) { p(c).edit().apply { if (v == null) remove("ignored_update") else putString("ignored_update", v) }.apply() }
}

data class Fav(val name: String, val appPath: String)

/** Favorite apps: the only list the app keeps (name and app page path, nothing read from the site). */
object Favorites {
    fun encode(list: List<Fav>): String = org.json.JSONArray().also { a -> list.forEach { a.put(org.json.JSONObject().put("n", it.name).put("p", it.appPath)) } }.toString()
    fun decode(json: String?): List<Fav> {
        if (json.isNullOrEmpty()) return emptyList()
        return runCatching {
            val a = org.json.JSONArray(json)
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> val n = o.optString("n"); val p = o.optString("p"); if (n.isEmpty() || p.isEmpty()) null else Fav(n, p) } }
        }.getOrDefault(emptyList())
    }
    fun load(c: Context): List<Fav> = decode(c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("favorites", null))
    fun save(c: Context, list: List<Fav>) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putString("favorites", encode(list)).apply() }
    fun toggle(list: List<Fav>, f: Fav): List<Fav> = if (list.any { it.appPath == f.appPath }) list.filterNot { it.appPath == f.appPath } else list + f
}
