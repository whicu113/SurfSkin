package com.monkee.iservplan.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.monkee.iservplan.MainActivity
import com.monkee.iservplan.R
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.widget.WidgetUpdateManager
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Schedules, updates, verifies, and cancels the dynamic IServPlan school alarm, evening confirmation check,
 * and automatic break notifications.
 */
object SchoolAlarmScheduler {

    private const val TAG = "IServPlanAlarm"
    private const val REQUEST_CODE_ALARM = 4101
    private const val REQUEST_CODE_SHOW = 4102
    private const val REQUEST_CODE_EVENING_CHECK = 4103
    private const val REQUEST_CODE_TEST_ALARM = 4104
    private const val REQUEST_CODE_BREAK_NOTIFY = 4105
    private const val REQUEST_CODE_BREAK_EXPIRE = 4106
    private const val REQUEST_CODE_MORNING_SYNC = 4107

    private const val STATUS_CHANNEL_ID = "iservplan_alarm_status_channel"
    private const val STATUS_NOTIFICATION_ID = 4110
    private const val BREAK_CHANNEL_ID = "iservplan_break_reminder_channel"
    private const val BREAK_NOTIFICATION_ID = 4120

    const val ACTION_ALARM_TRIGGER = "com.monkee.iservplan.alarm.TRIGGER"
    const val ACTION_EVENING_CHECK = "com.monkee.iservplan.alarm.EVENING_CHECK"
    const val ACTION_BREAK_NOTIFY = "com.monkee.iservplan.alarm.BREAK_NOTIFY"
    const val ACTION_BREAK_EXPIRE = "com.monkee.iservplan.alarm.BREAK_EXPIRE"
    const val ACTION_MORNING_SYNC = "com.monkee.iservplan.alarm.MORNING_SYNC"
    const val EXTRA_SCHOOL_START = "extra_school_start"
    const val EXTRA_COURSE = "extra_course"
    const val EXTRA_ROOM = "extra_room"
    const val EXTRA_DAY_NAME = "extra_day_name"
    const val EXTRA_WAKE_TIME = "extra_wake_time"
    const val EXTRA_CANCEL_AT_MILLIS = "extra_cancel_at_millis"
    const val EXTRA_STATUS_NAME = "extra_status_name"

