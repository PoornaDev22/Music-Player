package com.example.simplemusicplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistCodecTest {

    private val local = Song(uri = "content://media/1", title = "Local", artist = "A", durationMs = 1000)
    private val online = Song(uri = "https://example.com/a.mp3", title = "Online")

    @Test
    fun `playlists survive saving and loading`() {
        val playlists = listOf(Playlist(0, "Favourites"), Playlist(3, "Mix", listOf(local, online)))
        assertEquals(playlists, PlaylistCodec.decode(PlaylistCodec.encode(playlists)))
    }

    @Test
    fun `reads playlists saved by version 1`() {
        val json = """[{"id":2,"name":"Old","songUris":["content://media/1","https://example.com/a.mp3"],
            |"songTitles":["Local","Online"]}]""".trimMargin()
        val playlist = PlaylistCodec.decode(json).single()
        assertEquals("Old", playlist.name)
        assertEquals(2, playlist.id)
        assertEquals(listOf("Local", "Online"), playlist.songs.map { it.title })
        assertNull(playlist.songs[0].artist)
    }

    @Test
    fun `gives playlists that share an id their own ids`() {
        val json = """[{"id":1,"name":"A"},{"id":1,"name":"B"},{"id":2,"name":"C"}]"""
        val playlists = PlaylistCodec.decode(json)
        assertEquals(listOf("A", "B", "C"), playlists.map { it.name })
        assertEquals(listOf(1, 3, 2), playlists.map { it.id })
    }

    @Test
    fun `rejects damaged data`() {
        assertThrows(RuntimeException::class.java) { PlaylistCodec.decode("[{") }
    }

    @Test
    fun `resolving keeps online songs and order, updates local songs and drops deleted ones`() {
        val deleted = Song(uri = "content://media/9", title = "Deleted")
        val stale = local.copy(title = "Old title")
        val playlist = Playlist(1, "Mix", listOf(online, deleted, stale))
        assertEquals(listOf(online, local), playlist.resolveSongs(listOf(local)))
        assertEquals(playlist.songs, playlist.resolveSongs(null))
    }
}
