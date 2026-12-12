package com.monkee.iservplan

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HistoryEntry
import com.monkee.iservplan.data.RecapCalculator
import com.monkee.iservplan.data.RecapCard
import com.monkee.iservplan.data.RecapPeriod
import com.monkee.iservplan.data.SchoolType
import com.monkee.iservplan.model.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class RecapCalculatorTest {

    @Test
    fun `recap counts only entries strictly before today and ignores today and future dates`() {
        val dec10 = LocalDate.of(2026, 12, 10)
        val dec11 = LocalDate.of(2026, 12, 11)
        val dec12 = LocalDate.of(2026, 12, 12)
        val dec14 = LocalDate.of(2026, 12, 14)

        val entries = listOf(
            HistoryEntry(dec10, 1, "WI", "3.11", LessonStatus.NORMAL),
            HistoryEntry(dec10, 2, "WI", "3.11", LessonStatus.CANCELLED),
            // Today (dec11) and future (dec12, dec14) must NOT be counted!
            HistoryEntry(dec11, 1, "M3", "1.32", LessonStatus.NORMAL),
            HistoryEntry(dec12, 1, "E1", "2.10", LessonStatus.CANCELLED),
            HistoryEntry(dec14, 1, "ph", "2.26", LessonStatus.NORMAL)
        )

        val period = RecapPeriod.Monthly(YearMonth.of(2026, 12))
        val stats = RecapCalculator.calculateRecapStats(entries, period, today = dec11)

        assertNotNull(stats)
        assertEquals(1, stats!!.schoolDaysCount)
        assertEquals(dec10, stats.firstRecordedDate)
        assertEquals(dec10, stats.lastRecordedDate)
        assertEquals(1, stats.attendedLessons)
        assertEquals(1, stats.cancelledLessons)
        assertEquals(2, stats.totalLessons)
    }

    @Test
    fun `monthly recap unlocks on 1st of next month and school year recap unlocks on summer holiday start`() {
        val entries = listOf(
            HistoryEntry(LocalDate.of(2026, 11, 10), 1, "WI", "3.11", LessonStatus.NORMAL),
            HistoryEntry(LocalDate.of(2026, 12, 7), 1, "M3", "1.32", LessonStatus.NORMAL)
        )

        // On Dec 31: Nov 2026 is available, Dec 2026 is NOT yet available
        val dec31Recaps = RecapCalculator.findAvailableRecaps(
            entries = entries,
            today = LocalDate.of(2026, 12, 31),
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        assertEquals(listOf("month_2026-11"), dec31Recaps.map { it.id })

        // On Jan 1: Dec 2026 AND Nov 2026 are both available (old recaps stay accessible!)
        val jan1Recaps = RecapCalculator.findAvailableRecaps(
            entries = entries,
            today = LocalDate.of(2027, 1, 1),
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        assertEquals(listOf("month_2026-12", "month_2026-11"), jan1Recaps.map { it.id })

        // On 2027-07-28 (1 day before 2026/27 Sommerferien): no SchoolYear recap yet
        val beforeSummer = RecapCalculator.findAvailableRecaps(
            entries = entries,
            today = LocalDate.of(2027, 7, 28),
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        assertFalse(beforeSummer.any { it is RecapPeriod.SchoolYear })

        // On 2027-07-29 (start of 2026/27 Sommerferien): SchoolYear 2026/27 unlocks with start 2026-09-13!
        val onSummerStart = RecapCalculator.findAvailableRecaps(
            entries = entries,
            today = LocalDate.of(2027, 7, 29),
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        val sy2627 = onSummerStart.filterIsInstance<RecapPeriod.SchoolYear>().firstOrNull { it.schoolYear == "2026/27" }
        assertNotNull(sy2627)
        assertEquals(LocalDate.of(2026, 9, 13), sy2627!!.startDate)
        assertEquals(LocalDate.of(2027, 7, 28), sy2627.endDate)

        // An entry from 2025/26 (2025-10-01) must NOT be counted in 2026/27
        val mixedEntries = entries + HistoryEntry(LocalDate.of(2025, 10, 1), 1, "E1", "2.10", LessonStatus.NORMAL)
        val syStats = RecapCalculator.calculateRecapStats(mixedEntries, sy2627, today = LocalDate.of(2027, 7, 29))
        assertNotNull(syStats)
        assertEquals(2, syStats!!.schoolDaysCount)
        assertEquals(LocalDate.of(2026, 11, 10), syStats.firstRecordedDate)
    }

    @Test
    fun `all recap metrics and card omissions compute accurately`() {
        // Build a complete November 2026 dataset
        val mon = LocalDate.of(2026, 11, 2)
        val tue = LocalDate.of(2026, 11, 3)
        val wed = LocalDate.of(2026, 11, 4)
        val thu = LocalDate.of(2026, 11, 5)
        val fri = LocalDate.of(2026, 11, 6)

        val entries = listOf(
            // Mon: Sleep-in (1 & 2 cancelled), 3 & 4 active, 8 active (Mittagsschule)
            HistoryEntry(mon, 1, "s3", "SH1", LessonStatus.CANCELLED),
            HistoryEntry(mon, 2, "s3", "SH1", LessonStatus.CANCELLED),
            HistoryEntry(mon, 3, "M3", "1.32", LessonStatus.NORMAL),
            HistoryEntry(mon, 4, "M3", "1.32", LessonStatus.NORMAL),
            HistoryEntry(mon, 8, "ch2", "2.22", LessonStatus.NORMAL),

            // Tue: Early end (1 & 2 active, 3 cancelled)
            HistoryEntry(tue, 1, "M3", "1.32", LessonStatus.NORMAL),
            HistoryEntry(tue, 2, "M3", "1.32", LessonStatus.NORMAL),
            HistoryEntry(tue, 3, "d3", "1.27", LessonStatus.CANCELLED),

            // Wed: Completely free day by cancellation (all cancelled)
            HistoryEntry(wed, 1, "s3", "SH1", LessonStatus.CANCELLED),
            HistoryEntry(wed, 2, "s3", "SH1", LessonStatus.CANCELLED),

            // Thu: Clean day without cancellation (streak day 1)
            HistoryEntry(thu, 1, "M3", "1.32", LessonStatus.NORMAL),
            HistoryEntry(thu, 2, "M3", "1.32", LessonStatus.NORMAL),

            // Fri: Clean day without cancellation (streak day 2)
            HistoryEntry(fri, 1, "E1", "2.10", LessonStatus.NORMAL),
            HistoryEntry(fri, 2, "E1", "2.10", LessonStatus.NORMAL)
        )

        val stats = RecapCalculator.calculateRecapStats(
            entries = entries,
            period = RecapPeriod.Monthly(YearMonth.of(2026, 11)),
            today = LocalDate.of(2026, 12, 1)
        )!!

        assertEquals(5, stats.schoolDaysCount)
        assertEquals(9, stats.attendedLessons)
        assertEquals(9 * 45, stats.attendedMinutes)
        assertEquals(5, stats.cancelledLessons)
        assertEquals(14, stats.totalLessons)
        assertEquals(1, stats.afternoonLessons)
        assertEquals(2, stats.sleepInDays) // Mon and Wed both had 1 & 2 cancelled
        assertEquals(1, stats.earlyEndDays)
        assertEquals(1, stats.freeDaysByCancellation)
        assertEquals(DayOfWeek.MONDAY, stats.luckiestWeekday) // 2 on Mon, 1 on Tue, 2 on Wed -> Mon ties & wins by earlier weekday
        assertEquals(2, stats.weekdayCancellations[DayOfWeek.MONDAY])
        assertEquals(1, stats.weekdayCancellations[DayOfWeek.TUESDAY])
        assertEquals(2, stats.weekdayCancellations[DayOfWeek.WEDNESDAY])
        assertEquals(0, stats.weekdayCancellations[DayOfWeek.THURSDAY])
        assertEquals(0, stats.weekdayCancellations[DayOfWeek.FRIDAY])
        assertEquals("M3", stats.mostLoyalCourse)
        assertEquals(3, stats.earlyBirdDays) // Tue, Thu, Fri
        assertEquals(3, stats.distinctRoomsCount) // 1.32, 2.22, 2.10
        assertEquals("1.32", stats.homeRoom)
        assertEquals(6, stats.homeRoomCount)
        assertEquals(2, stats.longestNoCancelStreak) // Thu + Fri
        assertEquals(SchoolType.GLUECKSPILZ, stats.schoolType) // 5/14 = 35.7% >= 15%
    }

    @Test
    fun `cards with zero or missing data are omitted`() {
        val mon = LocalDate.of(2026, 11, 2)
        val entries = listOf(
            HistoryEntry(mon, 1, "M3", "", LessonStatus.NORMAL),
            HistoryEntry(mon, 2, "M3", "", LessonStatus.NORMAL)
        )

        val stats = RecapCalculator.calculateRecapStats(
            entries = entries,
            period = RecapPeriod.Monthly(YearMonth.of(2026, 11)),
            today = LocalDate.of(2026, 12, 1)
        )!!
        val cards = RecapCalculator.buildRecapCards(stats)
        val ids = cards.map { it.id }

        assertTrue("intro" in ids)
        assertTrue("attended" in ids)
        assertTrue("loyal_course" in ids)
        assertTrue("early_bird" in ids)
        assertTrue("streak" in ids)
        assertTrue("school_type" in ids)
        assertTrue("summary_share" in ids)

        // Zero-value cards must be omitted
        assertFalse("cancelled" in ids)
        assertFalse("afternoon" in ids)
        assertFalse("sleep_in" in ids)
        assertFalse("early_end" in ids)
        assertFalse("free_days" in ids)
        assertFalse("luckiest_day" in ids)
        assertFalse("rooms" in ids)
    }

    @Test
    fun `sample history generator produces valid non-empty recap stats`() {
        val today = LocalDate.of(2026, 12, 12)
        val (sampleEntries, samplePeriod) = RecapCalculator.generateSampleHistory(today)
        val stats = RecapCalculator.calculateRecapStats(sampleEntries, samplePeriod, today)
        assertNotNull(stats)
        assertTrue(stats!!.schoolDaysCount > 10)
        assertTrue(RecapCalculator.buildRecapCards(stats).size >= 10)
        assertNull(
            RecapCalculator.calculateRecapStats(emptyList(), samplePeriod, today)
        )
    }
}
