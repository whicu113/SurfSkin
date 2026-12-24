package com.monkee.iservplan.widget.art

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

internal fun weekdayShortArt(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> "Mo"
    DayOfWeek.TUESDAY -> "Di"
    DayOfWeek.WEDNESDAY -> "Mi"
    DayOfWeek.THURSDAY -> "Do"
    DayOfWeek.FRIDAY -> "Fr"
    DayOfWeek.SATURDAY -> "Sa"
    DayOfWeek.SUNDAY -> "So"
}

internal fun artHumanizeLabel(raw: String): String = when (raw.trim().uppercase()) {
    "LÄUFT" -> "Läuft"
    "FEIERABEND" -> "Feierabend"
    "KEIN PLAN", "KEIN TERMIN" -> if (raw.trim().uppercase() == "KEIN PLAN") "Kein Plan" else "Kein Termin"
    "KEIN UNTERRICHT" -> "Kein Unterricht"
    "1. STUNDE MORGEN" -> "1. Stunde morgen"
    "NÄCHSTER SCHULTAG" -> "Nächster Schultag"
    "NÄCHSTE WOCHE" -> "Nächste Woche"
    else -> raw.trim().lowercase().replaceFirstChar { it.uppercase() }
}

internal fun planDayForArtDate(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> "Montag"
    DayOfWeek.TUESDAY -> "Dienstag"
    DayOfWeek.WEDNESDAY -> "Mittwoch"
    DayOfWeek.THURSDAY -> "Donnerstag"
    DayOfWeek.FRIDAY -> "Freitag"
    DayOfWeek.SATURDAY -> "Montag"
    DayOfWeek.SUNDAY -> "Montag"
}

// ── Heutiger Stundenplan Art ───────────────────────────────────────────────

data class TodayArtItem(
    val isFree: Boolean,
    val isCurrent: Boolean,
    val isCancelled: Boolean,
    val startTime: String,
    val endTime: String,
    val subject: String,
    val subtitle: String,
    val statusLabel: String?,
    val subjectColor: Int,
    val periodCount: Int
)

data class TodayArtModel(
    val dayTitle: String,
    val dateLabel: String,
    val weekdayShort: String,
    val headerBadge: String,
    val items: List<TodayArtItem>,
    val emptyTitle: String,
    val emptySubtitle: String,
    val staleLabel: String?
)

data class TodayMicroFocus(
    val item: TodayArtItem,
    val label: String?
)

object TodayArtModelFactory {
    fun build(
        data: WidgetScheduleEngine.TodayTimetableData,
        snapshot: WidgetSnapshot,
        now: LocalDateTime,
        nowMillis: Long
    ): TodayArtModel {
        val items = data.items.map { item ->
            val subjectColor = when {
                item.isCancelled -> TodayArtStyle.CANCELLED
                item.kind == WidgetScheduleEngine.TodayItemKind.FREE -> TodayArtStyle.FREE_BLOCK
                else -> ArtModelFactory.subjectColorFor(item.courseKey, snapshot.subjectColorMap)
            }
            TodayArtItem(
                isFree = item.kind == WidgetScheduleEngine.TodayItemKind.FREE,
                isCurrent = item.isCurrent,
                isCancelled = item.isCancelled,
                startTime = item.startTime,
                endTime = item.endTime,
                subject = item.subject.trim().ifBlank { "—" },
                subtitle = item.subtitle.trim(),
                statusLabel = item.statusLabel?.trim()?.ifBlank { null },
                subjectColor = subjectColor,
                periodCount = item.periodCount
            )
        }
        return TodayArtModel(
            dayTitle = data.dayTitle,
            dateLabel = data.dateLabel,
            weekdayShort = weekdayShortArt(now.toLocalDate()),
            headerBadge = data.headerBadge,
            items = items,
            emptyTitle = data.emptyTitle,
            emptySubtitle = data.emptySubtitle,
            staleLabel = ArtModelFactory.staleLabel(snapshot.isStale, snapshot.cachedAtMillis, nowMillis)
        )
    }

