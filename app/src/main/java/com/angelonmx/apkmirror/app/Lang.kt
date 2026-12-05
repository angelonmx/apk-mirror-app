package com.angelonmx.apkmirror.app

import android.content.Context
import java.util.Locale

/** In-app language choice. "system" follows the phone. Stored in preferences, applied by wrapping the context. */
object Lang {
    val codes = listOf("system", "en", "es", "zh", "ja", "de", "it", "pt")
    /** Language names are shown in their own language so anyone can find theirs. */
    val nativeNames = mapOf("en" to "English", "es" to "Español", "zh" to "中文", "ja" to "日本語", "de" to "Deutsch", "it" to "Italiano", "pt" to "Português")

    fun saved(c: Context): String = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("lang", "system") ?: "system"
    fun save(c: Context, code: String) { c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putString("lang", code).apply() }

    fun wrap(c: Context): Context {
        val code = saved(c)
        if (code == "system") return c
        val cfg = android.content.res.Configuration(c.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag(code))
        return c.createConfigurationContext(cfg)
    }
}
