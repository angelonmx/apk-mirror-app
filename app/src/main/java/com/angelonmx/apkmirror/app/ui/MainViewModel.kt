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

/** The grouped search list. [hasMore]: the site has another page and the limit is not reached yet. */
data class SearchView(
    val query: String,
    val entries: List<AppEntry>,
    val hasMore: Boolean,
    val loadingMore: Boolean = false,
    val limitReached: Boolean = false,
    val moreError: String? = null,
)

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
     * The site's recent uploads, only when the Explore tab opens or the user taps Refresh. Page 1 is the home page, further pages
     * (10 uploads each, 3 s apart) are read only until the chosen number of apps is reached. The list fills in as pages arrive.
     */
    fun loadHome() {
        homeJob?.cancel()
        home.value = Load.Loading
        homeStatus.value = ""
        homeJob = viewModelScope.launch {
            val want = HomePrefs.count(app)
            val rows = mutableListOf<AppResult>()
            var page = 1
            val maxPages = want / 5 + 2
            try {
                while (page <= maxPages) {
                    if (page > 1) homeStatus.value = str(R.string.home_loading_page, page)
                    rows.addAll(repo.homePage(page))
                    val all = Parser.groupByApp(rows)
                    home.value = Load.Ok(all.take(want))
                    if (all.size >= want) break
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
    val releases = MutableStateFlow<Load<ReleasesPage>>(Load.Idle)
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
            is Screen.Releases -> loadReleases(s.appPath)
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
            is Screen.Releases -> loadReleases(s.appPath)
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
    private var releasesJob: kotlinx.coroutines.Job? = null
    private var variantsJob: kotlinx.coroutines.Job? = null
    private var rows = mutableListOf<AppResult>()
    private var nextPage = 2
    private var siteHasNext = false

    private fun searchView(query: String, loadingMore: Boolean = false, moreError: String? = null): SearchView {
        val limit = SearchPrefs.limit(app)
        val all = Parser.groupByApp(rows)
        val reached = all.size >= limit
        return SearchView(query, all.take(limit), hasMore = siteHasNext && !reached, loadingMore = loadingMore, limitReached = reached, moreError = moreError)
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

    /** One more page of results, only when the user taps "Load more". One request. */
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

    private fun loadReleases(appPath: String) {
        releasesJob?.cancel()
        releases.value = Load.Loading
        releasesJob = viewModelScope.launch {
            releases.value = try { Load.Ok(repo.appPage(appPath)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { message(e) }
        }
    }

    private fun loadVariants(path: String) {
        variantsJob?.cancel()
        variants.value = Load.Loading
        variantsJob = viewModelScope.launch {
            variants.value = try { Load.Ok(repo.variants(path)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { message(e) }
        }
    }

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