    /**
     * Picks the one statement for the 2x1 strip: the running item (lesson or break), else the
     * next item. The short label is "danach: <next lesson>" for the running item.
     */
    fun microFocus(model: TodayArtModel): TodayMicroFocus? {
        val items = model.items
        if (items.isEmpty()) return null
        val currentIndex = items.indexOfFirst { it.isCurrent }
        val primaryIndex = if (currentIndex >= 0) currentIndex else 0
        val primary = items[primaryIndex]
        val nextLesson = items.drop(primaryIndex + 1).firstOrNull { !it.isFree && !it.isCancelled }
        val label = when {
            primary.isCurrent -> if (nextLesson != null) "danach: ${nextLesson.subject}" else "danach: Schulschluss"
            primary.isCancelled -> primary.statusLabel ?: "Entfall"
            primary.isFree -> primary.startTime.takeIf { it.isNotBlank() && it != "—" }?.let { "ab $it" } ?: "Pause"
            primary.startTime.isNotBlank() && primary.startTime != "—" -> "ab ${primary.startTime}"
            else -> null
        }
        return TodayMicroFocus(primary, label)
    }

    fun microEmptyTitle(model: TodayArtModel): String =
        if (model.headerBadge.equals("KEIN PLAN", ignoreCase = true)) "Kein Plan" else model.emptyTitle

    fun description(model: TodayArtModel): String {
        val parts = ArrayList<String>()
        parts.add("Heutiger Stundenplan Art, ${model.weekdayShort}, ${model.dateLabel}")
        parts.add(artHumanizeLabel(model.headerBadge))
        if (model.items.isEmpty()) {
            if (model.emptyTitle.isNotBlank()) parts.add(model.emptyTitle)
            if (model.emptySubtitle.isNotBlank()) parts.add(model.emptySubtitle)
        } else {
            for (item in model.items) {
                val time = listOf(item.startTime, item.endTime).filter { it.isNotBlank() }.joinToString(" bis ")
                val label = buildString {
                    if (item.isCurrent) append("Jetzt: ")
                    if (time.isNotBlank()) append("$time ")
                    append(item.subject)
                    if (item.subtitle.isNotBlank()) append(", ${item.subtitle}")
                    item.statusLabel?.let { append(", $it") }
                }
                parts.add(label)
            }
        }
        model.staleLabel?.let { parts.add("Cache alt") }
        return parts.joinToString(", ")
    }
}

// ── Nächste Pause Art ──────────────────────────────────────────────────────

data class BreakArtModel(
    val phase: WidgetScheduleEngine.BreakPhase,
    val status: String,
    val title: String,
    val timeText: String,
    val timeCaption: String,
    val durationText: String,
    val countdownLabel: String,
    val countdownTargetEpochMillis: Long?,
    val countdownRemainingMillis: Long?,
    val nextText: String,
    val detailText: String,
    val staleLabel: String?,
    val sunAccent: Int,
    val gapKind: WidgetScheduleEngine.GapKind?
)

object BreakArtStyle {
    const val COUNTDOWN = 0xFFFFD66B.toInt()
    const val CD_MARGIN_START = 12f
    const val CD_MARGIN_BOTTOM = 10f

    fun countdownSizeDp(widthDp: Float, tier: ArtCanvasTier): Float = when (tier) {
        ArtCanvasTier.MICRO -> 13.5f
        ArtCanvasTier.COMPACT -> if (widthDp < 150f) 16.5f else 17.5f
        ArtCanvasTier.LARGE -> if (widthDp < 200f) 18f else 21f
    }

    fun countdownLabelSizeDp(tier: ArtCanvasTier): Float = if (tier == ArtCanvasTier.MICRO) 6.6f else 7.4f

    /** Worst-case width of native Chronometer digits in hour format ("0:00:00"). */
    fun countdownDigitsWidth(sizeDp: Float): Float = sizeDp * 4.45f

    /** Height reserved above the native Chronometer for its painted "IN"/"NOCH" label. */
    fun countdownLabelBlockDp(sizeDp: Float, tier: ArtCanvasTier): Float =
        countdownLabelSizeDp(tier) * 1.20f + 1.5f + if (tier == ArtCanvasTier.MICRO) 0.5f else 1.5f
}

