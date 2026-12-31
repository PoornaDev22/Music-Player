package com.example.simplemusicplayer.ui

import android.content.res.ColorStateList
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.widget.SeekBar
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil.load
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.databinding.ActivityPlayerBinding
import com.example.simplemusicplayer.playback.PlayerState
import com.example.simplemusicplayer.playback.SleepTimer
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Full screen player. */
class PlayerActivity : BaseActivity() {

    private lateinit var binding: ActivityPlayerBinding
    private val player by lazy { app.player }
    private var isSeeking = false
    private var shownArtwork: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars(bottom = true)
        binding.artwork.setImageResource(R.drawable.artwork_placeholder)
        binding.title.isSelected = true // Lets long titles scroll.
        setUpControls()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(player.state, app.playlists.playlists) { state, _ -> state }.collect(::show)
                }
                launch {
                    while (isActive) {
                        showProgress()
                        showSleepTimer()
                        delay(500)
                    }
                }
            }
        }
    }

    private fun setUpControls() {
        binding.backButton.setOnClickListener { finish() }
        binding.playPauseButton.setOnClickListener { player.togglePlay() }
        binding.nextButton.setOnClickListener { player.next() }
        binding.previousButton.setOnClickListener { player.previous() }
        binding.shuffleButton.setOnClickListener { player.toggleShuffle() }
        binding.repeatButton.setOnClickListener { player.cycleRepeat() }
        binding.favouriteButton.setOnClickListener {
            player.state.value.song?.let(app.playlists::toggleFavourite)
        }
        binding.queueButton.setOnClickListener {
            if (supportFragmentManager.findFragmentByTag(QueueSheet.TAG) == null) {
                QueueSheet().show(supportFragmentManager, QueueSheet.TAG)
            }
        }
        binding.sleepButton.setOnClickListener { chooseSleepTimer() }
        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) binding.elapsed.text = formatDuration(progress.toLong())
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                isSeeking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                isSeeking = false
                player.seekTo(seekBar.progress.toLong())
            }
        })
    }

    private fun show(state: PlayerState) {
        val song = state.song
        val title = song?.displayTitle(this) ?: getString(R.string.nothing_playing)
        binding.title.setTextIfChanged(title)
        binding.artist.text = song?.displayArtist(this)

        binding.playPauseButton.setImageResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        binding.playPauseButton.contentDescription =
            getString(if (state.isPlaying) R.string.pause else R.string.play)

        binding.shuffleButton.isActivated = state.shuffle
        binding.shuffleButton.contentDescription =
            getString(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off)

        binding.repeatButton.isActivated = state.repeatMode != Player.REPEAT_MODE_OFF
        binding.repeatButton.setImageResource(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat
        )
        binding.repeatButton.contentDescription = getString(
            when (state.repeatMode) {
                Player.REPEAT_MODE_ONE -> R.string.repeat_one
                Player.REPEAT_MODE_ALL -> R.string.repeat_all
                else -> R.string.repeat_off
            }
        )

        val isFavourite = song != null && app.playlists.isFavourite(song.uri)
        binding.favouriteButton.isEnabled = song != null
        binding.favouriteButton.isActivated = isFavourite
        binding.favouriteButton.setImageResource(
            if (isFavourite) R.drawable.ic_favorite else R.drawable.ic_favorite_border
        )
        binding.favouriteButton.contentDescription = getString(
            if (isFavourite) R.string.remove_from_favourites else R.string.add_to_favourites
        )
        showArtwork(song?.artworkUri ?: state.embeddedArtwork)
        showProgress()
    }

    private fun showArtwork(artwork: Any?) {
        if (artwork == shownArtwork) return
        shownArtwork = artwork
        binding.artwork.load(artwork) {
            allowHardware(false) // Palette has to read the pixels.
            crossfade(true)
            error(R.drawable.artwork_placeholder)
            fallback(R.drawable.artwork_placeholder)
            listener(
                onSuccess = { _, result -> tintBackground(result.drawable) },
                onError = { _, _ -> binding.root.background = null }
            )
        }
    }

    /** Washes the top of the screen in the cover's main colour, faint enough to keep text readable. */
    private fun tintBackground(cover: Drawable) {
        val bitmap = (cover as? BitmapDrawable)?.bitmap ?: return
        Palette.from(bitmap).generate { palette ->
            val color = palette?.dominantSwatch?.rgb ?: return@generate
            val surface = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorSurface)
            binding.root.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(ColorUtils.blendARGB(surface, color, 0.35f), surface, surface)
            )
        }
    }

    private fun showProgress() {
        val duration = player.durationMs
        binding.seekBar.isEnabled = duration > 0
        binding.duration.setTextIfChanged(formatDuration(duration))
        if (isSeeking) return
        binding.seekBar.max = duration.toInt().coerceAtLeast(1)
        binding.seekBar.progress = player.positionMs.toInt()
        binding.elapsed.setTextIfChanged(formatDuration(player.positionMs))
    }

    private fun showSleepTimer() {
        val state = app.sleepTimer.state.value
        val label = when (state) {
            SleepTimer.State.Off -> getString(R.string.sleep_timer)
            SleepTimer.State.EndOfTrack -> getString(R.string.sleep_timer_end_of_track_running)
            is SleepTimer.State.At -> getString(R.string.sleep_timer_running, formatDuration(state.remainingMs))
        }
        if (binding.sleepButton.text.toString() == label) return
        binding.sleepButton.text = label
        val color = MaterialColors.getColor(
            binding.root,
            if (state is SleepTimer.State.Off) com.google.android.material.R.attr.colorOnSurfaceVariant
            else com.google.android.material.R.attr.colorPrimary
        )
        binding.sleepButton.setTextColor(color)
        binding.sleepButton.iconTint = ColorStateList.valueOf(color)
    }

    private fun chooseSleepTimer() {
        val minutes = listOf(15, 30, 45, 60)
        val labels = minutes.map { resources.getQuantityString(R.plurals.minutes, it, it) } +
            getString(R.string.sleep_end_of_track)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sleep_timer)
            .setItems(labels.toTypedArray()) { _, which ->
                val chosen = minutes.getOrNull(which)
                if (chosen != null) {
                    app.sleepTimer.startMinutes(chosen)
                    toast(resources.getQuantityString(R.plurals.sleep_timer_set, chosen, chosen))
                } else {
                    app.sleepTimer.stopAtEndOfTrack()
                    toast(getString(R.string.sleep_timer_set_end))
                }
                showSleepTimer()
            }
            .setNegativeButton(R.string.cancel, null)
        if (app.sleepTimer.state.value !is SleepTimer.State.Off) {
            dialog.setPositiveButton(R.string.turn_off) { _, _ ->
                app.sleepTimer.cancel()
                toast(getString(R.string.sleep_timer_off))
                showSleepTimer()
            }
        }
        dialog.show()
    }
}
