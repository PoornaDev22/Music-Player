package com.example.simplemusicplayer.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.data.Song
import com.example.simplemusicplayer.databinding.ItemSongBinding
import com.google.android.material.color.MaterialColors

class SongViewHolder(private val binding: ItemSongBinding) : RecyclerView.ViewHolder(binding.root) {

    val menuButton get() = binding.menuButton

    fun bind(song: Song, isCurrent: Boolean) {
        val context = itemView.context
        binding.title.text = song.displayTitle(context)
        binding.subtitle.text = song.subtitle(context)
        binding.duration.isVisible = song.durationMs > 0
        binding.duration.text = formatDuration(song.durationMs)
        binding.menuButton.contentDescription =
            context.getString(R.string.more_options, song.displayTitle(context))
        binding.artwork.showArtwork(song.artworkUri)
        showCurrent(isCurrent)
    }

    fun showCurrent(isCurrent: Boolean) {
        itemView.isSelected = isCurrent
        binding.playingMark.isVisible = isCurrent
        binding.title.setTextColor(
            MaterialColors.getColor(
                itemView,
                if (isCurrent) com.google.android.material.R.attr.colorPrimary
                else com.google.android.material.R.attr.colorOnSurface
            )
        )
    }
}

class SongAdapter(
    private val onClick: (Song) -> Unit,
    private val onMenu: (Song) -> Unit
) : ListAdapter<Song, SongViewHolder>(Diff) {

    /** URI of the song in the player; its row is highlighted. */
    var currentUri: String? = null
        set(value) {
            if (field == value) return
            val old = field
            field = value
            currentList.forEachIndexed { position, song ->
                if (song.uri == old || song.uri == value) notifyItemChanged(position, CURRENT_CHANGED)
            }
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SongViewHolder {
        val holder = SongViewHolder(
            ItemSongBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
        // Look the song up on click: positions shift as the list changes.
        holder.itemView.setOnClickListener { holder.song()?.let(onClick) }
        holder.itemView.setOnLongClickListener { holder.song()?.let(onMenu) != null }
        holder.menuButton.setOnClickListener { holder.song()?.let(onMenu) }
        return holder
    }

    private fun RecyclerView.ViewHolder.song(): Song? =
        bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let(::getItem)

    override fun onBindViewHolder(holder: SongViewHolder, position: Int) =
        getItem(position).let { holder.bind(it, it.uri == currentUri) }

    override fun onBindViewHolder(holder: SongViewHolder, position: Int, payloads: List<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == CURRENT_CHANGED }) {
            holder.showCurrent(getItem(position).uri == currentUri)
        } else {
            onBindViewHolder(holder, position)
        }
    }

    private companion object {
        const val CURRENT_CHANGED = "current"

        val Diff = object : DiffUtil.ItemCallback<Song>() {
            override fun areItemsTheSame(oldItem: Song, newItem: Song) = oldItem.uri == newItem.uri
            override fun areContentsTheSame(oldItem: Song, newItem: Song) = oldItem == newItem
        }
    }
}