object BreakArtModelFactory {
    private const val SUN_BUTTER = 0xFFFFC24D.toInt()
    private const val SUN_TANGERINE = 0xFFFF7A45.toInt()
    private const val SUN_MINT = 0xFF8FE3C0.toInt()
    private const val SUN_MUTED = 0xFF9CCFC7.toInt()

    fun build(
        info: WidgetScheduleEngine.BreakWidgetInfo,
        snapshot: WidgetSnapshot,
        nowMillis: Long
    ): BreakArtModel {
        val accent = when (info.gapKind) {
            WidgetScheduleEngine.GapKind.REGULAR_BREAK -> SUN_BUTTER
            WidgetScheduleEngine.GapKind.LUNCH_BREAK -> SUN_TANGERINE
            WidgetScheduleEngine.GapKind.FREE_PERIOD -> SUN_MINT
            null -> when (info.phase) {
                WidgetScheduleEngine.BreakPhase.ACTIVE,
                WidgetScheduleEngine.BreakPhase.UPCOMING -> SUN_BUTTER
                WidgetScheduleEngine.BreakPhase.NO_SCHEDULE -> SUN_BUTTER
                WidgetScheduleEngine.BreakPhase.NO_BREAK,
                WidgetScheduleEngine.BreakPhase.FINISHED -> SUN_MUTED
                WidgetScheduleEngine.BreakPhase.NO_SCHOOL_DAY -> 0xFFFFB45C.toInt()
            }
        }
        return BreakArtModel(
            phase = info.phase,
            status = info.statusLabel.trim().ifBlank { "—" },
            title = info.title.trim().ifBlank { "—" },
            timeText = info.timeText.trim(),
            timeCaption = info.timeCaption.trim(),
            durationText = info.durationText.trim(),
            countdownLabel = info.countdownLabel?.trim()?.ifBlank { null } ?: "in",
            countdownTargetEpochMillis = info.countdownTargetEpochMillis,
            countdownRemainingMillis = info.countdownTargetEpochMillis?.let { (it - nowMillis).coerceAtLeast(0L) },
            nextText = info.nextText.trim(),
            detailText = info.detailText.trim(),
            staleLabel = ArtModelFactory.staleLabel(snapshot.isStale, snapshot.cachedAtMillis, nowMillis),
            sunAccent = accent,
            gapKind = info.gapKind
        )
    }

    fun description(model: BreakArtModel): String {
        val parts = ArrayList<String>()
        parts.add("Nächste Pause Art: ${model.title}")
        parts.add(artHumanizeLabel(model.status))
        val time = listOf(model.timeText, model.timeCaption).filter { it.isNotBlank() }.joinToString(" ")
        if (time.isNotBlank()) parts.add(time)
        if (model.durationText.isNotBlank()) parts.add(model.durationText)
        if (model.countdownTargetEpochMillis != null) {
            parts.add("Countdown läuft (${model.countdownLabel})")
        }
        if (model.nextText.isNotBlank()) parts.add(model.nextText)
        if (model.detailText.isNotBlank()) parts.add(model.detailText)
        model.staleLabel?.let { parts.add("Cache alt") }
        return parts.joinToString(", ")
    }
}

// ── Schulwecker Art ────────────────────────────────────────────────────────

data class AlarmArtModel(
    val phase: WidgetScheduleEngine.AlarmPhase,
    val state: AlarmArtState,
    val style: ArtStyle,
    val status: String,
    val wakeTime: String,
    val wakeHour: Int?,
    val wakeMinute: Int?,
    val wakeCaption: String,
    val warningLabel: String?,
    val tomorrowLabel: String,
    val tomorrowText: String,
    val detailText: String,
    val leadText: String,
    val footerMain: String,
    val footerPrimary: String,
    val footerSecondary: String,
    val footerEditorial: String,
    val isActuallyScheduled: Boolean
)

object AlarmArtStyle {
    const val NO_TIME = "--:--"
    private val TIME_REGEX = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")

