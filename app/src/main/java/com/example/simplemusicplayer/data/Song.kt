package com.example.simplemusicplayer.data

/**
 * A playable track. [uri] identifies it: a MediaStore content URI for music on the
 * device, or an http(s) URL for online songs.
 *
 * Every property has a default so Gson can read entries saved without the newer fields.
 */
data class Song(
    val uri: String = "",
    val title: String = "",
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long = 0,
    val artworkUri: String? = null,
    val dateAdded: Long = 0
) {
    val isOnline: Boolean get() = isOnlineUri(uri)
}

fun isOnlineUri(uri: String): Boolean =
    uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)

enum class SortOrder { TITLE, ARTIST, ALBUM, RECENTLY_ADDED }

fun List<Song>.sortedBy(order: SortOrder): List<Song> {
    val byTitle = compareBy(String.CASE_INSENSITIVE_ORDER, Song::title)
    // Songs with no artist or album go last rather than first.
    fun by(key: (Song) -> String?) =
        compareBy<Song> { key(it) == null }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { key(it).orEmpty() }
            .then(byTitle)
    return when (order) {
        SortOrder.TITLE -> sortedWith(byTitle)
        SortOrder.ARTIST -> sortedWith(by(Song::artist))
        SortOrder.ALBUM -> sortedWith(by(Song::album))
        SortOrder.RECENTLY_ADDED -> sortedWith(compareByDescending(Song::dateAdded).then(byTitle))
    }
}

/** Keeps songs whose title, artist or album contains every word of [query]. */
fun List<Song>.matching(query: String): List<Song> {
    val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return this
    return filter { song ->
        words.all { word ->
            song.title.contains(word, ignoreCase = true) ||
                song.artist.orEmpty().contains(word, ignoreCase = true) ||
                song.album.orEmpty().contains(word, ignoreCase = true)
        }
    }
}
