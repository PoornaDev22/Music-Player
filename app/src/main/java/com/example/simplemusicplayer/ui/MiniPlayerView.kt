package com.example.simplemusicplayer.ui

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.databinding.ViewMiniPlayerBinding
import com.example.simplemusicplayer.playback.PlayerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The bar above the navigation. Visible whenever a song is loaded, playing or paused. */
class MiniPlayerView(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

    private val binding = ViewMiniPlayerBinding.inflate(LayoutInflater.from(context), this, true)
    private val player = context.app.player
    private var shownArtwork: Any? = null

    init {
        isVisible = false
        binding.miniRow.setOnClickListener {
            context.startActivity(Intent(context, PlayerActivity::class.java))
        }
        binding.miniPlayPause.setOnClickListener { player.togglePlay() }
        binding.miniNext.setOnClickListener { player.next() }
        binding.miniClose.setOnClickListener { player.close() }
    }

    fun bind(activity: BaseActivity) {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { player.state.collect(::show) }
                launch {
                    while (isActive) {
                        val duration = player.durationMs
                        binding.miniProgress.progress =
                            if (duration > 0) (player.positionMs * 1000 / duration).toInt() else 0
                        delay(500)
                    }
                }
            }
        }
    }

    private fun show(state: PlayerState) {
        val song = state.song
        isVisible = song != null
        if (song == null) return
        binding.miniTitle.text = song.displayTitle(context)
        binding.miniSubtitle.text = song.displayArtist(context)
        binding.miniPlayPause.setImageResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        binding.miniPlayPause.contentDescription =
            context.getString(if (state.isPlaying) R.string.pause else R.string.play)
        val artwork: Any? = song.artworkUri ?: state.embeddedArtwork
        if (artwork != shownArtwork || binding.miniArtwork.drawable == null) {
            shownArtwork = artwork
            binding.miniArtwork.showArtwork(artwork)
        }
    }
}
