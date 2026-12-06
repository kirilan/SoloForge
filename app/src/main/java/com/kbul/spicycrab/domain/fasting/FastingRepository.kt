package com.kbul.spicycrab.domain.fasting

import com.kbul.spicycrab.widget.FastingWidget
import android.content.Context
import com.kbul.spicycrab.data.db.dao.FastSessionDao
import com.kbul.spicycrab.data.db.entities.FastSession
import com.kbul.spicycrab.data.prefs.SettingsRepo
import com.kbul.spicycrab.notifications.FastingNotificationService
import com.kbul.spicycrab.notifications.tryStartForegroundService
import com.kbul.spicycrab.notifications.tryStartService
import com.kbul.spicycrab.notifications.ReminderScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FastingRepository @Inject constructor(
    private val dao: FastSessionDao,
    private val reminderScheduler: ReminderScheduler,
    private val settings: SettingsRepo,
    @param:ApplicationContext private val context: Context,
) {
    private val startMutex = Mutex()

    fun observeActive(): Flow<FastSession?> = dao.observeActive()
    fun observeAll(): Flow<List<FastSession>> = dao.observeAll()
    suspend fun mostRecent(): FastSession? = dao.getMostRecent()
    suspend fun completedSessions(): List<FastSession> = dao.allCompleted()

    suspend fun resumeActiveNotification() {
        val active = dao.getActive() ?: return
        context.tryStartForegroundService(
            FastingNotificationService.startIntent(
                context,
                active.startEpoch,
                active.targetSeconds,
                FastingMode.label(active.modeName, active.targetSeconds),
            ),
        )
    }

    suspend fun startFast(mode: FastingMode): FastSession = startMutex.withLock {
        dao.getActive()?.let { return@withLock it }
        val now = System.currentTimeMillis()
        val customHours = settings.current().customFastHours
        val session = FastSession(
            modeName = mode.name,
            targetSeconds = mode.targetSeconds(customHours),
            eatingWindowSeconds = mode.eatingWindowSeconds(customHours),
            startEpoch = now,
            endEpoch = null,
            completed = false,
        )
        val id = dao.insert(session)
        val saved = session.copy(id = id)

        context.tryStartForegroundService(
            FastingNotificationService.startIntent(
                context, now, session.targetSeconds, FastingMode.label(mode.name, session.targetSeconds),
            ),
        )
        syncReminders()
        saved
    }

    suspend fun stopFast(active: FastSession) = startMutex.withLock {
        val current = dao.getById(active.id) ?: return@withLock
        if (current.endEpoch != null) return@withLock
        val now = System.currentTimeMillis()
        val elapsed = (now - current.startEpoch) / 1000L
        val completed = elapsed >= current.targetSeconds
        dao.update(current.copy(endEpoch = now, completed = completed))

        context.tryStartService(FastingNotificationService.stopIntent(context))
        syncReminders()
    }

    suspend fun updateSession(updated: FastSession): Boolean = startMutex.withLock {
        val existing = dao.getById(updated.id) ?: return@withLock false
        val now = System.currentTimeMillis()
        if (updated.startEpoch > now || updated.endEpoch?.let { it > now || it < updated.startEpoch } == true) {
            return@withLock false
        }
        if (updated.endEpoch == null) {
            val active = dao.getActive()
            if (active != null && active.id != updated.id) return@withLock false
        }
        val wasActive = existing.endEpoch == null
        val mode = FastingMode.fromName(updated.modeName)
        // A custom fast's hours live only on the row; presets re-derive theirs from the mode.
        val customHours = (updated.targetSeconds / 3600L).toInt()
        val targetSeconds = mode.targetSeconds(customHours)
        val end = updated.endEpoch
        val durationSec = if (end != null) (end - updated.startEpoch) / 1000L else 0L
        val completed = end != null && durationSec >= targetSeconds
        dao.update(
            updated.copy(
                targetSeconds = targetSeconds,
                eatingWindowSeconds = mode.eatingWindowSeconds(customHours),
                completed = completed,
            )
        )

        if (end == null) {
            context.tryStartForegroundService(
                FastingNotificationService.startIntent(
                    context, updated.startEpoch, targetSeconds, FastingMode.label(mode.name, targetSeconds),
                ),
            )
        } else {
            if (wasActive) {
                context.tryStartService(FastingNotificationService.stopIntent(context))
            }
        }
        syncReminders()
        true
    }

    suspend fun deleteSession(session: FastSession) = startMutex.withLock {
        val existing = dao.getById(session.id) ?: return@withLock
        if (existing.endEpoch == null) {
            context.tryStartService(FastingNotificationService.stopIntent(context))
        }
        dao.delete(existing)
        syncReminders()
    }

    suspend fun syncReminders() {
        FastingWidget.refresh(context)
        reminderScheduler.cancelAlmostThere()
        reminderScheduler.cancelEatingWindowClosing()
        val currentSettings = settings.current()
        val active = dao.getActive()
        if (active != null) {
            if (currentSettings.almostThereEnabled) {
                reminderScheduler.scheduleAlmostThere(active.startEpoch, active.targetSeconds)
            }
            return
        }
        if (!currentSettings.eatingWindowClosingEnabled) return
        val mostRecent = dao.getMostRecentlyCompleted() ?: return
        val end = mostRecent.endEpoch ?: return
        reminderScheduler.scheduleEatingWindowClosing(end, mostRecent.eatingWindowSeconds)
    }
}
