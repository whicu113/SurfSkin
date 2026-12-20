package com.monkee.iservplan.alarm

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.communication.CommunicationExecution
import com.monkee.iservplan.data.communication.CommunicationFaultMode
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.data.communication.CommunicationWorkPolicy
import com.monkee.iservplan.data.communication.ReminderWorkerDecision
import com.monkee.iservplan.data.communication.SnoozeWorkerDecision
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
        val debuggable = (applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val faultMode = if (debuggable && prefs.communicationDemoMode) {
            prefs.communicationFaultMode
        } else {
            CommunicationFaultMode.NONE
        }
        val outcome = CommunicationExecution.processOutbox(
            id = id,
            nowMillis = now,
            demoMode = prefs.communicationDemoMode,
            runtime = runtime,
            faultMode = faultMode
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
        val snooze = runtime.snoozes.value.firstOrNull { it.id == snoozeId }
        when (val decision = CommunicationWorkPolicy.snoozeDecision(snooze, now)) {
            SnoozeWorkerDecision.Missing -> Unit
            SnoozeWorkerDecision.Restore -> runtime.restoreDueSnoozes(now)
            is SnoozeWorkerDecision.Reschedule ->
                runtime.rescheduleSnoozeRestoreFromWorker(snoozeId, decision.delayMillis)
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
        val runtime = CommunicationRuntime.getInstance(applicationContext, PrefsManager(applicationContext))
        val now = System.currentTimeMillis()
        val reminder = runtime.reminders.value.firstOrNull { it.id == id } ?: return@withContext Result.success()
        when (val decision = CommunicationWorkPolicy.reminderDecision(reminder, now)) {
            ReminderWorkerDecision.Drop -> Unit
            ReminderWorkerDecision.Fire -> {
                com.monkee.iservplan.data.communication.CommunicationNotifications.postReminder(applicationContext, reminder)
                runtime.removeDeliveredReminder(id)
            }
            is ReminderWorkerDecision.Reschedule ->
                runtime.rescheduleReminderFromWorker(id, decision.delayMillis)
        }
        Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "reminder_id"
    }
}
