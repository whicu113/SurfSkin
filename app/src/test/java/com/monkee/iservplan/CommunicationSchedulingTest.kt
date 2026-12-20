package com.monkee.iservplan

import com.monkee.iservplan.data.HolidayKind
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.communication.SchedulePresetKind
import com.monkee.iservplan.data.communication.SchedulingLogic
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class CommunicationSchedulingTest {

    private val berlin: ZoneId = ZoneId.of("Europe/Berlin")
    private val noHolidays = emptyList<HolidayPeriod>()

    private fun lesson(
        day: String,
        period: String,
        status: LessonStatus = LessonStatus.NORMAL,
        date: String = "",
        course: String = "M3"
    ) = Lesson(
        day = day,
        period = period,
        course = course,
        subject = "Mathematik",
        teacher = "Mü",
        room = "2.11",
        status = status,
        date = date
    )

    private fun weekLessons(): List<Lesson> = listOf(
        lesson("Montag", "1"), lesson("Montag", "3"), lesson("Montag", "5"),
        lesson("Dienstag", "1"), lesson("Dienstag", "3"), lesson("Dienstag", "5"),
        lesson("Mittwoch", "1"), lesson("Mittwoch", "3"), lesson("Mittwoch", "5"),
        lesson("Donnerstag", "1"), lesson("Donnerstag", "3"), lesson("Donnerstag", "5"),
        lesson("Freitag", "1"), lesson("Freitag", "3"), lesson("Freitag", "5")
    )

    @Test
    fun `lastLessonEndOn picks latest active lesson end`() {
        val date = LocalDate.of(2026, 11, 10) // Tuesday
        val end = SchedulingLogic.lastLessonEndOn(weekLessons(), date, holidays = noHolidays)
        assertEquals(LocalDateTime.of(2026, 11, 10, 12, 15), end)
    }

    @Test
    fun `lastLessonEndOn ignores cancelled lessons`() {
        val date = LocalDate.of(2026, 11, 10)
        val lessons = listOf(
            lesson("Dienstag", "1"),
            lesson("Dienstag", "3"),
            lesson("Dienstag", "5", status = LessonStatus.CANCELLED)
        )
        val end = SchedulingLogic.lastLessonEndOn(lessons, date, holidays = noHolidays)
        assertEquals(LocalDateTime.of(2026, 11, 10, 10, 30), end)
    }

    @Test
    fun `lastLessonEndOn returns null without active lessons`() {
        val date = LocalDate.of(2026, 11, 14) // Saturday
        assertNull(SchedulingLogic.lastLessonEndOn(weekLessons(), date, holidays = noHolidays))
    }

    @Test
    fun `presets use today last lesson when still in the future`() {
        val now = ZonedDateTime.of(2026, 11, 12, 9, 0, 0, 0, berlin) // Thursday
        val presets = SchedulingLogic.computePresets(now, weekLessons(), holidays = noHolidays)
        val afterLast = presets.first { it.kind == SchedulePresetKind.AFTER_LAST_LESSON }
        assertEquals("Nach meiner letzten Stunde", afterLast.label)
        assertEquals(
            ZonedDateTime.of(2026, 11, 12, 12, 15, 0, 0, berlin).toInstant().toEpochMilli(),
            afterLast.epochMillis
        )
    }

    @Test
    fun `presets roll to next school day after last lesson has ended`() {
        val now = ZonedDateTime.of(2026, 11, 10, 14, 0, 0, 0, berlin) // Tuesday afternoon
        val presets = SchedulingLogic.computePresets(now, weekLessons(), holidays = noHolidays)
        val afterLast = presets.first { it.kind == SchedulePresetKind.AFTER_LAST_LESSON }
        assertEquals(
            ZonedDateTime.of(2026, 11, 11, 12, 15, 0, 0, berlin).toInstant().toEpochMilli(),
            afterLast.epochMillis
        )
    }

    @Test
    fun `presets roll over the weekend to Monday`() {
        val saturday = ZonedDateTime.of(2026, 11, 14, 10, 0, 0, 0, berlin)
        val presets = SchedulingLogic.computePresets(saturday, weekLessons(), holidays = noHolidays)
        val afterLast = presets.first { it.kind == SchedulePresetKind.AFTER_LAST_LESSON }
        val tomorrow = presets.first { it.kind == SchedulePresetKind.TOMORROW_MORNING }
        assertEquals(
            ZonedDateTime.of(2026, 11, 16, 12, 15, 0, 0, berlin).toInstant().toEpochMilli(),
            afterLast.epochMillis
        )
        assertEquals(
            ZonedDateTime.of(2026, 11, 16, 7, 30, 0, 0, berlin).toInstant().toEpochMilli(),
            tomorrow.epochMillis
        )
    }

    @Test
    fun `Friday after school schedules on Monday`() {
        val friday = ZonedDateTime.of(2026, 11, 13, 14, 0, 0, 0, berlin)
        val presets = SchedulingLogic.computePresets(friday, weekLessons(), holidays = noHolidays)
        val afterLast = presets.first { it.kind == SchedulePresetKind.AFTER_LAST_LESSON }
        assertEquals(
            ZonedDateTime.of(2026, 11, 16, 12, 15, 0, 0, berlin).toInstant().toEpochMilli(),
            afterLast.epochMillis
        )
    }

    @Test
    fun `nextSchoolDay skips holidays`() {
        val holidays = listOf(
            HolidayPeriod("2026/27", HolidayKind.HERBST, LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 30))
        )
        val next = SchedulingLogic.nextSchoolDay(LocalDate.of(2026, 10, 23), holidays, inclusive = false)
        assertEquals(LocalDate.of(2026, 11, 2), next)
    }

    @Test
    fun `nextSchoolDay is inclusive on a school day`() {
        val next = SchedulingLogic.nextSchoolDay(LocalDate.of(2026, 11, 10), noHolidays, inclusive = true)
        assertEquals(LocalDate.of(2026, 11, 10), next)
    }

    @Test
    fun `Monday preset stays same day before 8 and rolls a week after 8`() {
        val earlyMonday = ZonedDateTime.of(2026, 11, 9, 7, 0, 0, 0, berlin)
        val presetsEarly = SchedulingLogic.computePresets(earlyMonday, weekLessons(), holidays = noHolidays)
        val mondayEarly = presetsEarly.first { it.kind == SchedulePresetKind.NEXT_MONDAY }
        assertEquals(
            ZonedDateTime.of(2026, 11, 9, 8, 0, 0, 0, berlin).toInstant().toEpochMilli(),
            mondayEarly.epochMillis
        )

        val lateMonday = ZonedDateTime.of(2026, 11, 9, 9, 0, 0, 0, berlin)
        val presetsLate = SchedulingLogic.computePresets(lateMonday, weekLessons(), holidays = noHolidays)
        val mondayLate = presetsLate.first { it.kind == SchedulePresetKind.NEXT_MONDAY }
        assertEquals(
            ZonedDateTime.of(2026, 11, 16, 8, 0, 0, 0, berlin).toInstant().toEpochMilli(),
            mondayLate.epochMillis
        )
    }

    @Test
    fun `DST spring transition keeps 07_30 local time on Monday`() {
        // DST starts Sunday 29.03.2026 in Europe/Berlin.
        val saturday = ZonedDateTime.of(2026, 3, 28, 12, 0, 0, 0, berlin)
        val presets = SchedulingLogic.computePresets(saturday, weekLessons(), holidays = noHolidays)
        val tomorrow = presets.first { it.kind == SchedulePresetKind.TOMORROW_MORNING }
        val zoned = SchedulingLogic.toZoned(tomorrow.epochMillis, berlin)
        assertEquals(LocalDate.of(2026, 3, 30), zoned.toLocalDate())
        assertEquals(LocalTime.of(7, 30), zoned.toLocalTime())
        assertEquals("+02:00", zoned.offset.id)
    }

    @Test
    fun `DST autumn transition keeps 07_30 local time on Monday`() {
        // DST ends Sunday 25.10.2026 in Europe/Berlin.
        val saturday = ZonedDateTime.of(2026, 10, 24, 12, 0, 0, 0, berlin)
        val presets = SchedulingLogic.computePresets(saturday, weekLessons(), holidays = noHolidays)
        val tomorrow = presets.first { it.kind == SchedulePresetKind.TOMORROW_MORNING }
        val zoned = SchedulingLogic.toZoned(tomorrow.epochMillis, berlin)
        assertEquals(LocalDate.of(2026, 10, 26), zoned.toLocalDate())
        assertEquals(LocalTime.of(7, 30), zoned.toLocalTime())
        assertEquals("+01:00", zoned.offset.id)
    }

    @Test
    fun `timezone change changes displayed local time for the same instant`() {
        val epoch = ZonedDateTime.of(2026, 11, 10, 7, 30, 0, 0, berlin).toInstant().toEpochMilli()
        val utc = SchedulingLogic.toZoned(epoch, ZoneId.of("UTC"))
        assertEquals(LocalTime.of(6, 30), utc.toLocalTime())
        assertTrue(SchedulingLogic.formatSchedule(epoch, berlin).contains("07:30"))
    }

    @Test
    fun `validateSchedule rejects past and too far future`() {
        val now = ZonedDateTime.of(2026, 11, 10, 12, 0, 0, 0, berlin).toInstant().toEpochMilli()
        assertNotNull(SchedulingLogic.validateScheduleMillis(now - 1, now, berlin))
        assertNotNull(SchedulingLogic.validateScheduleMillis(now, now, berlin))
        assertNull(SchedulingLogic.validateScheduleMillis(now + 60_000, now, berlin))
        val twoYears = now + 2L * 366L * 24L * 60L * 60L * 1000L
        assertNotNull(SchedulingLogic.validateScheduleMillis(twoYears, now, berlin))
    }

    @Test
    fun `undo window is clamped between 5 and 10 seconds`() {
        assertEquals(1000L + 5_000L, SchedulingLogic.undoWindowEnd(1000L, 1))
        assertEquals(1000L + 10_000L, SchedulingLogic.undoWindowEnd(1000L, 99))
        assertEquals(1000L + 7_000L, SchedulingLogic.undoWindowEnd(1000L, 7))
    }

    @Test
    fun `explicit lesson date takes precedence over weekday name`() {
        val date = LocalDate.of(2026, 11, 10)
        val lessons = listOf(
            lesson("Montag", "5", date = "10.11.2026"),
            lesson("Dienstag", "1")
        )
        val end = SchedulingLogic.lastLessonEndOn(lessons, date, holidays = noHolidays)
        assertEquals(LocalDateTime.of(2026, 11, 10, 12, 15), end)
    }

    @Test
    fun `presets fall back to 15_00 when no lessons are known`() {
        val now = ZonedDateTime.of(2026, 11, 10, 9, 0, 0, 0, berlin)
        val presets = SchedulingLogic.computePresets(now, emptyList(), holidays = noHolidays)
        val afterLast = presets.first { it.kind == SchedulePresetKind.AFTER_LAST_LESSON }
        assertEquals(
            ZonedDateTime.of(2026, 11, 10, 15, 0, 0, 0, berlin).toInstant().toEpochMilli(),
            afterLast.epochMillis
        )
    }
}
