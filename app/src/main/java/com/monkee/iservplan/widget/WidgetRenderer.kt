package com.monkee.iservplan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.monkee.iservplan.R
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.SubjectColorManager
import com.monkee.iservplan.widget.WidgetScheduleEngine.AlarmPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.BreakPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.NextLessonPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.Tone
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class WidgetKind {
    NEXT_LESSON, TODAY_TIMETABLE, NEXT_BREAK, SCHOOL_ALARM, WEEKLY_TIMETABLE
}

/**
 * Binds pure [WidgetScheduleEngine] results to native RemoteViews layouts.
 * Uses the existing local cache and alarm prefs only; no network, WebView or credentials.
 */
object WidgetRenderer {

    private val SUBJECT_ARGB = intArrayOf(
        0xFF1FBF75.toInt(),
        0xFFFF7A1A.toInt(),
        0xFF6A47FF.toInt(),
        0xFFFF4D8D.toInt(),
        0xFF2D8CFF.toInt(),
        0xFF00B8D9.toInt(),
        0xFFA3D900.toInt()
    )

    private val WEEKDAY_NAMES = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag")

    private val TODAY_ROW_IDS = intArrayOf(
        R.id.today_row_1, R.id.today_row_2, R.id.today_row_3, R.id.today_row_4,
        R.id.today_row_5, R.id.today_row_6, R.id.today_row_7
    )
    private val TODAY_BAR_IDS = intArrayOf(
        R.id.today_bar_1, R.id.today_bar_2, R.id.today_bar_3, R.id.today_bar_4,
        R.id.today_bar_5, R.id.today_bar_6, R.id.today_bar_7
    )
    private val TODAY_START_IDS = intArrayOf(
        R.id.today_time_start_1, R.id.today_time_start_2, R.id.today_time_start_3, R.id.today_time_start_4,
        R.id.today_time_start_5, R.id.today_time_start_6, R.id.today_time_start_7
    )
    private val TODAY_END_IDS = intArrayOf(
        R.id.today_time_end_1, R.id.today_time_end_2, R.id.today_time_end_3, R.id.today_time_end_4,
        R.id.today_time_end_5, R.id.today_time_end_6, R.id.today_time_end_7
    )
    private val TODAY_SUBJECT_IDS = intArrayOf(
        R.id.today_subject_1, R.id.today_subject_2, R.id.today_subject_3, R.id.today_subject_4,
        R.id.today_subject_5, R.id.today_subject_6, R.id.today_subject_7
    )
    private val TODAY_SUBTITLE_IDS = intArrayOf(
        R.id.today_subtitle_1, R.id.today_subtitle_2, R.id.today_subtitle_3, R.id.today_subtitle_4,
        R.id.today_subtitle_5, R.id.today_subtitle_6, R.id.today_subtitle_7
    )
    private val TODAY_STATUS_IDS = intArrayOf(
        R.id.today_status_1, R.id.today_status_2, R.id.today_status_3, R.id.today_status_4,
        R.id.today_status_5, R.id.today_status_6, R.id.today_status_7
    )
    private val WEEKLY_ROW_IDS = intArrayOf(
        R.id.wk_row_1, R.id.wk_row_2, R.id.wk_row_3, R.id.wk_row_4, R.id.wk_row_5
    )
    private val WEEKLY_BAR_IDS = intArrayOf(
        R.id.wk_bar_1, R.id.wk_bar_2, R.id.wk_bar_3, R.id.wk_bar_4, R.id.wk_bar_5
    )
    private val WEEKLY_DAY_IDS = intArrayOf(
        R.id.wk_day_1, R.id.wk_day_2, R.id.wk_day_3, R.id.wk_day_4, R.id.wk_day_5
    )
    private val WEEKLY_DATE_IDS = intArrayOf(
        R.id.wk_date_1, R.id.wk_date_2, R.id.wk_date_3, R.id.wk_date_4, R.id.wk_date_5
    )
    private val WEEKLY_TIME_IDS = intArrayOf(
        R.id.wk_time_1, R.id.wk_time_2, R.id.wk_time_3, R.id.wk_time_4, R.id.wk_time_5
    )
    private val WEEKLY_SUBJECT_IDS = intArrayOf(
        R.id.wk_subject_1, R.id.wk_subject_2, R.id.wk_subject_3, R.id.wk_subject_4, R.id.wk_subject_5
    )
    private val WEEKLY_SUB_IDS = intArrayOf(
        R.id.wk_sub_1, R.id.wk_sub_2, R.id.wk_sub_3, R.id.wk_sub_4, R.id.wk_sub_5
    )

