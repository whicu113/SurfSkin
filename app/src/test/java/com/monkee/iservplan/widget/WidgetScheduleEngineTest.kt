package com.monkee.iservplan.widget

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayKind
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WidgetScheduleEngineTest {

    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val monday: LocalDate = LocalDate.of(2026, 12, 7)
    private val tuesday: LocalDate = LocalDate.of(2026, 12, 8)
    private val saturday: LocalDate = LocalDate.of(2026, 12, 12)

    private fun lesson(
        day: String,
        period: String,
        course: String,
        teacher: String = "",
        room: String = "",
        status: LessonStatus = LessonStatus.NORMAL,
        date: String = ""
    ) = Lesson(
        day = day,
        period = period,
        course = course,
        subject = course,
        teacher = teacher,
        room = room,
        status = status,
        date = date
    )

    private fun baseWeek(): List<Lesson> = listOf(
        lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
        lesson("Montag", "02 08:45 09:30", "Englisch", "Mr", "1.04"),
        lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01"),
        lesson("Montag", "05 11:30 12:15", "Deutsch", "Fr", "1.29"),
        lesson("Montag", "08 14:20 15:05", "Biologie", "Bio", "2.22"),
        lesson("Dienstag", "01 07:55 08:40", "M3", "Ef", "2.05"),
        lesson("Dienstag", "03 09:45 10:30", "Geschichte", "Hr", "2.11")
    )

    private fun at(date: LocalDate, hour: Int, minute: Int): LocalDateTime =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute))

    private fun epoch(date: LocalDate, hour: Int, minute: Int): Long =
        at(date, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun noHolidays(): List<HolidayPeriod> = emptyList()

    // ── Next lesson ───────────────────────────────────────────────────────

    @Test
    fun `next lesson reports no schedule when courses or cache are missing`() {
        val noCourses = WidgetScheduleEngine.nextLesson(
            lessons = baseWeek(),
            now = at(monday, 7, 0),
            zoneId = zone,
            holidays = noHolidays(),
            hasCourses = false,
            hasCache = true
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.NO_SCHEDULE, noCourses.phase)
        assertEquals("KEIN PLAN", noCourses.statusLabel)
        assertEquals("Kurse in SurfSkin wählen", noCourses.detail)
        assertEquals("—", noCourses.timeText)
        assertNull(noCourses.countdownTargetEpochMillis)

        val noCache = WidgetScheduleEngine.nextLesson(
            lessons = emptyList(),
            now = at(monday, 7, 0),
            zoneId = zone,
            holidays = noHolidays(),
            hasCourses = true,
            hasCache = false
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.NO_SCHEDULE, noCache.phase)
        assertEquals("In SurfSkin aktualisieren", noCache.detail)
    }

    @Test
    fun `before school shows first lesson countdown and next lesson`() {
        val info = WidgetScheduleEngine.nextLesson(
            lessons = baseWeek(),
            now = at(monday, 7, 0),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.BEFORE_SCHOOL, info.phase)
        assertEquals("VOR SCHULE", info.statusLabel)
        assertEquals("Mathematik", info.subject)
        assertEquals("Mül · 2.10", info.detail)
        assertEquals("07:55", info.timeText)
        assertEquals("Beginn", info.timeCaption)
        assertEquals("noch", info.countdownLabel)
        assertEquals(epoch(monday, 7, 55), info.countdownTargetEpochMillis)
        assertEquals("Danach: Englisch · 08:45", info.footerText)
        assertNull(info.progressPercent)
    }

    @Test
    fun `currently in class shows progress end time and next lesson`() {
        val info = WidgetScheduleEngine.nextLesson(
            lessons = baseWeek(),
            now = at(monday, 8, 10),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.IN_CLASS, info.phase)
        assertEquals("LÄUFT", info.statusLabel)
        assertEquals("Mathematik", info.subject)
        assertEquals("08:40", info.timeText)
        assertEquals("bis", info.timeCaption)
        assertEquals(epoch(monday, 8, 40), info.countdownTargetEpochMillis)
        assertEquals(33, info.progressPercent)
        assertEquals("Danach: Englisch · 08:45", info.footerText)
    }

    @Test
    fun `missing teacher and room never crash and fall back cleanly`() {
        val lessons = listOf(lesson("Montag", "01 07:55 08:40", "Mathematik"))
        val info = WidgetScheduleEngine.nextLesson(lessons, at(monday, 7, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals("Mathematik", info.subject)
        assertEquals("—", info.detail)
    }

    @Test
    fun `break and free period are distinguished correctly`() {
        // 08:42 is inside the 5-minute regular break between periods 1 and 2.
        val breakInfo = WidgetScheduleEngine.nextLesson(
            lessons = baseWeek(),
            now = at(monday, 8, 42),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.BREAK, breakInfo.phase)
        assertEquals(WidgetScheduleEngine.GapKind.REGULAR_BREAK, breakInfo.gapKind)
        assertEquals("PAUSE", breakInfo.statusLabel)
        assertEquals("Englisch", breakInfo.subject)
        assertEquals("Pause bis 08:45", breakInfo.footerText)

        // 10:30–11:30 is a 60-minute gap, not a regular break and not lunch.
        val freeInfo = WidgetScheduleEngine.nextLesson(
            lessons = baseWeek(),
            now = at(monday, 10, 45),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.FREE_PERIOD, freeInfo.phase)
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, freeInfo.gapKind)
        assertEquals("FREI", freeInfo.statusLabel)
        assertEquals("Deutsch", freeInfo.subject)
        assertEquals("Freistunde bis 11:30", freeInfo.footerText)

        // 12:15–14:20 overlaps period 7 lunch.
        val lunchInfo = WidgetScheduleEngine.nextLesson(
            lessons = baseWeek(),
            now = at(monday, 12, 30),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.NextLessonPhase.BREAK, lunchInfo.phase)
        assertEquals(WidgetScheduleEngine.GapKind.LUNCH_BREAK, lunchInfo.gapKind)
        assertEquals("MITTAG", lunchInfo.statusLabel)
        assertEquals("Biologie", lunchInfo.subject)
        assertEquals("Mittagspause bis 14:20", lunchInfo.footerText)
    }

    @Test
    fun `cancelled next lesson is shown as cancelled with the following real lesson`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10", LessonStatus.CANCELLED),
            lesson("Montag", "02 08:45 09:30", "Englisch", "Mr", "1.04"),
            lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01")
        )
        val info = WidgetScheduleEngine.nextLesson(lessons, at(monday, 7, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.CANCELLED, info.phase)
        assertEquals("ENTFALL", info.statusLabel)
        assertEquals("Mathematik", info.subject)
        assertEquals("07:55", info.timeText)
        assertEquals("in", info.countdownLabel)
        assertEquals(epoch(monday, 8, 45), info.countdownTargetEpochMillis)
        assertEquals("08:45 · Englisch", info.footerText)

        val timetable = WidgetScheduleEngine.todayTimetable(lessons, at(monday, 7, 0), holidays = noHolidays())
        val first = timetable.items.first()
        assertEquals("Mathematik", first.subject)
        assertTrue(first.isCancelled)
        assertEquals("Entfall", first.statusLabel)
        assertEquals(WidgetScheduleEngine.Tone.RED, first.statusTone)
    }

    @Test
    fun `substitution keeps lesson active and marks its status`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", "Neu", "4.02", LessonStatus.SUBSTITUTION)
        )
        val info = WidgetScheduleEngine.nextLesson(lessons, at(monday, 7, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.BEFORE_SCHOOL, info.phase)
        assertEquals("Vertretung · Neu · 4.02", info.detail)

        val timetable = WidgetScheduleEngine.todayTimetable(lessons, at(monday, 7, 0), holidays = noHolidays())
        assertEquals("Vertretung", timetable.items.first().statusLabel)
        assertEquals(WidgetScheduleEngine.Tone.ORANGE, timetable.items.first().statusTone)
    }

    @Test
    fun `double lesson is treated as one block without a fake break`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
            lesson("Montag", "02 08:45 09:30", "Mathematik", "Mül", "2.10"),
            lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01")
        )
        // Inside the 5-minute transition of the double lesson, the student is still in class.
        val info = WidgetScheduleEngine.nextLesson(lessons, at(monday, 8, 42), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.IN_CLASS, info.phase)
        assertEquals("Mathematik", info.subject)
        assertEquals("09:30", info.timeText)
        assertTrue((info.progressPercent ?: 0) > 0)

        // The next break is only after the merged double lesson.
        val breakInfo = WidgetScheduleEngine.nextBreak(lessons, at(monday, 8, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.UPCOMING, breakInfo.phase)
        assertEquals("09:30", breakInfo.timeText)
        assertEquals("15 Min.", breakInfo.durationText)
        assertEquals(WidgetScheduleEngine.GapKind.REGULAR_BREAK, breakInfo.gapKind)
        assertEquals("Danach: Physik · 09:45", breakInfo.nextText)

        // Only the double lesson: no break at all.
        val onlyDouble = WidgetScheduleEngine.nextBreak(lessons.take(2), at(monday, 8, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.NO_BREAK, onlyDouble.phase)
        assertEquals("KEINE PAUSE", onlyDouble.statusLabel)
    }

    @Test
    fun `school finished shows the next school day`() {
        val info = WidgetScheduleEngine.nextLesson(baseWeek(), at(monday, 16, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.SCHOOL_FINISHED, info.phase)
        assertEquals("FEIERABEND", info.statusLabel)
        assertEquals("M3", info.subject)
        assertEquals("07:55", info.timeText)
        assertEquals("Morgen", info.timeCaption)
        assertEquals("Nächste Stunde", info.footerText)
        assertNull(info.countdownTargetEpochMillis)

        val today = WidgetScheduleEngine.todayTimetable(baseWeek(), at(monday, 16, 0), holidays = noHolidays())
        assertTrue(today.items.isEmpty())
        assertEquals("Schultag beendet", today.emptyTitle)
        assertEquals("FEIERABEND", today.headerBadge)
        assertTrue(today.emptySubtitle.contains("Morgen 07:55"))
        assertTrue(today.emptySubtitle.contains("M3"))
    }

    @Test
    fun `weekend holiday and empty weekday produce intentional empty states`() {
        val weekend = WidgetScheduleEngine.nextLesson(baseWeek(), at(saturday, 10, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.NO_SCHOOL_DAY, weekend.phase)
        assertEquals("WOCHENENDE", weekend.statusLabel)
        assertEquals("Mathematik", weekend.subject)
        assertEquals("07:55", weekend.timeText)
        assertEquals("Mo", weekend.timeCaption)
        assertEquals(weekend.phase, WidgetScheduleEngine.nextLesson(baseWeek(), at(saturday, 10, 0), zone, WednesdayAbConfig(), noHolidays()).phase)

        val weekendToday = WidgetScheduleEngine.todayTimetable(baseWeek(), at(saturday, 10, 0), holidays = noHolidays())
        assertTrue(weekendToday.items.isEmpty())
        assertEquals("Wochenende", weekendToday.emptyTitle)

        val holiday = listOf(
            HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 9))
        )
        val holidayInfo = WidgetScheduleEngine.nextLesson(baseWeek(), at(LocalDate.of(2026, 12, 23), 10, 0), zone, WednesdayAbConfig(), holiday)
        assertEquals(WidgetScheduleEngine.NextLessonPhase.NO_SCHOOL_DAY, holidayInfo.phase)
        assertEquals("FERIEN", holidayInfo.statusLabel)
        val holidayToday = WidgetScheduleEngine.todayTimetable(baseWeek(), at(LocalDate.of(2026, 12, 23), 10, 0), holidays = holiday)
        assertEquals("Ferien", holidayToday.emptyTitle)

        val emptyMonday = listOf(lesson("Dienstag", "01 07:55 08:40", "M3", "Ef", "2.05"))
        val free = WidgetScheduleEngine.nextLesson(emptyMonday, at(monday, 7, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.NO_SCHOOL_DAY, free.phase)
        assertEquals("HEUTE FREI", free.statusLabel)
        assertEquals("M3", free.subject)
        assertEquals("Morgen", free.timeCaption)
    }

    // ── Today's timetable ─────────────────────────────────────────────────

    @Test
    fun `today timetable shows current lesson free periods lunch and cancellations`() {
        val lessons = baseWeek().toMutableList()
        lessons[2] = lessons[2].copy(status = LessonStatus.CANCELLED)
        lessons.add(lesson("Montag", "06 12:20 13:05", "Chemie", "Ch", "2.22", LessonStatus.SUBSTITUTION))

        val beforeSchool = WidgetScheduleEngine.todayTimetable(lessons, at(monday, 7, 0), holidays = noHolidays())
        assertEquals("Heute", beforeSchool.dayTitle)
        assertEquals("07.12.", beforeSchool.dateLabel)
        assertFalse(beforeSchool.items.any { it.isCurrent })
        assertTrue(beforeSchool.items.any { it.isCancelled && it.subject == "Physik" })
        assertTrue(beforeSchool.items.any { it.kind == WidgetScheduleEngine.TodayItemKind.FREE && it.subject == "Mittagspause" })
        assertTrue(beforeSchool.items.any { it.subject == "Chemie" && it.statusLabel == "Vertretung" })

        val inClass = WidgetScheduleEngine.todayTimetable(lessons, at(monday, 8, 10), holidays = noHolidays())
        assertEquals("LÄUFT", inClass.headerBadge)
        val current = inClass.items.first()
        assertTrue(current.isCurrent)
        assertEquals("Mathematik", current.subject)
        assertFalse(inClass.items.any { it.subject == "Mathematik" && !it.isCurrent })

        val inFree = WidgetScheduleEngine.todayTimetable(lessons, at(monday, 10, 45), holidays = noHolidays())
        val freeItem = inFree.items.first()
        assertEquals(WidgetScheduleEngine.TodayItemKind.FREE, freeItem.kind)
        assertEquals("Freistunde", freeItem.subject)
        assertTrue(freeItem.isCurrent)
        assertEquals("FREI", freeItem.statusLabel)
    }

    // ── Next break ────────────────────────────────────────────────────────

    @Test
    fun `next break reports active lunch break and remaining target`() {
        val info = WidgetScheduleEngine.nextBreak(baseWeek(), at(monday, 12, 30), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.ACTIVE, info.phase)
        assertEquals("LÄUFT", info.statusLabel)
        assertEquals("Mittagspause", info.title)
        assertEquals("14:20", info.timeText)
        assertEquals("bis", info.timeCaption)
        assertEquals("125 Min.", info.durationText)
        assertEquals("noch", info.countdownLabel)
        assertEquals(epoch(monday, 14, 20), info.countdownTargetEpochMillis)
        assertEquals("Danach: Biologie · 14:20", info.nextText)
        assertEquals("Zwischen Deutsch und Biologie", info.detailText)
    }

    @Test
    fun `next break never treats a free period as a regular break`() {
        val upcoming = WidgetScheduleEngine.nextBreak(baseWeek(), at(monday, 10, 15), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.UPCOMING, upcoming.phase)
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, upcoming.gapKind)
        assertEquals("Freistunde", upcoming.title)
        assertEquals("10:30", upcoming.timeText)
        assertEquals("60 Min.", upcoming.durationText)
        assertEquals("Danach: Deutsch · 11:30", upcoming.nextText)

        val active = WidgetScheduleEngine.nextBreak(baseWeek(), at(monday, 10, 35), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.ACTIVE, active.phase)
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, active.gapKind)
        assertEquals("Freistunde", active.title)
        assertEquals("11:30", active.timeText)
        assertEquals("bis", active.timeCaption)
        assertEquals("noch", active.countdownLabel)
        assertEquals("60 Min.", active.durationText)
        assertEquals("Danach: Deutsch · 11:30", active.nextText)
    }

    @Test
    fun `next break skips cancelled lessons and reports school finished`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
            lesson("Montag", "02 08:45 09:30", "Englisch", "Mr", "1.04", LessonStatus.CANCELLED),
            lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01")
        )
        val info = WidgetScheduleEngine.nextBreak(lessons, at(monday, 8, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.UPCOMING, info.phase)
        assertEquals("08:40", info.timeText)
        assertEquals("65 Min.", info.durationText)
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, info.gapKind)
        assertEquals("Danach: Physik · 09:45", info.nextText)

        val finished = WidgetScheduleEngine.nextBreak(baseWeek(), at(monday, 16, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.FINISHED, finished.phase)
        assertEquals("FEIERABEND", finished.statusLabel)
        assertEquals("Freistunde", finished.title)
        assertEquals("Morgen", finished.timeCaption)
        assertEquals("65 Min.", finished.durationText)
        assertNotNull(finished.detailText)
        assertTrue(finished.detailText.startsWith("Nächste Freistunde"))
    }

    @Test
    fun `next break handles weekend and no schedule`() {
        val weekend = WidgetScheduleEngine.nextBreak(baseWeek(), at(saturday, 10, 0), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.BreakPhase.NO_SCHOOL_DAY, weekend.phase)
        assertEquals("WOCHENENDE", weekend.statusLabel)
        assertEquals("Wochenende", weekend.title)
        assertEquals("Mo", weekend.timeCaption)

        val none = WidgetScheduleEngine.nextBreak(emptyList(), at(monday, 10, 0), zone, WednesdayAbConfig(), noHolidays(), hasCourses = false, hasCache = false)
        assertEquals(WidgetScheduleEngine.BreakPhase.NO_SCHEDULE, none.phase)
        assertEquals("—", none.timeText)
    }

    @Test
    fun `gap classification separates regular breaks lunch and free periods`() {
        assertEquals(WidgetScheduleEngine.GapKind.REGULAR_BREAK, WidgetScheduleEngine.classifyGap(8 * 60 + 40, 8 * 60 + 45))
        assertEquals(WidgetScheduleEngine.GapKind.REGULAR_BREAK, WidgetScheduleEngine.classifyGap(10 * 60 + 30, 10 * 60 + 50))
        assertEquals(WidgetScheduleEngine.GapKind.LUNCH_BREAK, WidgetScheduleEngine.classifyGap(12 * 60 + 15, 14 * 60 + 20))
        assertEquals(WidgetScheduleEngine.GapKind.LUNCH_BREAK, WidgetScheduleEngine.classifyGap(13 * 60 + 5, 14 * 60 + 20))
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, WidgetScheduleEngine.classifyGap(10 * 60 + 30, 11 * 60 + 30))
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, WidgetScheduleEngine.classifyGap(11 * 60 + 15, 12 * 60 + 20))
        assertEquals(WidgetScheduleEngine.GapKind.FREE_PERIOD, WidgetScheduleEngine.classifyGap(14 * 60 + 20, 15 * 60 + 10))
    }

    // ── Weekly timetable ──────────────────────────────────────────────────

    @Test
    fun `weekly timetable lists monday to friday with first lesson counts and changes`() {
        val lessons = baseWeek().toMutableList()
        lessons[2] = lessons[2].copy(status = LessonStatus.CANCELLED)
        lessons[4] = lessons[4].copy(status = LessonStatus.SUBSTITUTION)
        val data = WidgetScheduleEngine.weeklyTimetable(
            lessons = lessons,
            now = monday,
            holidays = noHolidays()
        )
        assertEquals("WOCHE", data.title)
        assertEquals("7.–11.12.", data.rangeLabel)
        assertFalse(data.isNextWeek)
        assertEquals(5, data.days.size)
        assertEquals(listOf("MO", "DI", "MI", "DO", "FR"), data.days.map { it.dayShort })
        assertTrue(data.days[0].isToday)
        assertFalse(data.days[1].isToday)

        val mondaySummary = data.days[0]
        assertEquals("07:55", mondaySummary.timeText)
        assertEquals("Mathematik", mondaySummary.subject)
        assertTrue(mondaySummary.subline.contains("4 Std."))
        assertTrue(mondaySummary.subline.contains("1 Entfall"))
        assertTrue(mondaySummary.subline.contains("1 Änderung"))
        assertTrue(mondaySummary.hasCancellation)
        assertTrue(mondaySummary.hasChange)

        val tuesdaySummary = data.days[1]
        assertEquals("07:55", tuesdaySummary.timeText)
        assertEquals("M3", tuesdaySummary.subject)
        assertEquals("2 Std.", tuesdaySummary.subline)
        assertFalse(tuesdaySummary.hasCancellation)

        val fridaySummary = data.days[4]
        assertTrue(fridaySummary.isFree)
        assertEquals("—", fridaySummary.timeText)
        assertEquals("Frei", fridaySummary.subject)
    }

    @Test
    fun `weekly timetable marks holidays and previews next week on weekends`() {
        val holiday = listOf(
            HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 9))
        )
        val data = WidgetScheduleEngine.weeklyTimetable(
            lessons = baseWeek(),
            now = LocalDate.of(2026, 12, 21),
            holidays = holiday
        )
        assertEquals("21.–25.12.", data.rangeLabel)
        assertTrue(data.days[2].isHoliday)
        assertEquals("Ferien", data.days[2].subject)
        assertEquals("Weihnachtsferien", data.days[2].subline)

        val weekend = WidgetScheduleEngine.weeklyTimetable(
            lessons = baseWeek(),
            now = saturday,
            holidays = noHolidays()
        )
        assertTrue(weekend.isNextWeek)
        assertEquals("14.–18.12.", weekend.rangeLabel)
        assertTrue(weekend.days.none { it.isToday })

        val noPlan = WidgetScheduleEngine.weeklyTimetable(
            lessons = emptyList(),
            now = monday,
            holidays = noHolidays(),
            hasCourses = false,
            hasCache = false
        )
        assertEquals(5, noPlan.days.size)
        assertTrue(noPlan.days.all { it.subject == "Kein Plan" })
    }

    // ── School alarm ──────────────────────────────────────────────────────

    @Test
    fun `alarm widget never claims a scheduled alarm when disabled or unarmed`() {
        val disabled = WidgetScheduleEngine.alarmInfo(
            lessons = baseWeek(),
            now = at(monday, 20, 0),
            alarmEnabled = false,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = true,
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.DISABLED, disabled.phase)
        assertEquals("AUS", disabled.statusLabel)
        assertEquals("—", disabled.wakeTime)
        assertEquals("07:55 · M3 · 2.05", disabled.tomorrowText)
        assertFalse(disabled.isActuallyScheduled)

        val noPermission = WidgetScheduleEngine.alarmInfo(
            lessons = baseWeek(),
            now = at(monday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 90,
            exactAlarmAllowed = false,
            alarmArmedInSystem = false,
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.PERMISSION_MISSING, noPermission.phase)
        assertEquals("INAKTIV", noPermission.statusLabel)
        assertEquals("06:25", noPermission.wakeTime)
        assertEquals("Morgen", noPermission.wakeCaption)
        assertTrue(noPermission.detailText.contains("Exakte Alarme"))
        assertFalse(noPermission.isActuallyScheduled)

        val unarmed = WidgetScheduleEngine.alarmInfo(
            lessons = baseWeek(),
            now = at(monday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = false,
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.NOT_ARMED, unarmed.phase)
        assertEquals("06:25", unarmed.wakeTime)
        assertTrue(unarmed.detailText.contains("nicht gestellt"))
        assertFalse(unarmed.isActuallyScheduled)
    }

    @Test
    fun `alarm widget reports scheduled alarm with tomorrow first lesson and lead time`() {
        val scheduled = WidgetScheduleEngine.alarmInfo(
            lessons = baseWeek(),
            now = at(monday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = true,
            fullScreenAllowed = true,
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.SCHEDULED, scheduled.phase)
        assertEquals("AKTIV", scheduled.statusLabel)
        assertEquals("06:25", scheduled.wakeTime)
        assertEquals("Morgen", scheduled.wakeCaption)
        assertEquals("07:55 · M3 · 2.05", scheduled.tomorrowText)
        assertEquals("1 Std. 30 Min. vor Schulbeginn", scheduled.detailText)
        assertTrue(scheduled.isActuallyScheduled)

        val shortLead = WidgetScheduleEngine.alarmInfo(
            lessons = baseWeek(),
            now = at(monday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 45,
            exactAlarmAllowed = true,
            alarmArmedInSystem = true,
            fullScreenAllowed = false,
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals("07:10", shortLead.wakeTime)
        assertTrue(shortLead.detailText.contains("45 Min. vor Schulbeginn"))
        assertTrue(shortLead.detailText.contains("Vollbild-Hinweis fehlt"))
    }

    @Test
    fun `alarm widget handles no upcoming lesson weekend and missing schedule`() {
        val none = WidgetScheduleEngine.alarmInfo(
            lessons = emptyList(),
            now = at(monday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = false,
            zoneId = zone,
            holidays = noHolidays(),
            hasCourses = true,
            hasCache = true
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON, none.phase)
        assertEquals("—", none.wakeTime)
        assertTrue(none.detailText.contains("kein Schulwecker"))
        assertFalse(none.isActuallyScheduled)

        // Friday evening with only Monday lessons: plan is Monday, tomorrow is weekend.
        val friday = LocalDate.of(2026, 12, 11)
        val weekend = WidgetScheduleEngine.alarmInfo(
            lessons = listOf(lesson("Montag", "01 07:55 08:40", "M3", "Ef", "2.05")),
            now = at(friday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = true,
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.SCHEDULED, weekend.phase)
        assertEquals("06:25", weekend.wakeTime)
        assertEquals("Mo", weekend.wakeCaption)
        assertEquals("Wochenende", weekend.tomorrowText)

        val noPlan = WidgetScheduleEngine.alarmInfo(
            lessons = emptyList(),
            now = at(monday, 20, 0),
            alarmEnabled = true,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = false,
            zoneId = zone,
            holidays = noHolidays(),
            hasCourses = false,
            hasCache = false
        )
        assertEquals(WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON, noPlan.phase)
        assertEquals("Kein Plan geladen", noPlan.tomorrowText)
        assertEquals("Kurse in SurfSkin wählen", noPlan.detailText)
    }

    // ── Cache, transitions and shared date resolution ─────────────────────

    @Test
    fun `stale cache detection uses saved timestamp and 24 hour threshold`() {
        val now = 1_000_000_000_000L
        assertFalse(WidgetScheduleEngine.isCacheStale(0L, now))
        assertFalse(WidgetScheduleEngine.isCacheStale(now - 23 * 60 * 60 * 1000L, now))
        assertFalse(WidgetScheduleEngine.isCacheStale(now - 24 * 60 * 60 * 1000L, now))
        assertTrue(WidgetScheduleEngine.isCacheStale(now - 24 * 60 * 60 * 1000L - 1L, now))
    }

    @Test
    fun `next transition uses lesson boundaries and needs cached data`() {
        val next = WidgetScheduleEngine.nextTransitionEpochMillis(
            lessons = baseWeek(),
            now = at(monday, 8, 10),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertEquals(epoch(monday, 8, 40), next)

        val afterLast = WidgetScheduleEngine.nextTransitionEpochMillis(
            lessons = baseWeek(),
            now = at(monday, 16, 0),
            zoneId = zone,
            holidays = noHolidays()
        )
        // Tuesday's first lesson starts at 07:55.
        assertEquals(epoch(tuesday, 7, 55), afterLast)

        val none = WidgetScheduleEngine.nextTransitionEpochMillis(
            lessons = emptyList(),
            now = at(monday, 8, 10),
            zoneId = zone,
            holidays = noHolidays(),
            hasCourses = false,
            hasCache = false
        )
        assertNull(none)
    }

    @Test
    fun `shared date resolution prefers explicit dates and applies holiday and A B rules`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", date = "08.12.2026"),
            lesson("Dienstag", "02 08:45 09:30", "Englisch")
        )
        assertEquals(listOf("Mathematik", "Englisch"), PlanParser.lessonsForDate(lessons, tuesday, holidays = noHolidays()).map { it.course })
        assertEquals(emptyList<String>(), PlanParser.lessonsForDate(lessons, monday, holidays = noHolidays()).map { it.course })
        assertEquals(emptyList<Lesson>(), PlanParser.lessonsForDate(lessons, tuesday, holidays = listOf(HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, tuesday, tuesday))))

        val wednesday = LocalDate.of(2026, 12, 9)
        val wedLessons = listOf(
            lesson("Mittwoch", "01 07:55 08:40", "ek"),
            lesson("Mittwoch", "03 09:45 10:30", "M3")
        )
        val config = WednesdayAbConfig(enabled = true, weekACourse = "ek", weekBCourse = "")
        val filtered = PlanParser.lessonsForDate(
            lessons = wedLessons,
            date = LocalDate.of(2026, 11, 11), // B week after Herbstferien
            wednesdayAbConfig = config,
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        )
        assertEquals(listOf("M3"), filtered.map { it.course })
        assertEquals(listOf("ek", "M3"), PlanParser.lessonsForDate(
            lessons = wedLessons,
            date = LocalDate.of(2026, 11, 4), // A week
            wednesdayAbConfig = config,
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS
        ).map { it.course })
        assertEquals(2, wedLessons.size)
        assertNotNull(PlanParser.germanDayName(wednesday))
    }

    @Test
    fun `after a cancelled first period the next real lesson is a break not before school`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10", LessonStatus.CANCELLED),
            lesson("Montag", "02 08:45 09:30", "Englisch", "Mr", "1.04")
        )
        val info = WidgetScheduleEngine.nextLesson(lessons, at(monday, 8, 42), zone, WednesdayAbConfig(), noHolidays())
        assertEquals(WidgetScheduleEngine.NextLessonPhase.BREAK, info.phase)
        assertEquals("PAUSE", info.statusLabel)
        assertEquals("Englisch", info.subject)
        assertEquals("Pause bis 08:45", info.footerText)
    }

    @Test
    fun `double lessons count as two periods in today and weekly headers`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
            lesson("Montag", "02 08:45 09:30", "Mathematik", "Mül", "2.10"),
            lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01")
        )
        val today = WidgetScheduleEngine.todayTimetable(lessons, at(monday, 7, 0), holidays = noHolidays())
        assertEquals("3 STD.", today.headerBadge)
        assertEquals(2, today.items.first().periodCount)

        val weekly = WidgetScheduleEngine.weeklyTimetable(lessons, monday, holidays = noHolidays())
        assertEquals("3 Std.", weekly.days[0].subline)
    }

    @Test
    fun `long holiday gaps still find the next active lesson`() {
        val holidays = listOf(
            HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 7), LocalDate.of(2027, 1, 10))
        )
        val info = WidgetScheduleEngine.nextLesson(baseWeek(), at(monday, 10, 0), zone, WednesdayAbConfig(), holidays)
        assertEquals(WidgetScheduleEngine.NextLessonPhase.NO_SCHOOL_DAY, info.phase)
        assertEquals("FERIEN", info.statusLabel)
        assertEquals("Mathematik", info.subject)
        assertEquals(LocalDate.of(2027, 1, 11), info.focusDate)
        assertEquals("11.01.", info.timeCaption)
    }

    @Test
    fun `alarm tomorrow uses the holiday label on the day before a holiday`() {
        val holidays = listOf(
            HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 9))
        )
        val info = WidgetScheduleEngine.alarmInfo(
            lessons = baseWeek(),
            now = at(LocalDate.of(2026, 12, 22), 20, 0),
            alarmEnabled = false,
            leadMinutes = 90,
            exactAlarmAllowed = true,
            alarmArmedInSystem = false,
            zoneId = zone,
            holidays = holidays
        )
        assertEquals("Weihnachtsferien", info.tomorrowText)
        assertEquals("MORGEN", info.tomorrowLabel)
    }

    @Test
    fun `wake alarm honors explicit dates like the timetable view`() {
        val lessons = listOf(
            lesson("Montag", "01 07:55 08:40", "Mathematik", date = "14.12.2026"),
            lesson("Dienstag", "01 07:55 08:40", "Englisch", date = "08.12.2026")
        )
        val plan = PlanParser.calculateNextWakeAlarm(
            lessons = lessons,
            leadMinutes = 90,
            now = at(monday, 6, 0),
            zoneId = zone,
            holidays = noHolidays()
        )
        assertNotNull(plan)
        assertEquals(tuesday, plan!!.wakeDateTime.toLocalDate())
        assertEquals("Englisch", plan.firstCourse)
    }
}
