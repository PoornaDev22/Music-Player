package com.example.simplemusicplayer.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.data.Playlist
import com.example.simplemusicplayer.data.resolveSongs
import com.example.simplemusicplayer.databinding.FragmentPlaylistsBinding
import com.example.simplemusicplayer.databinding.ItemPlaylistBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PlaylistsFragment : Fragment(R.layout.fragment_playlists) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentPlaylistsBinding.bind(view)
        val app = requireContext().app
        val adapter = PlaylistAdapter(
            onClick = { openPlaylist(it.id) },
            onMenu = { requireContext().showPlaylistMenu(it) }
        )
        binding.playlistList.adapter = adapter
        binding.newPlaylistButton.setOnClickListener {
            requireContext().showPlaylistNameDialog(R.string.new_playlist, R.string.create) { name ->
                openPlaylist(app.playlists.create(name).id)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(app.playlists.playlists, app.library.songs) { playlists, library ->
                    playlists.map { it.copy(songs = it.resolveSongs(library)) }
                }.collect(adapter::submitList)
            }
        }
    }

    private fun openPlaylist(id: Int) {
        startActivity(
            Intent(requireContext(), PlaylistActivity::class.java)
                .putExtra(PlaylistActivity.EXTRA_PLAYLIST_ID, id)
        )
    }
}

private class PlaylistAdapter(
    private val onClick: (Playlist) -> Unit,
    private val onMenu: (Playlist) -> Unit
) : ListAdapter<Playlist, PlaylistAdapter.Holder>(Diff) {

    class Holder(val binding: ItemPlaylistBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPlaylistBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val playlist = getItem(position)
        val context = holder.itemView.context
        with(holder.binding) {
            name.text = playlist.name
            songCount.text = context.resources.getQuantityString(
                R.plurals.song_count, playlist.songs.size, playlist.songs.size
            )
            artwork.showPlaylistArtwork(playlist)
            menuButton.contentDescription = context.getString(R.string.more_options, playlist.name)
            menuButton.setOnClickListener { onMenu(playlist) }
            root.setOnClickListener { onClick(playlist) }
            root.setOnLongClickListener { onMenu(playlist); true }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Playlist>() {
        override fun areItemsTheSame(oldItem: Playlist, newItem: Playlist) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Playlist, newItem: Playlist) = oldItem == newItem
    }
}
