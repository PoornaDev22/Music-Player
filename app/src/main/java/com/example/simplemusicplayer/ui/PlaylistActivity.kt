package com.example.simplemusicplayer.ui

import android.os.Bundle
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.data.Playlist
import com.example.simplemusicplayer.data.Song
import com.example.simplemusicplayer.data.resolveSongs
import com.example.simplemusicplayer.databinding.ActivityPlaylistBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The songs in one playlist. */
class PlaylistActivity : BaseActivity() {

    private lateinit var binding: ActivityPlaylistBinding
    private var songs = emptyList<Song>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlaylistBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars(bottom = true)
        binding.miniPlayer.bind(this)

        val id = intent.getIntExtra(EXTRA_PLAYLIST_ID, -1)
        val adapter = SongAdapter(
            onClick = { song -> app.player.play(songs, songs.indexOfFirst { it.uri == song.uri }) },
            onMenu = { song -> showSongMenu(song, playlistId = id) }
        )
        binding.songList.adapter = adapter
        binding.playButton.setOnClickListener { app.player.play(songs, 0, shuffle = false) }
        binding.shuffleButton.setOnClickListener { app.player.shuffleAll(songs) }
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            val playlist = app.playlists.get(id) ?: return@setOnMenuItemClickListener false
            when (item.itemId) {
                R.id.action_rename -> showRenameDialog(playlist)
                R.id.action_delete -> showDeleteDialog(playlist)
            }
            true
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(app.playlists.playlists, app.library.songs) { playlists, library ->
                        playlists.find { it.id == id }?.let { it.copy(songs = it.resolveSongs(library)) }
                    }.collect { playlist ->
                        // Gone once deleted, from here or from the list.
                        if (playlist == null) finish() else show(playlist, adapter)
                    }
                }
                launch {
                    app.player.state.map { it.song?.uri }.distinctUntilChanged().collect {
                        adapter.currentUri = it
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { app.library.refresh() }
    }

    private fun show(playlist: Playlist, adapter: SongAdapter) {
        songs = playlist.songs
        title = playlist.name
        binding.name.text = playlist.name
        val count = resources.getQuantityString(R.plurals.song_count, songs.size, songs.size)
        // Online songs have no known length, so a total would be wrong for a list with any.
        val total = if (songs.all { it.durationMs > 0 }) songs.sumOf { it.durationMs } else 0
        binding.details.text =
            if (total > 0) getString(R.string.subtitle_pair, count, formatDuration(total)) else count
        binding.artwork.showPlaylistArtwork(playlist)
        binding.actions.isVisible = songs.isNotEmpty()
        binding.toolbar.menu.setGroupVisible(0, !playlist.isFavourites)
        binding.message.show(
            if (songs.isNotEmpty()) null
            else Message(
                if (playlist.isFavourites) R.drawable.ic_favorite_border else R.drawable.ic_queue_music,
                R.string.empty_playlist_title,
                getString(
                    if (playlist.isFavourites) R.string.empty_favourites_message
                    else R.string.empty_playlist_message
                )
            )
        )
        adapter.submitList(songs)
    }

    companion object {
        const val EXTRA_PLAYLIST_ID = "playlist_id"
    }
}