    fun parseTime(raw: String): Pair<Int, Int>? {
        val match = TIME_REGEX.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        return hour to minute
    }
}

enum class AlarmArtState { ON, OFF, PROBLEM }

object AlarmArtModelFactory {
    private val SHORT_DATE = DateTimeFormatter.ofPattern("dd.MM.")

    /** Short state voice for the 1x1 card. */
    fun iconDescription(model: AlarmArtModel): String = when (model.state) {
        AlarmArtState.ON -> "Schulwecker an"
        AlarmArtState.OFF -> "Schulwecker aus"
        AlarmArtState.PROBLEM -> "Schulwecker Problem"
    }

    /**
     * Builds the redesigned alarm model.
     *
     * The visual state follows whether the alarm really rings: ON = coloured next wake time,
     * OFF = grey (switch off, holidays, weekend or no school today) with the time it would ring
     * if calculable, PROBLEM = grey with a small warning triangle (missing permission or not armed).
     * "Cache alt" is never carried into this model.
     */
    fun build(
        info: WidgetScheduleEngine.AlarmWidgetInfo,
        snapshot: WidgetSnapshot,
        nowMillis: Long,
        style: ArtStyle = ArtStyle.COVER,
        now: LocalDateTime? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        leadMinutes: Int = 30,
        alarmEnabled: Boolean = info.phase != WidgetScheduleEngine.AlarmPhase.DISABLED,
        exactAlarmAllowed: Boolean = info.phase != WidgetScheduleEngine.AlarmPhase.PERMISSION_MISSING,
        alarmArmedInSystem: Boolean = info.phase == WidgetScheduleEngine.AlarmPhase.SCHEDULED
    ): AlarmArtModel {
        val effectiveNow = now ?: Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()
        val today = effectiveNow.toLocalDate()
        val plan = if (snapshot.hasCourses && snapshot.hasCache) {
            PlanParser.calculateNextWakeAlarm(
                lessons = snapshot.lessons,
                leadMinutes = leadMinutes,
                now = effectiveNow,
                zoneId = zoneId,
                wednesdayAbConfig = snapshot.wednesdayAbConfig,
                holidays = snapshot.holidays
            )
        } else {
            null
        }
        val engineTime = AlarmArtStyle.parseTime(info.wakeTime)?.let { info.wakeTime.trim() }
        val rawTime = engineTime ?: plan?.wakeTimeText
        val displayTime = rawTime ?: AlarmArtStyle.NO_TIME
        val parsed = AlarmArtStyle.parseTime(displayTime)

        val holidayToday = AbWeekCalendar.findHoliday(today, snapshot.holidays)
        val weekendToday = today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY
        val todaySummary = if (snapshot.hasCourses && snapshot.hasCache) {
            PlanParser.summarizeDayStart(
                PlanParser.lessonsForDate(snapshot.lessons, today, snapshot.wednesdayAbConfig, snapshot.holidays)
            )
        } else {
            null
        }
        val hasSchoolToday = snapshot.hasCourses && snapshot.hasCache && holidayToday == null && !weekendToday &&
            todaySummary != null && !todaySummary.allCancelled && todaySummary.startTime.isNotBlank()

        val state = when {
            !alarmEnabled -> AlarmArtState.OFF
            !exactAlarmAllowed -> AlarmArtState.PROBLEM
            info.phase == WidgetScheduleEngine.AlarmPhase.NOT_ARMED -> AlarmArtState.PROBLEM
            !alarmArmedInSystem && rawTime != null -> AlarmArtState.PROBLEM
            info.phase == WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON -> AlarmArtState.OFF
            rawTime == null -> AlarmArtState.OFF
            !hasSchoolToday -> AlarmArtState.OFF
            else -> AlarmArtState.ON
        }

        val warningLabel = when {
            state != AlarmArtState.PROBLEM -> null
            !exactAlarmAllowed -> "Berechtigung fehlt"
            else -> "Nicht gestellt"
        }

        val status = when (state) {
            AlarmArtState.ON -> "AKTIV"
            AlarmArtState.PROBLEM -> "INAKTIV"
            AlarmArtState.OFF -> when {
                !alarmEnabled -> "AUS"
                rawTime == null || info.phase == WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON -> "KEIN UNTERRICHT"
                holidayToday != null -> "FERIEN"
                weekendToday -> "WOCHENENDE"
                else -> "KEIN UNTERRICHT"
            }
        }

        val rawCaption = info.wakeCaption.trim()
        val wakeCaption = if (rawCaption.isNotBlank() && info.phase != WidgetScheduleEngine.AlarmPhase.DISABLED &&
            info.phase != WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON
        ) {
            rawCaption
        } else {
            plan?.let { captionFor(it.wakeDateTime.toLocalDate(), today) }.orEmpty()
        }

        val rawLabel = info.tomorrowLabel.trim()
        val tomorrow = info.tomorrowText.trim()
        val hasScheduledTomorrow = tomorrow.isNotEmpty() && tomorrow.first().isDigit() && tomorrow.contains(" · ")
        val truthfulLabel = when {
            hasScheduledTomorrow -> rawLabel.ifBlank { "1. STUNDE MORGEN" }
            rawTime == null -> rawLabel.ifBlank { "MORGEN" }
            rawLabel.equals("1. STUNDE MORGEN", ignoreCase = true) || rawLabel.equals("MORGEN", ignoreCase = true) -> "NÄCHSTER SCHULTAG"
            else -> rawLabel.ifBlank { "NÄCHSTER SCHULTAG" }
        }

        val footer = buildFooter(displayTime, truthfulLabel, tomorrow)
        return AlarmArtModel(
            phase = info.phase,
            state = state,
            style = style,
            status = status,
            wakeTime = displayTime,
            wakeHour = parsed?.first,
            wakeMinute = parsed?.second,
            wakeCaption = wakeCaption,
            warningLabel = warningLabel,
            tomorrowLabel = truthfulLabel,
            tomorrowText = tomorrow,
            detailText = info.detailText.trim(),
            leadText = leadMinutesText(leadMinutes),
            footerMain = footer.first,
            footerPrimary = footer.second,
            footerSecondary = footer.third,
            footerEditorial = footer.fourth,
            isActuallyScheduled = state == AlarmArtState.ON && info.isActuallyScheduled
        )
    }