    private data class Pill(val backgroundRes: Int, val textColorRes: Int)

    fun updateAll(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        kind: WidgetKind
    ) {
        val clock = WidgetDemoMode.clock(context)
        val snapshot = WidgetDataRepository.load(context, nowMillis = clock.nowMillis)
        for (appWidgetId in appWidgetIds) {
            runCatching {
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val views = buildViews(context, snapshot, prefs = null, kind, appWidgetId, options, clock.now, clock.zoneId)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }.onFailure {
                android.util.Log.w("WidgetRenderer", "updateAll failed kind=$kind id=$appWidgetId", it)
            }
        }
    }

    fun update(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        kind: WidgetKind
    ) {
        val clock = WidgetDemoMode.clock(context)
        val snapshot = WidgetDataRepository.load(context, nowMillis = clock.nowMillis)
        runCatching {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val views = buildViews(context, snapshot, prefs = null, kind, appWidgetId, options, clock.now, clock.zoneId)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }.onFailure {
            android.util.Log.w("WidgetRenderer", "update failed kind=$kind id=$appWidgetId", it)
        }
    }

    internal fun buildViews(
        context: Context,
        snapshot: WidgetSnapshot,
        prefs: PrefsManager?,
        kind: WidgetKind,
        appWidgetId: Int,
        options: Bundle,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): RemoteViews = when (kind) {
        WidgetKind.NEXT_LESSON -> buildNextLesson(context, snapshot, appWidgetId, options, now, zoneId)
        WidgetKind.TODAY_TIMETABLE -> buildTodayTimetable(context, snapshot, appWidgetId, options, now)
        WidgetKind.NEXT_BREAK -> buildNextBreak(context, snapshot, appWidgetId, options, now, zoneId)
        WidgetKind.SCHOOL_ALARM -> buildSchoolAlarm(context, snapshot, prefs, options, now, zoneId)
        WidgetKind.WEEKLY_TIMETABLE -> buildWeeklyTimetable(context, snapshot, appWidgetId, options, now.toLocalDate())
    }

    // ── Next lesson ───────────────────────────────────────────────────────

    private fun buildNextLesson(
        context: Context,
        snapshot: WidgetSnapshot,
        appWidgetId: Int,
        options: Bundle,
        now: LocalDateTime,
        zoneId: ZoneId
    ): RemoteViews {
        val info = WidgetScheduleEngine.nextLesson(
            lessons = snapshot.lessons,
            now = now,
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val nowMillis = now.atZone(zoneId).toInstant().toEpochMilli()
        val expanded = isExpanded(options)
        val layout = if (expanded) R.layout.widget_next_lesson_expanded else R.layout.widget_next_lesson_compact
        val views = RemoteViews(context.packageName, layout)

        views.setTextViewText(R.id.nl_header_label, "NÄCHSTE STUNDE")
        applyPill(
            context,
            views,
            R.id.nl_status_pill,
            info.statusLabel,
            when (info.phase) {
                NextLessonPhase.IN_CLASS -> Tone.GREEN
                NextLessonPhase.CANCELLED -> Tone.RED
                NextLessonPhase.NO_SCHEDULE -> Tone.AMBER
                NextLessonPhase.SCHOOL_FINISHED -> Tone.MUTED
                else -> Tone.COBALT
            }
        )
        val subjectBarColor = when {
            info.phase == NextLessonPhase.CANCELLED -> color(context, R.color.widget_red)
            info.focusLesson != null -> subjectColor(context, snapshot, info.focusLesson.courseKey)
            else -> color(context, R.color.widget_muted)
        }
        views.setInt(R.id.nl_subject_bar, "setBackgroundColor", subjectBarColor)
        views.setTextViewText(R.id.nl_subject, info.subject)
        views.setTextViewTextSize(
            R.id.nl_subject,
            TypedValue.COMPLEX_UNIT_SP,
            nextLessonSubjectSizeSp(info.subject, expanded)
        )
        views.setTextViewText(R.id.nl_detail, info.detail)
        views.setTextViewText(R.id.nl_time, info.timeText)
        views.setTextViewText(R.id.nl_time_caption, info.timeCaption)
        views.setTextColor(R.id.nl_time, color(context, R.color.widget_cobalt))

        val footer = withStalePrefix(info.footerText, snapshot.isStale)
        if (footer.isBlank()) {
            views.setViewVisibility(R.id.nl_footer, View.GONE)
        } else {
            views.setViewVisibility(R.id.nl_footer, View.VISIBLE)
            views.setTextViewText(R.id.nl_footer, footer)
        }

        bindCountdown(
            views = views,
            viewId = R.id.nl_countdown,
            targetEpochMillis = info.countdownTargetEpochMillis,
            prefix = info.countdownLabel ?: "noch",
            nowMillis = nowMillis
        )

        val percent = info.progressPercent
        if (expanded && percent != null) {
            views.setViewVisibility(R.id.nl_progress_wrap, View.VISIBLE)
            views.setTextViewText(R.id.nl_progress_label, "FORTSCHRITT")
            views.setTextViewText(R.id.nl_progress_percent, "$percent %")
            views.setProgressBar(R.id.nl_progress, 100, percent, false)
        } else {
            views.setViewVisibility(R.id.nl_progress_wrap, View.GONE)
        }

        val focusDay = planDayForDate(info.focusDate ?: now.toLocalDate())
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(context, focusDay, 6100 + (appWidgetId and 0x3F))
        )
        return views
    }

