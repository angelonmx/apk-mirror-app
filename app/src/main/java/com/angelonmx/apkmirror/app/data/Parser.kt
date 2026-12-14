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
        val st = statsOf(r)
        AppResult(
            title = clean(a.text()) ?: return@mapNotNull null,
            developer = clean(r.selectFirst("a.byDeveloper")?.text())?.removePrefix("by ")?.trim(),
            path = path,
            variantsText = clean(r.selectFirst(".appRowVariantTag")?.text()),
            // The uploads list has no date of its own in the row: it is in the hidden info block as "December 13, 2026 at 8:13PM CST".
            date = clean(r.selectFirst("span.dateyear_utc")?.text()) ?: clean(st?.uploaded)?.substringBefore(" at ")?.trim()?.ifEmpty { null },
            isRelease = path.trimEnd('/').endsWith("-release"),
            stats = st,
        )
    }

    fun parseSearch(html: String): List<AppResult> {
        if (isChallenge(html)) throw ChallengeException()
        return parseRows(Jsoup.parse(html).select(".appRow"))
    }

    fun parseSearchPage(html: String): SearchPage {
        if (isChallenge(html)) throw ChallengeException()
        val doc = Jsoup.parse(html)
        return SearchPage(parseRows(mainRows(doc)), doc.selectFirst("a.nextpostslink") != null)
    }

    /**
     * The rows of the page's own list. Every page also repeats a small "Latest Uploads" list and a few
     * "Popular in the last..." lists in the sidebar; those are never part of the list the screen shows.
     */
    private fun mainRows(doc: org.jsoup.nodes.Document): List<Element> =
        doc.select(".appRow").filter { r -> r.parents().none { p -> p.classNames().any { it.contains("sidebar") } } }

    /** The page number of a site list link ("/uploads/page/3/?appcategory=x" -> 3). */
    private fun pageNumber(href: String): Int? = Regex("page/(\\d+)/").find(href)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * One page of the site's uploads list (all recent uploads, or one app's uploads with [appcategory]).
     * [lastPage] is the number of the last page the site's own pagination offers, when it shows it.
     */
    fun parseUploads(html: String): UploadsPage {
        if (isChallenge(html)) throw ChallengeException()
        val doc = Jsoup.parse(html)
        val rows = parseRows(mainRows(doc)).filter { it.isRelease }
        val last = doc.select("a[href*=page/]").mapNotNull { pageNumber(it.attr("href")) }.maxOrNull()
        return UploadsPage(rows, last, doc.selectFirst("a.nextpostslink") != null)
    }

    /** The app's own "See more uploads" link value, e.g. "youtube" from /uploads/?appcategory=youtube. */
    fun appCategory(html: String): String? {
        val a = Jsoup.parse(html).selectFirst("a[href*=appcategory=]") ?: return null
        return a.attr("href").substringAfter("appcategory=", "").substringBefore("&").trim().ifEmpty { null }
    }

    /** "Telegram 13.4.4" -> ("Telegram", "13.4.4"); "App 2.1 beta" -> ("App", "2.1 beta"). No version found: (title, null). */
    fun splitTitle(title: String): Pair<String, String?> {
        val t = title.trim().split(Regex("\\s+"))
        val i = t.indexOfLast { it.firstOrNull()?.isDigit() == true || (it.length > 1 && it[0] in "vV" && it[1].isDigit()) }
        if (i <= 0) return title.trim() to null
        return t.subList(0, i).joinToString(" ") to t.subList(i, t.size).joinToString(" ")
    }

    private fun appPathOf(releasePath: String) = releasePath.trimEnd('/').substringBeforeLast('/') + "/"

    /** One entry per app, in the order apps first appear. The latest version is the newest one seen for that app. */
    fun groupByApp(rows: List<AppResult>): List<AppEntry> {
        class Acc(val name: String, val path: String, var version: String?, var dev: String?, var date: String?, var n: Int)
        val map = LinkedHashMap<String, Acc>()
        for (r in rows) {
            val appPath = if (r.isRelease) appPathOf(r.path) else r.path
            val (name, ver) = if (r.isRelease) splitTitle(r.title) else (r.title to null)
            val a = map[appPath]
            if (a == null) { map[appPath] = Acc(name, appPath, ver, r.developer, r.date, 1); continue }
            a.n++
            if (a.dev == null) a.dev = r.developer
            if (ver != null && (a.version == null || UpdateChecker.isNewer(ver, a.version!!))) { a.version = ver; a.date = r.date ?: a.date }
        }
        return map.values.map { AppEntry(it.name, it.path, it.version, it.dev, it.date, it.n) }
    }

    /** Version list of an app page. Uses the main list (p-relative), not "related apps". */
    fun parseReleases(html: String): List<Release> {
        if (isChallenge(html)) throw ChallengeException()
        val doc = Jsoup.parse(html)
        val widget = doc.selectFirst(".listWidget.p-relative") ?: doc
        return parseRows(widget.select(".appRow")).filter { it.isRelease }
            .map { Release(it.title, it.path, it.variantsText, it.date, it.stats) }
    }

    private fun paneText(doc: org.jsoup.nodes.Document, anchor: String): String? {
        val pane = doc.select(".tab-pane").firstOrNull { it.selectFirst("a.doc-anchor[name=$anchor]") != null } ?: return null
        val notes = pane.selectFirst(".notes") ?: return null
        notes.select(".ains, .advertisement-text, script, style").remove()
        val mark = "\u2424"
        notes.select("br").after(mark); notes.select("p, li, div, h1, h2, h3, h4").prepend(mark)
        val lines = notes.text().split(mark).map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        return lines.joinToString("\n").ifEmpty { null }
    }

    /** Developer, description, "what's new" and the facts of the newest release, from the app page. */
    fun parseAppInfo(html: String, releases: List<Release>): AppInfo {
        val doc = Jsoup.parse(html)
        val first = releases.firstOrNull()
        return AppInfo(
            developer = clean(doc.selectFirst("h3.dev-title a")?.text()),
            description = paneText(doc, "description"),
            whatsNew = paneText(doc, "whatsnew"),
            latestVersion = first?.let { splitTitle(it.title).second ?: it.title },
            latestDate = first?.date,
            uploaded = first?.stats?.uploaded,
            fileSize = first?.stats?.fileSize,
            downloads = first?.stats?.downloads,
        )
    }

    /** The facts block of a variant page, one clean line per row (version, package, size, Android, architecture, uploader...). */
    fun parseVariantDetails(html: String): List<String> {
        if (isChallenge(html)) throw ChallengeException()
        val doc = Jsoup.parse(html)
        return doc.select(".appspec-row").mapNotNull { clean(it.text())?.replace(Regex("(\\d)([A-Z][a-z])"), "$1, $2") }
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
