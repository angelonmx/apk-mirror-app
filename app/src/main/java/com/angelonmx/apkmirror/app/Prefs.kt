package com.angelonmx.apkmirror.app

import android.content.Context

/** How many apps a search may list. Each extra page of results is one more request, so the list grows only when asked. */
object SearchPrefs {
    val options = listOf(25, 50, 100, 200, 300, 500, 1000)
    const val DEFAULT = 50
    fun limit(c: Context): Int = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("search_limit", DEFAULT).takeIf { it in options } ?: DEFAULT
    fun save(c: Context, n: Int) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putInt("search_limit", n).apply() }
    /** Check for updates when the app opens. On by default. */
    fun autoUpdate(c: Context): Boolean = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("auto_update", true)
    fun saveAutoUpdate(c: Context, on: Boolean) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putBoolean("auto_update", on).apply() }
}
