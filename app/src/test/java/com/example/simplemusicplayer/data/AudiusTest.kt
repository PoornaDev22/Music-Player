package com.example.simplemusicplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiusTest {

    @Test
    fun `reads a track`() {
        val songs = Audius.parse(
            """{"data":[{"id":"abc","title":" Song ","duration":61,"user":{"name":"Artist"},
                "artwork":{"150x150":"https://a/150.jpg","480x480":"https://a/480.jpg"},
                "is_streamable":true,"access":{"stream":true}}]}"""
        )
        assertEquals(
            listOf(
                Song(
                    uri = "https://api.audius.co/v1/tracks/abc/stream?app_name=MusicPlayer",
                    title = "Song", artist = "Artist", durationMs = 61_000,
                    artworkUri = "https://a/480.jpg"
                )
            ),
            songs
        )
        assertTrue(songs.single().isOnline)
    }

    @Test
    fun `leaves out tracks that cannot be played`() {
        val songs = Audius.parse(
            """{"data":[{"id":"paid","access":{"stream":false}},{"id":"gone","is_streamable":false},
                {"title":"no id"},null,{"id":"ok"},{"id":"ok"}]}"""
        )
        assertEquals(1, songs.size)
        assertTrue("/ok/" in songs.single().uri)
    }

    @Test
    fun `copes with an empty answer`() {
        assertEquals(emptyList<Song>(), Audius.parse("{}"))
        assertEquals(emptyList<Song>(), Audius.parse("""{"data":null}"""))
    }
}