    // ── Today's timetable ─────────────────────────────────────────────────

    private fun buildTodayTimetable(
        context: Context,
        snapshot: WidgetSnapshot,
        appWidgetId: Int,
        options: Bundle,
        now: LocalDateTime
    ): RemoteViews {
        val today = now.toLocalDate()
        val data = WidgetScheduleEngine.todayTimetable(
            lessons = snapshot.lessons,
            now = now,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val views = RemoteViews(context.packageName, R.layout.widget_today_timetable)
        val heightDp = heightDp(options)
        val maxRows = if (heightDp <= 0) 5 else ((heightDp - 62) / 35).coerceIn(1, 7)

        views.setTextViewText(R.id.today_day_label, data.dayTitle.uppercase())
        views.setTextViewText(R.id.today_date_label, "${weekdayShort(today)}, ${data.dateLabel}")
        views.setTextViewText(R.id.today_header_badge, data.headerBadge)
        applyPill(
            context,
            views,
            R.id.today_header_badge,
            data.headerBadge,
            when (data.headerBadge) {
                "LÄUFT" -> Tone.GREEN
                "KEIN PLAN" -> Tone.AMBER
                "FEIERABEND" -> Tone.MUTED
                else -> Tone.COBALT
            }
        )
        views.setViewVisibility(R.id.today_stale_badge, if (snapshot.isStale) View.VISIBLE else View.GONE)

        val refresh = WidgetNavigation.refreshPendingIntent(context, appWidgetId)
        views.setOnClickPendingIntent(R.id.today_refresh, refresh)
        val planDay = planDayForDate(today)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(context, planDay, 6300 + (appWidgetId and 0x3F))
        )

        val items = data.items
        val rowsToShow = items.size.coerceAtMost(maxRows)
        val availableHeightDp = if (heightDp <= 0) 5 * 35 else (heightDp - 62).coerceAtLeast(rowsToShow * 35)
        val rowHeightDp = if (rowsToShow > 0) (availableHeightDp / rowsToShow).coerceIn(34, 58) else 34
        val rowHeightPx = (rowHeightDp * context.resources.displayMetrics.density + 0.5f).toInt()
        for (index in 1..7) {
            if (index > rowsToShow) {
                views.setViewVisibility(TODAY_ROW_IDS[index - 1], View.GONE)
                continue
            }
            val item = items[index - 1]
            views.setViewVisibility(TODAY_ROW_IDS[index - 1], View.VISIBLE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setViewLayoutHeight(
                    TODAY_ROW_IDS[index - 1],
                    rowHeightPx.toFloat(),
                    TypedValue.COMPLEX_UNIT_PX
                )
            }
            bindTodayRow(context, views, index, item, snapshot, planDay)
        }

        if (items.isEmpty()) {
            views.setViewVisibility(R.id.today_list_top_spacer, View.GONE)
            views.setViewVisibility(R.id.today_spacer, View.GONE)
            views.setViewVisibility(R.id.today_empty, View.VISIBLE)
            views.setTextViewText(R.id.today_empty_title, data.emptyTitle)
            views.setTextViewText(R.id.today_empty_subtitle, withStalePrefix(data.emptySubtitle, snapshot.isStale))
        } else {
            views.setViewVisibility(R.id.today_list_top_spacer, View.VISIBLE)
            views.setViewVisibility(R.id.today_spacer, View.VISIBLE)
            views.setViewVisibility(R.id.today_empty, View.GONE)
        }
        return views
    }

