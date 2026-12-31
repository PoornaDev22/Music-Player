package com.example.simplemusicplayer.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.source.ShuffleOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueShuffleOrderTest {

    private fun ShuffleOrder.toList(): List<Int> =
        generateSequence(firstIndex) { getNextIndex(it) }.takeWhile { it != C.INDEX_UNSET }.toList()

    @Test
    fun `starts with the chosen song and plays every song once`() {
        val order = QueueShuffleOrder.startingWith(4, 10).toList()
        assertEquals(4, order.first())
        assertEquals((0..9).toList(), order.sorted())
    }

    @Test
    fun `walks backwards too`() {
        val order = QueueShuffleOrder(listOf(2, 0, 1))
        assertEquals(1, order.lastIndex)
        assertEquals(0, order.getPreviousIndex(1))
        assertEquals(C.INDEX_UNSET, order.getPreviousIndex(2))
    }

    @Test
    fun `play next puts the song right after the current one`() {
        // Song 0 is current and is followed by 1; the new song goes in at index 1.
        assertEquals(listOf(3, 0, 1, 2), QueueShuffleOrder(listOf(2, 0, 1)).cloneAndInsert(1, 1).toList())
    }

    @Test
    fun `adding after the last song played puts it at the end`() {
        // Song 1 plays last, so the new song goes in at index 2.
        assertEquals(listOf(3, 0, 1, 2), QueueShuffleOrder(listOf(2, 0, 1)).cloneAndInsert(2, 1).toList())
    }

    @Test
    fun `removing songs keeps the rest in order`() {
        assertEquals(listOf(1, 0), QueueShuffleOrder(listOf(2, 0, 1)).cloneAndRemove(1, 2).toList())
    }

    @Test
    fun `can be filled again after being emptied`() {
        val order = QueueShuffleOrder(listOf(1, 0)).cloneAndClear()
        assertEquals(C.INDEX_UNSET, order.firstIndex)
        assertEquals(listOf(0, 1, 2), order.cloneAndInsert(0, 3).toList().sorted())
    }
}
