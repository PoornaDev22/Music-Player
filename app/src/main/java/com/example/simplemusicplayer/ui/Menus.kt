package com.example.simplemusicplayer.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.media3.common.Player
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.app
import com.example.simplemusicplayer.data.Playlist
import com.example.simplemusicplayer.data.Song
import com.example.simplemusicplayer.databinding.DialogPlaylistNameBinding
import com.example.simplemusicplayer.databinding.ItemMenuBinding
import com.example.simplemusicplayer.databinding.SheetMenuBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder

private class MenuAction(@DrawableRes val icon: Int, @StringRes val label: Int, val run: () -> Unit)

private fun Context.showMenuSheet(
    title: String,
    subtitle: String,
    actions: List<MenuAction>,
    showArtwork: (ImageView) -> Unit
) {
    val dialog = BottomSheetDialog(this)
    val inflater = LayoutInflater.from(dialog.context)
    val binding = SheetMenuBinding.inflate(inflater)
    binding.title.text = title
    binding.subtitle.text = subtitle
    showArtwork(binding.artwork)
    for (action in actions) {
        val row = ItemMenuBinding.inflate(inflater, binding.items, true).root
        row.setText(action.label)
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(action.icon, 0, 0, 0)
        row.setOnClickListener {
            dialog.dismiss()
            action.run()
        }
    }
    dialog.setContentView(binding.root)
    dialog.behavior.skipCollapsed = true
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    dialog.show()
}

/** [playlistId] is the playlist the song was opened from, if any. */
fun AppCompatActivity.showSongMenu(song: Song, playlistId: Int? = null) {
    val playlists = app.playlists
    val isFavourite = playlists.isFavourite(song.uri)
    val actions = buildList {
        add(MenuAction(R.drawable.ic_play_next, R.string.play_next) {
            app.player.playNext(song)
            toast(getString(R.string.will_play_next))
        })
        add(MenuAction(R.drawable.ic_queue_music, R.string.add_to_queue) {
            app.player.addToQueue(song)
            toast(getString(R.string.added_to_queue))
        })
        add(MenuAction(R.drawable.ic_playlist_add, R.string.add_to_playlist) { showAddToPlaylist(song) })
        add(
            MenuAction(
                if (isFavourite) R.drawable.ic_favorite else R.drawable.ic_favorite_border,
                if (isFavourite) R.string.remove_from_favourites else R.string.add_to_favourites
            ) { playlists.toggleFavourite(song) }
        )
        add(MenuAction(R.drawable.ic_repeat_one, R.string.play_on_repeat) {
            app.player.play(listOf(song), 0, repeatMode = Player.REPEAT_MODE_ONE)
        })
        // Favourites already have their own entry above.
        val playlist = playlistId?.let(playlists::get)
        if (playlist != null && !playlist.isFavourites) {
            add(MenuAction(R.drawable.ic_remove, R.string.remove_from_playlist) {
                playlists.removeSong(playlist.id, song.uri)
                toast(getString(R.string.removed_from, playlist.name))
            })
        }
    }
    showMenuSheet(song.displayTitle(this), song.subtitle(this), actions) {
        it.showArtwork(song.artworkUri)
    }
}

private fun Context.showAddToPlaylist(song: Song) {
    val playlists = app.playlists.playlists.value.filterNot { it.isFavourites }
    fun createWithSong() = showPlaylistNameDialog(R.string.new_playlist, R.string.create) { name ->
        app.playlists.create(name, listOf(song))
        toast(getString(R.string.added_to, name))
    }
    if (playlists.isEmpty()) return createWithSong()
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.add_to_playlist)
        .setItems(playlists.map { it.name }.toTypedArray()) { _, which ->
            val playlist = playlists[which]
            val added = app.playlists.addSong(playlist.id, song)
            toast(getString(if (added) R.string.added_to else R.string.already_in, playlist.name))
        }
        .setPositiveButton(R.string.new_playlist) { _, _ -> createWithSong() }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

fun Context.showPlaylistMenu(playlist: Playlist) {
    val actions = buildList {
        if (playlist.songs.isNotEmpty()) {
            add(MenuAction(R.drawable.ic_play, R.string.play) {
                app.player.play(playlist.songs, 0, shuffle = false)
            })
            add(MenuAction(R.drawable.ic_shuffle, R.string.shuffle) {
                app.player.shuffleAll(playlist.songs)
            })
        }
        if (!playlist.isFavourites) {
            add(MenuAction(R.drawable.ic_edit, R.string.rename) { showRenameDialog(playlist) })
            add(MenuAction(R.drawable.ic_delete, R.string.delete_playlist) { showDeleteDialog(playlist) })
        }
    }
    val count = resources.getQuantityString(R.plurals.song_count, playlist.songs.size, playlist.songs.size)
    showMenuSheet(playlist.name, count, actions) { it.showPlaylistArtwork(playlist) }
}

fun Context.showRenameDialog(playlist: Playlist) =
    showPlaylistNameDialog(R.string.rename, R.string.save, playlist) { app.playlists.rename(playlist.id, it) }

fun Context.showDeleteDialog(playlist: Playlist) {
    MaterialAlertDialogBuilder(this)
        .setTitle(getString(R.string.delete_playlist_title, playlist.name))
        .setMessage(R.string.delete_playlist_message)
        .setPositiveButton(R.string.delete) { _, _ -> app.playlists.delete(playlist.id) }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

/** Asks for a name that is neither blank nor taken. [existing] is the playlist being renamed. */
fun Context.showPlaylistNameDialog(
    @StringRes title: Int,
    @StringRes button: Int,
    existing: Playlist? = null,
    onName: (String) -> Unit
) {
    val builder = MaterialAlertDialogBuilder(this)
    val binding = DialogPlaylistNameBinding.inflate(LayoutInflater.from(builder.context))
    val dialog = builder
        .setTitle(title)
        .setView(binding.root)
        .setPositiveButton(button) { _, _ -> onName(binding.nameField.text.toString().trim()) }
        .setNegativeButton(R.string.cancel, null)
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()

    val confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    fun validate() {
        val name = binding.nameField.text.toString()
        val taken = app.playlists.nameExists(name, exceptId = existing?.id)
        binding.nameLayout.error = if (taken) getString(R.string.name_taken) else null
        confirm.isEnabled = name.isNotBlank() && !taken
    }
    binding.nameField.doAfterTextChanged { validate() }
    binding.nameField.setText(existing?.name.orEmpty())
    binding.nameField.selectAll()
    binding.nameField.requestFocus()
    binding.nameField.setOnEditorActionListener { _, action, _ ->
        (action == EditorInfo.IME_ACTION_DONE).also { if (it && confirm.isEnabled) confirm.performClick() }
    }
}

/** The first cover found in the playlist, or a heart for favourites. */
fun ImageView.showPlaylistArtwork(playlist: Playlist) {
    if (playlist.isFavourites) showArtwork(null, R.drawable.artwork_favourites)
    else showArtwork(playlist.songs.firstNotNullOfOrNull { it.artworkUri })
}
