package com.kbul.spicycrab.domain.fasting

import com.kbul.spicycrab.data.db.entities.FastSession

enum class FastingEventKind { FAST_ENDS, NEXT_FAST_STARTS }

data class FastingEvent(val kind: FastingEventKind, val atEpoch: Long)

private const val STALE_AFTER_MS = 24 * 3600_000L

/**
 * The next thing on the fasting clock: when the running fast reaches its target, or when the next
 * fast is due (last end + its eating window, even if that fast was stopped early). A fast with no
 * eating window or a next-fast time more than a day overdue has nothing useful to say.
 */
fun nextFastingEvent(sessions: List<FastSession>, now: Long): FastingEvent? {
    sessions.firstOrNull { it.endEpoch == null }?.let {
        return FastingEvent(FastingEventKind.FAST_ENDS, it.startEpoch + it.targetSeconds * 1000L)
    }
    val last = sessions.filter { it.endEpoch != null }.maxByOrNull { it.endEpoch!! } ?: return null
    if (last.eatingWindowSeconds <= 0) return null
    val due = last.endEpoch!! + last.eatingWindowSeconds * 1000L
    return if (now - due > STALE_AFTER_MS) null else FastingEvent(FastingEventKind.NEXT_FAST_STARTS, due)
}
