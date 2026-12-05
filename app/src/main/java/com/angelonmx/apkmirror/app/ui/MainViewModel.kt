package com.angelonmx.apkmirror.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.angelonmx.apkmirror.app.Lang
import com.angelonmx.apkmirror.app.R
import com.angelonmx.apkmirror.app.data.*

sealed interface Screen {
    data object Search : Screen
    data class Releases(val appPath: String, val title: String) : Screen
    data class Variants(val releasePath: String, val title: String) : Screen
    data class Download(val variant: Variant, val appTitle: String) : Screen
    data class Verify(val url: String) : Screen
    data class Site(val url: String) : Screen
    data object Settings : Screen
}

sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Fail(val message: String, val needsVerification: Boolean = false) : Load<Nothing>
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object Error : UpdateState
    data class Available(val version: String, val url: String) : UpdateState
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Working(val message: String, val percent: Int) : DownloadState
    data class Done(val file: java.io.File) : DownloadState
    /** [fallbackUrl] lets the user finish on the site's own page. */
    data class Failed(val message: String, val fallbackUrl: String?) : DownloadState
}

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val webFetcher = WebViewFetcher(app)
    private val repo = Repository(webFetcher)
    private val downloader = Downloader()
    private fun str(id: Int, vararg a: Any) = Lang.wrap(app).getString(id, *a)
    val update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    private var downloadJob: kotlinx.coroutines.Job? = null
    val base = "https://www.apkmirror.com"

    private val _stack = MutableStateFlow<List<Screen>>(listOf(Screen.Search))
    val stack: StateFlow<List<Screen>> = _stack
    val search = MutableStateFlow<Load<Pair<String, List<AppResult>>>>(Load.Idle)
    val releases = MutableStateFlow<Load<List<Release>>>(Load.Idle)
    val variants = MutableStateFlow<Load<VariantsPage>>(Load.Idle)

    fun open(s: Screen) {
        if (s is Screen.Download && downloadJob?.isActive != true) download.value = DownloadState.Idle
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
            else -> {}
        }
    }

    private fun message(e: Exception): Load.Fail = when (e) {
        is ChallengeException -> Load.Fail(str(R.string.err_challenge), needsVerification = true)
        is RateLimitedException -> Load.Fail(str(R.string.err_ratelimit))
        else -> Load.Fail(str(R.string.err_load, e.message ?: str(R.string.err_network)))
    }

    fun doSearch(query: String) {
        if (query.isBlank()) { search.value = Load.Fail(str(R.string.type_name)); return }
        search.value = Load.Loading
        viewModelScope.launch {
            search.value = try { Load.Ok(query to repo.search(query)) } catch (e: Exception) { message(e) }
        }
    }

    private fun loadReleases(appPath: String) {
        releases.value = Load.Loading
        viewModelScope.launch {
            releases.value = try { Load.Ok(repo.releases(appPath)) } catch (e: Exception) { message(e) }
        }
    }

    private fun loadVariants(path: String) {
        variants.value = Load.Loading
        viewModelScope.launch {
            variants.value = try { Load.Ok(repo.variants(path)) } catch (e: Exception) { message(e) }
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
                download.value = DownloadState.Done(file)
                Installer.done(app, title, file)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: ChallengeException) { fail(title, str(R.string.err_challenge), pageUrl)
            } catch (e: Exception) { fail(title, e.message ?: str(R.string.err_network), pageUrl) }
        }
    }

    private fun fail(title: String, why: String, fallback: String) {
        download.value = DownloadState.Failed(why, fallback)
        Installer.failed(app, title, why)
    }

    /** Looks for a newer release. Automatic check at most once a day; [force] is the button in Settings. Never downloads. */
    fun checkUpdates(force: Boolean) {
        val prefs = app.getSharedPreferences("prefs", android.content.Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("last_update_check", 0) < 24L * 3600_000) return
        if (update.value == UpdateState.Checking) return
        update.value = UpdateState.Checking
        viewModelScope.launch {
            update.value = try {
                prefs.edit().putLong("last_update_check", now).apply()
                val latest = UpdateChecker.fetch()
                val current = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
                if (latest != null && UpdateChecker.isNewer(latest.version, current)) UpdateState.Available(latest.version, latest.url)
                else UpdateState.UpToDate
            } catch (e: Exception) { UpdateState.Error }
        }
    }

    companion object {
        /** "/apk/dev/app/app-1-2-release/" -> "/apk/dev/app/" */
        fun appPathOf(releasePath: String): String =
            releasePath.trimEnd('/').substringBeforeLast('/') + "/"
    }
}
