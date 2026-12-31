package com.example.simplemusicplayer.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Songs listed in the Firestore "songs" collection (fields: title, artist, url). */
class OnlineSongs(private val context: Context) {

    /** False when the app was built without google-services.json. */
    val isConfigured: Boolean get() = FirebaseApp.getApps(context).isNotEmpty()

    suspend fun load(): List<Song> = suspendCancellableCoroutine { continuation ->
        FirebaseFirestore.getInstance().collection("songs").get()
            .addOnSuccessListener { documents ->
                // Offline with nothing saved, Firestore reports an empty list instead of an error.
                if (documents.isEmpty && documents.metadata.isFromCache) {
                    continuation.resumeWithException(IOException("Could not reach the online library"))
                    return@addOnSuccessListener
                }
                // Read field by field: one malformed document must not break the whole list.
                val songs = documents.mapNotNull { document ->
                    val url = (document.get("url") as? String)?.trim()
                    if (url == null || !isOnlineUri(url)) return@mapNotNull null
                    Song(
                        uri = url,
                        title = (document.get("title") as? String).orEmpty(),
                        artist = (document.get("artist") as? String)?.takeIf { it.isNotBlank() }
                    )
                }
                continuation.resume(songs.distinctBy { it.uri })
            }
            .addOnFailureListener { continuation.resumeWithException(it) }
    }
}
