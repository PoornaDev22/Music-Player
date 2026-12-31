package com.example.simplemusicplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDurationTest {
    @Test
    fun `formats minutes and hours`() {
        assertEquals("0:00", formatDuration(-5))
        assertEquals("1:05", formatDuration(65_999))
        assertEquals("1:00:00", formatDuration(3_600_000))
    }
}
