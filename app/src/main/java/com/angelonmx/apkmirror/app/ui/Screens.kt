package com.angelonmx.apkmirror.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.angelonmx.apkmirror.app.Lang
import com.angelonmx.apkmirror.app.SearchPrefs
import com.angelonmx.apkmirror.app.R
import com.angelonmx.apkmirror.app.data.*

@Composable
fun SearchScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val state by vm.search.collectAsState()
    val update by vm.update.collectAsState()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.autoCheckOnOpen() }
    Column(Modifier.fillMaxSize()) {
        if (update is UpdateState.Available) { UpdateBlock(vm); Spacer(Modifier.height(8.dp)) }
        ScreenTitle(stringResource(R.string.search_title))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.doSearch(query) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.search_button)) { vm.doSearch(query) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { vm.open(Screen.Settings) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.settings_button)) }
        Spacer(Modifier.height(12.dp))
        LoadView(state, stringResource(R.string.searching), { vm.doSearch(query) }, { vm.open(Screen.Verify(vm.base)) }) { sv ->
            Text(if (sv.entries.isEmpty()) stringResource(R.string.no_results, sv.query) else stringResource(R.string.results_count, sv.entries.size, sv.query),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            LazyColumn(Modifier.fillMaxSize()) {
                items(sv.entries) { e ->
                    val by = e.developer?.let { ctx.getString(R.string.by_dev, it) }
                    val latest = e.latestVersion?.let { ctx.getString(R.string.latest_version_found, it) }
                    val spoken = listOfNotNull(e.name, by, latest, e.date).joinToString(", ")
                    A11yRow(spoken, ctx.getString(R.string.open_versions), { vm.open(Screen.Releases(e.appPath, e.name)) }) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        by?.let { Text(it) }
                        latest?.let { Text(it) }
                        e.date?.let { Text(it) }
                    }
                }
                item {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        if (sv.loadingMore) Text(stringResource(R.string.loading_more), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        sv.moreError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
                        if (sv.hasMore && !sv.loadingMore) BigButton(stringResource(R.string.load_more)) { vm.loadMore() }
                        if (sv.limitReached) Text(stringResource(R.string.limit_reached, SearchPrefs.limit(ctx)), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        else if (!sv.hasMore && !sv.loadingMore && sv.entries.isNotEmpty()) Text(stringResource(R.string.no_more_results))
                    }
                }
            }
        }
    }
}

@Composable
fun ReleasesScreen(vm: MainViewModel, s: Screen.Releases) {
    val ctx = LocalContext.current
    val state by vm.releases.collectAsState()
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.versions_of, s.title))
        LoadView(state, stringResource(R.string.loading_versions), { vm.retryCurrent() }, { vm.open(Screen.Verify(vm.base + s.appPath)) }) { items ->
            Text(stringResource(R.string.versions_count, items.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(items) { i, r ->
                    val tag = if (i == 0) ctx.getString(R.string.latest_tag) else null
                    val spoken = listOfNotNull(r.title, tag, r.variantsText, r.date, r.stats?.spoken(ctx)).joinToString(", ")
                    A11yRow(spoken, ctx.getString(R.string.open_variants), { vm.open(Screen.Variants(r.path, r.title)) }) {
                        Text(if (tag != null) "${r.title} · $tag" else r.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(listOfNotNull(r.variantsText, r.date).joinToString(" · "))
                        r.stats?.spoken(ctx)?.let { Text(it) }
                    }
                }
            }
        }
    }
}

@Composable
fun VariantsScreen(vm: MainViewModel, s: Screen.Variants) {
    val ctx = LocalContext.current
    val state by vm.variants.collectAsState()
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(s.title)
        LoadView(state, stringResource(R.string.loading_variants), { vm.retryCurrent() }, { vm.open(Screen.Verify(vm.base + s.releasePath)) }) { page ->
            page.stats?.spoken(ctx)?.let { Text(stringResource(R.string.site_data, it)) }
            Text(stringResource(R.string.variants_count_choose, page.variants.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.all_versions_button)) {
                vm.open(Screen.Releases(MainViewModel.appPathOf(s.releasePath), s.title))
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(page.variants) { v ->
                    A11yRow(v.spoken(ctx), ctx.getString(R.string.download_action), { vm.open(Screen.Download(v, s.title)) }) {
                        Text("${v.version} · ${v.kindLabel(ctx)}${v.splits?.let { " ($it)" } ?: ""}",
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(ctx.getString(R.string.arch_line, v.architecture, v.minAndroid, v.dpi))
                    }
                }
            }
        }
    }
}

