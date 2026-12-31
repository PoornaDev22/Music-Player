package com.example.simplemusicplayer.data

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Free music that artists publish on audius.co. Reading needs no account or key. */
class Audius {

    suspend fun trending(): List<Song> = load("$BASE/trending?limit=$LIMIT&$APP")

    suspend fun search(query: String): List<Song> =
        load("$BASE/search?query=${URLEncoder.encode(query, "UTF-8")}&limit=$LIMIT&$APP")

    private suspend fun load(url: String): List<Song> = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Audius answered ${connection.responseCode}")
            }
            parse(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private class Response(val data: List<Track?>? = null)
    private class User(val name: String? = null)
    private class Access(val stream: Boolean? = null)
    private class Artwork(@SerializedName("480x480") val medium: String? = null)
    private class Track(
        val id: String? = null,
        val title: String? = null,
        val user: User? = null,
        val duration: Double? = null,
        val artwork: Artwork? = null,
        val access: Access? = null,
        @SerializedName("is_streamable") val isStreamable: Boolean? = null
    )

    companion object {
        private const val BASE = "https://api.audius.co/v1/tracks"
        /** How Audius asks apps without a key to identify themselves. */
        private const val APP = "app_name=MusicPlayer"
        private const val LIMIT = 100
        private const val TIMEOUT_MS = 15_000

        /** Throws if [json] is not valid JSON. Tracks that can't be played, such as paid ones, are left out. */
        fun parse(json: String): List<Song> =
            Gson().fromJson(json, Response::class.java)?.data.orEmpty().mapNotNull { track ->
                val id = track?.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (track.isStreamable == false || track.access?.stream == false) return@mapNotNull null
                Song(
                    // This address is permanent and redirects to a short-lived one, so it is safe to save.
                    uri = "$BASE/$id/stream?$APP",
                    title = track.title.orEmpty().trim(),
                    artist = track.user?.name?.trim()?.takeIf { it.isNotEmpty() },
                    durationMs = ((track.duration ?: 0.0) * 1000).toLong(),
                    artworkUri = track.artwork?.medium
                )
            }.distinctBy { it.uri }
    }
}
