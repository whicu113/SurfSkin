package com.monkee.iservplan.widget

import android.content.Context
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.WednesdayAbConfig

/**
 * Read-only snapshot of the existing local timetable cache for widget rendering.
 * It never starts a WebView, reads cookies or contacts the network.
 */
data class WidgetSnapshot(
    val lessons: List<Lesson>,
    val hasCourses: Boolean,
    val hasCache: Boolean,
    val planDate: String,
    val cachedAtMillis: Long,
    val wednesdayAbConfig: WednesdayAbConfig,
    val holidays: List<HolidayPeriod>,
    val subjectColorMap: Map<String, Int>,
    val isStale: Boolean
)

object WidgetDataRepository {

    fun load(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        prefs: PrefsManager = PrefsManager(context)
    ): WidgetSnapshot {
        if (WidgetDemoMode.isEnabled(context)) return WidgetDemoMode.snapshot()
        val courses = prefs.courses
        val hasCourses = courses.isNotEmpty()
        val rawJson = prefs.cachedWeeklyLessonsJson
        val lessons = if (rawJson.isBlank() || rawJson.trim() == "[]") {
            emptyList()
        } else {
            PlanParser.parseWeeklyLessons(rawJson)
        }
        val hasCache = hasCourses && lessons.isNotEmpty()
        val savedAt = prefs.cachedWeeklyLessonsSavedMillis.takeIf { it > 0L }
            ?: prefs.lastBackgroundSyncMillis.takeIf { it > 0L }
            ?: 0L
        return WidgetSnapshot(
            lessons = lessons,
            hasCourses = hasCourses,
            hasCache = hasCache,
            planDate = prefs.cachedPlanDate,
            cachedAtMillis = savedAt,
            wednesdayAbConfig = prefs.wednesdayAbConfig,
            holidays = prefs.holidays.ifEmpty { AbWeekCalendar.DEFAULT_HOLIDAYS },
            subjectColorMap = prefs.subjectColorMap,
            // Unknown age is treated as stale: never present an old cache as fresh.
            isStale = hasCache && (savedAt <= 0L || WidgetScheduleEngine.isCacheStale(savedAt, nowMillis))
        )
    }
}
