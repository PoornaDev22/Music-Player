package com.example.simplemusicplayer.playback

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the user asked for; [PlaybackService] watches this and stops the music. */
class SleepTimer {
    sealed interface State {
        data object Off : State
        data object EndOfTrack : State
        /** [endsAt] is in [SystemClock.elapsedRealtime] time. */
        data class At(val endsAt: Long) : State {
            val remainingMs: Long get() = (endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        }
    }

    private val _state = MutableStateFlow<State>(State.Off)
    val state: StateFlow<State> = _state.asStateFlow()

    fun startMinutes(minutes: Int) {
        _state.value = State.At(SystemClock.elapsedRealtime() + minutes * 60_000L)
    }

    fun stopAtEndOfTrack() {
        _state.value = State.EndOfTrack
    }

    fun cancel() {
        _state.value = State.Off
    }
}
