package com.angelonmx.apkmirror.app.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class GroupingTest {
    private fun rel(title: String, path: String, dev: String? = "Dev") = AppResult(title, dev, path, "3 variants", "Dec 1, 2026", true)

    @Test fun splitTitle() {
        assertEquals("Telegram" to "13.4.4", Parser.splitTitle("Telegram 13.4.4"))
        assertEquals("WhatsApp Messenger" to "2.24.1 beta", Parser.splitTitle("WhatsApp Messenger 2.24.1 beta"))
        assertEquals("Plain" to null, Parser.splitTitle("Plain"))
    }

    @Test fun oneEntryPerAppWithNewestVersion() {
        val rows = listOf(
            rel("Example App 1.9.0", "/apk/d/example-app/example-app-1-9-0-release/"),
            rel("Example App 1.10.0", "/apk/d/example-app/example-app-1-10-0-release/"),
            rel("Other 3.0", "/apk/o/other/other-3-0-release/"),
            rel("Example App 1.2.0", "/apk/d/example-app/example-app-1-2-0-release/"),
        )
        val g = Parser.groupByApp(rows)
        assertEquals(2, g.size)
        assertEquals("Example App", g[0].name); assertEquals("1.10.0", g[0].latestVersion); assertEquals(3, g[0].seenVersions)
        assertEquals("/apk/d/example-app/", g[0].appPath)
        assertEquals("Other", g[1].name)
    }

    @Test fun emptyVariantsAreNeverCachedAndRetryReloads() = runTest {
        var calls = 0
        val repo = Repository(object : Fetcher {
            override suspend fun get(url: String): String { calls++; return "<html><title>x</title><body>half loaded</body></html>" }
        })
        repeat(2) { try { repo.variants("/apk/d/a/a-1-release/"); fail() } catch (e: EmptyPageException) {} }
        assertEquals(2, calls)
    }

    @Test fun searchPageDetectsNext() {
        val html = """<html><body><div class="appRow"><h5 class="appRowTitle"><a href="/apk/d/a/a-1-release/">A 1</a></h5></div><a class="nextpostslink" href="?page=2">N</a></body></html>"""
        val p = Parser.parseSearchPage(html)
        assertTrue(p.hasNext); assertEquals(1, p.rows.size)
    }
}
