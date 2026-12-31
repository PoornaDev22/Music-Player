package com.example.simplemusicplayer.ui

import android.content.Context
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import coil.load
import com.example.simplemusicplayer.R
import com.example.simplemusicplayer.data.Song
import com.example.simplemusicplayer.databinding.ViewMessageBinding
import java.util.Locale

/** 65_000 → "1:05", 3_600_000 → "1:00:00". */
fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1000
    val hours = totalSeconds / 3600
    val minutes = totalSeconds / 60 % 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}

fun Song.displayTitle(context: Context): String = title.ifBlank { context.getString(R.string.untitled) }

fun Song.displayArtist(context: Context): String =
    artist ?: context.getString(if (isOnline) R.string.online_song else R.string.unknown_artist)

fun Song.subtitle(context: Context): String {
    val by = displayArtist(context)
    return if (album == null) by else context.getString(R.string.subtitle_pair, by, album)
}

fun ImageView.showArtwork(data: Any?, @DrawableRes fallback: Int = R.drawable.artwork_placeholder) {
    load(data) {
        placeholder(fallback)
        error(fallback)
        fallback(fallback)
    }
}

/** Setting identical text still triggers a layout pass and restarts a scrolling title. */
fun TextView.setTextIfChanged(newText: String) {
    if (text.toString() != newText) text = newText
}

fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

/** Keeps content clear of the status bar, navigation bar and camera cutout. */
fun View.padForSystemBars(bottom: Boolean) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val bottomInset = if (bottom) bars.bottom else 0
        view.updatePadding(bars.left, bars.top, bars.right, bottomInset)
        insets.inset(bars.left, bars.top, bars.right, bottomInset)
    }
}

/** What to show in place of a list that has nothing in it. */
class Message(
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    val text: String,
    @StringRes val button: Int? = null,
    val onClick: () -> Unit = {}
)

fun ViewMessageBinding.show(message: Message?) {
    root.isVisible = message != null
    if (message == null) return
    messageIcon.setImageResource(message.icon)
    messageTitle.setText(message.title)
    messageText.text = message.text
    messageButton.isVisible = message.button != null
    message.button?.let(messageButton::setText)
    messageButton.setOnClickListener { message.onClick() }
}
