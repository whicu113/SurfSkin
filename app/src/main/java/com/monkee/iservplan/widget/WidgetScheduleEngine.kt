package com.monkee.iservplan.widget

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Pure schedule calculations for the launcher widgets.
 *
 * All timetable input comes from the existing cached weekly lessons. Time parsing, display merging,
 * A/B-week filtering and holiday handling reuse [PlanParser] and [AbWeekCalendar] so widgets never
 * maintain a second timetable implementation.
 */
object WidgetScheduleEngine {

    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.")
    private const val LUNCH_START_MINUTE = 13 * 60 + 5   // 13:05 (Period 7)
    private const val LUNCH_END_MINUTE = 14 * 60 + 20    // 14:20
    private const val REGULAR_BREAK_MAX_MINUTES = 20
    private const val STALE_AFTER_MILLIS = 24L * 60L * 60L * 1000L

    enum class GapKind(val title: String, val shortLabel: String) {
        REGULAR_BREAK("Pause", "PAUSE"),
        LUNCH_BREAK("Mittagspause", "MITTAG"),
        FREE_PERIOD("Freistunde", "FREI")
    }

    enum class Tone { NONE, COBALT, GREEN, ORANGE, RED, AMBER, MUTED }

    data class TimedLesson(
        val lesson: Lesson,
        val date: LocalDate,
        val startMinute: Int,
        val endMinute: Int,
        val startTime: String,
        val endTime: String,
        val periodLabel: String,
        val periodCount: Int = 1
    ) {
        val startSecond: Int get() = startMinute * 60
        val endSecond: Int get() = endMinute * 60
        val isCancelled: Boolean get() = lesson.status == LessonStatus.CANCELLED
        val subject: String get() = cleanText(lesson.subject).ifBlank { cleanText(lesson.course) }.ifBlank { "Unterricht" }
        val teacher: String get() = cleanText(lesson.teacher)
        val room: String get() = cleanText(lesson.room)
        val teacherRoom: String get() = listOf(teacher, room).filter { it.isNotBlank() }.joinToString(" · ")
        val courseKey: String get() = cleanText(lesson.course).ifBlank { subject }
        val statusLabel: String? get() = widgetStatusLabel(lesson.status)
        val statusTone: Tone
            get() = when (lesson.status) {
                LessonStatus.CANCELLED -> Tone.RED
                LessonStatus.SUBSTITUTION -> Tone.ORANGE
                LessonStatus.ROOM_CHANGE, LessonStatus.SHIFTED, LessonStatus.EVA -> Tone.COBALT
                LessonStatus.NORMAL -> Tone.NONE
            }
    }

    // ── Next lesson ───────────────────────────────────────────────────────

    enum class NextLessonPhase {
        BEFORE_SCHOOL, IN_CLASS, BREAK, FREE_PERIOD, CANCELLED,
        SCHOOL_FINISHED, NO_SCHOOL_DAY, NO_SCHEDULE
    }

    data class NextLessonInfo(
        val phase: NextLessonPhase,
        val statusLabel: String,
        val subject: String,
        val detail: String,
        val timeText: String,
        val timeCaption: String,
        val countdownLabel: String?,
        val countdownTargetEpochMillis: Long?,
        val footerText: String,
        val progressPercent: Int?,
        val gapKind: GapKind? = null,
        val focusLesson: TimedLesson? = null,
        val focusDate: LocalDate? = null
    )

