package com.kbul.spicycrab.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import com.kbul.spicycrab.MainActivity
import com.kbul.spicycrab.R
import com.kbul.spicycrab.data.db.dao.FastSessionDao
import com.kbul.spicycrab.data.db.entities.FastSession
import com.kbul.spicycrab.domain.fasting.FastingEventKind
import com.kbul.spicycrab.domain.fasting.FastingMode
import com.kbul.spicycrab.domain.fasting.nextFastingEvent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home-screen fasting progress. The elapsed time is a Chronometer the launcher animates itself
 * (no ticker of ours, same reason as the notification); the progress bar only moves on a fast
 * change or the provider's 30-minute update.
 */
@AndroidEntryPoint
class FastingWidget : AppWidgetProvider() {

    @Inject lateinit var dao: FastSessionDao

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = render(context, dao.getActive() ?: dao.getMostRecent())
                manager.updateAppWidget(ids, views)
            } finally {
                pending.finish()
            }
        }
    }

    private fun render(context: Context, fast: FastSession?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_fasting)
        val now = System.currentTimeMillis()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)

        val event = fast?.let { nextFastingEvent(listOf(it), now) }
        val eventTime = event?.let {
            DateUtils.formatDateTime(context, it.atEpoch, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
        }

        if (fast != null && fast.endEpoch == null) {
            views.setTextViewText(
                R.id.widget_title,
                context.getString(R.string.notif_fasting_title, FastingMode.label(fast.modeName, fast.targetSeconds)),
            )
            views.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime() - (now - fast.startEpoch), null, true)
            views.setViewVisibility(R.id.widget_elapsed, View.VISIBLE)
            val progress = ((now - fast.startEpoch) * 1000 / (fast.targetSeconds * 1000L).coerceAtLeast(1)).toInt()
            views.setProgressBar(R.id.widget_progress, 1000, progress.coerceIn(0, 1000), false)
            views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            views.setTextViewText(R.id.widget_subtitle, context.getString(R.string.notif_fasting_target, eventTime))
        } else {
            views.setTextViewText(R.id.widget_title, context.getString(R.string.fasting_ready))
            views.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime(), null, false)
            views.setViewVisibility(R.id.widget_elapsed, View.GONE)
            views.setViewVisibility(R.id.widget_progress, View.GONE)
            views.setTextViewText(
                R.id.widget_subtitle,
                if (event?.kind == FastingEventKind.NEXT_FAST_STARTS) {
                    "${context.getString(R.string.fasting_event_next_starts)} · $eventTime"
                } else {
                    ""
                },
            )
        }
        return views
    }

    companion object {
        /** Repaint every placed widget; called whenever the fast changes. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, FastingWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, FastingWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
}
