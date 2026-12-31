package com.example.simplemusicplayer.ui

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.data.Song
import com.example.simplemusicplayer.data.matching
import com.example.simplemusicplayer.databinding.FragmentSongListBinding
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** A searchable list of songs with a shuffle button. Subclasses say where the songs come from. */
abstract class SongListFragment : Fragment(R.layout.fragment_song_list) {

    protected sealed interface Content {
        /** Whether the search field is on screen. */
        val canSearch: Boolean

        class Loading(override val canSearch: Boolean = false) : Content

        /** Set [isSearched] when [songs] already are the results for the text in the search field. */
        class Songs(
            val songs: List<Song>, val isSearched: Boolean = false, val label: String? = null
        ) : Content {
            override val canSearch get() = true
        }

        class Empty(val message: Message, override val canSearch: Boolean = false) : Content
    }

    private class Screen(val content: Content, val query: String, val shown: List<Song>)

    @get:StringRes
    protected abstract val titleRes: Int
    protected abstract val content: Flow<Content>
    protected abstract suspend fun refresh()

    protected val query = MutableStateFlow("")
    private var allSongs = emptyList<Song>()
    private var shownSongs = emptyList<Song>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentSongListBinding.bind(view)
        val player = requireContext().app.player
        val adapter = SongAdapter(
            // Queue the whole list even from a search, so the music goes on after this song.
            onClick = { song ->
                binding.closeKeyboard()
                player.play(allSongs, allSongs.indexOfFirst { it.uri == song.uri })
            },
            onMenu = { song -> (requireActivity() as AppCompatActivity).showSongMenu(song) }
        )

        binding.screenTitle.setText(titleRes)
        binding.screenTitle.isVisible = resources.getBoolean(R.bool.show_screen_title)
        binding.songList.adapter = adapter
        binding.songList.setHasFixedSize(true)
        binding.songList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) binding.closeKeyboard()
            }
        })
        binding.searchField.doAfterTextChanged { query.value = it?.toString().orEmpty() }
        binding.searchField.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_SEARCH).also { if (it) binding.closeKeyboard() }
        }
        binding.shuffleButton.setOnClickListener { player.shuffleAll(shownSongs) }
        setUpSort(binding)
        setUpSources(binding)
        binding.refreshLayout.setColorSchemeColors(
            MaterialColors.getColor(view, com.google.android.material.R.attr.colorPrimary)
        )
        binding.refreshLayout.setProgressBackgroundColorSchemeColor(
            MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceContainerHigh)
        )
        binding.refreshLayout.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                refresh()
                binding.refreshLayout.isRefreshing = false
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(content, query) { content, query ->
                        val shown = when {
                            content !is Content.Songs -> emptyList()
                            content.isSearched -> content.songs
                            else -> content.songs.matching(query)
                        }
                        Screen(content, query.trim(), shown)
                    }.flowOn(Dispatchers.Default).collect { render(binding, adapter, it) }
                }
                launch {
                    player.state.map { it.song?.uri }.distinctUntilChanged().collect {
                        adapter.currentUri = it
                    }
                }
            }
        }
    }

    /** Hidden unless a subclass offers sorting. */
    protected open fun setUpSort(binding: FragmentSongListBinding) {
        binding.sortButton.isVisible = false
    }

    /** Does nothing unless a subclass has more than one source of songs. */
    protected open fun setUpSources(binding: FragmentSongListBinding) = Unit

    private fun render(binding: FragmentSongListBinding, adapter: SongAdapter, screen: Screen) {
        val hasSongs = screen.content is Content.Songs
        allSongs = (screen.content as? Content.Songs)?.songs.orEmpty()
        shownSongs = screen.shown
        binding.loading.isVisible = screen.content is Content.Loading
        binding.searchLayout.isVisible = screen.content.canSearch
        binding.actionRow.isVisible = hasSongs
        binding.refreshLayout.isEnabled = hasSongs
        binding.shuffleButton.isEnabled = shownSongs.isNotEmpty()
        binding.songCount.text = (screen.content as? Content.Songs)?.label
            ?: resources.getQuantityString(R.plurals.song_count, shownSongs.size, shownSongs.size)
        binding.message.show(
            when {
                screen.content is Content.Empty -> screen.content.message
                hasSongs && shownSongs.isEmpty() -> Message(
                    R.drawable.ic_search, R.string.no_results_title,
                    getString(R.string.no_results_message, screen.query)
                )
                else -> null
            }
        )
        adapter.submitList(shownSongs)
    }

    private fun FragmentSongListBinding.closeKeyboard() {
        searchField.clearFocus()
        ViewCompat.getWindowInsetsController(searchField)?.hide(WindowInsetsCompat.Type.ime())
    }
}
