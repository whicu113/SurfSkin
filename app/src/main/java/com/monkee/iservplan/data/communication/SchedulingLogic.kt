package com.monkee.iservplan.data.communication

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class SchedulePresetKind {
    AFTER_LAST_LESSON,
    TOMORROW_MORNING,
    NEXT_MONDAY,
    CUSTOM
}

data class SchedulePreset(
    val kind: SchedulePresetKind,
    val label: String,
    val epochMillis: Long
)

/**
 * Pure scheduling math for scheduled Mail and Kanäle messages.
 * All time arithmetic uses [ZoneId] (default Europe/Berlin) and is DST-safe.
 */
object SchedulingLogic {

    const val DEFAULT_ZONE_ID = "Europe/Berlin"
    const val MAX_SCHEDULE_AHEAD_DAYS = 366L

    val DEFAULT_ZONE: ZoneId = ZoneId.of(DEFAULT_ZONE_ID)

    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private val GERMAN_DAYS: Map<DayOfWeek, String> = mapOf(
        DayOfWeek.MONDAY to "Montag",
        DayOfWeek.TUESDAY to "Dienstag",
        DayOfWeek.WEDNESDAY to "Mittwoch",
        DayOfWeek.THURSDAY to "Donnerstag",
        DayOfWeek.FRIDAY to "Freitag",
        DayOfWeek.SATURDAY to "Samstag",
        DayOfWeek.SUNDAY to "Sonntag"
    )

    fun germanDayName(day: DayOfWeek): String = GERMAN_DAYS[day] ?: ""

