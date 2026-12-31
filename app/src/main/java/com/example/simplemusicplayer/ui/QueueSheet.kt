package com.example.simplemusicplayer.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.databinding.ItemSongBinding
import com.example.simplemusicplayer.databinding.SheetQueueBinding
import com.example.simplemusicplayer.playback.QueueEntry
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

/** The queue in playing order. Tap a song to jump to it. */
class QueueSheet : BottomSheetDialogFragment(R.layout.sheet_queue) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = SheetQueueBinding.bind(view)
        val player = requireContext().app.player
        val adapter = QueueAdapter(
            onClick = { player.playQueueItem(it.index) },
            onRemove = { player.removeQueueItem(it.index) }
        )
        binding.queueList.adapter = adapter
        var isFirstList = true
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                player.queue.collect { entries ->
                    adapter.submitList(entries) {
                        if (isFirstList && entries.isNotEmpty()) {
                            isFirstList = false
                            (binding.queueList.layoutManager as LinearLayoutManager)
                                .scrollToPositionWithOffset(entries.indexOfFirst { it.isCurrent }.coerceAtLeast(0), 0)
                        }
                    }
                }
            }
        }
    }

    private class QueueAdapter(
        private val onClick: (QueueEntry) -> Unit,
        private val onRemove: (QueueEntry) -> Unit
    ) : ListAdapter<QueueEntry, SongViewHolder>(Diff) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SongViewHolder {
            val holder = SongViewHolder(
                ItemSongBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
            holder.menuButton.setImageResource(R.drawable.ic_close)
            holder.itemView.setOnClickListener { holder.entry()?.let(onClick) }
            holder.menuButton.setOnClickListener { holder.entry()?.let(onRemove) }
            return holder
        }

        private fun RecyclerView.ViewHolder.entry(): QueueEntry? =
            bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let(::getItem)

        override fun onBindViewHolder(holder: SongViewHolder, position: Int) {
            val entry = getItem(position)
            holder.bind(entry.song, entry.isCurrent)
            val context = holder.itemView.context
            holder.menuButton.contentDescription =
                context.getString(R.string.remove_from_queue, entry.song.displayTitle(context))
        }
    }

    private object Diff : DiffUtil.ItemCallback<QueueEntry>() {
        override fun areItemsTheSame(oldItem: QueueEntry, newItem: QueueEntry) =
            oldItem.song.uri == newItem.song.uri

        override fun areContentsTheSame(oldItem: QueueEntry, newItem: QueueEntry) = oldItem == newItem
    }

    companion object {
        const val TAG = "queue"
    }
}
