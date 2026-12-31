package com.example.simplemusicplayer.playback

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.simplemusicplayer.data.Song
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerState(
    val song: Song? = null,
    /** Cover embedded in the file or stream; used when the song has no [Song.artworkUri]. */
    val embeddedArtwork: ByteArray? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL
)

data class QueueEntry(val index: Int, val song: Song, val isCurrent: Boolean)

/**
 * The screens' link to [PlaybackService]. Each visible screen calls [acquire] and [release];
 * the service stays bound only while at least one of them is showing.
 */
class PlayerConnection(private val context: Context) {

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    /** Every queued song in the order it will play. */
    val queue: StateFlow<List<QueueEntry>> = _queue.asStateFlow()

    private val _errors = MutableSharedFlow<String>(
        extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private var users = 0
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val waiting = mutableListOf<(MediaController) -> Unit>()

    val positionMs: Long get() = controller?.currentPosition ?: 0
    val durationMs: Long
        get() = controller?.duration?.takeIf { it != C.TIME_UNSET } ?: _state.value.song?.durationMs ?: 0

    fun acquire() {
        if (users++ == 0) connect()
    }

    fun release() {
        if (--users > 0) return
        future?.let(MediaController::releaseFuture)
        future = null
        controller = null
        waiting.clear()
    }

    fun reportError(message: String) {
        _errors.tryEmit(message)
    }

    /** Replaces the queue. [shuffle] and [repeatMode] keep their current setting when null. */
    fun play(songs: List<Song>, index: Int, shuffle: Boolean? = null, repeatMode: Int? = null) =
        withController { c ->
            if (index !in songs.indices) return@withController
            shuffle?.let { c.shuffleModeEnabled = it }
            repeatMode?.let { c.repeatMode = it }
            c.setMediaItems(songs.map { it.toMediaItem() }, index, C.TIME_UNSET)
            c.prepare()
            c.play()
        }

    fun shuffleAll(songs: List<Song>) {
        if (songs.isNotEmpty()) play(songs, songs.indices.random(), shuffle = true)
    }

    fun playNext(song: Song) = withController { c ->
        if (c.mediaItemCount == 0) play(listOf(song), 0)
        else c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
    }

    fun addToQueue(song: Song) = withController { c ->
        if (c.mediaItemCount == 0) play(listOf(song), 0)
        // Right after whichever song plays last, which is not the end of the list when shuffling.
        else c.addMediaItem(
            c.currentTimeline.getLastWindowIndex(c.shuffleModeEnabled) + 1, song.toMediaItem()
        )
    }

    fun togglePlay() = withController { Util.handlePlayPauseButtonAction(it) }
    fun next() = withController { it.seekToNext() }
    fun previous() = withController { it.seekToPrevious() }
    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }
    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withController { it.repeatMode = PlaybackService.nextRepeatMode(it.repeatMode) }

    fun playQueueItem(index: Int) = withController { c ->
        if (index >= c.mediaItemCount) return@withController
        c.seekToDefaultPosition(index)
        c.prepare()
        c.play()
    }

    fun removeQueueItem(index: Int) = withController { c ->
        if (index < c.mediaItemCount) c.removeMediaItem(index)
    }

    /** Stops playback and empties the queue, which also hides the mini player. */
    fun close() = withController { c ->
        c.stop()
        c.clearMediaItems()
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null && c.isConnected) action(c)
        else if (users > 0) {
            waiting += action
            if (c != null) connect() // The service went away; start it again.
        }
    }

    private fun connect() {
        future?.let(MediaController::releaseFuture)
        controller = null
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val pending = MediaController.Builder(context, token).buildAsync()
        future = pending
        pending.addListener({
            if (future !== pending || pending.isCancelled) return@addListener
            val connected = try {
                pending.get()
            } catch (e: Exception) {
                Log.e("PlayerConnection", "Could not connect to the playback service", e)
                return@addListener
            }
            controller = connected
            connected.addListener(listener)
            publishState(connected)
            publishQueue(connected)
            waiting.toList().also { waiting.clear() }.forEach { it(connected) }
        }, ContextCompat.getMainExecutor(context))
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publishState(player)
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED
                )
            ) publishQueue(player)
        }
    }

    private fun publishState(player: Player) {
        val showPause = !Util.shouldShowPlayButton(player)
        // Online songs are listed without an artist; the file's own tags often have one.
        val song = player.currentMediaItem?.toSong()?.let { song ->
            song.copy(artist = song.artist ?: player.mediaMetadata.artist?.toString()?.takeIf(String::isNotBlank))
        }
        _state.value = PlayerState(
            song = song,
            embeddedArtwork = player.mediaMetadata.artworkData,
            isPlaying = showPause,
            isBuffering = showPause && player.playbackState == Player.STATE_BUFFERING,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
    }

    private fun publishQueue(player: Player) {
        val timeline = player.currentTimeline
        val shuffle = player.shuffleModeEnabled
        val entries = ArrayList<QueueEntry>(timeline.windowCount)
        val window = Timeline.Window()
        var index = timeline.getFirstWindowIndex(shuffle)
        while (index != C.INDEX_UNSET && entries.size < timeline.windowCount) {
            val song = timeline.getWindow(index, window).mediaItem.toSong()
            entries += QueueEntry(index, song, index == player.currentMediaItemIndex)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
        }
        _queue.value = entries
    }
}