/** Hosts the site's own page in a visible WebView. Used for the browser check and as the fallback download path. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SitePage(url: String, onDownloadStarted: (String) -> Unit) {
    val ctx = LocalContext.current
    AndroidView(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.7f), factory = { c ->
        WebView(c).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = settings.userAgentString + " APKMirrorApp/1.0"
            webViewClient = WebViewClient()
            setDownloadListener { dl, userAgent, disposition, mime, _ ->
                val name = URLUtil.guessFileName(dl, disposition, mime)
                val req = DownloadManager.Request(Uri.parse(dl))
                    .addRequestHeader("User-Agent", userAgent)
                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(dl) ?: "")
                    .setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                onDownloadStarted(name)
            }
            loadUrl(url)
        }
    })
}

@Composable
fun DownloadScreen(vm: MainViewModel, s: Screen.Download) {
    val ctx = LocalContext.current
    val st by vm.download.collectAsState()
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.download_title, s.appTitle))
        Text(s.variant.spoken(ctx))
        if (s.variant.kind == "BUNDLE") Text(stringResource(R.string.bundle_note))
        Spacer(Modifier.height(12.dp))
        when (val d = st) {
            DownloadState.Idle -> {
                BigButton(stringResource(R.string.download_action)) { vm.startDownload(s.variant, s.appTitle) }
                Spacer(Modifier.height(8.dp))
                BigButton(stringResource(R.string.copy_link)) { vm.copyLink(s.variant) }
                Spacer(Modifier.height(8.dp))
                BigButton(stringResource(R.string.open_browser)) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(vm.base + s.variant.path))) }
                val ls by vm.linkStatus.collectAsState()
                if (ls.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(ls, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
            }
            is DownloadState.Working -> {
                // Live region: the text changes at most every 10 percent so the reader is not flooded.
                val text = if (d.percent >= 0) stringResource(R.string.downloading_pct, d.percent) else d.message
                Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Spacer(Modifier.height(8.dp))
                if (d.percent >= 0) LinearProgressIndicator(progress = { d.percent / 100f }, Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            is DownloadState.Done -> {
                val canInstall = Installer.canInstall(ctx)
                val isApk = d.file.name.endsWith(".apk", true)
                Text(
                    stringResource(R.string.done_msg, d.file.name) + (if (isApk && canInstall) "" else " ") + when {
                        !isApk -> stringResource(R.string.done_bundle)
                        !canInstall -> stringResource(R.string.done_need_perm)
                        else -> ""
                    },
                    Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
                Spacer(Modifier.height(8.dp))
                if (isApk && !canInstall) BigButton(stringResource(R.string.allow_unknown)) { ctx.startActivity(Installer.unknownSourcesSettings(ctx)) }
                else BigButton(stringResource(if (isApk) R.string.install else R.string.open_file)) { ctx.startActivity(Installer.installIntent(ctx, d.file)) }
            }
            is DownloadState.Failed -> {
                Text(d.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                Spacer(Modifier.height(8.dp))
                BigButton(stringResource(R.string.retry)) { vm.startDownload(s.variant, s.appTitle) }
                d.fallbackUrl?.let { u ->
                    Spacer(Modifier.height(8.dp))
                    BigButton(stringResource(R.string.open_site)) { vm.open(Screen.Site(u)) }
                    Spacer(Modifier.height(8.dp))
                    BigButton(stringResource(R.string.open_browser)) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                }
            }
        }
    }
}

@Composable
fun SiteScreen(s: Screen.Site) {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.site_title))
        Text(stringResource(R.string.site_hint))
        if (status.isNotEmpty()) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        val startedMsg = stringResource(R.string.dl_started, "%s")
        SitePage(s.url) { status = startedMsg.replace("%s", it) }
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.open_browser)) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }
    }
}

@Composable
fun VerifyScreen(vm: MainViewModel, s: Screen.Verify) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.verify_title))
        Text(stringResource(R.string.verify_text))
        SitePage(s.url) {}
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.verify_done)) { vm.back(); vm.retryCurrent() }
    }
}

/** Update status and, when a newer version exists, the prompt: download and install (each on a tap) or open the release page. */
@Composable
fun UpdateBlock(vm: MainViewModel) {
    val ctx = LocalContext.current
    val update by vm.update.collectAsState()
    val dl by vm.updateDownload.collectAsState()
    val u = update
    val msg = when (u) {
        UpdateState.Idle -> ""
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_none)
        is UpdateState.Error -> stringResource(R.string.update_error_reason, u.reason)
        is UpdateState.Available -> stringResource(R.string.update_available, u.version)
    }
    Column(Modifier.fillMaxWidth()) {
        if (msg.isNotEmpty()) Text(msg, color = if (u is UpdateState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        if (u is UpdateState.Available) {
            Spacer(Modifier.height(8.dp))
            when (val d = dl) {
                DownloadState.Idle -> if (u.apkUrl != null) BigButton(stringResource(R.string.update_download)) { vm.downloadUpdate(u) }
                is DownloadState.Working -> {
                    Text(if (d.percent >= 0) stringResource(R.string.downloading_pct, d.percent) else d.message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    LinearProgressIndicator(progress = { d.percent.coerceAtLeast(0) / 100f }, Modifier.fillMaxWidth())
                }
                is DownloadState.Done -> {
                    if (!Installer.canInstall(ctx)) {
                        Text(stringResource(R.string.done_need_perm), Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                        BigButton(stringResource(R.string.allow_unknown)) { ctx.startActivity(Installer.unknownSourcesSettings(ctx)) }
                    } else {
                        Text(stringResource(R.string.done_msg, d.file.name), Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                        BigButton(stringResource(R.string.install)) { ctx.startActivity(Installer.installIntent(ctx, d.file)) }
                    }
                }
                is DownloadState.Failed -> {
                    Text(d.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    BigButton(stringResource(R.string.retry)) { vm.downloadUpdate(u) }
                }
            }
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.update_open)) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val current = Lang.saved(ctx)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle(stringResource(R.string.settings_title))

        Text(stringResource(R.string.update_section), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        var auto by remember { mutableStateOf(SearchPrefs.autoUpdate(ctx)) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .toggleable(value = auto, role = Role.Switch, onValueChange = { auto = it; SearchPrefs.saveAutoUpdate(ctx, it) }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.auto_update_label), Modifier.weight(1f))
            Switch(checked = auto, onCheckedChange = null)
        }
        BigButton(stringResource(R.string.update_check)) { vm.checkUpdates() }
        Spacer(Modifier.height(8.dp))
        UpdateBlock(vm)
        Spacer(Modifier.height(16.dp))

        var limit by remember { mutableStateOf(SearchPrefs.limit(ctx)) }
        Text(stringResource(R.string.search_limit_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            SearchPrefs.options.forEach { n ->
                val sel = n == limit
                OutlinedButton(onClick = { SearchPrefs.save(ctx, n); limit = n }, modifier = Modifier.heightIn(min = 56.dp).padding(end = 8.dp)
                    .semantics { contentDescription = if (sel) "$n, ${ctx.getString(R.string.language_selected)}" else "$n" }) {
                    Text(if (sel) "✓ $n" else "$n")
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        Lang.codes.forEach { code ->
            val name = if (code == "system") ctx.getString(R.string.language_system) else Lang.nativeNames.getValue(code)
            val selected = code == current
            val spoken = if (selected) "$name, ${ctx.getString(R.string.language_selected)}" else name
            A11yRow(spoken, name, {
                if (!selected) { Lang.save(ctx, code); (ctx as? Activity)?.recreate() }
            }) {
                Text(if (selected) "✓ $name" else name, style = MaterialTheme.typography.titleMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text("APK Mirror ${ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName}")
        Text(stringResource(R.string.about_author))
        Text(stringResource(R.string.about_unofficial))
        Text(stringResource(R.string.about_license))
        Text(stringResource(R.string.about_privacy))
        Spacer(Modifier.height(16.dp))
    }
}