    sealed interface AlarmSyncState {
        data object Disabled : AlarmSyncState
        data object NoUpcomingLesson : AlarmSyncState
        data class NeedsExactAlarmPermission(val plan: PlanParser.WakeAlarmPlan) : AlarmSyncState
        data class Scheduled(
            val plan: PlanParser.WakeAlarmPlan,
            val verifiedInSystem: Boolean
        ) : AlarmSyncState
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.canUseFullScreenIntent()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun buildFullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            buildExactAlarmSettingsIntent(context)
        }
    }

    fun buildIgnoreBatteryOptimizationsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun isAlarmArmedInSystem(context: Context): Boolean {
        val existing = buildTriggerPendingIntent(
            context = context,
            requestCode = REQUEST_CODE_ALARM,
            wakeTimeText = "",
            schoolStartTime = "",
            firstCourse = "",
            room = "",
            dayName = "",
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        return existing != null && canScheduleExactAlarms(context)
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    /**
     * Re-evaluates the cached or supplied schedule, updates the exact alarm, and arms/cancels the evening check.
     */
    fun syncAlarm(
        context: Context,
        prefsManager: PrefsManager,
        lessonsOverride: List<Lesson>? = null,
        now: LocalDateTime = LocalDateTime.now()
    ): AlarmSyncState {
        val lessons = lessonsOverride ?: prefsManager.getCachedWeeklyLessons()
        BackgroundSyncManager.syncPeriodicSchedule(context, prefsManager)
        if (!prefsManager.alarmEnabled) {
            cancelAlarm(context)
            cancelEveningCheck(context)
            cancelMorningSync(context)
            return notifyWidgets(context, AlarmSyncState.Disabled)
        }

        scheduleEveningCheck(context, prefsManager, now)

        val plan = PlanParser.calculateNextWakeAlarm(
            lessons = lessons,
            leadMinutes = prefsManager.alarmLeadMinutes,
            now = now,
            wednesdayAbConfig = prefsManager.wednesdayAbConfig,
            holidays = prefsManager.holidays
        )
        if (plan == null) {
            cancelAlarm(context)
            cancelMorningSync(context)
            return notifyWidgets(context, AlarmSyncState.NoUpcomingLesson)
        }

        if (!canScheduleExactAlarms(context)) {
            cancelAlarm(context)
            cancelMorningSync(context)
            return notifyWidgets(context, AlarmSyncState.NeedsExactAlarmPermission(plan))
        }

        scheduleExactAlarmClock(
            context = context,
            requestCode = REQUEST_CODE_ALARM,
            triggerAtMillis = plan.wakeEpochMillis,
            wakeTimeText = plan.wakeTimeText,
            schoolStartTime = plan.schoolStartTime,
            firstCourse = plan.firstCourse,
            room = plan.room,
            dayName = plan.dayName
        )
        scheduleMorningPreAlarmSync(context, plan.wakeEpochMillis)

        val verified = isAlarmArmedInSystem(context)
        Log.i(
            TAG,
            "Scheduled school alarm for ${plan.dayName} ${plan.wakeTimeText} " +
                "(school start ${plan.schoolStartTime}, course=${plan.firstCourse}, verified=$verified)"
        )
        return notifyWidgets(context, AlarmSyncState.Scheduled(plan = plan, verifiedInSystem = verified))
    }

    private fun notifyWidgets(context: Context, state: AlarmSyncState): AlarmSyncState {
        runCatching { WidgetUpdateManager.refreshAll(context.applicationContext) }
        return state
    }

    /**
     * Schedules the daily evening check notification (default 22:00) confirming tomorrow's alarm & school start.
     */
    fun scheduleEveningCheck(
        context: Context,
        prefsManager: PrefsManager,
        now: LocalDateTime = LocalDateTime.now()
    ) {
        if (!prefsManager.alarmEnabled || !prefsManager.alarmEveningNoticeEnabled) {
            cancelEveningCheck(context)
            return
        }

        val triggerAtMillis = PlanParser.calculateNextEveningCheckEpochMillis(
            hour = prefsManager.alarmEveningHour,
            minute = prefsManager.alarmEveningMinute,
            now = now
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildEveningCheckPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        if (canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
        Log.i(
            TAG,
            "Scheduled evening confirmation check for ${
                String.format("%02d:%02d", prefsManager.alarmEveningHour, prefsManager.alarmEveningMinute)
            }"
        )
    }

    fun cancelEveningCheck(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val existing = buildEveningCheckPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    /**
     * Posts the evening status notification showing whether the system alarm is active and tomorrow's school start.
     */
    fun postEveningConfirmationNotification(
        context: Context,
        prefsManager: PrefsManager,
        now: LocalDateTime = LocalDateTime.now()
    ) {
        if (!prefsManager.alarmEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val state = syncAlarm(context, prefsManager, now = now)
        ensureStatusChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openAppPending = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, STATUS_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openAppPending)

        when (state) {
            is AlarmSyncState.Scheduled -> {
                val plan = state.plan
                val tomorrowDate = now.toLocalDate().plusDays(1)
                val isTomorrow = plan.wakeDateTime.toLocalDate() == tomorrowDate
                val dayLabel = if (isTomorrow) "Morgen (${plan.dayName})" else plan.dayName
                val leadText = formatLeadMinutes(prefsManager.alarmLeadMinutes)
                val roomPart = if (plan.room.isNotBlank()) " · Raum ${plan.room}" else ""
                val delayLine = if (plan.isDelayedByCancellation) {
                    "\nHinweis: Erste Stunde entfällt – spätere Weckzeit!"
                } else {
                    ""
                }
                val systemLine = if (state.verifiedInSystem) {
                    "\nSystem-Check: Wecker ist aktiv gestellt."
                } else {
                    "\nHinweis: Systemstatus bitte in der App prüfen."
                }

                val summary = if (isTomorrow) {
                    "Schulbeginn morgen: ${plan.schoolStartTime} Uhr (${plan.firstCourse})"
                } else {
                    "Morgen frei · Nächster Schulbeginn ${plan.dayName} ${plan.schoolStartTime} Uhr"
                }

                builder
                    .setContentTitle("Wecker aktiv: $dayLabel ${plan.wakeTimeText} Uhr")
                    .setContentText(summary)
                    .setStyle(
                        NotificationCompat.BigTextStyle().bigText(
                            "Weckzeit: ${plan.dayName}, ${plan.wakeTimeText} Uhr ($leadText vor Unterrichtsbeginn)\n" +
                                "Schulbeginn: ${plan.schoolStartTime} Uhr · ${plan.firstCourse}$roomPart" +
                                delayLine + systemLine
                        )
                    )
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
            }

            is AlarmSyncState.NeedsExactAlarmPermission -> {
                val permPending = PendingIntent.getActivity(
                    context,
                    4111,
                    buildExactAlarmSettingsIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder
                    .setContentTitle("Wecker nicht aktiv – Freigabe fehlt")
                    .setContentText("Tippe hier, um exakte Alarme für morgen (${state.plan.wakeTimeText} Uhr) zu erlauben.")
                    .setContentIntent(permPending)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
            }

            AlarmSyncState.NoUpcomingLesson -> {
                builder
                    .setContentTitle("Morgen kein Wecker nötig")
                    .setContentText("Im aktuellen Plan steht für die kommenden Tage kein Unterricht.")
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            }

            AlarmSyncState.Disabled -> return
        }

        manager.notify(STATUS_NOTIFICATION_ID, builder.build())
    }

    /**
     * Triggers a one-off test alarm in [seconds] without overwriting the real scheduled school alarm.
     */
    fun scheduleTestAlarmInSeconds(
        context: Context,
        seconds: Int,
        lessons: List<Lesson>,
        leadMinutes: Int
    ): Boolean {
        if (!canScheduleExactAlarms(context)) return false
        val prefs = PrefsManager(context)
        val preview = PlanParser.calculateNextWakeAlarm(
            lessons = lessons,
            leadMinutes = leadMinutes,
            wednesdayAbConfig = prefs.wednesdayAbConfig,
            holidays = prefs.holidays
        )
        val triggerMillis = System.currentTimeMillis() + seconds * 1000L
        val nowTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(triggerMillis),
            ZoneId.systemDefault()
        ).format(DateTimeFormatter.ofPattern("HH:mm"))

        scheduleExactAlarmClock(
            context = context,
            requestCode = REQUEST_CODE_TEST_ALARM,
            triggerAtMillis = triggerMillis,
            wakeTimeText = nowTime,
            schoolStartTime = preview?.schoolStartTime ?: "07:55",
            firstCourse = preview?.firstCourse ?: "Test-Alarm",
            room = preview?.room ?: "",
            dayName = "Test"
        )
        return true
    }

    fun scheduleSnooze(
        context: Context,
        minutes: Int,
        schoolStartTime: String,
        firstCourse: String,
        room: String,
        dayName: String
    ) {
        if (!canScheduleExactAlarms(context)) return
        val triggerMillis = System.currentTimeMillis() + minutes * 60_000L
        val wakeTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(triggerMillis),
            ZoneId.systemDefault()
        ).format(DateTimeFormatter.ofPattern("HH:mm"))

        scheduleExactAlarmClock(
            context = context,
            requestCode = REQUEST_CODE_ALARM,
            triggerAtMillis = triggerMillis,
            wakeTimeText = wakeTime,
            schoolStartTime = schoolStartTime,
            firstCourse = firstCourse,
            room = room,
            dayName = dayName
        )
        Log.i(TAG, "Scheduled snooze alarm for $wakeTime (+$minutes min)")
    }

    fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerIntent = buildTriggerPendingIntent(
            context = context,
            requestCode = REQUEST_CODE_ALARM,
            wakeTimeText = "",
            schoolStartTime = "",
            firstCourse = "",
            room = "",
            dayName = "",
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (triggerIntent != null) {
            alarmManager.cancel(triggerIntent)
            triggerIntent.cancel()
            Log.i(TAG, "Cancelled scheduled school alarm")
        }
    }

    fun buildSystemClockIntent(plan: PlanParser.WakeAlarmPlan): Intent {
        return Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, plan.wakeDateTime.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, plan.wakeDateTime.minute)
            putExtra(
                AlarmClock.EXTRA_MESSAGE,
                "Schulbeginn ${plan.schoolStartTime} (${plan.firstCourse})"
            )
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
    }

    private fun scheduleExactAlarmClock(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        wakeTimeText: String,
        schoolStartTime: String,
        firstCourse: String,
        room: String,
        dayName: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val showIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerIntent = buildTriggerPendingIntent(
            context = context,
            requestCode = requestCode,
            wakeTimeText = wakeTimeText,
            schoolStartTime = schoolStartTime,
            firstCourse = firstCourse,
            room = room,
            dayName = dayName,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
            triggerIntent
        )
    }

    private fun buildTriggerPendingIntent(
        context: Context,
        requestCode: Int,
        wakeTimeText: String,
        schoolStartTime: String,
        firstCourse: String,
        room: String,
        dayName: String,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, SchoolAlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            putExtra(EXTRA_WAKE_TIME, wakeTimeText)
            putExtra(EXTRA_SCHOOL_START, schoolStartTime)
            putExtra(EXTRA_COURSE, firstCourse)
            putExtra(EXTRA_ROOM, room)
            putExtra(EXTRA_DAY_NAME, dayName)
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun scheduleExactOrIdle(context: Context, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    /**
     * Schedules the next in-school break notification when enabled and returns the planned reminder (if any).
     */
    fun syncBreakReminder(
        context: Context,
        prefsManager: PrefsManager,
        lessonsOverride: List<Lesson>? = null,
        now: LocalDateTime = LocalDateTime.now()
    ): PlanParser.BreakReminderPlan? {
        BackgroundSyncManager.syncPeriodicSchedule(context, prefsManager)
        if (!prefsManager.breakNotificationsEnabled) {
            cancelBreakReminder(context)
            return null
        }

        val lessons = lessonsOverride ?: prefsManager.getCachedWeeklyLessons()
        val plan = PlanParser.calculateNextBreakNotification(
            lessons = lessons,
            now = now,
            wednesdayAbConfig = prefsManager.wednesdayAbConfig,
            holidays = prefsManager.holidays
        )
        if (plan == null) {
            cancelBreakReminder(context)
            return null
        }

        val pending = buildBreakNotifyPendingIntent(
            context = context,
            nextStart = plan.nextStartTime,
            nextCourse = plan.nextCourse,
            nextRoom = plan.nextRoom,
            statusName = plan.nextStatus.name,
            cancelAtMillis = plan.cancelEpochMillis,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return plan

        scheduleExactOrIdle(context, plan.notifyEpochMillis, pending)
        Log.i(
            TAG,
            "Scheduled break reminder for ${plan.dayName} ${plan.notifyTimeText} -> " +
                "${plan.nextCourse} (${plan.nextRoom}) starting ${plan.nextStartTime}"
        )
        return plan
    }

    fun cancelBreakReminder(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        buildBreakNotifyPendingIntent(
            context = context,
            nextStart = "",
            nextCourse = "",
            nextRoom = "",
            statusName = LessonStatus.NORMAL.name,
            cancelAtMillis = 0L,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
        buildBreakExpirePendingIntent(
            context = context,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(BREAK_NOTIFICATION_ID)
    }

    /**
     * Posts the break notification showing upcoming subject & room and schedules its auto-removal 5 minutes
     * after lesson start so the notification shade never gets cluttered.
     */
    fun postBreakNotification(
        context: Context,
        prefsManager: PrefsManager,
        nextStart: String,
        nextCourse: String,
        nextRoom: String,
        statusName: String,
        cancelAtMillis: Long
    ) {
        if (!prefsManager.breakNotificationsEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val nowMs = System.currentTimeMillis()
        val effectiveCancelAt = if (cancelAtMillis > nowMs) cancelAtMillis else nowMs + 5 * 60_000L
        val timeoutMs = (effectiveCancelAt - nowMs).coerceAtLeast(15_000L)

        ensureChannel(
            context = context,
            channelId = BREAK_CHANNEL_ID,
            name = "Pausen-Erinnerung",
            description = "Zeigt in den Pausen dein nächstes Fach und den Raum an (wird 5 Min. nach Beginn automatisch entfernt)",
            importance = NotificationManager.IMPORTANCE_HIGH
        )

        val status = try {
            LessonStatus.valueOf(statusName)
        } catch (_: Exception) {
            LessonStatus.NORMAL
        }
        if (status == LessonStatus.CANCELLED ||
            PlanParser.isBreakTargetCancelled(
                lessons = prefsManager.getCachedWeeklyLessons(),
                nextStartTime = nextStart,
                nextCourse = nextCourse,
                wednesdayAbConfig = prefsManager.wednesdayAbConfig,
                holidays = prefsManager.holidays
            )
        ) {
            Log.i(TAG, "Skipping break notification for cancelled lesson $nextCourse at $nextStart")
            syncBreakReminder(
                context = context,
                prefsManager = prefsManager,
                now = LocalDateTime.now().plusMinutes(1)
            )
            return
        }
        val statusPrefix = when (status) {
            LessonStatus.SUBSTITUTION -> "Vertretung: "
            LessonStatus.ROOM_CHANGE -> "Raumänderung: "
            LessonStatus.EVA -> "EVA: "
            LessonStatus.SHIFTED -> "Verlegt: "
            else -> "Gleich: "
        }
        val roomPart = if (nextRoom.isNotBlank()) " · Raum $nextRoom" else ""

        val openAppPending = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, BREAK_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$statusPrefix$nextCourse$roomPart")
            .setContentText("Beginn um $nextStart Uhr · verschwindet nach 5 Min. automatisch")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setTimeoutAfter(timeoutMs)
            .setContentIntent(openAppPending)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(BREAK_NOTIFICATION_ID, notification)

        // Immediately arm the following break too (so even if expire is delayed, chaining never stops)
        syncBreakReminder(
            context = context,
            prefsManager = prefsManager,
            now = LocalDateTime.now().plusMinutes(1)
        )

        // Backup explicit cancel right at 5m after class start
        val expireIntent = buildBreakExpirePendingIntent(
            context = context,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (expireIntent != null) {
            scheduleExactOrIdle(context, effectiveCancelAt, expireIntent)
        }
    }

    private fun scheduleMorningPreAlarmSync(context: Context, wakeEpochMillis: Long) {
        val syncAtMillis = wakeEpochMillis - 40 * 60_000L
        if (syncAtMillis <= System.currentTimeMillis() + 2 * 60_000L) {
            cancelMorningSync(context)
            return
        }
        val pi = buildMorningSyncPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        scheduleExactOrIdle(context, syncAtMillis, pi)
        Log.i(TAG, "Scheduled pre-alarm morning plan refresh 40m before wake")
    }

    fun cancelMorningSync(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        buildMorningSyncPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun buildMorningSyncPendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, SchoolAlarmReceiver::class.java).apply {
            action = ACTION_MORNING_SYNC
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_MORNING_SYNC, intent, flags)
    }

    fun handleBreakExpired(context: Context, prefsManager: PrefsManager) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(BREAK_NOTIFICATION_ID)
        syncBreakReminder(
            context = context,
            prefsManager = prefsManager,
            now = LocalDateTime.now().plusSeconds(1)
        )
    }

    private fun buildBreakNotifyPendingIntent(
        context: Context,
        nextStart: String,
        nextCourse: String,
        nextRoom: String,
        statusName: String,
        cancelAtMillis: Long,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, SchoolAlarmReceiver::class.java).apply {
            action = ACTION_BREAK_NOTIFY
            putExtra(EXTRA_SCHOOL_START, nextStart)
            putExtra(EXTRA_COURSE, nextCourse)
            putExtra(EXTRA_ROOM, nextRoom)
            putExtra(EXTRA_STATUS_NAME, statusName)
            putExtra(EXTRA_CANCEL_AT_MILLIS, cancelAtMillis)
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_BREAK_NOTIFY, intent, flags)
    }

    private fun buildBreakExpirePendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, SchoolAlarmReceiver::class.java).apply {
            action = ACTION_BREAK_EXPIRE
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_BREAK_EXPIRE, intent, flags)
    }

    private fun buildEveningCheckPendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, SchoolAlarmReceiver::class.java).apply {
            action = ACTION_EVENING_CHECK
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_EVENING_CHECK, intent, flags)
    }

    private fun ensureStatusChannel(context: Context) {
        ensureChannel(
            context = context,
            channelId = STATUS_CHANNEL_ID,
            name = "Abend-Bestätigung (Schul-Wecker)",
            description = "Abendliche Bestätigung (z. B. 22:00 Uhr), ob der Wecker aktiv ist und wann die Schule beginnt",
            importance = NotificationManager.IMPORTANCE_HIGH
        )
    }

    private fun ensureChannel(
        context: Context,
        channelId: String,
        name: String,
        description: String,
        importance: Int
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(channelId) != null) return
        val channel = NotificationChannel(channelId, name, importance).apply {
            this.description = description
            this.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun formatLeadMinutes(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h} Std."
            else -> "$m Min."
        }
    }
}