    private data class FooterTexts(val first: String, val second: String, val third: String, val fourth: String)

    private fun buildFooter(displayTime: String, label: String, tomorrow: String): FooterTexts {
        if (displayTime == AlarmArtStyle.NO_TIME) {
            return FooterTexts("Kein Termin berechenbar", "KEIN TERMIN", "", "Kein Termin berechenbar")
        }
        val parts = tomorrow.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
        val hasTime = parts.size >= 2 && AlarmArtStyle.parseTime(parts[0]) != null
        if (hasTime) {
            val time = parts[0]
            val subject = parts.getOrElse(1) { "" }
            val rawRoom = parts.getOrElse(2) { "" }
            val room = when {
                rawRoom.isBlank() -> ""
                rawRoom.first().isDigit() -> "Raum $rawRoom"
                else -> rawRoom
            }
            // Cover footer stays short: room number without the word "Raum" (like the draft).
            val main = listOf("1. Stunde", time, subject, rawRoom).filter { it.isNotBlank() }.joinToString(" · ")
            val primary = "1. STUNDE · $time"
            val secondary = listOf(subject, room).filter { it.isNotBlank() }.joinToString(" · ")
            val editorial = listOf(time, subject, room).filter { it.isNotBlank() }.joinToString(" · ")
            return FooterTexts(main, primary, secondary, editorial)
        }
        val labelHuman = artHumanizeLabel(label)
        val main = listOf(labelHuman, tomorrow).filter { it.isNotBlank() }.joinToString(" · ")
        return FooterTexts(main, label.uppercase(), tomorrow, tomorrow.ifBlank { labelHuman })
    }

