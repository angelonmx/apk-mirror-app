package com.angelonmx.apkmirror.app.ui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File
import com.angelonmx.apkmirror.app.Lang
import com.angelonmx.apkmirror.app.R

object Installer {
    private const val CHANNEL = "downloads"
    const val NOTIF_ID = 42

    fun canInstall(c: Context) = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettings(c: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(c: Context, f: File): Intent {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
        val mime = if (f.name.endsWith(".apk", true)) "application/vnd.android.package-archive" else "*/*"
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun nm(c: Context): NotificationManager {
        val m = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && m.getNotificationChannel(CHANNEL) == null)
            m.createNotificationChannel(NotificationChannel(CHANNEL, Lang.wrap(c).getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
        return m
    }

    /** Progress notification. The text carries the percentage so a screen reader reads it when focused. */
    fun progress(c: Context, title: String, percent: Int) {
        val b = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title).setOngoing(true).setOnlyAlertOnce(true)
            .setContentText(Lang.wrap(c).let { if (percent >= 0) it.getString(R.string.downloading_pct, percent) else it.getString(R.string.notif_progress_plain) })
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
        runCatching { nm(c).notify(NOTIF_ID, b.build()) }
    }

    fun done(c: Context, title: String, f: File) {
        val pi = PendingIntent.getActivity(c, 0, installIntent(c, f), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title).setContentText(Lang.wrap(c).getString(R.string.notif_done))
            .setAutoCancel(true).setContentIntent(pi)
        runCatching { nm(c).notify(NOTIF_ID, b.build()) }
    }

    fun failed(c: Context, title: String, why: String) {
        val b = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title).setContentText(Lang.wrap(c).getString(R.string.notif_failed, why)).setAutoCancel(true)
        runCatching { nm(c).notify(NOTIF_ID, b.build()) }
    }
}
