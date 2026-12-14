package com.angelonmx.apkmirror.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.angelonmx.apkmirror.app.*
import com.angelonmx.apkmirror.app.R
import com.angelonmx.apkmirror.app.HomePrefs
import com.angelonmx.apkmirror.app.data.UpdateChecker

private val categories = listOf(
    "general" to R.string.cat_general, "appearance" to R.string.cat_appearance, "downloads" to R.string.cat_downloads,
    "updates" to R.string.cat_updates, "about" to R.string.cat_about,
)

/** Settings: a list of categories. Each opens its own screen. */
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AppBar(stringResource(R.string.settings_title), { vm.back() })
        categories.forEach { (id, label) ->
            val name = ctx.getString(label)
            A11yRow(name, name, { vm.open(Screen.SettingsCat(id)) }) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** One setting as one row: "label: current value". Opens a dialog on tap. */
@Composable
private fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val spoken = ctx.getString(R.string.setting_row, label, value)
    A11yRow(spoken, label, onClick) { Text(spoken, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
}

/** A dialog with one radio choice per option. The current option is spoken as selected. */
@Composable
private fun ChoiceDialog(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEachIndexed { i, name ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = i == selected, role = Role.RadioButton, onClick = { onPick(i) }),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = i == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(name, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 56.dp)) { Text(ctx.getString(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun Section(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() })

/** One choice in a group: spoken as "name, selected" when chosen. */
@Composable
private fun Choice(name: String, selected: Boolean, onPick: () -> Unit, lead: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    val spoken = if (selected) "$name, ${ctx.getString(R.string.language_selected)}" else name
    A11yRow(spoken, name, onPick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            lead?.invoke()
            Text(if (selected) "✓ $name" else name, style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SettingsCatScreen(vm: MainViewModel, s: Screen.SettingsCat) {
    val ctx = LocalContext.current
    val title = ctx.getString(categories.first { it.first == s.id }.second)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AppBar(title, { vm.back() })
        when (s.id) {
            "general" -> {
                var perPage by remember { mutableStateOf(VersionsPrefs.perPage(ctx)) }
                var homeCount by remember { mutableStateOf(HomePrefs.count(ctx)) }
                var dialog by remember { mutableStateOf<String?>(null) }
                val current = Lang.saved(ctx)
                fun langName(code: String) = if (code == "system") ctx.getString(R.string.language_system) else Lang.nativeNames.getValue(code)
                ValueRow(ctx.getString(R.string.versions_per_page_title), "$perPage") { dialog = "perPage" }
                ValueRow(ctx.getString(R.string.home_count_title), "$homeCount") { dialog = "home" }
                ValueRow(ctx.getString(R.string.language), langName(current)) { dialog = "lang" }
                when (dialog) {
                    "perPage" -> ChoiceDialog(ctx.getString(R.string.versions_per_page_title), VersionsPrefs.options.map { "$it" }, VersionsPrefs.options.indexOf(perPage), { i -> VersionsPrefs.save(ctx, VersionsPrefs.options[i]); perPage = VersionsPrefs.options[i]; dialog = null }) { dialog = null }
                    "home" -> ChoiceDialog(ctx.getString(R.string.home_count_title), HomePrefs.options.map { "$it" }, HomePrefs.options.indexOf(homeCount), { i -> HomePrefs.save(ctx, HomePrefs.options[i]); homeCount = HomePrefs.options[i]; vm.homeCountChanged(); dialog = null }) { dialog = null }
                    "lang" -> ChoiceDialog(ctx.getString(R.string.language), Lang.codes.map { langName(it) }, Lang.codes.indexOf(current), { i ->
                        val code = Lang.codes[i]; dialog = null
                        if (code != current) { Lang.save(ctx, code); (ctx as? Activity)?.recreate() }
                    }) { dialog = null }
                }
            }
            "appearance" -> {
                val look by vm.look.collectAsState()
                Section(stringResource(R.string.theme_mode))
                listOf("system" to R.string.mode_system, "light" to R.string.mode_light, "dark" to R.string.mode_dark).forEach { (m, label) ->
                    Choice(ctx.getString(label), look.mode == m, { vm.setLook(look.copy(mode = m)) })
                }
                Section(stringResource(R.string.accent_title))
                val swatch = mapOf("violet" to 0xFF4A2FC4, "blue" to 0xFF0B57D0, "green" to 0xFF1B6B2F, "orange" to 0xFFA84300, "red" to 0xFFB3261E, "pink" to 0xFFA0306B)
                listOf("violet" to R.string.acc_violet, "blue" to R.string.acc_blue, "green" to R.string.acc_green, "orange" to R.string.acc_orange, "red" to R.string.acc_red, "pink" to R.string.acc_pink).forEach { (a, label) ->
                    Choice(ctx.getString(label), look.accent == a, { vm.setLook(look.copy(accent = a)) }) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(swatch.getValue(a)))); Spacer(Modifier.width(12.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = look.contrast, role = Role.Switch, onValueChange = { vm.setLook(look.copy(contrast = it)) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.contrast_label), Modifier.weight(1f)); Switch(checked = look.contrast, onCheckedChange = null)
                }
            }
            "downloads" -> {
                var folder by remember { mutableStateOf(Storage.folderName(ctx)) }
                var chosen by remember { mutableStateOf(Misc.downloadTree(ctx) != null) }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
                    if (uri != null) {
                        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                        Misc.saveDownloadTree(ctx, uri.toString()); chosen = true; folder = Storage.folderName(ctx)
                    }
                }
                Section(stringResource(R.string.download_folder_title))
                Text(if (chosen) stringResource(R.string.folder_current, folder ?: "?") else stringResource(R.string.folder_default),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Spacer(Modifier.height(8.dp))
                BigButton(stringResource(R.string.choose_folder)) { picker.launch(null) }
                if (chosen) { Spacer(Modifier.height(8.dp)); BigButton(stringResource(R.string.use_default_folder)) { Misc.saveDownloadTree(ctx, null); chosen = false; folder = null } }
            }
            "updates" -> {
                var auto by remember { mutableStateOf(SearchPrefs.autoUpdate(ctx)) }
                val ignored by vm.ignoredUpdate.collectAsState()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = auto, role = Role.Switch, onValueChange = { auto = it; SearchPrefs.saveAutoUpdate(ctx, it) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(stringResource(R.string.auto_update_label), Modifier.weight(1f)); Switch(checked = auto, onCheckedChange = null) }
                Spacer(Modifier.height(8.dp))
                BigButton(stringResource(R.string.update_check)) { vm.checkUpdates() }
                Spacer(Modifier.height(8.dp))
                UpdateStatus(vm)
                ignored?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.update_ignored, it))
                    Spacer(Modifier.height(8.dp))
                    BigButton(stringResource(R.string.update_unignore)) { vm.clearIgnoredUpdate() }
                }
            }
            else -> {
                Text("APK Mirror ${ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.about_author))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.about_unofficial))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.about_license))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.about_privacy))
                Spacer(Modifier.height(12.dp))
                BigButton(stringResource(R.string.open_repo)) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${UpdateChecker.REPO}"))) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** The result of an update check, always announced: checking, up to date, found, or the error with its reason. */
@Composable
fun UpdateStatus(vm: MainViewModel) {
    val update by vm.update.collectAsState()
    val u = update
    val msg = when (u) {
        UpdateState.Idle -> ""
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_none)
        is UpdateState.Error -> stringResource(R.string.update_error_reason, u.reason)
        is UpdateState.Available -> stringResource(R.string.update_available, u.version)
    }
    if (msg.isNotEmpty()) Text(msg, color = if (u is UpdateState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
    if (u is UpdateState.Available) {
        Spacer(Modifier.height(8.dp))
        BigButton(stringResource(R.string.update_show_dialog)) { vm.updateDialog.value = true }
    }
}

private fun prettyDate(iso: String): String = runCatching {
    val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(iso.take(10))!!
    java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG).format(d)
}.getOrDefault(iso.take(10))

/**
 * Shown when a newer version exists. Separate text lines for a screen reader: version, publish date, what's new.
 * Buttons: "No" (ignore this version), "Later" bottom left, "Update now" bottom right. Nothing installs without a tap.
 */
@Composable
fun UpdateDialog(vm: MainViewModel) {
    val ctx = LocalContext.current
    val update by vm.update.collectAsState()
    val dl by vm.updateDownload.collectAsState()
    val u = update as? UpdateState.Available ?: return
    Dialog(onDismissRequest = { vm.updateLater() }) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
            Column(Modifier.padding(20.dp)) {
                Text(stringResource(R.string.update_dialog_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.update_version, u.version))
                if (u.published.isNotEmpty()) Text(stringResource(R.string.update_date, prettyDate(u.published)))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.update_notes_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    Text(u.notes.ifEmpty { stringResource(R.string.update_no_notes) })
                }
                Spacer(Modifier.height(8.dp))
                when (val d = dl) {
                    is DownloadState.Working -> {
                        Text(if (d.percent >= 0) stringResource(R.string.downloading_pct, d.percent) else d.message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        LinearProgressIndicator(progress = { d.percent.coerceAtLeast(0) / 100f }, Modifier.fillMaxWidth())
                    }
                    is DownloadState.Done -> Text(
                        if (Installer.canInstall(ctx)) stringResource(R.string.done_msg, d.file.name) else stringResource(R.string.done_need_perm),
                        Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    is DownloadState.Failed -> Text(d.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    DownloadState.Idle -> {}
                }
                Spacer(Modifier.height(8.dp))
                if (dl is DownloadState.Idle) {
                    OutlinedButton(onClick = { vm.updateIgnore() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.update_no)) }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.update_open)) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.updateLater() }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.later)) }
                    when (val d = dl) {
                        is DownloadState.Done -> {
                            if (!Installer.canInstall(ctx)) Button(onClick = { ctx.startActivity(Installer.unknownSourcesSettings(ctx)) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.allow_unknown)) }
                            else Button(onClick = { ctx.startActivity(Installer.installIntent(ctx, d.file)) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.install)) }
                        }
                        is DownloadState.Working -> {}
                        else -> Button(onClick = { if (u.apkUrl != null) vm.downloadUpdate(u) else ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.update_now)) }
                    }
                }
            }
        }
    }
}
