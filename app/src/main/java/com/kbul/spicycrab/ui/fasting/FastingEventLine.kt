package com.kbul.spicycrab.ui.fasting

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.kbul.spicycrab.R
import com.kbul.spicycrab.domain.fasting.FastingEventKind
import com.kbul.spicycrab.domain.fasting.FastingEvent

/** "Fast ends · Today, 20:30 · in 3 hours", shared by the Home tile and the Fast screen. */
@Composable
internal fun FastingEventLine(event: FastingEvent?, now: Long, modifier: Modifier = Modifier) {
    if (event == null) return
    val past = event.atEpoch <= now
    val title = when (event.kind) {
        FastingEventKind.FAST_ENDS -> if (past) R.string.fasting_goal_reached else R.string.fasting_event_fast_ends
        FastingEventKind.NEXT_FAST_STARTS -> if (past) R.string.fasting_event_next_due else R.string.fasting_event_next_starts
    }
    val context = LocalContext.current
    // The system formats both parts, so "Tomorrow" and "in 3 hours" come out in the user's locale.
    val clock = DateUtils.getRelativeDateTimeString(
        context, event.atEpoch, DateUtils.DAY_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, DateUtils.FORMAT_SHOW_TIME,
    )
    val relative = DateUtils.getRelativeTimeSpanString(event.atEpoch, now, DateUtils.MINUTE_IN_MILLIS)
    Column(modifier) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        // Past a week the relative span degrades to a bare date, which would just repeat the clock.
        val withinWeek = kotlin.math.abs(event.atEpoch - now) < DateUtils.WEEK_IN_MILLIS
        Text(if (withinWeek) "$clock · $relative" else clock.toString(), style = MaterialTheme.typography.bodyMedium)
    }
}
