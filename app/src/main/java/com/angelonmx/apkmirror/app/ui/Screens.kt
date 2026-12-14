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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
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
fun ReleasesScreen(vm: MainViewModel, s: Screen.Releases) {
    val ctx = LocalContext.current
    val state by vm.releases.collectAsState()
    val favs by vm.favorites.collectAsState()
    val notice by vm.notice.collectAsState()
    var menu by remember { mutableStateOf(false) }
    val appUrl = vm.base + s.appPath
    val isFav = favs.any { it.appPath == s.appPath }
    val copiedMsg = stringResource(R.string.app_link_copied)
    val addedMsg = stringResource(R.string.fav_added, s.title)
    val removedMsg = stringResource(R.string.fav_removed, s.title)
    Column(Modifier.fillMaxSize()) {
        AppBar(s.title, { vm.back() }) {
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.options)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.copy_app_link)) }, modifier = Modifier.heightIn(min = 56.dp), onClick = {
                        menu = false
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("APKMirror", appUrl))
                        vm.notice.value = copiedMsg
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.share_app_link)) }, modifier = Modifier.heightIn(min = 56.dp), onClick = {
                        menu = false
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, appUrl)
                        ctx.startActivity(Intent.createChooser(send, null))
                    })
                    DropdownMenuItem(text = { Text(stringResource(if (isFav) R.string.fav_remove else R.string.fav_add)) }, modifier = Modifier.heightIn(min = 56.dp), onClick = {
                        menu = false
                        vm.notice.value = if (vm.toggleFavorite(s.title, s.appPath)) addedMsg else removedMsg
                    })
                }
            }
        }
        if (notice.isNotEmpty()) Text(notice, Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        LoadView(state, stringResource(R.string.loading_versions), { vm.retryCurrent() }, { vm.open(Screen.Verify(vm.base + s.appPath)) }) { v ->
            val prevLabel = stringResource(R.string.page_prev)
            val nextLabel = stringResource(R.string.page_next)
            val pageLabel = v.totalPages?.let { ctx.getString(R.string.versions_page, v.page, it) }
                ?: ctx.getString(R.string.versions_page_unknown, v.page)
            val versionsTotal = v.totalVersions ?: v.releases.size
            LazyColumn(
                Modifier.fillMaxSize()
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(prevLabel) { vm.versionsPage(-1); true },
                            CustomAccessibilityAction(nextLabel) { vm.versionsPage(1); true },
                        )
                    }
                    .pointerInput(v.page, v.loadingPage) {
                        var dx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f },
                            onHorizontalDrag = { _, delta -> dx += delta },
                            onDragEnd = { if (dx > 120f) vm.versionsPage(-1) else if (dx < -120f) vm.versionsPage(1) },
                        )
                    },
            ) {
                item {
                    Column {
                        v.info.developer?.let { Text(stringResource(R.string.info_developer, it)) }
                        v.info.latestVersion?.let { Text(stringResource(R.string.info_latest_version, it)) }
                        v.info.latestDate?.let { Text(stringResource(R.string.info_latest_date, it)) }
                        v.info.uploaded?.let { Text(stringResource(R.string.info_uploaded, it)) }
                        v.info.fileSize?.let { Text(stringResource(R.string.info_size, it)) }
                        v.info.downloads?.let { Text(stringResource(R.string.info_downloads, it)) }
                        Text(stringResource(R.string.info_first_published_na))
                        v.info.description?.let { d ->
                            Text(stringResource(R.string.info_description), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
                            d.lines().forEach { Text(it, Modifier.padding(top = 4.dp)) }
                        }
                        v.info.whatsNew?.let { d ->
                            Text(stringResource(R.string.info_whatsnew), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
                            d.lines().forEach { Text(it, Modifier.padding(top = 4.dp)) }
                        }
                        Text(stringResource(R.string.versions_count, versionsTotal), Modifier.padding(top = 12.dp).semantics { heading() })
                    }
                }
                item {
                    Text(
                        pageLabel, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    )
                }
                itemsIndexed(v.pageReleases) { i, r ->
                    val global = (v.page - 1) * v.perPage + i
                    val tag = if (global == 0) ctx.getString(R.string.latest_tag) else null
                    val spoken = listOfNotNull(r.title, tag, r.variantsText, r.date, r.stats?.spoken(ctx)).joinToString(", ")
                    A11yRow(spoken, ctx.getString(R.string.open_variants), { vm.open(Screen.Variants(r.path, r.title)) }) {
                        Text(if (tag != null) "${r.title} · $tag" else r.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(listOfNotNull(r.variantsText, r.date).joinToString(" · "))
                        r.stats?.spoken(ctx)?.let { Text(it) }
                    }
                }
                item {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        if (v.loadingPage) Text(stringResource(R.string.versions_loading_page, v.page), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        v.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.versionsPage(-1) }, enabled = v.hasPrev && !v.loadingPage, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                                Text(prevLabel)
                            }
                            OutlinedButton(onClick = { vm.versionsPage(1) }, enabled = v.hasNext && !v.loadingPage, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                                Text(nextLabel)
                            }
                        }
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
        AppBar(s.title, { vm.back() })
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
        AppBar(stringResource(R.string.download_title, s.appTitle), { vm.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        val v = s.variant
        Text(stringResource(R.string.variant_info_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.v_version, v.version))
        Text(stringResource(R.string.v_type, v.kindLabel(ctx) + (v.splits?.let { " ($it)" } ?: "")))
        v.build?.let { Text(stringResource(R.string.v_build, it)) }
        v.date?.let { Text(stringResource(R.string.v_date, it)) }
        Text(stringResource(R.string.v_arch, v.architecture))
        Text(stringResource(R.string.v_min, v.minAndroid))
        Text(stringResource(R.string.v_dpi, v.dpi))
        val details by vm.variantDetails.collectAsState()
        when (val dd = details) {
            Load.Idle -> {}
            Load.Loading -> Text(stringResource(R.string.loading_details), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            is Load.Fail -> Text(stringResource(R.string.details_failed, dd.message), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            is Load.Ok -> dd.value.forEach { Text(it) }
        }
        if (v.kind == "BUNDLE") Text(stringResource(R.string.bundle_note), Modifier.padding(top = 8.dp))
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
                    stringResource(R.string.done_msg, d.file.name) + (d.savedTo?.let { " " + stringResource(R.string.saved_to, it) } ?: if (com.angelonmx.apkmirror.app.Misc.downloadTree(ctx) != null) " " + stringResource(R.string.folder_save_failed) else "") + (if (isApk && canInstall) "" else " ") + when {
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
}

@Composable
fun SiteScreen(vm: MainViewModel, s: Screen.Site) {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(R.string.site_title), { vm.back() })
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
        AppBar(stringResource(R.string.verify_title), { vm.back() })
        Text(stringResource(R.string.verify_text))
        SitePage(s.url) {}
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.verify_done)) { vm.back(); vm.retryCurrent() }
    }
}