    private fun bindTodayRow(
        context: Context,
        views: RemoteViews,
        index: Int,
        item: WidgetScheduleEngine.TodayTimetableItem,
        snapshot: WidgetSnapshot,
        planDay: String
    ) {
        val rowId = TODAY_ROW_IDS[index - 1]
        val barId = TODAY_BAR_IDS[index - 1]
        val startId = TODAY_START_IDS[index - 1]
        val endId = TODAY_END_IDS[index - 1]
        val subjectId = TODAY_SUBJECT_IDS[index - 1]
        val subtitleId = TODAY_SUBTITLE_IDS[index - 1]
        val statusId = TODAY_STATUS_IDS[index - 1]

        views.setInt(
            rowId,
            "setBackgroundResource",
            if (item.isCurrent) R.drawable.widget_row_current else android.R.color.transparent
        )
        val barColor = when {
            item.isCancelled -> color(context, R.color.widget_red)
            item.kind == WidgetScheduleEngine.TodayItemKind.FREE -> color(context, R.color.widget_muted)
            else -> subjectColor(context, snapshot, item.courseKey)
        }
        views.setInt(barId, "setBackgroundColor", barColor)

        views.setTextViewText(startId, item.startTime)
        views.setTextViewText(endId, item.endTime)
        views.setTextViewText(subjectId, item.subject)
        views.setTextViewText(subtitleId, item.subtitle)

        val isFree = item.kind == WidgetScheduleEngine.TodayItemKind.FREE
        views.setTextColor(
            startId,
            color(
                context,
                if (item.isCancelled || isFree) R.color.widget_ink_secondary else R.color.widget_ink
            )
        )
        views.setTextColor(
            subjectId,
            color(
                context,
                when {
                    isFree -> R.color.widget_free_ink
                    item.isCancelled -> R.color.widget_ink_secondary
                    else -> R.color.widget_ink
                }
            )
        )
        views.setTextColor(subtitleId, color(context, R.color.widget_ink_secondary))

        val statusLabel = item.statusLabel
        if (statusLabel.isNullOrBlank()) {
            views.setViewVisibility(statusId, View.GONE)
        } else {
            views.setViewVisibility(statusId, View.VISIBLE)
            applyPill(context, views, statusId, statusLabel, item.statusTone)
        }

        views.setOnClickPendingIntent(
            rowId,
            WidgetNavigation.planPendingIntent(context, planDay, 6300 + (planDay.hashCode() and 0x3F))
        )
    }

    // ── Next break ────────────────────────────────────────────────────────

    /**
     * RemoteViews cannot apply TextView auto-size on every launcher, so long subjects step down
     * in size before they would be ellipsized next to the fixed-width time column.
     */
    private fun nextLessonSubjectSizeSp(subject: String, expanded: Boolean): Float {
        val length = subject.length.coerceAtLeast(1)
        val raw = if (expanded) 240f / length else 150f / length
        val min = if (expanded) 13.5f else 12.5f
        val max = if (expanded) 24f else 20f
        val clamped = raw.coerceIn(min, max)
        return kotlin.math.round(clamped * 2f) / 2f
    }

