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
