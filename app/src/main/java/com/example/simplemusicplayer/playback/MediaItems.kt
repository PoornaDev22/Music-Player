package com.example.simplemusicplayer.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.example.simplemusicplayer.data.Song

/** The song's URI doubles as the media id, so it survives the trip through the media session. */
@OptIn(UnstableApi::class)
fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri?.let(Uri::parse))
            .setDurationMs(durationMs.takeIf { it > 0 })
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
    )
    .build()

@OptIn(UnstableApi::class)
fun MediaItem.toSong(): Song = Song(
    uri = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString(),
    album = mediaMetadata.albumTitle?.toString(),
    durationMs = mediaMetadata.durationMs ?: 0,
    artworkUri = mediaMetadata.artworkUri?.toString()
)

/**
 * Sessions strip the playable URI from items sent by controllers, so it is put back here.
 * Android blocks plain http, and Cloudinary hands out http links that also work over https.
 */
fun MediaItem.playable(): MediaItem = buildUpon()
    .setUri(mediaId.replaceFirst("http://res.cloudinary.com/", "https://res.cloudinary.com/"))
    .build()
