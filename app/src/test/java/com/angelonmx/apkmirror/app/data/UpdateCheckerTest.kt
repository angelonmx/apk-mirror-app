package com.angelonmx.apkmirror.app.data

import org.junit.Assert.*
import org.junit.Test

class UpdateCheckerTest {
    @Test fun newer() {
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.2"))
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("2.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.9.9", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0.0-rc1", "1.0.0"))
    }
    @Test fun parse() {
        val r = UpdateChecker.parse("""{"tag_name":"v1.2.3","html_url":"https://github.com/x/y/releases/tag/v1.2.3","name":"x"}""")!!
        assertEquals("1.2.3", r.version); assertEquals("https://github.com/x/y/releases/tag/v1.2.3", r.url)
        assertNull(UpdateChecker.parse("""{"message":"Not Found"}"""))
        assertNull(UpdateChecker.parse("not json"))
    }
}

class UpdateListTest {
    private val json = """[
      {"tag_name":"v1.0.1","html_url":"https://github.com/x/y/releases/tag/v1.0.1","draft":false,"prerelease":true,
       "body":"Bug fixes and tabs","published_at":"2030-01-02T03:04:05Z",
       "assets":[{"name":"APK-Mirror-v1.0.1-universal-debug.apk","browser_download_url":"https://example.invalid/d.apk"},{"name":"APK-Mirror-v1.0.1-universal.apk","browser_download_url":"https://example.invalid/r.apk"}]},
      {"tag_name":"v1.0.2","html_url":"https://github.com/x/y/releases/tag/v1.0.2","draft":true,"prerelease":false,"assets":[]},
      {"tag_name":"v1.0.0","html_url":"https://github.com/x/y/releases/tag/v1.0.0","draft":false,"prerelease":true,"assets":[]}
    ]"""

    @Test fun prereleasesCountDraftsDoNot() {
        val r = UpdateChecker.parseList(json)!!
        assertEquals("1.0.1", r.version)
        assertEquals("https://example.invalid/r.apk", r.apkUrl)
        assertEquals("Bug fixes and tabs", r.notes)
        assertEquals("2030-01-02T03:04:05Z", r.published)
        assertTrue(UpdateChecker.isNewer(r.version, "1.0.0"))
        assertFalse(UpdateChecker.isNewer(r.version, "1.0.1"))
    }

    @Test fun emptyOrBadListIsNull() {
        assertNull(UpdateChecker.parseList("[]"))
        assertNull(UpdateChecker.parseList("""{"message":"Not Found"}"""))
    }

    @Test fun httpErrorGivesReasonAndNoReleaseIsNull() = kotlinx.coroutines.test.runTest {
        val s = okhttp3.mockwebserver.MockWebServer()
        s.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(500))
        s.enqueue(okhttp3.mockwebserver.MockResponse().setBody("[]"))
        s.enqueue(okhttp3.mockwebserver.MockResponse().setBody(json))
        s.start()
        val base = s.url("/").toString().trimEnd('/')
        try { UpdateChecker.fetch(base = base); fail() } catch (e: UpdateCheckException) { assertTrue(e.reason.contains("500")) }
        assertNull(UpdateChecker.fetch(base = base))
        assertEquals("1.0.1", UpdateChecker.fetch(base = base)!!.version)
        assertTrue(s.takeRequest().path!!.startsWith("/repos/"))
        s.shutdown()
    }
}
