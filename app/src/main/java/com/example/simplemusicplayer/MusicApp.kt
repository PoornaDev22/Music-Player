package com.example.simplemusicplayer

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.simplemusicplayer.data.Audius
import com.example.simplemusicplayer.data.MusicLibrary
import com.example.simplemusicplayer.data.OnlineSongs
import com.example.simplemusicplayer.data.PlaylistRepository
import com.example.simplemusicplayer.playback.PlaybackStateStore
import com.example.simplemusicplayer.playback.PlayerConnection
import com.example.simplemusicplayer.playback.SleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the objects shared by every screen and the playback service. */
class MusicApp : Application(), ImageLoaderFactory {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val library by lazy { MusicLibrary(this) }
    val playlists by lazy { PlaylistRepository(this) }
    val onlineSongs by lazy { OnlineSongs(this) }
    val audius by lazy { Audius() }
    val player by lazy { PlayerConnection(this) }
    val playbackState by lazy { PlaybackStateStore(this, scope) }
    val sleepTimer = SleepTimer()

    /** Audius only allows its content, covers included, to be cached while the app is running. */
    override fun newImageLoader() = ImageLoader.Builder(this).diskCache(null).build()
}

val Context.app: MusicApp get() = applicationContext as MusicApp