    private fun buildNextBreak(
        context: Context,
        snapshot: WidgetSnapshot,
        appWidgetId: Int,
        options: Bundle,
        now: LocalDateTime,
        zoneId: ZoneId
    ): RemoteViews {
        val info = WidgetScheduleEngine.nextBreak(
            lessons = snapshot.lessons,
            now = now,
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val nowMillis = now.atZone(zoneId).toInstant().toEpochMilli()
        val expanded = isExpanded(options)
        val layout = if (expanded) R.layout.widget_next_break_expanded else R.layout.widget_next_break_compact
        val views = RemoteViews(context.packageName, layout)

        views.setTextViewText(R.id.nb_header_label, "NÄCHSTE PAUSE")
        applyPill(
            context,
            views,
            R.id.nb_status_pill,
            info.statusLabel,
            when (info.phase) {
                BreakPhase.ACTIVE -> Tone.GREEN
                BreakPhase.UPCOMING -> Tone.COBALT
                BreakPhase.NO_SCHEDULE -> Tone.AMBER
                BreakPhase.NO_BREAK, BreakPhase.FINISHED -> Tone.MUTED
                BreakPhase.NO_SCHOOL_DAY -> Tone.COBALT
            }
        )
        views.setTextViewText(R.id.nb_title, info.title)
        val staleInDetail = expanded && info.detailText.isNotBlank()
        val duration = when {
            info.durationText.isBlank() && snapshot.isStale && !staleInDetail -> "Cache alt"
            info.durationText.isBlank() -> ""
            snapshot.isStale && !staleInDetail -> "${info.durationText} · Cache alt"
            else -> info.durationText
        }
        views.setTextViewText(R.id.nb_duration, duration)
        views.setTextViewText(R.id.nb_main_time, info.timeText)
        views.setTextViewText(R.id.nb_time_caption, info.timeCaption)
        views.setTextViewText(R.id.nb_next_text, info.nextText)

        bindCountdown(
            views = views,
            viewId = R.id.nb_countdown,
            targetEpochMillis = info.countdownTargetEpochMillis,
            prefix = info.countdownLabel ?: "in",
            nowMillis = nowMillis
        )

        if (expanded && info.detailText.isNotBlank()) {
            views.setViewVisibility(R.id.nb_detail_text, View.VISIBLE)
            views.setTextViewText(R.id.nb_detail_text, withStalePrefix(info.detailText, snapshot.isStale))
        } else {
            views.setViewVisibility(R.id.nb_detail_text, View.GONE)
        }

        val focusDay = planDayForDate(info.focusDate ?: now.toLocalDate())
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(context, focusDay, 6500 + (appWidgetId and 0x3F))
        )
        return views
    }

    // ── School alarm ──────────────────────────────────────────────────────

    private fun buildSchoolAlarm(
        context: Context,
        snapshot: WidgetSnapshot,
        prefs: PrefsManager?,
        options: Bundle,
        now: LocalDateTime,
        zoneId: ZoneId
    ): RemoteViews {
        val alarm = WidgetDemoMode.alarmInputs(context) { prefs ?: PrefsManager(context) }
        val info = WidgetScheduleEngine.alarmInfo(
            lessons = snapshot.lessons,
            now = now,
            alarmEnabled = alarm.alarmEnabled,
            leadMinutes = alarm.leadMinutes,
            exactAlarmAllowed = alarm.exactAlarmAllowed,
            alarmArmedInSystem = alarm.alarmArmedInSystem,
            fullScreenAllowed = alarm.fullScreenAllowed,
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val expanded = isExpanded(options)
        val layout = if (expanded) R.layout.widget_school_alarm_expanded else R.layout.widget_school_alarm_compact
        val views = RemoteViews(context.packageName, layout)

        views.setTextViewText(R.id.al_header_label, "SCHULWECKER")
        applyPill(
            context,
            views,
            R.id.al_status_pill,
            info.statusLabel,
            when (info.phase) {
                AlarmPhase.SCHEDULED -> Tone.GREEN
                AlarmPhase.DISABLED, AlarmPhase.NO_UPCOMING_LESSON -> Tone.MUTED
                AlarmPhase.PERMISSION_MISSING, AlarmPhase.NOT_ARMED -> Tone.AMBER
            }
        )
        views.setTextViewText(R.id.al_main_time, info.wakeTime)
        views.setTextViewText(R.id.al_time_caption, info.wakeCaption)
        views.setTextViewText(R.id.al_tomorrow_label, if (expanded) info.tomorrowLabel else "MORGEN")
        views.setTextViewText(R.id.al_tomorrow_text, info.tomorrowText)

        views.setTextColor(
            R.id.al_main_time,
            color(
                context,
                if (info.isActuallyScheduled) R.color.widget_ink else R.color.widget_ink_secondary
            )
        )
        val detail = withStalePrefix(info.detailText, snapshot.isStale)
        if (detail.isBlank()) {
            views.setViewVisibility(R.id.al_detail_text, View.GONE)
        } else {
            views.setViewVisibility(R.id.al_detail_text, View.VISIBLE)
            views.setTextViewText(R.id.al_detail_text, detail)
            views.setTextColor(
                R.id.al_detail_text,
                color(
                    context,
                    when (info.phase) {
                        AlarmPhase.PERMISSION_MISSING, AlarmPhase.NOT_ARMED -> R.color.widget_red
                        AlarmPhase.DISABLED, AlarmPhase.NO_UPCOMING_LESSON -> R.color.widget_ink_secondary
                        AlarmPhase.SCHEDULED -> R.color.widget_ink_secondary
                    }
                )
            )
        }

        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.alarmSettingsPendingIntent(context)
        )
        return views
    }

