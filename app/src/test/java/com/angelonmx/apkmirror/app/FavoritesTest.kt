package com.angelonmx.apkmirror.app

import org.junit.Assert.*
import org.junit.Test

class FavoritesTest {
    @Test fun encodeDecodeRoundTrip() {
        val list = listOf(Fav("Example App", "/apk/example-dev/example-app/"), Fav("Otra Cosa", "/apk/other-dev/otra-cosa/"))
        assertEquals(list, Favorites.decode(Favorites.encode(list)))
    }

    @Test fun decodeBadInputIsEmpty() {
        assertTrue(Favorites.decode(null).isEmpty())
        assertTrue(Favorites.decode("").isEmpty())
        assertTrue(Favorites.decode("not json").isEmpty())
        assertTrue(Favorites.decode("""[{"n":"x"}]""").isEmpty()) // missing path dropped
    }

    @Test fun toggleAddsAndRemovesByPath() {
        val f = Fav("Example App", "/apk/example-dev/example-app/")
        val added = Favorites.toggle(emptyList(), f)
        assertEquals(1, added.size)
        val renamed = Favorites.toggle(added, Fav("Example App (new name)", "/apk/example-dev/example-app/"))
        assertTrue(renamed.isEmpty()) // same path removes, a changed name does not duplicate
    }
}
