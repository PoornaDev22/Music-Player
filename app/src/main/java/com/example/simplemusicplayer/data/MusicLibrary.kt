package com.example.simplemusicplayer.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** The music stored on this device. */
class MusicLibrary(private val context: Context) {

    private val prefs = context.getSharedPreferences("library_prefs", Context.MODE_PRIVATE)

    /** null until the first successful scan. */
    private val _songs = MutableStateFlow<List<Song>?>(null)
    val songs: StateFlow<List<Song>?> = _songs.asStateFlow()

    private val _sortOrder = MutableStateFlow(
        SortOrder.entries.firstOrNull { it.name == prefs.getString(KEY_SORT, null) } ?: SortOrder.TITLE
    )
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    fun setSortOrder(order: SortOrder) {
        prefs.edit { putString(KEY_SORT, order.name) }
        _sortOrder.value = order
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh() {
        if (!hasPermission()) {
            _songs.value = null
            return
        }
        val result = withContext(Dispatchers.IO) { runCatching { queryDevice() } }
        result.onSuccess { _songs.value = it }
            .onFailure {
                Log.e(TAG, "Could not read the device's music", it)
                if (_songs.value == null) _songs.value = emptyList()
            }
    }

    private fun queryDevice(): List<Song> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED
        )
        // IS_MUSIC leaves out ringtones, alarms and notification sounds.
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val songs = mutableListOf<Song>()
        context.contentResolver.query(collection, projection, selection, null, null)?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAdded = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            while (c.moveToNext()) {
                songs += Song(
                    uri = ContentUris.withAppendedId(collection, c.getLong(id)).toString(),
                    title = c.getString(title).orEmpty(),
                    artist = c.getString(artist).knownOrNull(),
                    album = c.getString(album).knownOrNull(),
                    durationMs = c.getLong(duration),
                    artworkUri = ContentUris.withAppendedId(ALBUM_ART, c.getLong(albumId)).toString(),
                    dateAdded = c.getLong(dateAdded)
                )
            }
        }
        return songs
    }

    private fun String?.knownOrNull(): String? =
        takeUnless { it.isNullOrBlank() || it == MediaStore.UNKNOWN_STRING }

    companion object {
        private const val TAG = "MusicLibrary"
        private const val KEY_SORT = "sort_order"
        private val ALBUM_ART = Uri.parse("content://media/external/audio/albumart")

        val PERMISSION: String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}
