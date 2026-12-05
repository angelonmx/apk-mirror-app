package com.angelonmx.apkmirror.app.data

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Every language must have every string, with the same %1$s / %2$d placeholders as English. */
class StringsTest {
    private fun load(dir: String): Map<String, String> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        return Regex("<string name=\"([a-z0-9_]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }
    private fun ph(s: String) = Regex("%\\d\\$[sd]").findAll(s).map { it.value }.sorted().toList()

    @Test fun allLanguagesComplete() {
        val en = load("values")
        for (l in listOf("es", "zh", "ja", "de", "it", "pt")) {
            val m = load("values-$l")
            assertEquals("missing keys in $l", emptySet<String>(), en.keys - m.keys)
            assertEquals("extra keys in $l", emptySet<String>(), m.keys - en.keys)
            for ((k, v) in en) {
                assertEquals("placeholders $k in $l", ph(v), ph(m.getValue(k)))
                assertTrue("empty $k in $l", m.getValue(k).isNotBlank())
            }
        }
    }
}
