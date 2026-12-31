package com.example.simplemusicplayer.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.example.simplemusicplayer.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's playlists, with favourites always first. Use from the main thread. */
class PlaylistRepository(context: Context) {

    // Same file and key as version 1.0, so existing playlists carry over.
    private val prefs = context.getSharedPreferences("music_player_prefs", Context.MODE_PRIVATE)
    private val favouritesName = context.getString(R.string.favourites)

    private val _playlists = MutableStateFlow(load())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    fun get(id: Int): Playlist? = _playlists.value.find { it.id == id }

    fun nameExists(name: String, exceptId: Int? = null): Boolean =
        _playlists.value.any { it.id != exceptId && it.name.equals(name.trim(), ignoreCase = true) }

    fun create(name: String, songs: List<Song> = emptyList()): Playlist {
        val playlist = Playlist(_playlists.value.maxOf { it.id } + 1, name.trim(), songs)
        save(_playlists.value + playlist)
        return playlist
    }

    fun rename(id: Int, name: String) = update(id) { it.copy(name = name.trim()) }

    fun delete(id: Int) {
        if (id != Playlist.FAVOURITES_ID) save(_playlists.value.filterNot { it.id == id })
    }

    /** Returns false if the song was already there. */
    fun addSong(id: Int, song: Song): Boolean {
        val playlist = get(id) ?: return false
        if (playlist.songs.any { it.uri == song.uri }) return false
        update(id) { it.copy(songs = it.songs + song) }
        return true
    }

    fun removeSong(id: Int, uri: String) =
        update(id) { p -> p.copy(songs = p.songs.filterNot { it.uri == uri }) }

    fun isFavourite(uri: String): Boolean =
        get(Playlist.FAVOURITES_ID)?.songs.orEmpty().any { it.uri == uri }

    /** Returns whether the song is a favourite afterwards. */
    fun toggleFavourite(song: Song): Boolean {
        if (isFavourite(song.uri)) removeSong(Playlist.FAVOURITES_ID, song.uri)
        else addSong(Playlist.FAVOURITES_ID, song)
        return isFavourite(song.uri)
    }

    private fun update(id: Int, change: (Playlist) -> Playlist) =
        save(_playlists.value.map { if (it.id == id) change(it) else it })

    private fun save(playlists: List<Playlist>) {
        prefs.edit { putString(KEY, PlaylistCodec.encode(playlists)) }
        _playlists.value = playlists
    }

    private fun load(): List<Playlist> {
        val json = prefs.getString(KEY, null)
        val stored = if (json == null) emptyList() else try {
            PlaylistCodec.decode(json)
        } catch (e: RuntimeException) {
            Log.e("PlaylistRepository", "Saved playlists are unreadable; keeping a copy", e)
            prefs.edit { putString("$KEY.unreadable", json) }
            emptyList()
        }
        val (favourites, others) = stored.partition { it.isFavourites }
        return listOf(
            Playlist(Playlist.FAVOURITES_ID, favouritesName, favourites.firstOrNull()?.songs.orEmpty())
        ) + others
    }

    private companion object {
        const val KEY = "user_playlists"
    }
}