    // ── Weekly timetable ──────────────────────────────────────────────────

    private fun buildWeeklyTimetable(
        context: Context,
        snapshot: WidgetSnapshot,
        appWidgetId: Int,
        options: Bundle,
        today: LocalDate
    ): RemoteViews {
        val data = WidgetScheduleEngine.weeklyTimetable(
            lessons = snapshot.lessons,
            now = today,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val views = RemoteViews(context.packageName, R.layout.widget_weekly_timetable)
        val weekTitle = if (data.isNextWeek) "NÄCHSTE WOCHE" else "WOCHE"
        val abSuffix = if (snapshot.wednesdayAbConfig.enabled) {
            val weekType = AbWeekCalendar.getWeekType(data.days.first().date, snapshot.holidays)
            " · ${weekType.name}"
        } else {
            ""
        }
        views.setTextViewText(R.id.wk_title, weekTitle + abSuffix)
        views.setTextViewText(R.id.wk_range, data.rangeLabel)
        views.setViewVisibility(R.id.wk_stale_badge, if (snapshot.isStale) View.VISIBLE else View.GONE)

        views.setOnClickPendingIntent(
            R.id.wk_refresh,
            WidgetNavigation.refreshPendingIntent(context, appWidgetId)
        )
        val todayPlanDay = planDayForDate(today)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(context, todayPlanDay, 6700 + (appWidgetId and 0x3F))
        )

        val heightDp = heightDp(options)
        val rowHeightPx = if (heightDp > 0) {
            val rowHeightDp = ((heightDp - 63).coerceAtLeast(5 * 31)).toFloat() / 5f
            (rowHeightDp * context.resources.displayMetrics.density + 0.5f).toInt()
        } else {
            (50f * context.resources.displayMetrics.density + 0.5f).toInt()
        }
        for (index in 1..5) {
            val day = data.days[index - 1]
            val rowId = WEEKLY_ROW_IDS[index - 1]
            val barId = WEEKLY_BAR_IDS[index - 1]
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setViewLayoutHeight(rowId, rowHeightPx.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            }
            val dayId = WEEKLY_DAY_IDS[index - 1]
            val dateId = WEEKLY_DATE_IDS[index - 1]
            val timeId = WEEKLY_TIME_IDS[index - 1]
            val subjectId = WEEKLY_SUBJECT_IDS[index - 1]
            val subId = WEEKLY_SUB_IDS[index - 1]

            views.setInt(
                rowId,
                "setBackgroundResource",
                if (day.isToday) R.drawable.widget_row_current else android.R.color.transparent
            )
            views.setInt(
                barId,
                "setBackgroundColor",
                if (day.isFree) color(context, R.color.widget_transparent) else subjectColor(context, snapshot, day.courseKey)
            )
            views.setInt(
                dayId,
                "setBackgroundResource",
                if (day.isToday) R.drawable.widget_pill_cobalt else android.R.color.transparent
            )
            views.setTextViewText(dayId, day.dayShort)
            views.setTextColor(
                dayId,
                color(context, if (day.isToday || !day.isFree) R.color.widget_cobalt else R.color.widget_ink_secondary)
            )
            views.setTextViewText(dateId, day.dayNumber)
            views.setTextColor(dateId, color(context, R.color.widget_ink_secondary))
            views.setTextViewText(timeId, day.timeText)
            views.setTextColor(
                timeId,
                color(context, if (day.isFree) R.color.widget_ink_secondary else R.color.widget_ink)
            )
            views.setTextViewText(subjectId, day.subject)
            views.setTextColor(
                subjectId,
                color(context, if (day.isHoliday) R.color.widget_ink_secondary else R.color.widget_ink)
            )
            views.setTextViewText(subId, day.subline)
            views.setTextColor(
                subId,
                color(
                    context,
                    when {
                        day.hasCancellation -> R.color.widget_red
                        day.hasChange -> R.color.widget_orange
                        else -> R.color.widget_ink_secondary
                    }
                )
            )
            views.setOnClickPendingIntent(
                rowId,
                WidgetNavigation.planPendingIntent(
                    context,
                    WEEKDAY_NAMES[index - 1],
                    6800 + index
                )
            )
        }
        return views
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private fun bindCountdown(
        views: RemoteViews,
        viewId: Int,
        targetEpochMillis: Long?,
        prefix: String,
        nowMillis: Long
    ) {
        if (targetEpochMillis == null) {
            views.setViewVisibility(viewId, View.GONE)
            return
        }
        val remaining = (targetEpochMillis - nowMillis).coerceAtLeast(0L)
        val base = SystemClock.elapsedRealtime() + remaining
        views.setViewVisibility(viewId, View.VISIBLE)
        views.setChronometer(viewId, base, "$prefix %s", true)
    }

    private fun applyPill(context: Context, views: RemoteViews, viewId: Int, label: String, tone: Tone) {
        val pill = when (tone) {
            Tone.COBALT -> Pill(R.drawable.widget_pill_cobalt, R.color.widget_cobalt)
            Tone.GREEN -> Pill(R.drawable.widget_pill_green, R.color.widget_green)
            Tone.ORANGE -> Pill(R.drawable.widget_pill_orange, R.color.widget_orange)
            Tone.RED -> Pill(R.drawable.widget_pill_red, R.color.widget_red)
            Tone.AMBER -> Pill(R.drawable.widget_pill_amber, R.color.widget_amber)
            Tone.MUTED, Tone.NONE -> Pill(R.drawable.widget_pill_muted, R.color.widget_muted)
        }
        views.setTextViewText(viewId, label)
        views.setInt(viewId, "setBackgroundResource", pill.backgroundRes)
        views.setTextColor(viewId, color(context, pill.textColorRes))
    }

    private fun isExpanded(options: Bundle): Boolean {
        // Expanded cards need this height for title, time, countdown and progress.
        // A wide but short widget stays compact so its content is not clipped.
        return heightDp(options) >= 160
    }

    private fun widthDp(options: Bundle): Int =
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).coerceAtLeast(0)

