package com.monkee.iservplan.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.communication.CommunicationRuntime
import com.monkee.iservplan.widget.WidgetUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives alarm fire broadcasts, evening/morning background plan sync triggers, break reminders,
 * and boot/time-change events to keep alarms reliable even when the app is closed or the device is locked.
 */
class SchoolAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            SchoolAlarmScheduler.ACTION_ALARM_TRIGGER -> {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val handoffLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IServPlan:AlarmHandoff")
                handoffLock.acquire(8_000L)
                try {
                    val serviceIntent = Intent(context, AlarmService::class.java).apply {
                        action = AlarmService.ACTION_START
                        putExtra(
                            SchoolAlarmScheduler.EXTRA_WAKE_TIME,
                            intent.getStringExtra(SchoolAlarmScheduler.EXTRA_WAKE_TIME).orEmpty()
                        )
                        putExtra(
                            SchoolAlarmScheduler.EXTRA_SCHOOL_START,
                            intent.getStringExtra(SchoolAlarmScheduler.EXTRA_SCHOOL_START).orEmpty()
                        )
                        putExtra(
                            SchoolAlarmScheduler.EXTRA_COURSE,
                            intent.getStringExtra(SchoolAlarmScheduler.EXTRA_COURSE).orEmpty()
                        )
                        putExtra(
                            SchoolAlarmScheduler.EXTRA_ROOM,
                            intent.getStringExtra(SchoolAlarmScheduler.EXTRA_ROOM).orEmpty()
                        )
                        putExtra(
                            SchoolAlarmScheduler.EXTRA_DAY_NAME,
                            intent.getStringExtra(SchoolAlarmScheduler.EXTRA_DAY_NAME).orEmpty()
                        )
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                } finally {
                    if (handoffLock.isHeld) handoffLock.release()
                }
            }

            SchoolAlarmScheduler.ACTION_EVENING_CHECK -> {
                val pendingResult = goAsync()
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val syncLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IServPlan:EveningCheck")
                syncLock.acquire(15_000L)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = PrefsManager(context)
                        HeadlessPlanFetcher.fetchLatestPlan(context, prefs, timeoutMs = 10_000L)
                        SchoolAlarmScheduler.postEveningConfirmationNotification(
                            context = context,
                            prefsManager = prefs
                        )
                    } finally {
                        try {
                            if (syncLock.isHeld) syncLock.release()
                        } catch (_: Exception) {
                        }
                        pendingResult.finish()
                    }
                }
            }

            SchoolAlarmScheduler.ACTION_MORNING_SYNC -> {
                val pendingResult = goAsync()
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val syncLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "IServPlan:MorningSync")
                syncLock.acquire(15_000L)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = PrefsManager(context)
                        if (prefs.alarmEnabled || prefs.breakNotificationsEnabled) {
                            HeadlessPlanFetcher.fetchLatestPlan(context, prefs, timeoutMs = 11_000L)
                            SchoolAlarmScheduler.syncAlarm(context, prefs)
                            SchoolAlarmScheduler.syncBreakReminder(context, prefs)
                        }
                    } finally {
                        try {
                            if (syncLock.isHeld) syncLock.release()
                        } catch (_: Exception) {
                        }
                        pendingResult.finish()
                    }
                }
            }

            SchoolAlarmScheduler.ACTION_BREAK_NOTIFY -> {
                SchoolAlarmScheduler.postBreakNotification(
                    context = context,
                    prefsManager = PrefsManager(context),
                    nextStart = intent.getStringExtra(SchoolAlarmScheduler.EXTRA_SCHOOL_START).orEmpty(),
                    nextCourse = intent.getStringExtra(SchoolAlarmScheduler.EXTRA_COURSE).orEmpty(),
                    nextRoom = intent.getStringExtra(SchoolAlarmScheduler.EXTRA_ROOM).orEmpty(),
                    statusName = intent.getStringExtra(SchoolAlarmScheduler.EXTRA_STATUS_NAME).orEmpty(),
                    cancelAtMillis = intent.getLongExtra(SchoolAlarmScheduler.EXTRA_CANCEL_AT_MILLIS, 0L)
                )
            }

            SchoolAlarmScheduler.ACTION_BREAK_EXPIRE -> {
                SchoolAlarmScheduler.handleBreakExpired(context, PrefsManager(context))
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                val prefs = PrefsManager(context)
                SchoolAlarmScheduler.syncAlarm(context, prefs)
                SchoolAlarmScheduler.syncBreakReminder(context, prefs)
                BackgroundSyncManager.syncPeriodicSchedule(context, prefs)
                // Re-arm scheduled sends, snoozes and reminders after boot, app update,
                // force-stop recovery or clock/timezone changes.
                runCatching {
                    CommunicationRuntime.getInstance(context, prefs).rearmPendingWork()
                }
                WidgetUpdateManager.refreshAll(context)
            }
        }
    }
}
