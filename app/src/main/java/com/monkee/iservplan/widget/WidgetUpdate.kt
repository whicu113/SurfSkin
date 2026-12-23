package com.monkee.iservplan.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.monkee.iservplan.alarm.SchoolAlarmScheduler
import com.monkee.iservplan.widget.art.NextBreakArtRenderer
import com.monkee.iservplan.widget.art.NextBreakArtWidgetProvider
import com.monkee.iservplan.widget.art.NextLessonArtRenderer
import com.monkee.iservplan.widget.art.NextLessonArtWidgetProvider
import com.monkee.iservplan.widget.art.SchoolAlarmArtRenderer
import com.monkee.iservplan.widget.art.SchoolAlarmArtWidgetProvider
import com.monkee.iservplan.widget.art.TodayTimetableArtRenderer
import com.monkee.iservplan.widget.art.TodayTimetableArtWidgetProvider
import com.monkee.iservplan.widget.art.WeeklyTimetableArtRenderer
import com.monkee.iservplan.widget.art.WeeklyTimetableArtWidgetProvider
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Event-driven refresh hub for all launcher widgets.
 * Widget updates only re-read the local cache and never start a network fetch or WebView.
 */
object WidgetUpdateManager {

    private val providerClasses = listOf(
        NextLessonWidgetProvider::class.java,
        TodayTimetableWidgetProvider::class.java,
        NextBreakWidgetProvider::class.java,
        SchoolAlarmWidgetProvider::class.java,
        WeeklyTimetableWidgetProvider::class.java
    )

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        var hasAnyWidget = false
        for (providerClass in providerClasses) {
            val ids = runCatching {
                manager.getAppWidgetIds(ComponentName(appContext, providerClass))
            }.getOrDefault(IntArray(0))
            if (ids.isEmpty()) continue
            hasAnyWidget = true
            val kind = when (providerClass) {
                NextLessonWidgetProvider::class.java -> WidgetKind.NEXT_LESSON
                TodayTimetableWidgetProvider::class.java -> WidgetKind.TODAY_TIMETABLE
                NextBreakWidgetProvider::class.java -> WidgetKind.NEXT_BREAK
                SchoolAlarmWidgetProvider::class.java -> WidgetKind.SCHOOL_ALARM
                else -> WidgetKind.WEEKLY_TIMETABLE
            }
            runCatching { WidgetRenderer.updateAll(appContext, manager, ids, kind) }
        }
        val artUpdaters: List<Pair<Class<*>, (Context, AppWidgetManager, IntArray) -> Unit>> = listOf(
            NextLessonArtWidgetProvider::class.java to { ctx, mgr, ids -> NextLessonArtRenderer.updateAll(ctx, mgr, ids) },
            TodayTimetableArtWidgetProvider::class.java to { ctx, mgr, ids -> TodayTimetableArtRenderer.updateAll(ctx, mgr, ids) },
            NextBreakArtWidgetProvider::class.java to { ctx, mgr, ids -> NextBreakArtRenderer.updateAll(ctx, mgr, ids) },
            SchoolAlarmArtWidgetProvider::class.java to { ctx, mgr, ids -> SchoolAlarmArtRenderer.updateAll(ctx, mgr, ids) },
            WeeklyTimetableArtWidgetProvider::class.java to { ctx, mgr, ids -> WeeklyTimetableArtRenderer.updateAll(ctx, mgr, ids) }
        )
        for ((providerClass, updateAll) in artUpdaters) {
            val ids = runCatching {
                manager.getAppWidgetIds(ComponentName(appContext, providerClass))
            }.getOrDefault(IntArray(0))
            if (ids.isEmpty()) continue
            hasAnyWidget = true
            runCatching { updateAll(appContext, manager, ids) }
        }
        if (hasAnyWidget) {
            WidgetUpdateScheduler.scheduleNext(appContext)
        } else {
            WidgetUpdateScheduler.cancel(appContext)
        }
    }

    fun refreshSingle(context: Context, appWidgetId: Int, kind: WidgetKind) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        runCatching { WidgetRenderer.update(appContext, manager, appWidgetId, kind) }
        WidgetUpdateScheduler.scheduleNext(appContext)
    }

    fun cancelScheduledUpdate(context: Context) {
        WidgetUpdateScheduler.cancel(context.applicationContext)
    }
}

/**
 * Schedules one inexpensive, inexact wake-up at the next lesson/break boundary.
 * Chronometer views keep countdowns live between these event-driven updates.
 */
object WidgetUpdateScheduler {

    private const val REQUEST_CODE_NEXT_TRANSITION = 6900

    fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        if (WidgetDemoMode.isEnabled(appContext)) {
            cancel(appContext)
            return
        }
        val now = LocalDateTime.now()
        val snapshot = WidgetDataRepository.load(appContext)
        val nextEpoch = WidgetScheduleEngine.nextTransitionEpochMillis(
            lessons = snapshot.lessons,
            now = now,
            zoneId = ZoneId.systemDefault(),
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (nextEpoch == null) {
            cancel(appContext)
            return
        }
        val pendingIntent = buildPendingIntent(
            appContext,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        val nowMillis = System.currentTimeMillis()
        val delay = (nextEpoch - nowMillis).coerceAtLeast(1_000L) + 300L
        val monotonicTrigger = SystemClock.elapsedRealtime() + delay
        runCatching {
            if (SchoolAlarmScheduler.canScheduleExactAlarms(appContext)) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    monotonicTrigger,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    monotonicTrigger,
                    pendingIntent
                )
            }
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Use the same flags as scheduleNext so the PendingIntent matches the scheduled alarm.
        val pendingIntent = buildPendingIntent(
            appContext,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager.cancel(pendingIntent) }
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, WidgetUpdateReceiver::class.java).apply {
            action = WidgetDestinations.ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_NEXT_TRANSITION, intent, flags)
    }
}

/**
 * Refreshes widgets after widget refresh taps, reboot, app updates, date changes, time changes
 * and timezone changes. Uses the existing local cache only.
 */
class WidgetUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WidgetDestinations.ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> WidgetUpdateManager.refreshAll(context)
        }
    }
}
