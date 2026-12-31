package com.example.simplemusicplayer.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.data.MusicLibrary
import com.example.simplemusicplayer.data.SortOrder
import com.example.simplemusicplayer.data.sortedBy
import com.example.simplemusicplayer.databinding.FragmentSongListBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Music stored on the device. */
class SongsFragment : SongListFragment() {

    private val library by lazy { requireContext().app.library }
    private val hasPermission = MutableStateFlow(true)
    private var askedAt = 0L
    private var askedFromButton = false

    override val titleRes = R.string.songs

    override val content: Flow<Content> by lazy {
        combine(library.songs, library.sortOrder, hasPermission) { songs, order, allowed ->
            when {
                !allowed -> Content.Empty(permissionMessage)
                songs == null -> Content.Loading()
                songs.isEmpty() -> Content.Empty(emptyMessage)
                else -> Content.Songs(songs.sortedBy(order))
            }
        }
    }

    private val permissionMessage by lazy {
        Message(
            R.drawable.ic_music_note, R.string.permission_title,
            getString(R.string.permission_message), R.string.permission_button
        ) { askForPermission(fromButton = true) }
    }

    private val emptyMessage by lazy {
        Message(
            R.drawable.ic_music_note, R.string.no_songs_title,
            getString(R.string.no_songs_message), R.string.scan_again
        ) { lifecycleScope.launch { refresh() } }
    }

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            hasPermission.value = library.hasPermission()
            if (hasPermission.value) {
                lifecycleScope.launch { refresh() }
            } else if (askedFromButton && SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MS) {
                // An instant refusal means Android no longer shows the dialog after repeated
                // denials. Settings is then the only place left to allow access.
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", requireContext().packageName, null)
                    )
                )
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (savedInstanceState == null && !library.hasPermission()) askForPermission(fromButton = false)
    }

    override fun onStart() {
        super.onStart()
        hasPermission.value = library.hasPermission()
    }

    override suspend fun refresh() = library.refresh()

    /** Asks for everything at once: Android drops a second request made while one is showing. */
    private fun askForPermission(fromButton: Boolean) {
        askedFromButton = fromButton
        askedAt = SystemClock.elapsedRealtime()
        val permissions = mutableListOf(MusicLibrary.PERMISSION)
        if (!fromButton && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionRequest.launch(permissions.toTypedArray())
    }

    override fun setUpSort(binding: FragmentSongListBinding) {
        val labels = SortOrder.entries.map {
            getString(
                when (it) {
                    SortOrder.TITLE -> R.string.sort_title
                    SortOrder.ARTIST -> R.string.sort_artist
                    SortOrder.ALBUM -> R.string.sort_album
                    SortOrder.RECENTLY_ADDED -> R.string.sort_recent
                }
            )
        }
        binding.sortButton.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.sort_by)
                .setSingleChoiceItems(labels.toTypedArray(), library.sortOrder.value.ordinal) { dialog, which ->
                    library.setSortOrder(SortOrder.entries[which])
                    dialog.dismiss()
                }
                .show()
        }
    }

    private companion object {
        const val NO_DIALOG_MS = 300
    }
}
