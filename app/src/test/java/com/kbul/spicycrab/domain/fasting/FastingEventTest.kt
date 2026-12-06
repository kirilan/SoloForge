package com.kbul.spicycrab.domain.fasting

import com.kbul.spicycrab.data.db.entities.FastSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FastingEventTest {

    private val h = 3600_000L
    private val now = 1_000 * h

    private fun fast(start: Long, end: Long?, target: Long = 16, window: Long = 8) =
        FastSession(modeName = "SIXTEEN_EIGHT", targetSeconds = target * 3600, eatingWindowSeconds = window * 3600,
            startEpoch = start, endEpoch = end, completed = end != null)

    @Test
    fun noHistoryHasNoEvent() = assertNull(nextFastingEvent(emptyList(), now))

    @Test
    fun runningFastEndsAtTargetEvenWhenPastIt() {
        val running = fast(now - 20 * h, null)
        assertEquals(FastingEvent(FastingEventKind.FAST_ENDS, now - 4 * h), nextFastingEvent(listOf(running), now))
    }

    @Test
    fun nextFastIsLatestEndPlusItsWindow() {
        val older = fast(now - 50 * h, now - 34 * h)
        val stoppedEarly = fast(now - 10 * h, now - 2 * h)
        assertEquals(
            FastingEvent(FastingEventKind.NEXT_FAST_STARTS, now + 6 * h),
            nextFastingEvent(listOf(older, stoppedEarly), now),
        )
    }

    @Test
    fun noEatingWindowMeansNoEvent() =
        assertNull(nextFastingEvent(listOf(fast(now - 30 * h, now - h, target = 28, window = 0)), now))

    @Test
    fun overdueByMoreThanADayIsDropped() {
        assertEquals(FastingEventKind.NEXT_FAST_STARTS, nextFastingEvent(listOf(fast(now - 40 * h, now - 24 * h)), now)?.kind)
        assertNull(nextFastingEvent(listOf(fast(now - 50 * h, now - 34 * h)), now))
    }
}
