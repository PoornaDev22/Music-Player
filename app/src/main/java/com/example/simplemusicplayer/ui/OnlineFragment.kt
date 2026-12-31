package com.example.simplemusicplayer.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.data.Song
import com.example.simplemusicplayer.databinding.FragmentSongListBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/** Songs streamed from the app's own online library or from Audius. */
class OnlineFragment : SongListFragment() {

    private enum class Source { LIBRARY, AUDIUS }

    private val source = MutableStateFlow(Source.LIBRARY)
    private val library = MutableStateFlow<Content>(Content.Loading())
    private val audius = MutableStateFlow<Content>(Content.Loading(canSearch = true))
    private var audiusJob: Job? = null

    override val titleRes = R.string.online

    @OptIn(ExperimentalCoroutinesApi::class)
    override val content: Flow<Content> =
        source.flatMapLatest { if (it == Source.LIBRARY) library else audius }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val hasLibrary = requireContext().app.onlineSongs.isConfigured
        source.value = when {
            !hasLibrary -> Source.AUDIUS
            savedInstanceState != null -> Source.entries[savedInstanceState.getInt(KEY_SOURCE)]
            else -> source.value
        }
        super.onViewCreated(view, savedInstanceState)
        if (hasLibrary && library.value !is Content.Songs) reloadLibrary()

        viewLifecycleOwner.lifecycleScope.launch {
            // Audius is only contacted once it has been chosen. Null means it is not showing.
            combine(source, query) { source, query -> query.trim().takeIf { source == Source.AUDIUS } }
                .distinctUntilChanged()
                .collect { if (it != null) loadAudius(it, typing = it.isNotEmpty()) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SOURCE, source.value.ordinal)
    }

    override fun setUpSources(binding: FragmentSongListBinding) {
        fun showSource() {
            val isAudius = source.value == Source.AUDIUS
            binding.searchField.setHint(if (isAudius) R.string.search_audius else R.string.search_songs)
            binding.infoButton.isVisible = isAudius
        }
        binding.sourceChips.isVisible = requireContext().app.onlineSongs.isConfigured
        binding.sourceChips.check(
            if (source.value == Source.AUDIUS) R.id.audiusChip else R.id.libraryChip
        )
        showSource()
        binding.infoButton.setOnClickListener { showAudiusLinks() }
        binding.sourceChips.setOnCheckedStateChangeListener { _, checked ->
            source.value = if (R.id.audiusChip in checked) Source.AUDIUS else Source.LIBRARY
            showSource()
            binding.songList.scrollToPosition(0)
        }
    }

    /** Audius requires apps to give their users these documents. */
    private fun showAudiusLinks() {
        val links = listOf(
            R.string.audius_privacy to "https://audius.co/documents/PrivacyPolicy.pdf",
            R.string.audius_terms to "https://audius.co/documents/ApiTerms.pdf",
            R.string.audius_license to "https://audius.org/open-music-license.pdf"
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.about_audius)
            .setItems(links.map { getString(it.first) }.toTypedArray()) { _, which ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(links[which].second)))
                } catch (e: ActivityNotFoundException) {
                    requireContext().toast(links[which].second) // No browser: at least show the address.
                }
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    override suspend fun refresh() {
        if (source.value == Source.AUDIUS) loadAudius(query.value.trim(), keepList = true).join()
        else refreshLibrary()
    }

    private fun reloadLibrary() {
        library.value = Content.Loading()
        viewLifecycleOwner.lifecycleScope.launch { refreshLibrary() }
    }

    private suspend fun refreshLibrary() {
        library.value = load(::reloadLibrary, canSearch = false) {
            val songs = requireContext().app.onlineSongs.load()
            if (songs.isNotEmpty()) Content.Songs(songs)
            else Content.Empty(
                Message(
                    R.drawable.ic_cloud, R.string.online_empty_title,
                    getString(R.string.online_empty_message), R.string.try_again, ::reloadLibrary
                )
            )
        }
    }

    /** Shows the results for [search], or what is trending when it is empty. */
    private fun loadAudius(search: String, typing: Boolean = false, keepList: Boolean = false): Job {
        audiusJob?.cancel()
        return viewLifecycleOwner.lifecycleScope.launch {
            if (typing) delay(TYPING_PAUSE_MS) // Wait for a pause rather than search on every letter.
            if (!keepList) audius.value = Content.Loading(canSearch = true)
            audius.value = load({ loadAudius(query.value.trim()) }, canSearch = true) {
                val client = requireContext().app.audius
                showAudius(search, if (search.isEmpty()) client.trending() else client.search(search))
            }
        }.also { audiusJob = it }
    }

    private fun showAudius(search: String, songs: List<Song>): Content = when {
        songs.isEmpty() -> Content.Empty(
            Message(
                R.drawable.ic_search, R.string.no_results_title,
                getString(R.string.no_results_message, search)
            ),
            canSearch = true
        )
        else -> Content.Songs(
            songs, isSearched = true,
            label = if (search.isEmpty()) getString(R.string.audius_trending) else null
        )
    }

    /** Runs [block], turning a failure into a message with a button that calls [retry]. */
    private suspend fun load(
        retry: () -> Unit, canSearch: Boolean, block: suspend () -> Content
    ): Content = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive() // A newer search must not be replaced by this error.
        Log.e("OnlineFragment", "Could not load online songs", e)
        Content.Empty(
            Message(
                R.drawable.ic_cloud, R.string.online_failed_title,
                getString(R.string.online_failed_message), R.string.try_again, retry
            ),
            canSearch
        )
    }

    private companion object {
        const val KEY_SOURCE = "source"
        const val TYPING_PAUSE_MS = 400L
    }
}
