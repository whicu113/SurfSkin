package com.monkee.iservplan.widget

import android.content.Context
import android.content.SharedPreferences
import com.monkee.iservplan.alarm.SchoolAlarmScheduler
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Simulated clock used by widget renderers so demo mode never depends on the device clock. */
data class WidgetClock(
    val now: LocalDateTime,
    val nowMillis: Long,
    val zoneId: ZoneId
)

data class WidgetAlarmInputs(
    val alarmEnabled: Boolean,
    val leadMinutes: Int,
    val exactAlarmAllowed: Boolean,
    val alarmArmedInSystem: Boolean,
    val fullScreenAllowed: Boolean
)

/**
 * Developer-options demo mode for the launcher widgets only.
 *
 * The enabled flag lives in its own preferences file. Real courses, cached timetable,
 * school-alarm settings, scheduled alarms and the device clock are never changed.
 * Turning the switch off clears the demo file, so all widgets return to real data.
 */
object WidgetDemoMode {
    const val PREFS_NAME = "surfskin_widget_demo"
    private const val KEY_ENABLED = "enabled"

    private const val DEMO_ALARM_LEAD_MINUTES = 30

    // Wednesday in a regular school week, 11:35: 5th period is running.
    val DEMO_DATE: LocalDate = LocalDate.of(2026, 12, 16)
    val DEMO_TIME: LocalTime = LocalTime.of(11, 35)
    private const val DEMO_PLAN_DATE = "16.12.2026"

    private val SUBJECT_COLOR_MAP = mapOf(
        "Mathematik" to 0,
        "Deutsch" to 1,
        "Gemeinschaftskunde" to 2,
        "Englisch" to 3,
        "Physik" to 4,
        "Chemie" to 5,
        "Biologie" to 6,
        "Geschichte" to 2
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    /** Enables demo data or resets everything back to real widget data. */
    fun setEnabled(context: Context, enabled: Boolean) {
        val editor = prefs(context).edit().clear()
        if (enabled) editor.putBoolean(KEY_ENABLED, true)
        editor.apply()
    }

    fun now(): LocalDateTime = LocalDateTime.of(DEMO_DATE, DEMO_TIME)

    fun clock(context: Context, zoneId: ZoneId = ZoneId.systemDefault()): WidgetClock {
        if (isEnabled(context)) {
            val now = now()
            return WidgetClock(now, now.atZone(zoneId).toInstant().toEpochMilli(), zoneId)
        }
        return WidgetClock(LocalDateTime.now(zoneId), System.currentTimeMillis(), zoneId)
    }

    /**
     * Alarm inputs for widget rendering. In demo mode the real alarm preferences and the
     * system alarm state are never read; the demo alarm is always enabled and armed.
     */
    fun alarmInputs(context: Context, prefsProvider: () -> PrefsManager): WidgetAlarmInputs {
        if (isEnabled(context)) {
            return WidgetAlarmInputs(
                alarmEnabled = true,
                leadMinutes = DEMO_ALARM_LEAD_MINUTES,
                exactAlarmAllowed = true,
                alarmArmedInSystem = true,
                fullScreenAllowed = true
            )
        }
        val prefs = prefsProvider()
        return WidgetAlarmInputs(
            alarmEnabled = prefs.alarmEnabled,
            leadMinutes = prefs.alarmLeadMinutes,
            exactAlarmAllowed = SchoolAlarmScheduler.canScheduleExactAlarms(context),
            alarmArmedInSystem = SchoolAlarmScheduler.isAlarmArmedInSystem(context),
            fullScreenAllowed = SchoolAlarmScheduler.canUseFullScreenIntent(context)
        )
    }

    fun snapshot(zoneId: ZoneId = ZoneId.systemDefault()): WidgetSnapshot {
        val now = now()
        val nowMillis = now.atZone(zoneId).toInstant().toEpochMilli()
        return WidgetSnapshot(
            lessons = lessons(),
            hasCourses = true,
            hasCache = true,
            planDate = DEMO_PLAN_DATE,
            cachedAtMillis = nowMillis,
            wednesdayAbConfig = WednesdayAbConfig(),
            holidays = emptyList(),
            subjectColorMap = SUBJECT_COLOR_MAP,
            isStale = false
        )
    }

    private fun lessons(): List<Lesson> = listOf(
        // Monday
        lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
        lesson("Montag", "02 08:45 09:30", "Englisch", "Mr", "1.04"),
        lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01"),
        lesson("Montag", "05 11:30 12:15", "Deutsch", "Fr", "1.29"),
        lesson("Montag", "08 14:20 15:05", "Biologie", "Bio", "2.22"),
        // Tuesday
        lesson("Dienstag", "01 07:55 08:40", "Englisch", "Mr", "1.04"),
        lesson("Dienstag", "03 09:45 10:30", "Geschichte", "Hr", "2.11"),
        lesson("Dienstag", "05 11:30 12:15", "Chemie", "Ch", "2.22", LessonStatus.SUBSTITUTION),
        // Wednesday: full day with a running lesson, a cancellation and a lunch break
        lesson("Mittwoch", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
        lesson("Mittwoch", "02 08:45 09:30", "Englisch", "Mr", "1.04"),
        lesson("Mittwoch", "03 09:45 10:30", "Physik", "Ab", "3.01"),
        lesson("Mittwoch", "04 10:30 11:15", "Deutsch", "Fr", "1.29"),
        lesson("Mittwoch", "05 11:30 12:15", "Gemeinschaftskunde", "Hr", "2.11"),
        // Period 6 is a free period, so the lunch gap is 12:15–14:20 in every widget.
        lesson("Mittwoch", "08 14:20 15:05", "Biologie", "Bio", "2.22"),
        lesson("Mittwoch", "09 15:10 15:55", "Geschichte", "Hr", "2.11", LessonStatus.CANCELLED),
        // Thursday
        lesson("Donnerstag", "01 07:55 08:40", "Deutsch", "Fr", "1.29"),
        lesson("Donnerstag", "02 08:45 09:30", "Mathematik", "Mül", "2.10"),
        lesson("Donnerstag", "03 09:45 10:30", "Englisch", "Mr", "1.04"),
        lesson("Donnerstag", "05 11:30 12:15", "Physik", "Ab", "3.01"),
        lesson("Donnerstag", "06 12:20 13:05", "Geschichte", "Hr", "2.11"),
        // Friday
        lesson("Freitag", "01 07:55 08:40", "Biologie", "Bio", "2.22"),
        lesson("Freitag", "02 08:45 09:30", "Chemie", "Ch", "2.22"),
        lesson("Freitag", "03 09:45 10:30", "Deutsch", "Fr", "1.29"),
        lesson("Freitag", "04 10:30 11:15", "Gemeinschaftskunde", "Hr", "2.11")
    )

    private fun lesson(
        day: String,
        period: String,
        subject: String,
        teacher: String,
        room: String,
        status: LessonStatus = LessonStatus.NORMAL
    ) = Lesson(
        day = day,
        period = period,
        course = subject,
        subject = subject,
        teacher = teacher,
        room = room,
        status = status,
        date = ""
    )
}
