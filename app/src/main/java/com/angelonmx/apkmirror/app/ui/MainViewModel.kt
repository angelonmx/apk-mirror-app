package com.angelonmx.apkmirror.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.angelonmx.apkmirror.app.Lang
import com.angelonmx.apkmirror.app.R
import com.angelonmx.apkmirror.app.SearchPrefs
import com.angelonmx.apkmirror.app.HomePrefs
import com.angelonmx.apkmirror.app.VersionsPrefs
import com.angelonmx.apkmirror.app.Favorites
import com.angelonmx.apkmirror.app.Fav
import com.angelonmx.apkmirror.app.Appearance
import com.angelonmx.apkmirror.app.Misc
import com.angelonmx.apkmirror.app.data.*

sealed interface Screen {
    data object Search : Screen
    data class Releases(val appPath: String, val title: String) : Screen
    data class Variants(val releasePath: String, val title: String) : Screen
    data class Download(val variant: Variant, val appTitle: String) : Screen
    data class Verify(val url: String) : Screen
    data class Site(val url: String) : Screen
    data object Settings : Screen
    data class SettingsCat(val id: String) : Screen
}

sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Fail(val message: String, val needsVerification: Boolean = false) : Load<Nothing>
}

/** The grouped search list. [hasMore]: the site has another page of results. */
data class SearchView(
    val query: String,
    val entries: List<AppEntry>,
    val hasMore: Boolean,
    val loadingMore: Boolean = false,
    val moreError: String? = null,
)

/**
 * One page of an app's version list. [releases] holds every version read so far, newest first; the screen shows
 * only the slice of the current [page]. [totalVersions] is the site's own count, once it is known.
 */