    private fun captionFor(date: LocalDate, today: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(today, date)
        return when {
            diff == 0L -> "Heute"
            diff == 1L -> "Morgen"
            diff in 2L..6L -> when (date.dayOfWeek) {
                DayOfWeek.MONDAY -> "Mo"
                DayOfWeek.TUESDAY -> "Di"
                DayOfWeek.WEDNESDAY -> "Mi"
                DayOfWeek.THURSDAY -> "Do"
                DayOfWeek.FRIDAY -> "Fr"
                DayOfWeek.SATURDAY -> "Sa"
                DayOfWeek.SUNDAY -> "So"
            }
            else -> date.format(SHORT_DATE)
        }
    }

    private fun leadMinutesText(minutes: Int): String {
        val safe = minutes.coerceIn(0, 300)
        val h = safe / 60
        val m = safe % 60
        return when {
            h > 0 && m > 0 -> "$h Std. $m Min. vor Schulbeginn"
            h > 0 -> "$h Std. vor Schulbeginn"
            m > 0 -> "$m Min. vor Schulbeginn"
            else -> "Zum Schulbeginn"
        }
    }

    private fun styleName(style: ArtStyle): String = when (style) {
        ArtStyle.COVER -> "Cover"
        ArtStyle.POSTER -> "Poster"
        ArtStyle.EDITORIAL -> "Editorial"
    }

    fun description(model: AlarmArtModel): String {
        val parts = ArrayList<String>()
        parts.add("Schulwecker Art")
        parts.add("Stil ${styleName(model.style)}")
        parts.add(artHumanizeLabel(model.status))
        val wake = listOf(model.wakeTime, model.wakeCaption).filter { it.isNotBlank() && it != AlarmArtStyle.NO_TIME }.joinToString(" ")
        if (wake.isNotBlank()) parts.add("Weckzeit $wake") else parts.add("Keine Weckzeit")
        model.warningLabel?.let { parts.add(it) }
        if (model.tomorrowText.isNotBlank()) {
            parts.add("${artHumanizeLabel(model.tomorrowLabel)}: ${model.tomorrowText}")
        }
        if (model.detailText.isNotBlank()) parts.add(model.detailText)
        return parts.joinToString(", ")
    }
}

// ── Wochenplan Art ─────────────────────────────────────────────────────────

data class WeekArtLesson(
    val subject: String,
    val color: Int,
    val isCancelled: Boolean,
    val hasChange: Boolean
)

data class WeekArtDay(
    val dayShort: String,
    val dayNumber: String,
    val isToday: Boolean,
    val isHoliday: Boolean,
    val isFree: Boolean,
    val timeText: String,
    val subject: String,
    val subline: String,
    val lessonCount: Int?,
    val hasCancellation: Boolean,
    val hasChange: Boolean,
    val accent: Int,
    val endTimeText: String = "",
    val lessons: List<WeekArtLesson> = emptyList(),
    val changeSummary: String = ""
)

data class WeekArtModel(
    val title: String,
    val rangeLabel: String,
    val abSuffix: String,
    val days: List<WeekArtDay>,
    val staleLabel: String?,
    val isNextWeek: Boolean
)

data class WeekMicroContent(
    val kicker: String,
    val hero: String,
    val label: String?
)

object WeekArtModelFactory {
    private val COUNT_REGEX = Regex("(\\d+)\\s+Std\\.")