    fun isSchoolDay(date: LocalDate, holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS): Boolean {
        if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) return false
        return !AbWeekCalendar.isHoliday(date, holidays)
    }

    /**
     * Returns the next school day strictly after [from] (or [from] itself when inclusive and it is a school day).
     */
    fun nextSchoolDay(
        from: LocalDate,
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        inclusive: Boolean = false
    ): LocalDate {
        var candidate = if (inclusive) from else from.plusDays(1)
        var guard = 0
        while (!isSchoolDay(candidate, holidays) && guard < 400) {
            candidate = candidate.plusDays(1)
            guard++
        }
        return candidate
    }

    private fun parseLessonDate(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val parts = trimmed.split(".")
            if (parts.size == 3) {
                LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun activeLessonsOn(
        lessons: List<Lesson>,
        date: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig,
        holidays: List<HolidayPeriod>
    ): List<Lesson> {
        val germanDay = germanDayName(date.dayOfWeek)
        val shortDate = String.format(Locale.GERMAN, "%02d.%02d", date.dayOfMonth, date.monthValue)
        val raw = lessons.filter { lesson ->
            if (lesson.status == LessonStatus.CANCELLED) return@filter false
            val explicit = parseLessonDate(lesson.date)
            if (explicit != null) {
                explicit == date
            } else {
                val d = lesson.day.trim()
                d.equals(germanDay, ignoreCase = true) ||
                    d.startsWith(germanDay, ignoreCase = true) ||
                    d.contains(shortDate)
            }
        }
        return if (date.dayOfWeek == DayOfWeek.WEDNESDAY) {
            PlanParser.applyWednesdayAbFilter(raw, date, wednesdayAbConfig, holidays)
        } else {
            raw
        }
    }

    /**
     * Finds the end of the last non-cancelled lesson on [date], or null when there is none.
     */
    fun lastLessonEndOn(
        lessons: List<Lesson>,
        date: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): LocalDateTime? {
        val ends = activeLessonsOn(lessons, date, wednesdayAbConfig, holidays).mapNotNull { lesson ->
            val info = PlanParser.resolvePeriodTime(lesson.period)
            val endText = info.endTime.ifBlank {
                if (info.startTime.isBlank()) return@mapNotNull null
                val start = runCatching { LocalTime.parse(info.startTime, TIME_FORMAT) }.getOrNull()
                    ?: return@mapNotNull null
                start.plusMinutes(45).format(TIME_FORMAT)
            }
            val time = runCatching { LocalTime.parse(endText, TIME_FORMAT) }.getOrNull() ?: return@mapNotNull null
            LocalDateTime.of(date, time)
        }
        return ends.maxOrNull()
    }

    /**
     * Finds the next date (today if [from] is a school day with lessons remaining) with at least one active lesson.
     */
    fun nextDateWithLastLesson(
        lessons: List<Lesson>,
        from: ZonedDateTime,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): LocalDateTime? {
        val zone = from.zone
        val nowLocal = from.toLocalDateTime()
        for (offset in 0..60) {
            val date = from.toLocalDate().plusDays(offset.toLong())
            if (offset > 0 && !isSchoolDay(date, holidays)) continue
            val end = lastLessonEndOn(lessons, date, wednesdayAbConfig, holidays) ?: continue
            if (end.isAfter(nowLocal)) {
                return end
            }
        }
        return null
    }

    private fun epoch(dt: LocalDateTime, zone: ZoneId): Long =
        dt.atZone(zone).toInstant().toEpochMilli()

    /**
     * Computes the three dynamic presets for the schedule sheet. Labels are stable and German.
     */
    fun computePresets(
        now: ZonedDateTime,
        lessons: List<Lesson>,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<SchedulePreset> {
        val zone = now.zone
        val nowLocal = now.toLocalDateTime()

        val lastLesson = nextDateWithLastLesson(lessons, now, wednesdayAbConfig, holidays)
            ?: run {
                val fallbackDay = nextSchoolDay(now.toLocalDate(), holidays, inclusive = true)
                LocalDateTime.of(fallbackDay, LocalTime.of(15, 0))
            }

        val tomorrowBase = nextSchoolDay(now.toLocalDate(), holidays, inclusive = false)
        val tomorrow = LocalDateTime.of(tomorrowBase, LocalTime.of(7, 30))

        var mondayDate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        if (!LocalDateTime.of(mondayDate, LocalTime.of(8, 0)).isAfter(nowLocal)) {
            mondayDate = mondayDate.plusWeeks(1)
        }
        val monday = LocalDateTime.of(mondayDate, LocalTime.of(8, 0))

        return listOf(
            SchedulePreset(
                kind = SchedulePresetKind.AFTER_LAST_LESSON,
                label = "Nach meiner letzten Stunde",
                epochMillis = epoch(lastLesson, zone)
            ),
            SchedulePreset(
                kind = SchedulePresetKind.TOMORROW_MORNING,
                label = "Morgen um 07:30",
                epochMillis = epoch(tomorrow, zone)
            ),
            SchedulePreset(
                kind = SchedulePresetKind.NEXT_MONDAY,
                label = "Montag um 08:00",
                epochMillis = epoch(monday, zone)
            )
        )
    }

    fun toEpochMillis(
        date: LocalDate,
        time: LocalTime,
        zone: ZoneId = DEFAULT_ZONE
    ): Long = date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    fun toZoned(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): ZonedDateTime =
        Instant.ofEpochMilli(epochMillis).atZone(zone)

    /**
     * Returns a German validation error, or null when the schedule time is valid.
     */
    fun validateScheduleMillis(
        scheduledAtMillis: Long,
        nowMillis: Long,
        zone: ZoneId = DEFAULT_ZONE
    ): String? {
        if (scheduledAtMillis <= nowMillis) return "Der Zeitpunkt muss in der Zukunft liegen."
        val max = nowMillis + MAX_SCHEDULE_AHEAD_DAYS * 24L * 60L * 60L * 1000L
        if (scheduledAtMillis > max) return "Der Zeitpunkt darf höchstens ein Jahr in der Zukunft liegen."
        val zoned = toZoned(scheduledAtMillis, zone)
        if (zoned.year < 2020) return "Ungültiges Datum."
        return null
    }

    fun formatSchedule(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): String {
        val zoned = toZoned(epochMillis, zone)
        return "${zoned.toLocalDate().format(DATE_FORMAT)}, ${zoned.toLocalTime().format(TIME_FORMAT)} Uhr"
    }

    fun formatScheduleShort(epochMillis: Long, zone: ZoneId = DEFAULT_ZONE): String {
        val zoned = toZoned(epochMillis, zone)
        return "${zoned.toLocalDate().format(DATE_FORMAT)} · ${zoned.toLocalTime().format(TIME_FORMAT)}"
    }

    fun formattedDate(date: LocalDate): String = date.format(DATE_FORMAT)

    fun undoWindowEnd(sentAtMillis: Long, undoSeconds: Int): Long =
        sentAtMillis + undoSeconds.coerceIn(5, 10) * 1000L
}