data class VersionsView(
    val info: AppInfo,
    val releases: List<Release>,
    val page: Int,
    val perPage: Int,
    val totalVersions: Int?,
    val allLoaded: Boolean,
    val loadingPage: Boolean = false,
    val error: String? = null,
) {
    val totalPages: Int? get() = totalVersions?.let { ((it + perPage - 1) / perPage).coerceAtLeast(1) }
    val pageReleases: List<Release> get() = releases.drop((page - 1) * perPage).take(perPage)
    val hasPrev: Boolean get() = page > 1
    val hasNext: Boolean get() = totalPages?.let { page < it } ?: (releases.size > page * perPage || !allLoaded)
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Error(val reason: String) : UpdateState
    data class Available(val version: String, val url: String, val apkUrl: String?, val notes: String = "", val published: String = "") : UpdateState
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Working(val message: String, val percent: Int) : DownloadState
    data class Done(val file: java.io.File, val savedTo: String? = null) : DownloadState
    /** [fallbackUrl] lets the user finish on the site's own page. */
    data class Failed(val message: String, val fallbackUrl: String?) : DownloadState
}

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val webFetcher = WebViewFetcher(app).also { it.clearCaches() }
    private val repo = Repository(webFetcher)
    private val downloader = Downloader()
    private fun str(id: Int, vararg a: Any) = Lang.wrap(app).getString(id, *a)
    val update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    private var downloadJob: kotlinx.coroutines.Job? = null
    val base = "https://www.apkmirror.com"

    val tab = MutableStateFlow(0)   // 0 Explore, 1 Search, 2 Favorites
    val home = MutableStateFlow<Load<List<AppEntry>>>(Load.Idle)
    private var homeJob: kotlinx.coroutines.Job? = null
    val homeStatus = MutableStateFlow("")

    /**
     * The site's recent uploads (/uploads/, 30 per page), grouped one entry per app, read only until the chosen
     * number of apps is reached. Each extra page is one more request, 3 s apart. The list fills in as pages arrive.
     */
    fun loadHome() {
        homeJob?.cancel()
        home.value = Load.Loading
        homeStatus.value = ""
        homeJob = viewModelScope.launch {
            val want = HomePrefs.count(app)
            val rows = mutableListOf<AppResult>()
            var page = 1
            val maxPages = want / 20 + 2
            try {
                while (page <= maxPages) {
                    if (page > 1) homeStatus.value = str(R.string.home_loading_page, page)
                    val got = repo.homePage(page)
                    rows.addAll(got.rows)
                    val all = Parser.groupByApp(rows)
                    home.value = Load.Ok(all.take(want))
                    if (all.size >= want || !got.hasNext || got.rows.isEmpty()) break
                    page++
                }
                homeStatus.value = ""
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) {
                if (rows.isEmpty()) home.value = message(e)
                else homeStatus.value = str(R.string.home_partial, Parser.groupByApp(rows).size.coerceAtMost(want))
            }
        }
    }

    /** The chosen number of recent apps changed: the Explore list reads itself again next time it is shown. */
    fun homeCountChanged() {
        homeJob?.cancel()
        home.value = Load.Idle
        homeStatus.value = ""
    }

    val favorites = MutableStateFlow(Favorites.load(app))
    fun isFavorite(appPath: String) = favorites.value.any { it.appPath == appPath }
    /** Returns true when the app is now a favorite. */
    fun toggleFavorite(name: String, appPath: String): Boolean {
        val list = Favorites.toggle(favorites.value, Fav(name, appPath))
        Favorites.save(app, list); favorites.value = list
        return list.any { it.appPath == appPath }
    }

    val notice = MutableStateFlow("")
    data class Look(val mode: String, val accent: String, val contrast: Boolean)
    val look = MutableStateFlow(Look(Appearance.mode(app), Appearance.accent(app), Appearance.contrast(app)))
    fun setLook(l: Look) { Appearance.save(app, l.mode, l.accent, l.contrast); look.value = l }

    private val _stack = MutableStateFlow<List<Screen>>(listOf(Screen.Search))
    val stack: StateFlow<List<Screen>> = _stack
    val search = MutableStateFlow<Load<SearchView>>(Load.Idle)
    val releases = MutableStateFlow<Load<VersionsView>>(Load.Idle)
    val variantDetails = MutableStateFlow<Load<List<String>>>(Load.Idle)
    private var detailsJob: kotlinx.coroutines.Job? = null
    /** Reads the extra facts of the chosen variant (package, size, Android, signatures...). One request, when the variant screen opens. */
    fun loadVariantDetails(path: String) {
        detailsJob?.cancel()
        variantDetails.value = Load.Loading
        detailsJob = viewModelScope.launch {
            variantDetails.value = try { Load.Ok(repo.variantDetails(path)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { message(e) }
        }
    }
    val variants = MutableStateFlow<Load<VariantsPage>>(Load.Idle)

    fun open(s: Screen) {
        if (s is Screen.Download) linkStatus.value = ""
        if (s is Screen.Releases) notice.value = ""
        if (s is Screen.Download && downloadJob?.isActive != true) download.value = DownloadState.Idle
        if (s is Screen.Download) loadVariantDetails(s.variant.path)
        _stack.value = _stack.value + s
        when (s) {
            is Screen.Releases -> loadVersions(s.appPath)
            is Screen.Variants -> loadVariants(s.releasePath)
            else -> {}
        }
    }

    /** Returns false when already at the root, so the activity can finish. */
    fun back(): Boolean {
        if (_stack.value.size <= 1) return false
        _stack.value = _stack.value.dropLast(1)
        return true
    }

    fun retryCurrent() {
        when (val s = _stack.value.last()) {
            is Screen.Releases -> loadVersions(s.appPath)
            is Screen.Variants -> loadVariants(s.releasePath)
            is Screen.Download -> loadVariantDetails(s.variant.path)
            else -> {}
        }
    }

    private fun message(e: Exception): Load.Fail = when (e) {
        is EmptyPageException -> Load.Fail(str(R.string.err_empty_page))
        is ChallengeException -> Load.Fail(str(R.string.err_challenge), needsVerification = true)
        is RateLimitedException -> Load.Fail(str(R.string.err_ratelimit))
        else -> Load.Fail(str(R.string.err_load, e.message ?: str(R.string.err_network)))
    }

    private var searchJob: kotlinx.coroutines.Job? = null
    private var rows = mutableListOf<AppResult>()
    private var nextPage = 2
    private var siteHasNext = false

    private fun searchView(query: String, loadingMore: Boolean = false, moreError: String? = null): SearchView {
        val all = Parser.groupByApp(rows)
        return SearchView(query, all, hasMore = siteHasNext, loadingMore = loadingMore, moreError = moreError)
    }

    fun doSearch(query: String) {
        if (query.isBlank()) { search.value = Load.Fail(str(R.string.type_name)); return }
        tab.value = 1
        searchJob?.cancel()
        search.value = Load.Loading
        searchJob = viewModelScope.launch {
            search.value = try {
                val page = repo.searchPage(query, 1)
                rows = page.rows.toMutableList(); nextPage = 2; siteHasNext = page.hasNext
                Load.Ok(searchView(query))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { message(e) }
        }
    }

    /** One more page of results. The list has no limit: it keeps growing while the user asks. One request. */
    fun loadMore() {
        val cur = (search.value as? Load.Ok)?.value ?: return
        if (!cur.hasMore || cur.loadingMore) return
        search.value = Load.Ok(cur.copy(loadingMore = true, moreError = null))
        searchJob = viewModelScope.launch {
            try {
                val page = repo.searchPage(cur.query, nextPage)
                rows.addAll(page.rows); nextPage++; siteHasNext = page.hasNext && page.rows.isNotEmpty()
                search.value = Load.Ok(searchView(cur.query))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                search.value = Load.Ok(searchView(cur.query, moreError = (message(e) as Load.Fail).message))
            }
        }
    }

    // ---- One app's version list: every version the site has, newest first, shown in pages ----

    private var versionsJob: kotlinx.coroutines.Job? = null
    private var pageJob: kotlinx.coroutines.Job? = null
    private var probeJob: kotlinx.coroutines.Job? = null
    private var versionsPath: String? = null
    private var versionsCategory: String? = null
    private var versionsInfo: AppInfo? = null
    private var loadedReleases = mutableListOf<Release>()
    private var sitePage = 0
    private var lastSitePage: Int? = null
    private var rowsPerSitePage = 30
    private var totalVersions: Int? = null
    private var allLoaded = false

    /** Publishes the current state, keeping the page inside the range the list actually has. */
    private fun publish(page: Int, loading: Boolean = false, error: String? = null) {
        val info = versionsInfo ?: return
        val perPage = VersionsPrefs.perPage(app)
        val pages = totalVersions?.let { ((it + perPage - 1) / perPage).coerceAtLeast(1) }
        val fixed = if (pages != null) page.coerceIn(1, pages) else page.coerceAtLeast(1)
        releases.value = Load.Ok(VersionsView(info, loadedReleases.toList(), fixed, perPage, totalVersions, allLoaded, loading, error))
    }

    /**
     * Reads the app page (its facts and the newest versions) and the first page of the app's whole uploads list
     * (the site's own "See more uploads" list, 30 versions per page). Two requests.
     */
    private fun loadVersions(appPath: String) {
        versionsJob?.cancel(); pageJob?.cancel(); probeJob?.cancel()
        releases.value = Load.Loading
        versionsPath = appPath
        versionsCategory = null
        versionsInfo = null
        loadedReleases = mutableListOf()
        sitePage = 0
        lastSitePage = null
        rowsPerSitePage = 30
        totalVersions = null
        allLoaded = false
        versionsJob = viewModelScope.launch {
            try {
                val appPage = repo.appPage(appPath)
                versionsInfo = appPage.info
                val category = appPage.appCategory ?: appPath.trimEnd('/').substringAfterLast('/')
                versionsCategory = category
                val first = repo.uploadsPage(category, 1)
                loadedReleases = first.rows.map { it.toRelease() }.toMutableList()
                sitePage = 1
                lastSitePage = first.lastPage
                if (first.rows.isNotEmpty()) rowsPerSitePage = first.rows.size
                if (first.lastPage == null || first.lastPage <= 1 || !first.hasNext) {
                    totalVersions = first.rows.size
                    allLoaded = true
                }
                publish(1)
                learnTotal(category)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { releases.value = message(e) }
        }
    }

    /** Reads the site's last page once, only to know the exact number of versions ("page X of N"). Failure is not an error. */
    private fun learnTotal(category: String) {
        val last = lastSitePage ?: return
        if (last <= 1 || totalVersions != null) return
        probeJob = viewModelScope.launch {
            try {
                val page = repo.uploadsPage(category, last)
                totalVersions = (last - 1) * rowsPerSitePage + page.rows.size
                publish(currentVersionsPage())
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { /* the list still works; it just does not know how many pages it has */ }
        }
    }

    private fun AppResult.toRelease() = Release(title, path, variantsText, date, stats)

    private fun currentVersionsPage(): Int = (releases.value as? Load.Ok)?.value?.page ?: 1

    /** Next (delta +1) or previous (delta -1) page of versions. Reads the site's next page only when that page is not loaded yet. */
    fun versionsPage(delta: Int) {
        val cur = (releases.value as? Load.Ok)?.value ?: return
        if (cur.loadingPage) return
        val target = cur.page + delta
        if (target < 1) return
        if (cur.totalPages != null && target > cur.totalPages!!) return
        if (target > cur.page && loadedReleases.size < target * cur.perPage && !allLoaded) {
            releases.value = Load.Ok(cur.copy(page = target, loadingPage = true, error = null))
            loadUntil(target * cur.perPage, target)
            return
        }
        releases.value = Load.Ok(cur.copy(page = target, error = null))
    }

    /** Reads the site's next uploads page until [need] versions are loaded (or the list ends). One request per page. */
    private fun loadUntil(need: Int, page: Int) {
        pageJob?.cancel()
        val category = versionsCategory ?: return
        pageJob = viewModelScope.launch {
            try {
                while (loadedReleases.size < need && !allLoaded) {
                    val next = sitePage + 1
                    val last = lastSitePage
                    if (last != null && next > last) { allLoaded = true; break }
                    val got = repo.uploadsPage(category, next)
                    sitePage = next
                    if (got.rows.isEmpty()) { allLoaded = true; break }
                    loadedReleases.addAll(got.rows.map { it.toRelease() })
                    if (last != null && next >= last) allLoaded = true
                    if (last == null && !got.hasNext) allLoaded = true
                    publish(page, loading = true)
                }
                publish(page)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { publish(page, error = (message(e) as Load.Fail).message) }
        }
    }

    private fun loadVariants(path: String) {
        variants.value = Load.Loading
        variantsJob = viewModelScope.launch {
            variants.value = try { Load.Ok(repo.variants(path)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { message(e) }
        }
    }
    private var variantsJob: kotlinx.coroutines.Job? = null

    /**
     * Runs only from the user's tap on "Descargar". One variant, one request chain:
     * variant page (read) -> site's own download page in the hidden WebView (its own wait) -> the file request the page starts.
     */
    fun startDownload(v: Variant, appTitle: String) {
        if (downloadJob?.isActive == true) return
        val pageUrl = base + v.path
        downloadJob = viewModelScope.launch {
            val title = "$appTitle ${v.version}"
            try {
                download.value = DownloadState.Working(str(R.string.preparing), -1)
                val dlPage = repo.downloadPageUrl(v.path)
                    ?: return@launch fail(title, str(R.string.err_no_button), pageUrl)
                download.value = DownloadState.Working(str(R.string.waiting_site), -1)
                val req = webFetcher.captureDownload(dlPage)
                    ?: return@launch fail(title, str(R.string.err_no_start), pageUrl)
                var lastAnnounced = -10
                val file = downloader.download(req, app.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)!!) { done, total ->
                    val pct = Downloader.percent(done, total)
                    if (pct >= lastAnnounced + 10 || (pct == 100 && lastAnnounced < 100)) {
                        lastAnnounced = pct
                        download.value = DownloadState.Working(str(R.string.downloading), pct)
                        Installer.progress(app, title, pct)
                    }
                }
                download.value = DownloadState.Done(file, Storage.export(app, file))
                Installer.done(app, title, file)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: ChallengeException) { fail(title, str(R.string.err_challenge), pageUrl)
            } catch (e: Exception) { fail(title, e.message ?: str(R.string.err_network), pageUrl) }
        }
    }

    val linkStatus = MutableStateFlow("")

    /**
     * Copies the site's own link for this variant: the page behind the site's "DOWNLOAD" button (read from the variant page, one request,
     * only when the user taps). If that button cannot be read, copies the variant page address instead. Never builds download.php links.
     */
    fun copyLink(v: Variant) {
        linkStatus.value = str(R.string.link_copying)
        viewModelScope.launch {
            val pageUrl = base + v.path
            val found = try { repo.downloadPageUrl(v.path) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
            val url = found ?: pageUrl
            val ok = found != null
            val cm = app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("APKMirror", url))
            linkStatus.value = str(if (ok) R.string.link_copied else R.string.link_copied_page)
        }
    }

    private fun fail(title: String, why: String, fallback: String) {
        download.value = DownloadState.Failed(why, fallback)
        Installer.failed(app, title, why)
    }

    /** Looks for a newer release on GitHub. Always ends in a visible result: found, up to date, or an error with its reason. */
    fun checkUpdates(manual: Boolean = true) {
        if (update.value == UpdateState.Checking) return
        update.value = UpdateState.Checking
        viewModelScope.launch {
            update.value = try {
                val latest = UpdateChecker.fetch()
                val current = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
                if (latest != null && UpdateChecker.isNewer(latest.version, current)) {
                    if (manual || Misc.ignoredUpdate(app) != latest.version) updateDialog.value = true
                    UpdateState.Available(latest.version, latest.url, latest.apkUrl, latest.notes, latest.published)
                } else UpdateState.UpToDate
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: UpdateCheckException) { UpdateState.Error(e.reason)
            } catch (e: Exception) { UpdateState.Error(e.message ?: str(R.string.err_network)) }
        }
    }

    private var autoChecked = false
    /** At launch, once per app start, only when the setting is on. */
    fun autoCheckOnOpen() {
        if (autoChecked) return
        autoChecked = true
        if (SearchPrefs.autoUpdate(app)) checkUpdates(manual = false)
    }

    val updateDialog = MutableStateFlow(false)
    val ignoredUpdate = MutableStateFlow(Misc.ignoredUpdate(app))
    /** "Later": close the dialog, ask again next time. */
    fun updateLater() { updateDialog.value = false }
    /** "No": do not offer this version again automatically. */
    fun updateIgnore() {
        (update.value as? UpdateState.Available)?.let { Misc.saveIgnoredUpdate(app, it.version); ignoredUpdate.value = it.version }
        updateDialog.value = false
    }
    fun clearIgnoredUpdate() { Misc.saveIgnoredUpdate(app, null); ignoredUpdate.value = null }
    val updateDownload = MutableStateFlow<DownloadState>(DownloadState.Idle)
    private var updateJob: kotlinx.coroutines.Job? = null

    /** Only from the user's tap. Downloads the release APK from GitHub with the in-app downloader; installing is a second tap. */
    fun downloadUpdate(u: UpdateState.Available) {
        val apk = u.apkUrl ?: return
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            try {
                updateDownload.value = DownloadState.Working(str(R.string.downloading), 0)
                var last = -10
                val file = downloader.download(DownloadRequest(apk, "APKMirrorApp (update)", "", null, "application/vnd.android.package-archive"),
                    app.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)!!) { done, total ->
                    val pct = Downloader.percent(done, total)
                    if (pct >= last + 10 || (pct == 100 && last < 100)) { last = pct; updateDownload.value = DownloadState.Working(str(R.string.downloading), pct) }
                }
                updateDownload.value = DownloadState.Done(file)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { updateDownload.value = DownloadState.Failed(e.message ?: str(R.string.err_network), u.url) }
        }
    }

    companion object {
        /** "/apk/dev/app/app-1-2-release/" -> "/apk/dev/app/" */
        fun appPathOf(releasePath: String): String =
            releasePath.trimEnd('/').substringBeforeLast('/') + "/"
    }
}
