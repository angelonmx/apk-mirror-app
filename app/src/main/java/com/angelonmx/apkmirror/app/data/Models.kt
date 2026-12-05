package com.angelonmx.apkmirror.app.data

/** Read-only facts shown by the site next to each release. APKMirror has no star ratings; these are the popularity signals it shows. */
data class ReleaseStats(val uploaded: String?, val fileSize: String?, val downloads: String?, val comments: String?) {
}

data class AppResult(
    val title: String,
    val developer: String?,
    val path: String,
    val variantsText: String?,
    val date: String?,
    val isRelease: Boolean,
    val stats: ReleaseStats? = null,
)

data class Release(val title: String, val path: String, val variantsText: String?, val date: String?, val stats: ReleaseStats? = null)

data class Variant(
    val version: String,
    val kind: String,          // "APK" or "BUNDLE"
    val splits: String?,       // "10 S"
    val build: String?,
    val date: String?,
    val architecture: String,
    val minAndroid: String,
    val dpi: String,
    val path: String,
) {
}

data class VariantsPage(val title: String, val stats: ReleaseStats?, val variants: List<Variant>)

class ChallengeException : Exception("The site asked for a human verification (Cloudflare).")
class RateLimitedException : Exception("The site is limiting requests. Wait a minute.")

class EmptyPageException : Exception("The page loaded but the list was empty.")

/** One app in the search list. [latestVersion] is the newest version seen in the search results, not a guarantee. */
data class AppEntry(
    val name: String,
    val appPath: String,
    val latestVersion: String?,
    val developer: String?,
    val date: String?,
    val seenVersions: Int,
)

data class SearchPage(val rows: List<AppResult>, val hasNext: Boolean)

/** Facts from the app page, each shown as its own line. Anything the site does not show is null. */
data class AppInfo(
    val developer: String?,
    val description: String?,
    val whatsNew: String?,
    val latestVersion: String?,
    val latestDate: String?,
    val uploaded: String?,
    val fileSize: String?,
    val downloads: String?,
)

data class ReleasesPage(val info: AppInfo, val releases: List<Release>)
