package com.monkee.iservplan.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.communication.CommunicationExecution
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.data.communication.CommunicationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * WorkManager worker for scheduled Mail and Kanäle messages.
 *
 * Delivery is at-most-once from the local perspective: an interrupted or ambiguous send is
 * marked UNKNOWN and never resent automatically. WorkManager persists the work across device
 * reboot and process death.
 */
class ScheduledSendWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString(KEY_OUTBOX_ID) ?: return@withContext Result.failure()
        val prefs = PrefsManager(applicationContext)
        val runtime = CommunicationRuntime.getInstance(applicationContext, prefs)
        val now = System.currentTimeMillis()
        val outcome = CommunicationExecution.processOutbox(
            id = id,
            nowMillis = now,
            demoMode = prefs.communicationDemoMode,
            runtime = runtime
        )
        when (outcome) {
            CommunicationExecution.Outcome.Retry -> Result.retry()
            CommunicationExecution.Outcome.Done -> Result.success()
            CommunicationExecution.Outcome.Missing -> Result.success()
        }
    }

    companion object {
        const val KEY_OUTBOX_ID = "outbox_id"
    }
}

/**
 * Restores an expired snooze item and posts its notification.
 */
class SnoozeRestoreWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val snoozeId = inputData.getString(KEY_SNOOZE_ID) ?: return@withContext Result.failure()
        val runtime = CommunicationRuntime.getInstance(applicationContext, PrefsManager(applicationContext))
        val now = System.currentTimeMillis()
        runtime.restoreDueSnoozes(now)
        // If the snooze was not yet due (clock changes), re-enqueue for the remaining delay.
        val stillPending = runtime.snoozes.value.firstOrNull { it.id == snoozeId }
        if (stillPending != null) {
            val remaining = stillPending.snoozeUntilMillis - now
            if (remaining > 0) {
                runtime.addReminder(
                    com.monkee.iservplan.data.communication.LocalReminder(
                        id = "snooze_reschedule_$snoozeId",
                        title = stillPending.title,
                        sourceText = stillPending.preview,
                        date = java.time.Instant.ofEpochMilli(stillPending.snoozeUntilMillis)
                            .atZone(java.time.ZoneId.of("Europe/Berlin")).toLocalDate(),
                        remindAtMillis = stillPending.snoozeUntilMillis,
                        createdAtMillis = now
                    )
                )
            }
        }
        Result.success()
    }

    companion object {
        const val KEY_SNOOZE_ID = "snooze_id"
    }
}

/**
 * Posts a local reminder notification created from a recognized German date.
 */
class ReminderNotifyWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString(KEY_REMINDER_ID) ?: return@withContext Result.failure()
        val store = CommunicationStore(applicationContext)
        val reminder = store.loadReminders().firstOrNull { it.id == id } ?: return@withContext Result.success()
        if (reminder.remindAtMillis <= System.currentTimeMillis() + 1000L) {
            com.monkee.iservplan.data.communication.CommunicationNotifications.postReminder(applicationContext, reminder)
        }
        Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "reminder_id"
    }
}
