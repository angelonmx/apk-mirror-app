package com.angelonmx.apkmirror.app.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class DownloaderTest {
    @Test fun streamsFileWithProgressAndCookie() = runTest {
        val data = ByteArray(300_000) { (it % 251).toByte() }
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(Buffer().write(data)).setHeader("Content-Disposition", "attachment; filename=\"app-1.apk\""))
        server.start()
        val dir = Files.createTempDirectory("dl").toFile()
        val seen = mutableListOf<Long>()
        val f = Downloader().download(DownloadRequest(server.url("/wp-content/themes/x/file?id=1").toString(), "UA/1", "cf=1", null, null), dir) { d, _ -> seen += d }
        val rec = server.takeRequest()
        assertEquals("UA/1", rec.getHeader("User-Agent")); assertEquals("cf=1", rec.getHeader("Cookie"))
        assertEquals(1, server.requestCount)
        assertEquals("app-1.apk", f.name)
        assertArrayEquals(data, f.readBytes())
        assertTrue(seen.isNotEmpty() && seen == seen.sorted() && seen.last() == 300_000L)
        server.shutdown()
    }

    @Test fun failsOn403() = runTest {
        val server = MockWebServer(); server.enqueue(MockResponse().setResponseCode(403)); server.start()
        val dir = Files.createTempDirectory("dl").toFile()
        try { Downloader().download(DownloadRequest(server.url("/f").toString(), "UA", "", null, null), dir) { _, _ -> }; fail() }
        catch (e: RateLimitedException) { }
        server.shutdown()
    }

    @Test fun fileNameIsSafeAndPercentWorks() {
        assertEquals("evil.apk", Downloader.fileName("attachment; filename=\"../../evil.apk\"", "https://x/y"))
        assertEquals("file.apkm", Downloader.fileName(null, "https://x/a/file.apkm?key=1"))
        assertEquals(50, Downloader.percent(50, 100)); assertEquals(-1, Downloader.percent(5, -1))
    }
}
