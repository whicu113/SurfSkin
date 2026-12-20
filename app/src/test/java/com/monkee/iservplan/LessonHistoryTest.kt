package com.monkee.iservplan

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayKind
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.HistoryEntry
import com.monkee.iservplan.data.LessonHistoryLogic
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LessonHistoryTest {

    @Test
    fun `double periods expand to two entries, period 7 excluded, and duplicates merged`() {
        val today = LocalDate.of(2026, 12, 7) // Monday
        val lessons = listOf(
            Lesson("Montag", "3-4 09:45 11:15", "WI", "WI", "", "3.11", LessonStatus.NORMAL, date = "07.12.2026"),
            Lesson("Montag", "07 Mittagspause", "Mittag", "Mittag", "", "", LessonStatus.NORMAL, date = "07.12.2026"),
            Lesson("Montag", "01 07:55 08:40", "M3", "M3", "", "2.05", LessonStatus.NORMAL, date = "07.12.2026"),
            Lesson("Montag", "01 07:55 08:40", "M3", "M3", "", "2.05", LessonStatus.NORMAL, date = "07.12.2026")
        )

        val merged = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = emptyList(),
            newLessons = lessons,
            today = today
        )

        assertEquals(listOf(1, 3, 4), merged.map { it.period })
        assertTrue(merged.none { it.period == 7 })
        assertEquals("WI", merged[1].course)
        assertEquals("WI", merged[2].course)
    }

    @Test
    fun `period is cancelled only when all entries in that slot are cancelled`() {
        val today = LocalDate.of(2026, 12, 7)
        val lessons = listOf(
            // Period 1: one cancelled, one normal -> NOT cancelled
            Lesson("Montag", "01", "E1", "E1", "", "2.10", LessonStatus.CANCELLED, date = "07.12.2026"),
            Lesson("Montag", "01", "WI", "WI", "", "3.11", LessonStatus.NORMAL, date = "07.12.2026"),
            // Period 2: both cancelled -> CANCELLED
            Lesson("Montag", "02", "E1", "E1", "", "2.10", LessonStatus.CANCELLED, date = "07.12.2026"),
            Lesson("Montag", "02", "WI", "WI", "", "3.11", LessonStatus.CANCELLED, date = "07.12.2026")
        )

        val merged = LessonHistoryLogic.mergeLessonsIntoHistory(emptyList(), lessons, today = today)
        assertEquals(2, merged.size)
        assertEquals(LessonStatus.NORMAL, merged[0].status)
        assertEquals("WI", merged[0].course)
        assertEquals(LessonStatus.CANCELLED, merged[1].status)
    }

    @Test
    fun `past dates are never overwritten while today and future dates update`() {
        val monday = LocalDate.of(2026, 12, 7)
        val tuesday = LocalDate.of(2026, 12, 8)
        val wednesday = LocalDate.of(2026, 12, 9)

        val existing = listOf(
            HistoryEntry(monday, 1, "WI", "1.28", LessonStatus.CANCELLED),
            HistoryEntry(tuesday, 1, "M3", "2.05", LessonStatus.NORMAL)
        )

        // On Tuesday, Monday's cleaned timetable now shows NORMAL, Tuesday shows CANCELLED, Wednesday shows NORMAL
        val newLessons = listOf(
            Lesson("Montag", "01", "WI", "WI", "", "1.28", LessonStatus.NORMAL, date = "07.12.2026"),
            Lesson("Dienstag", "01", "M3", "M3", "", "2.05", LessonStatus.CANCELLED, date = "08.12.2026"),
            Lesson("Mittwoch", "03", "E1", "E1", "", "2.11", LessonStatus.NORMAL, date = "09.12.2026")
        )

        val merged = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = existing,
            newLessons = newLessons,
            today = tuesday
        )

        assertEquals(3, merged.size)
        // Monday stayed CANCELLED!
        assertEquals(LessonStatus.CANCELLED, merged.first { it.date == monday }.status)
        // Tuesday (today) updated to CANCELLED!
        assertEquals(LessonStatus.CANCELLED, merged.first { it.date == tuesday }.status)
        // Wednesday (future) added!
        assertEquals(LessonStatus.NORMAL, merged.first { it.date == wednesday }.status)
    }

    @Test
    fun `weekends, holidays, and missing column dates are never recorded`() {
        val today = LocalDate.of(2026, 12, 7)
        val customHolidays = listOf(
            HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 9))
        )
        val lessons = listOf(
            Lesson("Samstag", "01", "WI", "WI", "", "1.28", LessonStatus.NORMAL, date = "12.12.2026"),
            Lesson("Sonntag", "01", "WI", "WI", "", "1.28", LessonStatus.NORMAL, date = "13.12.2026"),
            Lesson("Mittwoch", "01", "WI", "WI", "", "1.28", LessonStatus.NORMAL, date = "23.12.2026"),
            Lesson("Montag", "01", "WI", "WI", "", "1.28", LessonStatus.NORMAL, date = "")
        )

        val merged = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = emptyList(),
            newLessons = lessons,
            today = today,
            holidays = customHolidays
        )

        assertTrue(merged.isEmpty())
    }

    @Test
    fun `wednesday AB filter is applied when recording history`() {
        // 2026-11-04 is Wednesday in A-week after Herbstferien
        val wedA = LocalDate.of(2026, 11, 4)
        val wedB = LocalDate.of(2026, 11, 11)
        val config = WednesdayAbConfig(enabled = true, weekACourse = "ek", weekBCourse = "")

        val lessonsA = listOf(
            Lesson("Mittwoch", "01", "ek", "ek", "", "1.10", LessonStatus.NORMAL, date = "04.11.2026"),
            Lesson("Mittwoch", "03", "M3", "M3", "", "2.05", LessonStatus.NORMAL, date = "04.11.2026")
        )
        val mergedA = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = emptyList(),
            newLessons = lessonsA,
            today = wedA,
            wednesdayAbConfig = config,
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        assertEquals(listOf(1, 3), mergedA.map { it.period })

        val lessonsB = listOf(
            Lesson("Mittwoch", "01", "ek", "ek", "", "1.10", LessonStatus.NORMAL, date = "11.11.2026"),
            Lesson("Mittwoch", "03", "M3", "M3", "", "2.05", LessonStatus.NORMAL, date = "11.11.2026")
        )
        val mergedB = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = mergedA,
            newLessons = lessonsB,
            today = wedB,
            wednesdayAbConfig = config,
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        val bEntries = mergedB.filter { it.date == wedB }
        assertEquals(listOf(3), bEntries.map { it.period })
    }

    @Test
    fun `history json and weekly lesson date round-trip cleanly`() {
        val entries = listOf(
            HistoryEntry(LocalDate.of(2026, 12, 7), 1, "WI", "3.11", LessonStatus.NORMAL),
            HistoryEntry(LocalDate.of(2026, 12, 8), 3, "M3", "2.05", LessonStatus.CANCELLED)
        )
        val parsed = LessonHistoryLogic.parseEntriesJson(LessonHistoryLogic.entriesToJson(entries))
        assertEquals(entries, parsed)

        val lessons = listOf(
            Lesson("Montag", "01", "WI", "WI", "", "3.11", LessonStatus.NORMAL, date = "07.12.2026")
        )
        val roundTripped = PlanParser.parseWeeklyLessons(PlanParser.lessonsToJson(lessons))
        assertEquals("07.12.2026", roundTripped.first().date)
    }

    @Test
    fun `backup export, import merge preserves existing days and rejects broken or oversized files`() {
        val dec7 = LocalDate.of(2026, 12, 7)
        val dec8 = LocalDate.of(2026, 12, 8)
        val dec9 = LocalDate.of(2026, 12, 9)

        val existing = listOf(
            HistoryEntry(dec7, 1, "WI", "3.11", LessonStatus.CANCELLED),
            HistoryEntry(dec8, 1, "M3", "1.32", LessonStatus.NORMAL)
        )
        val toExport = listOf(
            // dec7 has DIFFERENT status in backup -> must NOT overwrite existing dec7!
            HistoryEntry(dec7, 1, "WI", "3.11", LessonStatus.NORMAL),
            // dec9 is missing locally -> must be added!
            HistoryEntry(dec9, 3, "E1", "2.10", LessonStatus.NORMAL),
            HistoryEntry(dec9, 4, "E1", "2.10", LessonStatus.NORMAL)
        )

        val exportedJson = LessonHistoryLogic.entriesToJson(toExport)
        val imported = LessonHistoryLogic.parseBackupJson(exportedJson).getOrThrow()
        val merged = LessonHistoryLogic.mergeImportedHistory(existing, imported)

        assertEquals(4, merged.size)
        // Existing dec7 stayed CANCELLED and dec8 stayed intact
        assertEquals(LessonStatus.CANCELLED, merged.first { it.date == dec7 }.status)
        assertEquals("M3", merged.first { it.date == dec8 }.course)
        // Missing dec9 was added
        assertEquals(2, merged.count { it.date == dec9 })

        // Broken JSON / missing entries / invalid status / >2MB must fail
        assertTrue(LessonHistoryLogic.parseBackupJson("not-json").isFailure)
        assertTrue(LessonHistoryLogic.parseBackupJson("""{"version":1}""").isFailure)
        assertTrue(LessonHistoryLogic.parseBackupJson("""{"entries":[{"date":"bad","period":1,"status":"NORMAL"}]}""").isFailure)
        val huge = "x".repeat(LessonHistoryLogic.MAX_BACKUP_BYTES + 1)
        assertTrue(LessonHistoryLogic.parseBackupJson(huge).isFailure)
    }
}