    fun build(
        data: WidgetScheduleEngine.WeeklyTimetableData,
        snapshot: WidgetSnapshot,
        today: LocalDate,
        nowMillis: Long
    ): WeekArtModel {
        val abSuffix = if (snapshot.wednesdayAbConfig.enabled) {
            val weekType = AbWeekCalendar.getWeekType(data.days.first().date, snapshot.holidays)
            " · ${weekType.name}"
        } else {
            ""
        }
        val days = data.days.map { day ->
            val accent = if (day.isFree || day.isHoliday) {
                0xFFB9C1E6.toInt()
            } else {
                ArtModelFactory.subjectColorFor(day.courseKey, snapshot.subjectColorMap)
            }
            val lessonCount = COUNT_REGEX.find(day.subline)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: if (!day.isFree && !day.isHoliday && day.hasCancellation) 0 else null
            val changeSummary = day.changeSummary.trim().ifBlank {
                day.subline.split(" · ")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.contains("Std.", ignoreCase = true) }
                    .joinToString(" · ")
            }.ifBlank {
                when {
                    day.hasCancellation && day.hasChange -> "Entfall · Änderung"
                    day.hasCancellation -> "Entfall"
                    day.hasChange -> "Änderung"
                    else -> ""
                }
            }
            WeekArtDay(
                dayShort = day.dayShort.uppercase(),
                dayNumber = day.dayNumber,
                isToday = day.isToday,
                isHoliday = day.isHoliday,
                isFree = day.isFree,
                timeText = day.timeText.trim(),
                subject = day.subject.trim().ifBlank { "—" },
                subline = day.subline.trim(),
                lessonCount = lessonCount,
                hasCancellation = day.hasCancellation,
                hasChange = day.hasChange,
                accent = accent,
                endTimeText = day.endTimeText.trim(),
                lessons = day.lessons.map { lesson ->
                    WeekArtLesson(
                        subject = lesson.subject.trim().ifBlank { "—" },
                        color = if (lesson.isCancelled) ArtModelFactory.CANCELLED_SOFT else
                            ArtModelFactory.subjectColorFor(lesson.courseKey, snapshot.subjectColorMap),
                        isCancelled = lesson.isCancelled,
                        hasChange = lesson.hasChange
                    )
                },
                changeSummary = changeSummary
            )
        }
        return WeekArtModel(
            title = if (data.isNextWeek) "NÄCHSTE WOCHE" else "WOCHE",
            rangeLabel = data.rangeLabel.trim(),
            abSuffix = abSuffix,
            days = days,
            staleLabel = ArtModelFactory.staleLabel(snapshot.isStale, snapshot.cachedAtMillis, nowMillis),
            isNextWeek = data.isNextWeek
        )
    }

    /** Content of the 2x1 strip: only today's day with start, end and change summary. */
    fun microContent(model: WeekArtModel): WeekMicroContent {
        val today = model.days.firstOrNull { it.isToday }
            ?: return WeekMicroContent(
                kicker = (model.title + model.abSuffix).uppercase(),
                hero = model.rangeLabel,
                label = null
            )
        val kicker = "${today.dayShort} ${today.dayNumber}"
        if (today.isHoliday) {
            return WeekMicroContent(kicker, "FERIEN", today.subline.ifBlank { null })
        }
        if (today.isFree) {
            val hero = if (today.subject.equals("Kein Plan", ignoreCase = true)) "KEIN PLAN" else "FREI"
            return WeekMicroContent(kicker, hero, today.subline.ifBlank { null })
        }
        val start = today.timeText.takeIf { it.isNotBlank() && it != "—" }
        val end = today.endTimeText.takeIf { it.isNotBlank() && it != "—" }
        if (start == null) {
            return WeekMicroContent(kicker, "ENTFALL", today.changeSummary.ifBlank { "Nur Entfall" })
        }
        val hero = if (end != null && end != start) "$start–$end" else start
        val label = today.changeSummary.ifBlank { "Keine Änderungen" }
        return WeekMicroContent(kicker, hero, label)
    }

    fun description(model: WeekArtModel): String {
        val parts = ArrayList<String>()
        parts.add("Wochenplan Art, ${artHumanizeLabel(model.title)}${model.abSuffix}, ${model.rangeLabel}")
        for (day in model.days) {
            val label = buildString {
                append("${day.dayShort} ${day.dayNumber}: ")
                if (day.isHoliday) {
                    append("Ferien")
                    if (day.subline.isNotBlank()) append(" (${day.subline})")
                } else if (day.isFree) {
                    append(if (day.subject.isNotBlank()) day.subject else "Frei")
                    if (day.subline.isNotBlank()) append(" (${day.subline})")
                } else {
                    if (day.timeText.isNotBlank()) append("${day.timeText} ")
                    append(day.subject)
                    if (day.subline.isNotBlank()) append(", ${day.subline}")
                }
                if (day.isToday) append(", heute")
            }
            parts.add(label)
        }
        model.staleLabel?.let { parts.add("Cache alt") }
        return parts.joinToString(", ")
    }
}
