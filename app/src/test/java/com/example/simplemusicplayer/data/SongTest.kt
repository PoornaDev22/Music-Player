package com.example.simplemusicplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SongTest {

    private val a = Song("1", "banana", artist = "Zed", album = "One", dateAdded = 1)
    private val b = Song("2", "Apple", artist = null, album = "two", dateAdded = 3)
    private val c = Song("3", "cherry", artist = "abba", album = null, dateAdded = 2)
    private val songs = listOf(a, b, c)

    @Test
    fun `sorts ignoring case, with unknown values last`() {
        assertEquals(listOf(b, a, c), songs.sortedBy(SortOrder.TITLE))
        assertEquals(listOf(c, a, b), songs.sortedBy(SortOrder.ARTIST))
        assertEquals(listOf(a, b, c), songs.sortedBy(SortOrder.ALBUM))
        assertEquals(listOf(b, c, a), songs.sortedBy(SortOrder.RECENTLY_ADDED))
    }

    @Test
    fun `search matches every word in any field`() {
        assertEquals(songs, songs.matching("  "))
        assertEquals(listOf(a), songs.matching("BAN zed"))
        assertEquals(listOf(b), songs.matching("two"))
        assertEquals(emptyList<Song>(), songs.matching("banana abba"))
    }
}
