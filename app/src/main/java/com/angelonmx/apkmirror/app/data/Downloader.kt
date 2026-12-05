package com.angelonmx.apkmirror.app.data

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** What the site's own page asked the browser to download (captured from the WebView, not guessed). */
data class DownloadRequest(val url: String, val userAgent: String, val cookie: String, val contentDisposition: String?, val mime: String?)

class Downloader(private val client: OkHttpClient = OkHttpClient()) {
    /**
     * Streams [req] into [dir]. Makes exactly the one request the browser page asked for.
     * [onProgress] gets (bytesDone, totalOrMinus1). Returns the saved file.
     */
    suspend fun download(req: DownloadRequest, dir: File, onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val r = Request.Builder().url(req.url)
            .header("User-Agent", req.userAgent)
            .apply { if (req.cookie.isNotEmpty()) header("Cookie", req.cookie) }
            .build()
        client.newCall(r).execute().use { resp ->
            if (resp.code == 429 || resp.code == 403) throw RateLimitedException()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Respuesta vacía")
            val name = fileName(resp.header("Content-Disposition") ?: req.contentDisposition, req.url)
            dir.mkdirs()
            val out = File(dir, name)
            val total = body.contentLength()
            var done = 0L
            body.byteStream().use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n); done += n
                        onProgress(done, total)
                    }
                }
            }
            if (total >= 0 && done != total) throw IOException("Descarga incompleta")
            out
        }
    }

    companion object {
        fun fileName(disposition: String?, url: String): String {
            val m = disposition?.let { Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(it) }
            val raw = m?.groupValues?.get(1)?.trim()
                ?: url.substringBefore('?').substringAfterLast('/').ifEmpty { "descarga.apk" }
            // Never let a server-provided name escape the target directory.
            return raw.substringAfterLast('/').substringAfterLast('\\').ifEmpty { "descarga.apk" }
        }

        fun percent(done: Long, total: Long): Int = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else -1
    }
}
