package mx.apkmirror.a11y.ui

import android.content.Context
import mx.apkmirror.a11y.R
import mx.apkmirror.a11y.data.ReleaseStats
import mx.apkmirror.a11y.data.Variant

/** Plain sentences a screen reader reads as one unit, in the app language. */
fun ReleaseStats.spoken(c: Context): String? = listOfNotNull(
    fileSize?.let { c.getString(R.string.stat_size, it) },
    downloads?.let { c.getString(R.string.stat_downloads, it) },
    comments?.let { c.getString(R.string.stat_comments, it) },
).joinToString(", ").ifEmpty { null }

fun Variant.kindLabel(c: Context) = c.getString(if (kind == "BUNDLE") R.string.bundle_label else R.string.apk_label)

fun Variant.spoken(c: Context): String = buildString {
    append(c.getString(R.string.spoken_variant, version, kindLabel(c) + (splits?.let { " ($it)" } ?: ""), architecture, minAndroid, dpi))
    if (date != null) append(", $date")
}