    private fun heightDp(options: Bundle): Int =
        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).coerceAtLeast(0)

    private fun color(context: Context, resId: Int): Int = ContextCompat.getColor(context, resId)

    private fun subjectColor(context: Context, snapshot: WidgetSnapshot, courseKey: String): Int {
        if (courseKey.isBlank()) return color(context, R.color.widget_muted)
        val index = SubjectColorManager.getPaletteIndex(courseKey, snapshot.subjectColorMap)
            .coerceIn(0, SUBJECT_ARGB.lastIndex)
        return SUBJECT_ARGB[index]
    }

    private fun withStalePrefix(text: String, stale: Boolean): String {
        if (!stale) return text
        return if (text.isBlank()) "Cache alt" else "Cache alt · $text"
    }

    private fun planDayForDate(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Montag"
        DayOfWeek.TUESDAY -> "Dienstag"
        DayOfWeek.WEDNESDAY -> "Mittwoch"
        DayOfWeek.THURSDAY -> "Donnerstag"
        DayOfWeek.FRIDAY -> "Freitag"
        DayOfWeek.SATURDAY -> "Samstag"
        DayOfWeek.SUNDAY -> "Montag"
    }

    private fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Mo"
        DayOfWeek.TUESDAY -> "Di"
        DayOfWeek.WEDNESDAY -> "Mi"
        DayOfWeek.THURSDAY -> "Do"
        DayOfWeek.FRIDAY -> "Fr"
        DayOfWeek.SATURDAY -> "Sa"
        DayOfWeek.SUNDAY -> "So"
    }
}
