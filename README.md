# Music Player

An Android music player for songs on your device, songs in your own online library, and free music
from [Audius](https://audius.co).

- Browse, search and sort the music on your device
- Search and stream music from Audius, or browse what is trending there
- Playlists and favourites
- Queue with "Play next", shuffle and repeat
- Background playback with notification, lock screen and headset controls
- Sleep timer
- Picks up where you left off
- Light and dark themes, portrait and landscape

Requires Android 6.0 (API 23) or newer.

## Building

Open the folder in Android Studio, or run:

```
./gradlew assembleDebug
```

You need JDK 17 and the Android SDK with platform 35.

### Online songs

The Online tab has two sources.

**Library** reads a Firestore collection named `songs`. Each document has:

| Field    | Type   |                                |
|----------|--------|--------------------------------|
| `title`  | string | Song title                     |
| `artist` | string | Optional                       |
| `url`    | string | Direct `https` link to the audio |

To enable it, download `google-services.json` from your Firebase project and put it in `app/`.
The file is not committed. Without it the app still builds, and the Online tab only has Audius.

**Audius** needs no setup. It is called without a key, using `app_name`. If the app outgrows that,
get a free API key from Audius. Their [API terms](https://audius.co/documents/ApiTerms.pdf) require
apps to show users the Audius privacy policy and API terms (the info button in the Online tab) and
not to keep cached content between sessions, which is why covers are not cached on disk. Commercial
use has extra attribution rules; see the [Open Music License](https://audius.org/open-music-license.pdf).

## Code

| Package    | Contents                                                              |
|------------|-----------------------------------------------------------------------|
| `data`     | Songs, playlists, the device's music library, online sources          |
| `playback` | Media3 playback service, shuffle order, sleep timer, saved queue      |
| `ui`       | Screens, lists, menus and the mini player                             |

Run the unit tests with `./gradlew testDebugUnitTest`.