    fun nextLesson(
        lessons: List<Lesson>,
        now: LocalDateTime,
        zoneId: ZoneId = ZoneId.systemDefault(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        hasCourses: Boolean = true,
        hasCache: Boolean = true
    ): NextLessonInfo {
        if (!hasCourses || !hasCache) {
            return NextLessonInfo(
                phase = NextLessonPhase.NO_SCHEDULE,
                statusLabel = "KEIN PLAN",
                subject = "Kein Plan",
                detail = if (!hasCourses) "Kurse in SurfSkin wählen" else "In SurfSkin aktualisieren",
                timeText = "—",
                timeCaption = "",
                countdownLabel = null,
                countdownTargetEpochMillis = null,
                footerText = "Tippen zum Öffnen",
                progressPercent = null
            )
        }

        val today = now.toLocalDate()
        val rawToday = PlanParser.lessonsForDate(lessons, today, wednesdayAbConfig, holidays)
        val allBlocks = mergedBlocks(rawToday, today, includeCancelled = true)
        val activeBlocks = mergedBlocks(rawToday, today, includeCancelled = false)
        val nowSecond = now.toLocalTime().toSecondOfDay()
        val current = activeBlocks.firstOrNull { nowSecond >= it.startSecond && nowSecond < it.endSecond }

        if (current != null) {
            val nextToday = activeBlocks.firstOrNull { it.startSecond >= current.endSecond }
            val future = if (nextToday == null) findNextActive(lessons, today.plusDays(1), wednesdayAbConfig, holidays) else null
            val total = (current.endSecond - current.startSecond).coerceAtLeast(1)
            val elapsed = (nowSecond - current.startSecond).coerceIn(0, total)
            val percent = ((elapsed * 100.0) / total).toInt().coerceIn(0, 100)
            val footer = when {
                nextToday != null -> "Danach: ${nextToday.subject} · ${nextToday.startTime}"
                future != null -> "${relativeDayLabel(future.first, today)} ${future.second.startTime} · ${future.second.subject}"
                else -> "Letzte Stunde"
            }
            return NextLessonInfo(
                phase = NextLessonPhase.IN_CLASS,
                statusLabel = "LÄUFT",
                subject = current.subject,
                detail = focusDetail(current),
                timeText = current.endTime,
                timeCaption = "bis",
                countdownLabel = "noch",
                countdownTargetEpochMillis = epoch(today, current.endMinute, zoneId),
                footerText = footer,
                progressPercent = percent,
                focusLesson = current,
                focusDate = today
            )
        }

        val nextChronological = allBlocks.firstOrNull { it.endSecond > nowSecond }
        if (nextChronological != null && nextChronological.isCancelled) {
            val nextActiveToday = activeBlocks.firstOrNull { it.startSecond >= nextChronological.endSecond }
            val future = if (nextActiveToday == null) findNextActive(lessons, today.plusDays(1), wednesdayAbConfig, holidays) else null
            val nextActive = nextActiveToday ?: future?.second
            val nextDate = nextActiveToday?.date ?: future?.first
            val nextActiveStartMinute = nextActive?.takeIf { nextDate == today }?.startMinute
            val gapKind = gapBefore(nextChronological, activeBlocks, nowSecond, today)
            val footer = when {
                nextActiveToday != null -> "${nextActiveToday.startTime} · ${nextActiveToday.subject}"
                future != null -> "${relativeDayLabel(future.first, today)} ${future.second.startTime} · ${future.second.subject}"
                else -> "Kein Unterricht mehr"
            }
            return NextLessonInfo(
                phase = NextLessonPhase.CANCELLED,
                statusLabel = "ENTFALL",
                subject = nextChronological.subject,
                detail = nextChronological.teacherRoom.ifBlank { "—" },
                timeText = nextChronological.startTime,
                timeCaption = "Entfall",
                countdownLabel = if (nextActiveStartMinute != null) "in" else null,
                countdownTargetEpochMillis = nextActiveStartMinute?.let { epoch(today, it, zoneId) },
                footerText = footer,
                progressPercent = null,
                gapKind = gapKind,
                focusLesson = nextChronological,
                focusDate = today
            )
        }

        val nextActiveToday = activeBlocks.firstOrNull { it.startSecond > nowSecond }
        if (nextActiveToday != null) {
            // Include cancelled blocks: after a cancelled first period the day has already started,
            // so the time until the first real lesson is a break/free period, not "before school".
            val previous = allBlocks.lastOrNull {
                it.endSecond <= nowSecond && it.startSecond < nextActiveToday.startSecond
            }
            val gapKind = if (previous != null) classifyGap(previous.endMinute, nextActiveToday.startMinute) else null
            val isBreak = gapKind != null && gapKind != GapKind.FREE_PERIOD
            if (gapKind != null) {
                val nextAfter = activeBlocks.firstOrNull { it.startSecond >= nextActiveToday.endSecond }
                val future = if (nextAfter == null) findNextActive(lessons, today.plusDays(1), wednesdayAbConfig, holidays) else null
                val footer = when {
                    nextAfter != null -> "Danach: ${nextAfter.subject} · ${nextAfter.startTime}"
                    future != null -> "${relativeDayLabel(future.first, today)} ${future.second.startTime} · ${future.second.subject}"
                    else -> "Danach: Schulschluss"
                }
                return NextLessonInfo(
                    phase = if (isBreak) NextLessonPhase.BREAK else NextLessonPhase.FREE_PERIOD,
                    statusLabel = gapKind.shortLabel,
                    subject = nextActiveToday.subject,
                    detail = focusDetail(nextActiveToday),
                    timeText = nextActiveToday.startTime,
                    timeCaption = "Beginn",
                    countdownLabel = "noch",
                    countdownTargetEpochMillis = epoch(today, nextActiveToday.startMinute, zoneId),
                    footerText = "${gapKind.title} bis ${nextActiveToday.startTime}",
                    progressPercent = null,
                    gapKind = gapKind,
                    focusLesson = nextActiveToday,
                    focusDate = today
                )
            }

            // Before the first lesson of the day. Show the next active block, even if earlier blocks are cancelled.
            val futureAfter = activeBlocks.firstOrNull { it.startSecond >= nextActiveToday.endSecond }
                ?: findNextActive(lessons, today.plusDays(1), wednesdayAbConfig, holidays)?.second
            val footer = if (futureAfter != null) {
                "Danach: ${futureAfter.subject} · ${futureAfter.startTime}"
            } else {
                "Erste Stunde"
            }
            return NextLessonInfo(
                phase = NextLessonPhase.BEFORE_SCHOOL,
                statusLabel = "VOR SCHULE",
                subject = nextActiveToday.subject,
                detail = focusDetail(nextActiveToday),
                timeText = nextActiveToday.startTime,
                timeCaption = "Beginn",
                countdownLabel = "noch",
                countdownTargetEpochMillis = epoch(today, nextActiveToday.startMinute, zoneId),
                footerText = footer,
                progressPercent = null,
                focusLesson = nextActiveToday,
                focusDate = today
            )
        }

        // No active lesson left today.
        val future = findNextActive(lessons, today.plusDays(1), wednesdayAbConfig, holidays)
        if (activeBlocks.isNotEmpty() && nowSecond >= activeBlocks.last().endSecond) {
            return if (future != null) {
                NextLessonInfo(
                    phase = NextLessonPhase.SCHOOL_FINISHED,
                    statusLabel = "FEIERABEND",
                    subject = future.second.subject,
                    detail = focusDetail(future.second),
                    timeText = future.second.startTime,
                    timeCaption = relativeDayLabel(future.first, today),
                    countdownLabel = null,
                    countdownTargetEpochMillis = null,
                    footerText = "Nächste Stunde",
                    progressPercent = null,
                    focusLesson = future.second,
                    focusDate = future.first
                )
            } else {
                NextLessonInfo(
                    phase = NextLessonPhase.SCHOOL_FINISHED,
                    statusLabel = "FEIERABEND",
                    subject = "Schulschluss",
                    detail = "Kein weiterer Unterricht im Plan",
                    timeText = "—",
                    timeCaption = "",
                    countdownLabel = null,
                    countdownTargetEpochMillis = null,
                    footerText = "",
                    progressPercent = null
                )
            }
        }

        val reason = noSchoolReason(today, holidays, rawToday)
        return if (future != null) {
            NextLessonInfo(
                phase = NextLessonPhase.NO_SCHOOL_DAY,
                statusLabel = reason.uppercase(),
                subject = future.second.subject,
                detail = focusDetail(future.second),
                timeText = future.second.startTime,
                timeCaption = relativeDayLabel(future.first, today),
                countdownLabel = null,
                countdownTargetEpochMillis = null,
                footerText = "Nächste Stunde",
                progressPercent = null,
                focusLesson = future.second,
                focusDate = future.first
            )
        } else {
            NextLessonInfo(
                phase = NextLessonPhase.NO_SCHOOL_DAY,
                statusLabel = reason.uppercase(),
                subject = reason,
                detail = "Kein Unterricht im aktuellen Plan",
                timeText = "—",
                timeCaption = "",
                countdownLabel = null,
                countdownTargetEpochMillis = null,
                footerText = "",
                progressPercent = null
            )
        }
    }

    // ── Next break ────────────────────────────────────────────────────────

    enum class BreakPhase { ACTIVE, UPCOMING, NO_BREAK, FINISHED, NO_SCHOOL_DAY, NO_SCHEDULE }

    data class BreakWidgetInfo(
        val phase: BreakPhase,
        val statusLabel: String,
        val title: String,
        val timeText: String,
        val timeCaption: String,
        val durationText: String,
        val countdownLabel: String?,
        val countdownTargetEpochMillis: Long?,
        val nextText: String,
        val detailText: String,
        val gapKind: GapKind?,
        val focusDate: LocalDate?
    )

    private data class GapWindow(
        val previous: TimedLesson,
        val next: TimedLesson,
        val date: LocalDate,
        val startMinute: Int,
        val endMinute: Int,
        val durationMinutes: Int,
        val kind: GapKind
    )

    fun nextBreak(
        lessons: List<Lesson>,
        now: LocalDateTime,
        zoneId: ZoneId = ZoneId.systemDefault(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        hasCourses: Boolean = true,
        hasCache: Boolean = true
    ): BreakWidgetInfo {
        if (!hasCourses || !hasCache) {
            return BreakWidgetInfo(
                phase = BreakPhase.NO_SCHEDULE,
                statusLabel = "KEIN PLAN",
                title = "Kein Plan",
                timeText = "—",
                timeCaption = "",
                durationText = "",
                countdownLabel = null,
                countdownTargetEpochMillis = null,
                nextText = if (!hasCourses) "Kurse in SurfSkin wählen" else "In SurfSkin aktualisieren",
                detailText = "",
                gapKind = null,
                focusDate = null
            )
        }

        val today = now.toLocalDate()
        val rawToday = PlanParser.lessonsForDate(lessons, today, wednesdayAbConfig, holidays)
        val active = mergedBlocks(rawToday, today, includeCancelled = false)
        val nowSecond = now.toLocalTime().toSecondOfDay()

        if (active.size >= 2) {
            val gaps = buildGaps(active, today)
            val activeGap = gaps.firstOrNull { g ->
                nowSecond >= g.startMinute * 60 && nowSecond < g.endMinute * 60
            }
            if (activeGap != null) {
                return activeBreakInfo(activeGap, today, zoneId)
            }
            val upcoming = gaps.firstOrNull { it.startMinute * 60 > nowSecond }
            if (upcoming != null) {
                return upcomingBreakInfo(upcoming, today, zoneId, relativeTo = today)
            }
        }

        val beforeFirstLesson = active.isNotEmpty() && nowSecond < active.first().startSecond
        val dayEnded = active.isNotEmpty() && nowSecond >= active.last().endSecond
        val noMoreToday = active.size < 2 || active.last().startSecond <= nowSecond
        if (dayEnded || (noMoreToday && !beforeFirstLesson && active.isNotEmpty())) {
            val futureGap = if (dayEnded) findFirstGapOnFutureDay(lessons, today.plusDays(1), wednesdayAbConfig, holidays) else null
            if (futureGap != null) {
                val (date, gap) = futureGap
                return BreakWidgetInfo(
                    phase = if (dayEnded) BreakPhase.FINISHED else BreakPhase.NO_BREAK,
                    statusLabel = if (dayEnded) "FEIERABEND" else "KEINE PAUSE",
                    title = gap.kind.title,
                    timeText = formatMinutes(gap.startMinute),
                    timeCaption = relativeDayLabel(date, today),
                    durationText = "${gap.durationMinutes} Min.",
                    countdownLabel = null,
                    countdownTargetEpochMillis = null,
                    nextText = "Danach: ${gap.next.subject} · ${gap.next.startTime}",
                    detailText = "Nächste ${gap.kind.title} am ${relativeDayLabel(date, today)} um ${formatMinutes(gap.startMinute)}",
                    gapKind = gap.kind,
                    focusDate = date
                )
            }
            return BreakWidgetInfo(
                phase = if (dayEnded) BreakPhase.FINISHED else BreakPhase.NO_BREAK,
                statusLabel = if (dayEnded) "FEIERABEND" else "KEINE PAUSE",
                title = if (dayEnded) "Schulschluss" else "Keine Pause",
                timeText = if (active.isNotEmpty()) active.last().endTime else "—",
                timeCaption = if (active.isNotEmpty()) "Schulschluss" else "",
                durationText = "",
                countdownLabel = null,
                countdownTargetEpochMillis = null,
                nextText = "Keine weitere Pause im Plan",
                detailText = if (active.size == 1) "Heute nur eine Stunde" else "Stunden liegen ohne Lücke hintereinander",
                gapKind = null,
                focusDate = today
            )
        }

        if (active.isEmpty()) {
            val reason = noSchoolReason(today, holidays, rawToday)
            val futureGap = findFirstGapOnFutureDay(lessons, today.plusDays(1), wednesdayAbConfig, holidays)
            if (futureGap != null) {
                val (date, gap) = futureGap
                return BreakWidgetInfo(
                    phase = BreakPhase.NO_SCHOOL_DAY,
                    statusLabel = reason.uppercase(),
                    title = reason,
                    timeText = formatMinutes(gap.startMinute),
                    timeCaption = relativeDayLabel(date, today),
                    durationText = "${gap.durationMinutes} Min.",
                    countdownLabel = null,
                    countdownTargetEpochMillis = null,
                    nextText = "Danach: ${gap.next.subject} · ${gap.next.startTime}",
                    detailText = "Nächste ${gap.kind.title} am ${relativeDayLabel(date, today)} um ${formatMinutes(gap.startMinute)}",
                    gapKind = gap.kind,
                    focusDate = date
                )
            }
            return BreakWidgetInfo(
                phase = BreakPhase.NO_SCHOOL_DAY,
                statusLabel = reason.uppercase(),
                title = reason,
                timeText = "—",
                timeCaption = "",
                durationText = "",
                countdownLabel = null,
                countdownTargetEpochMillis = null,
                nextText = "Keine Pause im aktuellen Plan",
                detailText = "",
                gapKind = null,
                focusDate = today
            )
        }

        // Before the first lesson: only one lesson or only consecutive lessons.
        val firstGap = findFirstGapOnFutureDay(lessons, today.plusDays(1), wednesdayAbConfig, holidays)
        return BreakWidgetInfo(
            phase = BreakPhase.NO_BREAK,
            statusLabel = "KEINE PAUSE",
            title = "Keine Pause",
            timeText = active.last().endTime,
            timeCaption = "Schulschluss",
            durationText = "",
            countdownLabel = null,
            countdownTargetEpochMillis = null,
            nextText = if (firstGap != null) {
                "Nächste Pause: ${relativeDayLabel(firstGap.first, today)} ${formatMinutes(firstGap.second.startMinute)}"
            } else {
                "Keine Pause im Plan"
            },
            detailText = if (active.size == 1) "Heute nur eine Stunde" else "Stunden liegen ohne Lücke hintereinander",
            gapKind = null,
            focusDate = today
        )
    }

    private fun activeBreakInfo(gap: GapWindow, today: LocalDate, zoneId: ZoneId): BreakWidgetInfo =
        BreakWidgetInfo(
            phase = BreakPhase.ACTIVE,
            statusLabel = "LÄUFT",
            title = gap.kind.title,
            timeText = formatMinutes(gap.endMinute),
            timeCaption = "bis",
            durationText = "${gap.durationMinutes} Min.",
            countdownLabel = "noch",
            countdownTargetEpochMillis = epoch(today, gap.endMinute, zoneId),
            nextText = "Danach: ${gap.next.subject} · ${gap.next.startTime}",
            detailText = "Zwischen ${gap.previous.subject} und ${gap.next.subject}",
            gapKind = gap.kind,
            focusDate = today
        )

    private fun upcomingBreakInfo(
        gap: GapWindow,
        today: LocalDate,
        zoneId: ZoneId,
        relativeTo: LocalDate
    ): BreakWidgetInfo = BreakWidgetInfo(
        phase = BreakPhase.UPCOMING,
        statusLabel = "NÄCHSTE",
        title = gap.kind.title,
        timeText = formatMinutes(gap.startMinute),
        timeCaption = if (gap.date == relativeTo) "Beginn" else relativeDayLabel(gap.date, relativeTo),
        durationText = "${gap.durationMinutes} Min.",
        countdownLabel = "in",
        countdownTargetEpochMillis = epoch(gap.date, gap.startMinute, zoneId),
        nextText = "Danach: ${gap.next.subject} · ${gap.next.startTime}",
        detailText = "Zwischen ${gap.previous.subject} und ${gap.next.subject}",
        gapKind = gap.kind,
        focusDate = gap.date
    )

    private fun buildGaps(blocks: List<TimedLesson>, date: LocalDate): List<GapWindow> {
        val result = ArrayList<GapWindow>()
        for (i in 1 until blocks.size) {
            val previous = blocks[i - 1]
            val next = blocks[i]
            if (next.startMinute <= previous.endMinute) continue
            val duration = next.startMinute - previous.endMinute
            result.add(
                GapWindow(
                    previous = previous,
                    next = next,
                    date = date,
                    startMinute = previous.endMinute,
                    endMinute = next.startMinute,
                    durationMinutes = duration,
                    kind = classifyGap(previous.endMinute, next.startMinute)
                )
            )
        }
        return result
    }

    private fun findFirstGapOnFutureDay(
        lessons: List<Lesson>,
        fromDate: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig,
        holidays: List<HolidayPeriod>
    ): Pair<LocalDate, GapWindow>? {
        for (offset in 0L..60L) {
            val date = fromDate.plusDays(offset)
            val raw = PlanParser.lessonsForDate(lessons, date, wednesdayAbConfig, holidays)
            val active = mergedBlocks(raw, date, includeCancelled = false)
            if (active.size < 2) continue
            val gap = buildGaps(active, date).firstOrNull() ?: continue
            return date to gap
        }
        return null
    }

    fun classifyGap(startMinute: Int, endMinute: Int): GapKind {
        val duration = endMinute - startMinute
        if (duration <= REGULAR_BREAK_MAX_MINUTES) return GapKind.REGULAR_BREAK
        val overlapsLunch = startMinute < LUNCH_END_MINUTE && endMinute > LUNCH_START_MINUTE
        return if (overlapsLunch) GapKind.LUNCH_BREAK else GapKind.FREE_PERIOD
    }

    // ── Today's timetable ─────────────────────────────────────────────────

    enum class TodayItemKind { LESSON, FREE }

    data class TodayTimetableItem(
        val kind: TodayItemKind,
        val startTime: String,
        val endTime: String,
        val subject: String,
        val subtitle: String,
        val statusLabel: String?,
        val statusTone: Tone,
        val isCurrent: Boolean,
        val isCancelled: Boolean,
        val courseKey: String,
        val startSecond: Int,
        val endSecond: Int,
        val periodCount: Int = 1
    )

    data class TodayTimetableData(
        val dayTitle: String,
        val dateLabel: String,
        val headerBadge: String,
        val items: List<TodayTimetableItem>,
        val emptyTitle: String,
        val emptySubtitle: String
    )

    fun todayTimetable(
        lessons: List<Lesson>,
        now: LocalDateTime,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        hasCourses: Boolean = true,
        hasCache: Boolean = true
    ): TodayTimetableData {
        val today = now.toLocalDate()
        val dateLabel = today.format(DATE_FMT)

        if (!hasCourses || !hasCache) {
            return TodayTimetableData(
                dayTitle = "Heute",
                dateLabel = dateLabel,
                headerBadge = "KEIN PLAN",
                items = emptyList(),
                emptyTitle = "Kein Stundenplan geladen",
                emptySubtitle = if (!hasCourses) "Wähle deine Kurse in SurfSkin." else "Aktualisiere den Plan in SurfSkin."
            )
        }

        val raw = PlanParser.lessonsForDate(lessons, today, wednesdayAbConfig, holidays)
        val allBlocks = mergedBlocks(raw, today, includeCancelled = true)
        val dayTitle = noSchoolReason(today, holidays, raw)
        if (allBlocks.isEmpty()) {
            return TodayTimetableData(
                dayTitle = dayTitle,
                dateLabel = dateLabel,
                headerBadge = "0 STD.",
                items = emptyList(),
                emptyTitle = dayTitle,
                emptySubtitle = if (dayTitle == "Ferien") "Erhol dich gut – kein Unterricht." else "Keine Stunden im aktuellen Plan."
            )
        }

        val timeline = ArrayList<TodayTimetableItem>()
        for (i in allBlocks.indices) {
            val block = allBlocks[i]
            timeline.add(todayLessonItem(block))
            val next = allBlocks.getOrNull(i + 1) ?: continue
            if (next.startMinute <= block.endMinute) continue
            val gapKind = classifyGap(block.endMinute, next.startMinute)
            if (gapKind != GapKind.REGULAR_BREAK) {
                val duration = next.startMinute - block.endMinute
                timeline.add(
                    TodayTimetableItem(
                        kind = TodayItemKind.FREE,
                        startTime = formatMinutes(block.endMinute),
                        endTime = next.startTime,
                        subject = gapKind.title,
                        subtitle = "$duration Min. · danach ${next.subject}",
                        statusLabel = gapKind.shortLabel,
                        statusTone = Tone.MUTED,
                        isCurrent = false,
                        isCancelled = false,
                        courseKey = "",
                        startSecond = block.endMinute * 60,
                        endSecond = next.startMinute * 60
                    )
                )
            }
        }

        val nowSecond = now.toLocalTime().toSecondOfDay()
        val visible = timeline.mapNotNull { item ->
            if (item.endSecond <= nowSecond) return@mapNotNull null
            val current = nowSecond >= item.startSecond && nowSecond < item.endSecond
            val markedCurrent = current && (item.kind == TodayItemKind.FREE || !item.isCancelled)
            item.copy(isCurrent = markedCurrent)
        }.toList()

        if (visible.isEmpty()) {
            val nextSchoolDay = findNextActive(lessons, today.plusDays(1), wednesdayAbConfig, holidays)
            val subtitle = if (nextSchoolDay != null) {
                "Nächster Unterricht: ${relativeDayLabel(nextSchoolDay.first, today)} ${nextSchoolDay.second.startTime} · ${nextSchoolDay.second.subject}"
            } else {
                "Kein weiterer Unterricht im Plan."
            }
            return TodayTimetableData(
                dayTitle = "Heute",
                dateLabel = dateLabel,
                headerBadge = "FEIERABEND",
                items = emptyList(),
                emptyTitle = "Schultag beendet",
                emptySubtitle = subtitle
            )
        }

        val currentActive = visible.any { it.isCurrent && it.kind == TodayItemKind.LESSON }
        val remainingActive = visible
            .filter { it.kind == TodayItemKind.LESSON && !it.isCancelled }
            .sumOf { it.periodCount }
        val badge = if (currentActive) "LÄUFT" else "$remainingActive STD."
        return TodayTimetableData(
            dayTitle = "Heute",
            dateLabel = dateLabel,
            headerBadge = badge,
            items = visible,
            emptyTitle = "",
            emptySubtitle = ""
        )
    }

    private fun todayLessonItem(block: TimedLesson): TodayTimetableItem = TodayTimetableItem(
        kind = TodayItemKind.LESSON,
        startTime = block.startTime,
        endTime = block.endTime,
        subject = block.subject,
        subtitle = block.teacherRoom.ifBlank { "—" },
        statusLabel = block.statusLabel,
        statusTone = block.statusTone,
        isCurrent = false,
        isCancelled = block.isCancelled,
        courseKey = block.courseKey,
        startSecond = block.startSecond,
        endSecond = block.endSecond,
        periodCount = block.periodCount
    )

    // ── Weekly timetable ──────────────────────────────────────────────────

    data class WeekDayLesson(
        val subject: String,
        val courseKey: String,
        val startTime: String,
        val endTime: String,
        val isCancelled: Boolean,
        val hasChange: Boolean,
        val statusLabel: String? = null
    )

    data class WeekDaySummary(
        val date: LocalDate,
        val dayShort: String,
        val dayNumber: String,
        val isToday: Boolean,
        val isHoliday: Boolean,
        val isFree: Boolean,
        val timeText: String,
        val subject: String,
        val subline: String,
        val courseKey: String,
        val hasCancellation: Boolean,
        val hasChange: Boolean,
        val endTimeText: String = "",
        val lessons: List<WeekDayLesson> = emptyList(),
        val changeSummary: String = ""
    )

    data class WeeklyTimetableData(
        val title: String,
        val rangeLabel: String,
        val days: List<WeekDaySummary>,
        val isNextWeek: Boolean
    )

    fun weeklyTimetable(
        lessons: List<Lesson>,
        now: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        hasCourses: Boolean = true,
        hasCache: Boolean = true
    ): WeeklyTimetableData {
        val thisMonday = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
        val weekStart = if (weekend) thisMonday.plusWeeks(1) else thisMonday
        val range = formatWeekRange(weekStart, weekStart.plusDays(4))

        if (!hasCourses || !hasCache) {
            val emptyDays = (0L..4L).map { offset ->
                val date = weekStart.plusDays(offset)
                WeekDaySummary(
                    date = date,
                    dayShort = shortWeekday(date),
                    dayNumber = date.dayOfMonth.toString(),
                    isToday = date == now,
                    isHoliday = false,
                    isFree = true,
                    timeText = "—",
                    subject = "Kein Plan",
                    subline = if (!hasCourses) "Kurse wählen" else "Plan aktualisieren",
                    courseKey = "",
                    hasCancellation = false,
                    hasChange = false
                )
            }
            return WeeklyTimetableData("WOCHE", range, emptyDays, weekend)
        }

        val days = (0L..4L).map { offset ->
            val date = weekStart.plusDays(offset)
            val holiday = AbWeekCalendar.findHoliday(date, holidays)
            if (holiday != null) {
                return@map WeekDaySummary(
                    date = date,
                    dayShort = shortWeekday(date),
                    dayNumber = date.dayOfMonth.toString(),
                    isToday = date == now,
                    isHoliday = true,
                    isFree = true,
                    timeText = "—",
                    subject = "Ferien",
                    subline = holiday.kind.label,
                    courseKey = "",
                    hasCancellation = false,
                    hasChange = false
                )
            }
            val raw = PlanParser.lessonsForDate(lessons, date, wednesdayAbConfig, holidays)
            val active = mergedBlocks(raw, date, includeCancelled = false)
            val allBlocks = mergedBlocks(raw, date, includeCancelled = true)
            val cancelledCount = raw.count { it.status == LessonStatus.CANCELLED }
            val changeCount = raw.count {
                it.status == LessonStatus.SUBSTITUTION ||
                    it.status == LessonStatus.ROOM_CHANGE ||
                    it.status == LessonStatus.SHIFTED ||
                    it.status == LessonStatus.EVA
            }
            val dayLessons = allBlocks.map { block ->
                val status = block.lesson.status
                WeekDayLesson(
                    subject = block.subject,
                    courseKey = block.courseKey,
                    startTime = block.startTime,
                    endTime = block.endTime,
                    isCancelled = block.isCancelled,
                    hasChange = status == LessonStatus.SUBSTITUTION ||
                        status == LessonStatus.ROOM_CHANGE ||
                        status == LessonStatus.SHIFTED ||
                        status == LessonStatus.EVA,
                    statusLabel = block.statusLabel
                )
            }
            val dayEnd = active.lastOrNull()?.endTime ?: allBlocks.lastOrNull()?.endTime ?: "—"
            val changeParts = ArrayList<String>()
            if (cancelledCount > 0) {
                changeParts.add(if (cancelledCount == 1) "1 Entfall" else "$cancelledCount Entfälle")
            }
            if (changeCount > 0) {
                changeParts.add(if (changeCount == 1) "1 Änderung" else "$changeCount Änderungen")
            }
            val changeSummary = changeParts.joinToString(" · ")
            val first = active.firstOrNull()
            if (first == null && cancelledCount == 0) {
                return@map WeekDaySummary(
                    date = date,
                    dayShort = shortWeekday(date),
                    dayNumber = date.dayOfMonth.toString(),
                    isToday = date == now,
                    isHoliday = false,
                    isFree = true,
                    timeText = "—",
                    subject = "Frei",
                    subline = "Keine Stunden",
                    courseKey = "",
                    hasCancellation = false,
                    hasChange = false
                )
            }

            // Count actual periods, not merged blocks: a double lesson is two lessons.
            val lessonCount = raw.count { it.status != LessonStatus.CANCELLED }
            val parts = ArrayList<String>()
            parts.add(if (lessonCount == 1) "1 Std." else "$lessonCount Std.")
            if (cancelledCount > 0) {
                parts.add(if (cancelledCount == 1) "1 Entfall" else "$cancelledCount Entfälle")
            }
            if (changeCount > 0) {
                parts.add(if (changeCount == 1) "1 Änderung" else "$changeCount Änderungen")
            }
            WeekDaySummary(
                date = date,
                dayShort = shortWeekday(date),
                dayNumber = date.dayOfMonth.toString(),
                isToday = date == now,
                isHoliday = false,
                isFree = false,
                timeText = first?.startTime ?: "—",
                subject = first?.subject ?: "Nur Entfall",
                subline = parts.joinToString(" · "),
                courseKey = first?.courseKey ?: "",
                hasCancellation = cancelledCount > 0,
                hasChange = changeCount > 0,
                endTimeText = dayEnd,
                lessons = dayLessons,
                changeSummary = changeSummary
            )
        }
        return WeeklyTimetableData("WOCHE", range, days, weekend)
    }

    // ── School alarm ──────────────────────────────────────────────────────

    enum class AlarmPhase { DISABLED, SCHEDULED, PERMISSION_MISSING, NOT_ARMED, NO_UPCOMING_LESSON }

    data class AlarmWidgetInfo(
        val phase: AlarmPhase,
        val statusLabel: String,
        val wakeTime: String,
        val wakeCaption: String,
        val tomorrowLabel: String,
        val tomorrowText: String,
        val detailText: String,
        val isActuallyScheduled: Boolean
    )

    fun alarmInfo(
        lessons: List<Lesson>,
        now: LocalDateTime,
        alarmEnabled: Boolean,
        leadMinutes: Int,
        exactAlarmAllowed: Boolean,
        alarmArmedInSystem: Boolean,
        fullScreenAllowed: Boolean = true,
        zoneId: ZoneId = ZoneId.systemDefault(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        hasCourses: Boolean = true,
        hasCache: Boolean = true
    ): AlarmWidgetInfo {
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val tomorrowSummary = if (hasCourses && hasCache) {
            PlanParser.summarizeDayStart(PlanParser.lessonsForDate(lessons, tomorrow, wednesdayAbConfig, holidays))
        } else {
            null
        }
        val tomorrowHoliday = AbWeekCalendar.findHoliday(tomorrow, holidays)
        val tomorrowWeekend = tomorrow.dayOfWeek == DayOfWeek.SATURDAY || tomorrow.dayOfWeek == DayOfWeek.SUNDAY
        val tomorrowText = when {
            !hasCourses || !hasCache -> "Kein Plan geladen"
            tomorrowHoliday != null -> tomorrowHoliday.kind.label
            tomorrowWeekend -> "Wochenende"
            tomorrowSummary == null -> "Kein Unterricht"
            tomorrowSummary.allCancelled || tomorrowSummary.startTime.isBlank() -> "Kein Unterricht"
            else -> {
                val room = tomorrowSummary.firstRoom.ifBlank { "" }
                listOf(tomorrowSummary.startTime, tomorrowSummary.firstCourse, room)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
            }
        }
        val tomorrowLabel = if (
            hasCourses && hasCache && tomorrowHoliday == null && !tomorrowWeekend &&
            tomorrowSummary != null && !tomorrowSummary.allCancelled && tomorrowSummary.startTime.isNotBlank()
        ) {
            "1. STUNDE MORGEN"
        } else {
            "MORGEN"
        }

        if (!alarmEnabled) {
            return AlarmWidgetInfo(
                phase = AlarmPhase.DISABLED,
                statusLabel = "AUS",
                wakeTime = "—",
                wakeCaption = "Wecker aus",
                tomorrowLabel = tomorrowLabel,
                tomorrowText = tomorrowText,
                detailText = "In SurfSkin aktivieren",
                isActuallyScheduled = false
            )
        }

        val plan = if (hasCourses && hasCache) {
            PlanParser.calculateNextWakeAlarm(
                lessons = lessons,
                leadMinutes = leadMinutes,
                now = now,
                zoneId = zoneId,
                wednesdayAbConfig = wednesdayAbConfig,
                holidays = holidays
            )
        } else {
            null
        }

        if (plan == null) {
            return AlarmWidgetInfo(
                phase = AlarmPhase.NO_UPCOMING_LESSON,
                statusLabel = "KEIN TERMIN",
                wakeTime = "—",
                wakeCaption = "Kein Unterricht",
                tomorrowLabel = tomorrowLabel,
                tomorrowText = tomorrowText,
                detailText = when {
                    !hasCourses -> "Kurse in SurfSkin wählen"
                    !hasCache -> "In SurfSkin aktualisieren"
                    else -> "Im aktuellen Plan ist kein Schulwecker nötig"
                },
                isActuallyScheduled = false
            )
        }

        val caption = relativeDayLabel(plan.wakeDateTime.toLocalDate(), today)
        val planDetail = leadMinutesText(leadMinutes)

        if (!exactAlarmAllowed) {
            return AlarmWidgetInfo(
                phase = AlarmPhase.PERMISSION_MISSING,
                statusLabel = "INAKTIV",
                wakeTime = plan.wakeTimeText,
                wakeCaption = caption,
                tomorrowLabel = tomorrowLabel,
                tomorrowText = tomorrowText,
                detailText = "Exakte Alarme in SurfSkin erlauben",
                isActuallyScheduled = false
            )
        }

        if (!alarmArmedInSystem) {
            return AlarmWidgetInfo(
                phase = AlarmPhase.NOT_ARMED,
                statusLabel = "INAKTIV",
                wakeTime = plan.wakeTimeText,
                wakeCaption = caption,
                tomorrowLabel = tomorrowLabel,
                tomorrowText = tomorrowText,
                detailText = "Wecker ist nicht gestellt – SurfSkin öffnen",
                isActuallyScheduled = false
            )
        }

        return AlarmWidgetInfo(
            phase = AlarmPhase.SCHEDULED,
            statusLabel = "AKTIV",
            wakeTime = plan.wakeTimeText,
            wakeCaption = caption,
            tomorrowLabel = "1. STUNDE MORGEN",
            tomorrowText = tomorrowText,
            detailText = if (fullScreenAllowed) planDetail else "$planDetail · Vollbild-Hinweis fehlt",
            isActuallyScheduled = true
        )
    }

    // ── Shared helpers ────────────────────────────────────────────────────

    fun isCacheStale(
        cachedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = STALE_AFTER_MILLIS
    ): Boolean = cachedAtMillis > 0L && nowMillis - cachedAtMillis > maxAgeMillis

    /**
     * Returns the next real lesson/break boundary so widgets can refresh event-driven instead of polling.
     */
    fun nextTransitionEpochMillis(
        lessons: List<Lesson>,
        now: LocalDateTime,
        zoneId: ZoneId = ZoneId.systemDefault(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        hasCourses: Boolean = true,
        hasCache: Boolean = true
    ): Long? {
        if (!hasCourses || !hasCache) return null
        val nowMillis = now.atZone(zoneId).toInstant().toEpochMilli()
        var best: Long? = null
        for (offset in 0L..60L) {
            val date = now.toLocalDate().plusDays(offset)
            val raw = PlanParser.lessonsForDate(lessons, date, wednesdayAbConfig, holidays)
            if (raw.isEmpty()) continue
            val blocks = mergedBlocks(raw, date, includeCancelled = true)
            for (block in blocks) {
                val starts = epoch(date, block.startMinute, zoneId)
                val ends = epoch(date, block.endMinute, zoneId)
                for (candidate in listOf(starts, ends)) {
                    if (candidate > nowMillis && (best == null || candidate < best)) {
                        best = candidate
                    }
                }
            }
            if (best != null && offset >= 1L) break
        }
        return best
    }

    private fun mergedBlocks(dayLessons: List<Lesson>, date: LocalDate, includeCancelled: Boolean): List<TimedLesson> {
        if (dayLessons.isEmpty()) return emptyList()
        val source = if (includeCancelled) dayLessons else dayLessons.filter { it.status != LessonStatus.CANCELLED }
        if (source.isEmpty()) return emptyList()
        return PlanParser.mergeConsecutiveLessonsForDisplay(source).mapNotNull { block ->
            val start = parseMinutes(block.startTime) ?: return@mapNotNull null
            var end = parseMinutes(block.endTime) ?: (start + 45)
            if (end <= start) end = start + 45
            TimedLesson(
                lesson = block.lesson,
                date = date,
                startMinute = start,
                endMinute = end,
                startTime = block.startTime.ifBlank { formatMinutes(start) },
                endTime = block.endTime.ifBlank { formatMinutes(end) },
                periodLabel = block.periodLabel,
                periodCount = block.slots.size.coerceAtLeast(1)
            )
        }.sortedWith(compareBy({ it.startMinute }, { it.endMinute }))
    }

    private fun focusDetail(block: TimedLesson): String {
        val base = block.teacherRoom.ifBlank { "—" }
        val status = block.statusLabel ?: return base
        return "$status · $base"
    }

    private fun gapBefore(
        nextBlock: TimedLesson,
        activeBlocks: List<TimedLesson>,
        nowSecond: Int,
        today: LocalDate
    ): GapKind? {
        val previous = activeBlocks.lastOrNull { it.endSecond <= nowSecond } ?: return null
        val gapEnd = minOf(nextBlock.startMinute * 60, nextBlock.endSecond)
        if (gapEnd <= previous.endMinute * 60) return null
        val endMinute = gapEnd / 60
        return classifyGap(previous.endMinute, endMinute)
    }

    private fun findNextActive(
        lessons: List<Lesson>,
        fromDate: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig,
        holidays: List<HolidayPeriod>
    ): Pair<LocalDate, TimedLesson>? {
        for (offset in 0L..60L) {
            val date = fromDate.plusDays(offset)
            val raw = PlanParser.lessonsForDate(lessons, date, wednesdayAbConfig, holidays)
            val first = mergedBlocks(raw, date, includeCancelled = false).firstOrNull() ?: continue
            return date to first
        }
        return null
    }

    private fun noSchoolReason(date: LocalDate, holidays: List<HolidayPeriod>, rawDayLessons: List<Lesson>): String {
        if (AbWeekCalendar.isHoliday(date, holidays)) return "Ferien"
        if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) return "Wochenende"
        return "Heute frei"
    }

    private fun relativeDayLabel(date: LocalDate, today: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(today, date)
        return when {
            diff == 0L -> "Heute"
            diff == 1L -> "Morgen"
            diff in 2L..6L -> shortWeekday(date).lowercase().replaceFirstChar { it.uppercase() }
            else -> date.format(DATE_FMT)
        }
    }

    private fun shortWeekday(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "MO"
        DayOfWeek.TUESDAY -> "DI"
        DayOfWeek.WEDNESDAY -> "MI"
        DayOfWeek.THURSDAY -> "DO"
        DayOfWeek.FRIDAY -> "FR"
        DayOfWeek.SATURDAY -> "SA"
        DayOfWeek.SUNDAY -> "SO"
    }

    private fun formatWeekRange(start: LocalDate, end: LocalDate): String {
        val startFmt = DATE_FMT.format(start)
        val endFmt = DATE_FMT.format(end)
        return if (start.month == end.month) {
            "${start.dayOfMonth}.–$endFmt"
        } else {
            "$startFmt–$endFmt"
        }
    }

    private fun parseMinutes(hhmm: String): Int? {
        if (hhmm.isBlank()) return null
        return try {
            val time = LocalTime.parse(hhmm, TIME_FMT)
            time.hour * 60 + time.minute
        } catch (_: Exception) {
            null
        }
    }

    private fun formatMinutes(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

    private fun epoch(date: LocalDate, minuteOfDay: Int, zoneId: ZoneId): Long =
        date.atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(zoneId).toInstant().toEpochMilli()

    private fun cleanText(raw: String): String =
        raw.replace("(???)", " ").replace("???", " ").replace(Regex("\\s{2,}"), " ").trim()

    private fun widgetStatusLabel(status: LessonStatus): String? = when (status) {
        LessonStatus.NORMAL -> null
        LessonStatus.CANCELLED -> "Entfall"
        LessonStatus.SUBSTITUTION -> "Vertretung"
        LessonStatus.EVA -> "EVA"
        LessonStatus.ROOM_CHANGE -> "Raumwechsel"
        LessonStatus.SHIFTED -> "Verlegt"
    }

    private fun leadMinutesText(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h} Std. ${m} Min. vor Schulbeginn"
            h > 0 -> "$h Std. vor Schulbeginn"
            m > 0 -> "$m Min. vor Schulbeginn"
            else -> "Zum Schulbeginn"
        }
    }
}
