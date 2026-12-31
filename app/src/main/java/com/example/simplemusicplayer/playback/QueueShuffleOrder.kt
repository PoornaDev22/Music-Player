package com.example.simplemusicplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * A shuffle order that respects the queue. ExoPlayer's default puts inserted songs at random
 * positions, which would break "Play next" while shuffling. Here a song inserted after song X
 * in the list also plays right after X.
 *
 * [order] lists song indices in the order they play.
 */
@OptIn(UnstableApi::class)
class QueueShuffleOrder(private val order: List<Int>) : ShuffleOrder {

    private val positionOf = IntArray(order.size).also { positions ->
        order.forEachIndexed { position, index -> positions[index] = position }
    }

    override fun getLength() = order.size

    override fun getNextIndex(index: Int) = order.getOrElse(positionOf[index] + 1) { C.INDEX_UNSET }

    override fun getPreviousIndex(index: Int) = order.getOrElse(positionOf[index] - 1) { C.INDEX_UNSET }

    override fun getFirstIndex() = order.firstOrNull() ?: C.INDEX_UNSET

    override fun getLastIndex() = order.lastOrNull() ?: C.INDEX_UNSET

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        val inserted = (insertionIndex until insertionIndex + insertionCount).toList()
        if (order.isEmpty()) return QueueShuffleOrder(inserted.shuffled())
        val shifted = order.map { if (it >= insertionIndex) it + insertionCount else it }
        val at = if (insertionIndex == 0) 0 else positionOf[insertionIndex - 1] + 1
        return QueueShuffleOrder(shifted.take(at) + inserted + shifted.drop(at))
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val removed = indexToExclusive - indexFrom
        return QueueShuffleOrder(
            order.filterNot { it in indexFrom until indexToExclusive }
                .map { if (it >= indexToExclusive) it - removed else it }
        )
    }

    override fun cloneAndClear(): ShuffleOrder = QueueShuffleOrder(emptyList())

    companion object {
        /** Shuffles [length] songs with [first] at the front, so every other song is still to come. */
        fun startingWith(first: Int, length: Int, random: Random = Random): QueueShuffleOrder =
            QueueShuffleOrder(listOf(first) + (0 until length).filter { it != first }.shuffled(random))
    }
}
