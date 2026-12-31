package com.example.simplemusicplayer.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class Playlist(
    val id: Int,
    val name: String,
    val songs: List<Song> = emptyList()
) {
    val isFavourites: Boolean get() = id == FAVOURITES_ID

    companion object {
        /** Reserved for the built-in favourites list; user playlists start at 1. */
        const val FAVOURITES_ID = 0
    }
}

/**
 * Brings saved entries up to date with the device's [library]: local songs get their current
 * details and deleted ones drop out. Online songs are kept as they are. A null library means
 * it has not been read yet, so nothing can be said about local songs.
 */
fun Playlist.resolveSongs(library: List<Song>?): List<Song> {
    if (library == null) return songs
    val byUri = library.associateBy { it.uri }
    return songs.mapNotNull { if (it.isOnline) it else byUri[it.uri] }
}

/** Converts playlists to and from the JSON kept in shared preferences. */
object PlaylistCodec {
    private val gson = Gson()

    /** [songUris] and [songTitles] are how version 1.0 of the app stored songs. */
    private class Stored(
        val id: Int = 0,
        val name: String? = null,
        val songs: List<Song>? = null,
        val songUris: List<String>? = null,
        val songTitles: List<String>? = null
    )

    fun encode(playlists: List<Playlist>): String =
        gson.toJson(playlists.map { Stored(id = it.id, name = it.name, songs = it.songs) })

    /** Throws if [json] is not valid playlist JSON. */
    fun decode(json: String): List<Playlist> {
        val stored: List<Stored?> =
            gson.fromJson(json, object : TypeToken<List<Stored?>>() {}.type) ?: return emptyList()
        val usedIds = mutableSetOf<Int>()
        // Version 1.0 could give two playlists the same id, which made them edit each other.
        var nextFreeId = (stored.maxOfOrNull { it?.id ?: 0 } ?: 0) + 1
        return stored.filterNotNull().map { entry ->
            val id = if (usedIds.add(entry.id)) entry.id else nextFreeId++.also { usedIds.add(it) }
            val songs = entry.songs ?: entry.songUris.orEmpty().mapIndexed { index, uri ->
                Song(uri = uri, title = entry.songTitles?.getOrNull(index).orEmpty())
            }
            Playlist(id, entry.name.orEmpty(), songs)
        }
    }
}
