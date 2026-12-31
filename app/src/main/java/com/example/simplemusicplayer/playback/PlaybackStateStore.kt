package com.example.simplemusicplayer.playback

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.media3.common.Player
import com.example.simplemusicplayer.data.Song
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Remembers the queue and position so the app can pick up where it left off. */
class PlaybackStateStore(context: Context, private val scope: CoroutineScope) {

    class Saved(val songs: List<Song>, val index: Int, val positionMs: Long)

    private val prefs = context.getSharedPreferences("playback_state", Context.MODE_PRIVATE)
    private val gson = Gson()
    private var saveJob: Job? = null

    var shuffle: Boolean
        get() = prefs.getBoolean("shuffle", false)
        set(value) = prefs.edit { putBoolean("shuffle", value) }

    var repeatMode: Int
        get() = prefs.getInt("repeat", Player.REPEAT_MODE_ALL)
        set(value) = prefs.edit { putInt("repeat", value) }

    fun saveQueue(songs: List<Song>) {
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.Default) {
            val json = gson.toJson(songs)
            ensureActive()
            prefs.edit { putString("queue", json) }
        }
    }

    fun savePosition(index: Int, positionMs: Long) = prefs.edit {
        putInt("index", index)
        putLong("position", positionMs)
    }

    fun load(): Saved? {
        val json = prefs.getString("queue", null) ?: return null
        val songs: List<Song> = try {
            gson.fromJson(json, object : TypeToken<List<Song>>() {}.type) ?: emptyList()
        } catch (e: RuntimeException) {
            Log.w("PlaybackStateStore", "Ignoring an unreadable saved queue", e)
            emptyList()
        }
        if (songs.isEmpty()) return null
        val index = prefs.getInt("index", 0)
        return if (index in songs.indices) Saved(songs, index, prefs.getLong("position", 0))
        else Saved(songs, 0, 0)
    }
}
