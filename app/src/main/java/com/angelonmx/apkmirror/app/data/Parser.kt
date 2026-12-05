package com.angelonmx.apkmirror.app.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object Parser {
    private fun clean(s: String?) = s?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null }

    fun isChallenge(html: String): Boolean {
        val t = Jsoup.parse(html).title()
        return t.contains("Just a moment", true) || t.contains("Attention Required", true)
    }

    fun isBlocked(html: String): Boolean {
        val t = Jsoup.parse(html).title()
        return t.contains("Access denied", true) || t.contains("Error 1015", true) || t.contains("429")
    }

    /** The site puts a hidden "info" block right after each row with size, uploaded date and downloads. */
    private fun statsOf(r: Element): ReleaseStats? {
        val info = r.nextElementSibling()?.takeIf { it.hasClass("infoSlide") }
        fun v(name: String) = info?.select("p")?.firstOrNull { it.selectFirst(".infoSlide-name")?.text()?.startsWith(name) == true }
            ?.selectFirst(".infoSlide-value")?.text()?.let { clean(it) }
        val comments = clean(r.selectFirst(".bubble a")?.text())?.takeIf { it.all(Char::isDigit) }
        val st = ReleaseStats(v("Uploaded"), v("File size"), v("Downloads"), comments)
        return if (st.uploaded == null && st.fileSize == null && st.downloads == null && st.comments == null) null else st
    }

    private fun rowTitle(r: Element) = r.selectFirst("h5.appRowTitle a") ?: r.selectFirst("a.fontBlack")

    private fun parseRows(rows: List<Element>): List<AppResult> = rows.mapNotNull { r ->
        val a = rowTitle(r) ?: return@mapNotNull null
        val path = a.attr("href")
        if (path.isEmpty()) return@mapNotNull null
        AppResult(
            title = clean(a.text()) ?: return@mapNotNull null,
            developer = clean(r.selectFirst("a.byDeveloper")?.text())?.removePrefix("by ")?.trim(),
            path = path,
            variantsText = clean(r.selectFirst(".appRowVariantTag")?.text()),
            date = clean(r.selectFirst("span.dateyear_utc")?.text()),
            isRelease = path.trimEnd('/').endsWith("-release"),
            stats = statsOf(r),
        )
    }

    fun parseSearch(html: String): List<AppResult> {
        if (isChallenge(html)) throw ChallengeException()
        return parseRows(Jsoup.parse(html).select(".appRow"))
    }

    /** Version list of an app page. Uses the main list (p-relative), not "related apps". */
    fun parseReleases(html: String): List<Release> {
        if (isChallenge(html)) throw ChallengeException()
        val doc = Jsoup.parse(html)
        val widget = doc.selectFirst(".listWidget.p-relative") ?: doc
        return parseRows(widget.select(".appRow")).filter { it.isRelease }
            .map { Release(it.title, it.path, it.variantsText, it.date, it.stats) }
    }

    /** Variants plus the release title and stats (taken from the "All releases" row that matches [releasePath]). */
    fun parseVariantsPage(html: String, releasePath: String): VariantsPage {
        val variants = parseVariants(html)
        val doc = Jsoup.parse(html)
        val title = clean(doc.selectFirst("h1")?.text()) ?: doc.title()
        val own = parseRows(doc.select(".appRow")).firstOrNull { it.path == releasePath }
        return VariantsPage(title, own?.stats, variants)
    }

    /** On a variant page, the site's own "DOWNLOAD APK" button points to the page that starts the download. Returns the absolute URL. */
    fun parseDownloadPageUrl(html: String, base: String): String? {
        if (isChallenge(html)) throw ChallengeException()
        val a = Jsoup.parse(html, base).selectFirst("a.downloadButton[href]") ?: return null
        return a.absUrl("href").ifEmpty { null }
    }

    fun parseVariants(html: String): List<Variant> {
        if (isChallenge(html)) throw ChallengeException()
        val doc = Jsoup.parse(html)
        val rows = doc.select(".variants-table .table-row").filter { it.selectFirst("a[href*=download]") != null }
        return rows.mapNotNull { row ->
            val cells = row.select("> .table-cell")
            if (cells.size < 4) return@mapNotNull null
            val first = cells[0]
            val link = first.selectFirst("a.accent_color[href]") ?: return@mapNotNull null
            val badges = first.select(".apkm-badge").map { it.text().trim() }
            val kind = if (badges.any { it.equals("BUNDLE", true) }) "BUNDLE" else "APK"
            val splits = badges.firstOrNull { it.matches(Regex("\\d+ S")) }
            val build = first.select("span.colorLightBlack").firstOrNull { it.text().trim().matches(Regex("\\d+")) }?.text()?.trim()
            Variant(
                version = clean(link.text()) ?: "",
                kind = kind,
                splits = splits,
                build = build,
                date = clean(first.selectFirst("span.dateyear_utc")?.text()),
                architecture = clean(cells[1].text()) ?: "?",
                minAndroid = clean(cells[2].text()) ?: "?",
                dpi = clean(cells[3].text()) ?: "?",
                path = link.attr("href"),
            )
        }
    }
}
