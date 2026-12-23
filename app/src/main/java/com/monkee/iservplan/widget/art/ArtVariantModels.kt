package com.monkee.iservplan.widget.art

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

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
    val status: String,
    val wakeTime: String,
    val wakeHour: Int?,
    val wakeMinute: Int?,
    val wakeCaption: String,
    val tomorrowLabel: String,
    val tomorrowText: String,
    val detailText: String,
    val isActuallyScheduled: Boolean,
    val staleLabel: String?
)

object AlarmArtStyle {
    private val TIME_REGEX = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")

    fun parseTime(raw: String): Pair<Int, Int>? {
        val match = TIME_REGEX.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        return hour to minute
    }
}

enum class AlarmArtState {
    ON, OFF, PROBLEM;

    companion object {
        fun of(phase: WidgetScheduleEngine.AlarmPhase): AlarmArtState = when (phase) {
            WidgetScheduleEngine.AlarmPhase.DISABLED -> OFF
            WidgetScheduleEngine.AlarmPhase.PERMISSION_MISSING,
            WidgetScheduleEngine.AlarmPhase.NOT_ARMED -> PROBLEM
            WidgetScheduleEngine.AlarmPhase.SCHEDULED,
            WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON -> ON
        }
    }
}

val AlarmArtModel.state: AlarmArtState
    get() = AlarmArtState.of(phase)

object AlarmArtModelFactory {

    /** Short state voice for the 1x1 icon. */
    fun iconDescription(model: AlarmArtModel): String = when (model.state) {
        AlarmArtState.ON -> "Schulwecker an"
        AlarmArtState.OFF -> "Schulwecker aus"
        AlarmArtState.PROBLEM -> "Schulwecker Problem"
    }

    /** The one large statement of the 2x1 strip. */
    fun microHero(model: AlarmArtModel): String = when (model.state) {
        AlarmArtState.OFF -> "AUS"
        AlarmArtState.ON, AlarmArtState.PROBLEM -> if (model.wakeHour != null) model.wakeTime else when (model.phase) {
            WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON -> "FREI"
            else -> "INAKTIV"
        }
    }

    /** The single short label under the 2x1 hero. */
    fun microLabel(model: AlarmArtModel): String = when (model.state) {
        AlarmArtState.OFF -> "Wecker aus"
        AlarmArtState.PROBLEM -> when (model.phase) {
            WidgetScheduleEngine.AlarmPhase.PERMISSION_MISSING -> "Berechtigung fehlt"
            else -> "Nicht gestellt"
        }
        AlarmArtState.ON -> model.wakeCaption.ifBlank { if (model.wakeHour != null) "Morgen" else "Kein Unterricht" }
    }
    fun build(
        info: WidgetScheduleEngine.AlarmWidgetInfo,
        snapshot: WidgetSnapshot,
        nowMillis: Long
    ): AlarmArtModel {
        val parsed = AlarmArtStyle.parseTime(info.wakeTime)
        val rawLabel = info.tomorrowLabel.trim()
        val tomorrow = info.tomorrowText.trim()
        // The shared engine reports the scheduled phase as "1. STUNDE MORGEN" even when
        // tomorrow is a weekend, a holiday or has no lesson. Keep the label truthful
        // without changing the engine used by the classic widgets.
        val hasScheduledTomorrow = tomorrow.isNotEmpty() && tomorrow.first().isDigit() && tomorrow.contains(" · ")
        val label = if (rawLabel.equals("1. STUNDE MORGEN", ignoreCase = true) && !hasScheduledTomorrow) {
            if (tomorrow.isBlank() || tomorrow.equals("Kein Plan geladen", ignoreCase = true)) "MORGEN" else "NÄCHSTER SCHULTAG"
        } else {
            rawLabel
        }
        return AlarmArtModel(
            phase = info.phase,
            status = info.statusLabel.trim().ifBlank { "—" },
            wakeTime = info.wakeTime.trim().ifBlank { "—" },
            wakeHour = parsed?.first,
            wakeMinute = parsed?.second,
            wakeCaption = info.wakeCaption.trim(),
            tomorrowLabel = label,
            tomorrowText = tomorrow,
            detailText = info.detailText.trim(),
            isActuallyScheduled = info.isActuallyScheduled,
            staleLabel = ArtModelFactory.staleLabel(snapshot.isStale, snapshot.cachedAtMillis, nowMillis)
        )
    }

    fun description(model: AlarmArtModel): String {
        val parts = ArrayList<String>()
        parts.add("Schulwecker Art")
        parts.add(artHumanizeLabel(model.status))
        val wake = listOf(model.wakeTime, model.wakeCaption).filter { it.isNotBlank() }.joinToString(" ")
        if (wake.isNotBlank()) parts.add("Weckzeit $wake")
        if (model.tomorrowText.isNotBlank()) {
            parts.add("${artHumanizeLabel(model.tomorrowLabel)}: ${model.tomorrowText}")
        }
        if (model.detailText.isNotBlank()) parts.add(model.detailText)
        model.staleLabel?.let { parts.add("Cache alt") }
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
