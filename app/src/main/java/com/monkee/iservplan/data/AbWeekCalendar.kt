package com.monkee.iservplan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class SchoolWeekType {
    A,
    B
}

enum class HolidayKind(val label: String) {
    HERBST("Herbstferien"),
    WEIHNACHTEN("Weihnachtsferien"),
    FASCHING("Faschingsferien"),
    OSTERN("Osterferien"),
    PFINGSTEN("Pfingstferien"),
    SOMMER("Sommerferien")
}

/**
 * Represents an official school holiday period (inclusive [start]..[end] in local calendar dates).
 */
data class HolidayPeriod(
    val schoolYear: String,
    val kind: HolidayKind,
    val start: LocalDate,
    val end: LocalDate
)

sealed class DayWeekStatus {
    data class SchoolWeek(val weekType: SchoolWeekType) : DayWeekStatus()
    data class Holiday(val period: HolidayPeriod) : DayWeekStatus()
}

/**
 * Central A/B-week and school holiday engine.
 *
 * Rule:
 * - During official holiday periods, no regular classes take place and A/B counting pauses.
 * - The first actual school week after EVERY holiday period always starts with **A**.
 * - Subsequent school weeks alternate B, A, B, A... until the next holiday period.
 * - Single public holidays or long weekends do not trigger a reset.
 * - All calculations use pure [LocalDate] (no timezone / DST drift).
 */
object AbWeekCalendar {

    private val FALLBACK_ANCHOR_MONDAY: LocalDate = LocalDate.of(2025, 9, 15)

    /**
     * Default Baden-Württemberg school holiday periods for 2025/26 and 2026/27.
     * Additional school years can be added here or via Settings/PrefsManager at runtime.
     */
    val DEFAULT_HOLIDAYS: List<HolidayPeriod> = listOf(
        // Schuljahr 2025/26
        HolidayPeriod("2025/26", HolidayKind.SOMMER, LocalDate.of(2025, 7, 31), LocalDate.of(2025, 9, 13)),
        HolidayPeriod("2025/26", HolidayKind.HERBST, LocalDate.of(2025, 10, 27), LocalDate.of(2025, 10, 31)),
        HolidayPeriod("2025/26", HolidayKind.WEIHNACHTEN, LocalDate.of(2025, 12, 22), LocalDate.of(2026, 1, 5)),
        HolidayPeriod("2025/26", HolidayKind.FASCHING, LocalDate.of(2026, 2, 16), LocalDate.of(2026, 2, 20)),
        HolidayPeriod("2025/26", HolidayKind.OSTERN, LocalDate.of(2026, 3, 30), LocalDate.of(2026, 4, 10)),
        HolidayPeriod("2025/26", HolidayKind.PFINGSTEN, LocalDate.of(2026, 5, 26), LocalDate.of(2026, 6, 5)),
        // Schuljahr 2026/27
        HolidayPeriod("2026/27", HolidayKind.SOMMER, LocalDate.of(2026, 7, 30), LocalDate.of(2026, 9, 12)),
        HolidayPeriod("2026/27", HolidayKind.HERBST, LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 30)),
        HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 9)),
        HolidayPeriod("2026/27", HolidayKind.FASCHING, LocalDate.of(2027, 2, 8), LocalDate.of(2027, 2, 12)),
        HolidayPeriod("2026/27", HolidayKind.OSTERN, LocalDate.of(2027, 3, 22), LocalDate.of(2027, 4, 2)),
        HolidayPeriod("2026/27", HolidayKind.PFINGSTEN, LocalDate.of(2027, 5, 18), LocalDate.of(2027, 5, 29)),
        HolidayPeriod("2026/27", HolidayKind.SOMMER, LocalDate.of(2027, 7, 29), LocalDate.of(2027, 9, 11))
    )

    fun findHoliday(
        date: LocalDate,
        holidays: List<HolidayPeriod> = DEFAULT_HOLIDAYS
    ): HolidayPeriod? {
        return holidays.firstOrNull { !date.isBefore(it.start) && !date.isAfter(it.end) }
    }

    fun isHoliday(
        date: LocalDate,
        holidays: List<HolidayPeriod> = DEFAULT_HOLIDAYS
    ): Boolean = findHoliday(date, holidays) != null

    /**
     * Returns the first actual school day (Mon–Fri, outside any holiday) after [holiday] ends.
     */
    fun firstSchoolDayAfter(
        holiday: HolidayPeriod,
        holidays: List<HolidayPeriod> = DEFAULT_HOLIDAYS
    ): LocalDate {
        var candidate = holiday.end.plusDays(1)
        var guard = 0
        while (guard < 400) {
            val isWeekday = candidate.dayOfWeek != DayOfWeek.SATURDAY &&
                candidate.dayOfWeek != DayOfWeek.SUNDAY
            if (isWeekday && !isHoliday(candidate, holidays)) {
                return candidate
            }
            candidate = candidate.plusDays(1)
            guard++
        }
        return holiday.end.plusDays(1)
    }

    /**
     * Central A/B-week calculation for any local calendar date.
     * Finds the Monday of the first school week after the most recent ended holiday
     * (which is always an A-week) and counts elapsed weeks to [date]'s week.
     */
    fun getWeekType(
        date: LocalDate,
        holidays: List<HolidayPeriod> = DEFAULT_HOLIDAYS
    ): SchoolWeekType {
        val targetMonday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val activeHoliday = findHoliday(date, holidays)
        val referenceDate = activeHoliday?.start?.minusDays(1) ?: date
        val referenceMonday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val resetMonday = holidays
            .filter { !it.end.isAfter(referenceDate) }
            .map { h ->
                firstSchoolDayAfter(h, holidays)
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            }
            .filter { !it.isAfter(referenceMonday) }
            .maxOrNull()
            ?: FALLBACK_ANCHOR_MONDAY

        val weeksElapsed = ChronoUnit.WEEKS.between(resetMonday, targetMonday)
        val mod = ((weeksElapsed % 2L) + 2L) % 2L
        return if (mod == 0L) SchoolWeekType.A else SchoolWeekType.B
    }

    fun getDayStatus(
        date: LocalDate,
        holidays: List<HolidayPeriod> = DEFAULT_HOLIDAYS
    ): DayWeekStatus {
        val holiday = findHoliday(date, holidays)
        return if (holiday != null) {
            DayWeekStatus.Holiday(holiday)
        } else {
            DayWeekStatus.SchoolWeek(getWeekType(date, holidays))
        }
    }

    fun holidaysToJson(holidays: List<HolidayPeriod>): String {
        val arr = JSONArray()
        holidays.sortedBy { it.start }.forEach { h ->
            arr.put(
                JSONObject().apply {
                    put("schoolYear", h.schoolYear)
                    put("kind", h.kind.name)
                    put("start", h.start.toString())
                    put("end", h.end.toString())
                }
            )
        }
        return arr.toString()
    }

    fun parseHolidaysJson(json: String): List<HolidayPeriod> {
        return try {
            val arr = JSONArray(json)
            val result = ArrayList<HolidayPeriod>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val schoolYear = obj.optString("schoolYear", "").trim()
                val kindName = obj.optString("kind", "")
                val kind = HolidayKind.entries.firstOrNull { it.name == kindName } ?: continue
                val start = LocalDate.parse(obj.optString("start", ""))
                val end = LocalDate.parse(obj.optString("end", ""))
                if (schoolYear.isNotEmpty() && !end.isBefore(start)) {
                    result.add(HolidayPeriod(schoolYear, kind, start, end))
                }
            }
            result.sortedBy { it.start }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
