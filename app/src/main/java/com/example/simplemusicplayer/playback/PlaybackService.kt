package com.example.simplemusicplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.app.TaskStackBuilder
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.example.simplemusicplayer.MainActivity
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.ui.PlayerActivity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Owns the player. Media3 supplies the notification, lock screen and headset controls;
 * ExoPlayer handles audio focus and pausing when headphones are unplugged.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private val scope = MainScope()

    /** Set when a new queue arrives, so its shuffle order can start with the chosen song. */
    private var isNewQueue = false
    private var failuresInARow = 0

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.setShuffleOrder(QueueShuffleOrder(emptyList()))
        restoreLastSession()
        player.addListener(PlayerListener())

        val openPlayer = TaskStackBuilder.create(this)
            .addNextIntent(Intent(this, MainActivity::class.java))
            .addNextIntent(Intent(this, PlayerActivity::class.java))
            .getPendingIntent(0, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .setSessionActivity(checkNotNull(openPlayer))
            .setCustomLayout(notificationButtons())
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_music_note) }
        )
        scope.launch { app.sleepTimer.state.collectLatest(::runSleepTimer) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        savePosition()
        // Keep playing when the app is swiped away, but don't linger while paused.
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        savePosition()
        scope.cancel()
        session?.release()
        session = null
        player.release()
        super.onDestroy()
    }

    private fun restoreLastSession() {
        player.shuffleModeEnabled = app.playbackState.shuffle
        player.repeatMode = app.playbackState.repeatMode
        // Left unprepared: nothing is read or downloaded until the user presses play.
        app.playbackState.load()?.let { saved ->
            player.setMediaItems(saved.songs.map { it.toMediaItem().playable() }, saved.index, saved.positionMs)
            shuffleFromCurrent()
        }
    }

    private fun savePosition() {
        if (player.mediaItemCount > 0) {
            app.playbackState.savePosition(player.currentMediaItemIndex, player.currentPosition)
        }
    }

    private fun shuffleFromCurrent() {
        if (player.mediaItemCount == 0) return
        player.setShuffleOrder(
            QueueShuffleOrder.startingWith(player.currentMediaItemIndex, player.mediaItemCount)
        )
    }

    private suspend fun runSleepTimer(state: SleepTimer.State) {
        player.pauseAtEndOfMediaItems = state is SleepTimer.State.EndOfTrack
        if (state !is SleepTimer.State.At) return
        delay((state.remainingMs - FADE_MS).coerceAtLeast(0))
        try {
            for (step in FADE_STEPS downTo 1) {
                player.volume = step / FADE_STEPS.toFloat()
                delay(FADE_MS / FADE_STEPS)
            }
            player.pause()
        } finally {
            player.volume = 1f
        }
        app.sleepTimer.cancel()
    }

    private fun notificationButtons(): List<CommandButton> {
        val shuffleOn = player.shuffleModeEnabled
        val repeatIcon = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        return listOf(
            CommandButton.Builder(
                if (shuffleOn) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
            )
                .setDisplayName(getString(R.string.shuffle))
                .setSessionCommand(TOGGLE_SHUFFLE)
                .build(),
            CommandButton.Builder(repeatIcon)
                .setDisplayName(getString(R.string.repeat))
                .setSessionCommand(CYCLE_REPEAT)
                .build()
        )
    }

    private inner class PlayerListener : Player.Listener {

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
            if (isNewQueue) {
                isNewQueue = false
                shuffleFromCurrent()
            }
            app.playbackState.saveQueue(List(player.mediaItemCount) { player.getMediaItemAt(it).toSong() })
            savePosition()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = savePosition()

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) failuresInARow = 0 else savePosition()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) app.sleepTimer.cancel()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            app.playbackState.shuffle = shuffleModeEnabled
            if (shuffleModeEnabled) shuffleFromCurrent()
            session?.setCustomLayout(notificationButtons())
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            app.playbackState.repeatMode = repeatMode
            session?.setCustomLayout(notificationButtons())
        }

        override fun onPlayerError(error: PlaybackException) {
            val title = player.currentMediaItem?.mediaMetadata?.title
            Log.e(TAG, "Could not play $title", error)
            val offline = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            app.player.reportError(
                if (offline) getString(R.string.error_no_connection)
                else getString(R.string.error_cannot_play, title)
            )
            // Skip a broken song, but stop once it looks like nothing will play. When offline,
            // stay on the song so pressing play tries it again.
            failuresInARow++
            val limit = minOf(player.mediaItemCount, MAX_FAILURES)
            if (!offline && failuresInARow < limit && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            } else {
                failuresInARow = 0
                player.pause()
            }
        }
    }

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(TOGGLE_SHUFFLE)
                .add(CYCLE_REPEAT)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setCustomLayout(ImmutableList.copyOf(notificationButtons()))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand) {
                TOGGLE_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CYCLE_REPEAT -> player.repeatMode = nextRepeatMode(player.repeatMode)
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            // Other apps may press play and pause, but not choose what gets opened.
            if (controller.packageName != packageName) {
                return Futures.immediateFailedFuture(UnsupportedOperationException())
            }
            return Futures.immediateFuture(mediaItems.map { it.playable() }.toMutableList())
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (controller.packageName == packageName && mediaItems.isNotEmpty()) isNewQueue = true
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val MAX_FAILURES = 5
        private const val FADE_MS = 5_000L
        private const val FADE_STEPS = 25
        private val TOGGLE_SHUFFLE = SessionCommand("toggle_shuffle", Bundle.EMPTY)
        private val CYCLE_REPEAT = SessionCommand("cycle_repeat", Bundle.EMPTY)

        fun nextRepeatMode(mode: Int): Int = when (mode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
    }
}
