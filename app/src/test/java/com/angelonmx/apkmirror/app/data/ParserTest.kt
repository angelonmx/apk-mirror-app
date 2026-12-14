package com.angelonmx.apkmirror.app.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    private fun fx(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()

    @Test fun search() {
        val r = Parser.parseSearch(fx("search_example.html"))
        assertTrue(r.size >= 2)
        val first = r.first()
        assertEquals("Example App 2.0", first.title)
        assertEquals("Example Dev", first.developer)
        assertEquals("4 variants", first.variantsText)
        assertTrue(first.isRelease)
        assertTrue(first.path.startsWith("/apk/example-dev/example-app/"))
    }

    @Test fun releases() {
        val r = Parser.parseReleases(fx("app_versions_example.html"))
        assertTrue(r.size >= 2)
        assertEquals("Example App 2.0", r[0].title)
        assertTrue(r.all { it.path.contains("/example-app/") }) // related apps excluded
    }

    @Test fun variants() {
        val v = Parser.parseVariants(fx("release_example.html"))
        assertEquals(3, v.size)
        assertEquals("BUNDLE", v[0].kind); assertEquals("10 S", v[0].splits)
        assertEquals("universal", v[0].architecture); assertTrue(v[0].minAndroid.startsWith("Android 12L"))
        assertEquals("120-480dpi", v[0].dpi)
        assertEquals("arm64-v8a", v[1].architecture)
        assertEquals("APK", v[2].kind); assertEquals("nodpi", v[2].dpi)
        assertTrue(v[2].path.endsWith("-4-android-apk-download/"))
        
    }

    @Test fun releaseStats() {
        val r = Parser.parseReleases(fx("app_versions_example.html"))
        val st = r[0].stats!!
        assertEquals("36.73 MB", st.fileSize); assertEquals("303", st.downloads); assertEquals("16", st.comments)
        assertNull(r[1].stats)
    }

    @Test fun variantsPageHasTitleAndStats() {
        val p = Parser.parseVariantsPage(fx("release_example.html"), "/apk/example-dev/example-app/example-app-2-0-release/")
        assertEquals("Example App 2.0", p.title)
        assertEquals(3, p.variants.size)
        assertEquals("303", p.stats!!.downloads)
    }

    @Test fun appPathFromRelease() {
        assertEquals("/apk/example-dev/example-app/", com.angelonmx.apkmirror.app.ui.MainViewModel.appPathOf("/apk/example-dev/example-app/example-app-2-0-release/"))
    }

    @Test fun downloadPageUrl() {
        val u = Parser.parseDownloadPageUrl(fx("variant_example.html"), "https://www.apkmirror.com")
        assertEquals("https://www.apkmirror.com/apk/example-dev/example-app/example-app-2-0-release/example-app-2-0-4-android-apk-download/download/?key=abc123&forcebaseapk=true", u)
        assertNull(Parser.parseDownloadPageUrl("<html><title>x</title></html>", "https://www.apkmirror.com"))
    }

    @Test fun appInfo() {
        val html = fx("app_info_example.html")
        val i = Parser.parseAppInfo(html, Parser.parseReleases(html))
        assertEquals("Example Dev", i.developer)
        assertEquals("A made-up app.\nSecond paragraph.", i.description) // advertisement removed
        assertEquals("Fixed bugs.\nFaster start.", i.whatsNew)
        assertEquals("2.0", i.latestVersion); assertEquals("January 2, 2030", i.latestDate)
        assertEquals("10 MB", i.fileSize); assertEquals("42", i.downloads)
    }

    @Test fun variantDetailsOneLinePerRow() {
        val d = Parser.parseVariantDetails(fx("variant_details_example.html"))
        assertEquals(4, d.size)
        assertTrue(d[0].contains("com.example.app")); assertTrue(d[2].contains("Target: Android 14"))
    }

    @Test fun challengeDetected() {
        assertThrows(ChallengeException::class.java) { Parser.parseSearch(fx("challenge.html")) }
    }

    @Test fun uploadsListIgnoresTheSidebarAndReadsTheLastPage() {
        val p = Parser.parseUploads(fx("uploads_page_example.html"))
        assertEquals(2, p.rows.size) // the page's own list only: not the sidebar's "Latest Uploads", not the plain app row
        assertEquals("Example App 3.0", p.rows[0].title)
        assertEquals("Example Dev", p.rows[0].developer)
        assertEquals("10 MB", p.rows[0].stats!!.fileSize)
        assertTrue(p.rows.all { it.isRelease })
        assertTrue(p.rows.none { it.path.contains("/side/") })
        assertEquals(10, p.lastPage)
        assertTrue(p.hasNext)
    }

    @Test fun appCategoryComesFromTheSiteOwnLink() {
        val html = """<html><body><a href="/uploads/?appcategory=youtube">See more uploads...</a></body></html>"""
        assertEquals("youtube", Parser.appCategory(html))
        assertNull(Parser.appCategory("<html><body>nothing</body></html>"))
    }

    @Test fun rateLimiterSpacesRequests() = runTest {
        var t = 0L; val sleeps = mutableListOf<Long>()
        val rl = RateLimiter(3000, { t }, { sleeps += it; t += it })
        rl.run { t += 100 }; rl.run { t += 100 }; rl.run { }
        assertEquals(listOf(3000L, 3000L), sleeps)
    }

    @Test fun repositoryDoesNotCacheAndNeverUsesDownloadPhp() = runTest {
        val urls = mutableListOf<String>()
        val repo = Repository(object : Fetcher { override suspend fun get(url: String): String { urls += url; return fx("search_example.html") } })
        repo.search("example"); repo.search("example")
        assertEquals(2, urls.size)
        assertTrue(urls[0].contains("s=example"))
        assertFalse(urls.any { it.contains("download.php") })
    }
}
