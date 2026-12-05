package com.angelonmx.apkmirror.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.angelonmx.apkmirror.app.ui.*

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(Lang.wrap(newBase))

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val look by vm.look.collectAsState()
            AppTheme(look) { Surface {
                FirstLaunchPermissions(notifPermission::launch)
                val showUpdate by vm.updateDialog.collectAsState()
                if (showUpdate) UpdateDialog(vm)
                val stack by vm.stack.collectAsState()
                BackHandler(enabled = stack.size > 1) { vm.back() }
                Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
                    when (val s = stack.last()) {
                        Screen.Search -> SearchScreen(vm)
                        is Screen.Releases -> ReleasesScreen(vm, s)
                        is Screen.Variants -> VariantsScreen(vm, s)
                        is Screen.Download -> DownloadScreen(vm, s)
                        is Screen.Verify -> VerifyScreen(vm, s)
                        is Screen.Site -> SiteScreen(vm, s)
                        Screen.Settings -> SettingsScreen(vm)
                        is Screen.SettingsCat -> SettingsCatScreen(vm, s)
                    }
                }
            } }
        }
    }
}

/** On first launch: asks for notifications (Android 13+), then explains the install permission and opens its settings page. */
@androidx.compose.runtime.Composable
private fun FirstLaunchPermissions(askNotifications: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = ctx.getSharedPreferences("prefs", android.content.Context.MODE_PRIVATE)
    var step by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(if (prefs.getBoolean("asked_permissions", false)) 0 else 1)
    }
    fun finish() { prefs.edit().putBoolean("asked_permissions", true).apply(); step = 0 }
    if (step == 1) androidx.compose.material3.AlertDialog(
        onDismissRequest = {},
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.perm_notif_title)) },
        text = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.perm_notif_text)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                if (android.os.Build.VERSION.SDK_INT >= 33) askNotifications(android.Manifest.permission.POST_NOTIFICATIONS)
                if (Installer.canInstall(ctx)) finish() else step = 2
            }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.continue_btn)) }
        },
    )
    if (step == 2) androidx.compose.material3.AlertDialog(
        onDismissRequest = {},
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.perm_install_title)) },
        text = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.perm_install_text)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                ctx.startActivity(Installer.unknownSourcesSettings(ctx)); finish()
            }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.open_settings)) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { finish() }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.later)) } },
    )
}
