package com.angelonmx.apkmirror.app.ui

import com.angelonmx.apkmirror.app.data.AppInfo
import com.angelonmx.apkmirror.app.data.Release
import org.junit.Assert.*
import org.junit.Test

/** The version list shows a slice of everything loaded so far, and knows how many pages the site has. */
class VersionsViewTest {
    private val info = AppInfo(null, null, null, null, null, null, null, null)
    private fun rel(i: Int) = Release("App $i", "/apk/d/a/a-$i-release/", null, "December 1, 2026", null)
    private fun view(loaded: Int, page: Int, perPage: Int, total: Int?, allLoaded: Boolean = false) =
        VersionsView(info, (1..loaded).map(::rel), page, perPage, total, allLoaded)

    @Test fun slicesOnePageAndKnowsTheLastPage() {
        assertEquals(101, view(loaded = 45, page = 1, perPage = 20, total = 2009).totalPages)
        val v = view(loaded = 45, page = 1, perPage = 20, total = 45)
        assertEquals(3, v.totalPages)
        assertEquals(20, v.pageReleases.size)
        assertEquals("App 1", v.pageReleases.first().title)
        assertTrue(v.hasNext); assertFalse(v.hasPrev)

        val last = v.copy(page = 3)
        assertEquals(5, last.pageReleases.size)
        assertEquals("App 41", last.pageReleases.first().title)
        assertTrue(last.hasPrev); assertFalse(last.hasNext)
    }

    @Test fun unknownTotalStillMovesForward() {
        val v = view(loaded = 30, page = 1, perPage = 20, total = null)
        assertNull(v.totalPages)
        assertTrue(v.hasNext)
        val second = v.copy(page = 2, allLoaded = true)
        assertEquals(10, second.pageReleases.size)
        assertFalse(second.hasNext)
        assertTrue(second.hasPrev)
    }

    @Test fun noPreviousPageOnTheFirstOne() {
        assertFalse(view(loaded = 20, page = 1, perPage = 20, total = 40).hasPrev)
        assertTrue(view(loaded = 40, page = 2, perPage = 20, total = 40).hasPrev)
        assertFalse(view(loaded = 40, page = 2, perPage = 20, total = 40).hasNext)
    }
}
