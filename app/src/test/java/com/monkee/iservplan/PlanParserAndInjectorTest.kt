package com.monkee.iservplan

import com.monkee.iservplan.data.JsInjector
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.model.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanParserAndInjectorTest {

    @Test
    fun `buildFilterScript embeds escaped courses and flags without leaked Kotlin templates`() {
        val script = JsInjector.buildFilterScript(
            courses = listOf("ph", "E1", "M3", "d3", "s", "F\"test"),
            darkMode = true,
            hideNav = true
        )

        assertTrue(script.contains("\"ph\""))
        assertTrue(script.contains("\"E1\""))
        assertTrue(script.contains("\"F\\\"test\""))
        assertTrue(script.contains("darkMode: true"))
        assertTrue(script.contains("hideNav: true"))
        assertFalse(script.contains("\$coursesJson"))
        assertFalse(script.contains("\$darkFlag"))
        assertFalse(script.contains("\$hideNavFlag"))
    }

    @Test
    fun `parseFilterStats parses valid and invalid json safely`() {
        val stats = PlanParser.parseFilterStats(
            """{"total":11,"cancelled":4,"changed":5,"scanned":20,"date":"01.12.2026"}"""
        )
        assertEquals(11, stats.total)
        assertEquals(4, stats.cancelled)
        assertEquals(5, stats.changed)
        assertEquals(20, stats.scanned)
        assertEquals("01.12.2026", stats.date)

        val fallback = PlanParser.parseFilterStats("not-json")
        assertEquals(0, fallback.total)
        assertEquals("", fallback.date)
    }

    @Test
    fun `parseWeeklyLessons maps statuses and fields correctly`() {
        val json = """
            [
              {"day":"Montag","period":"1. Std","course":"F","room":"2.10","status":"NORMAL","info":"12 F 2.10"},
              {"day":"Dienstag","period":"3. Std","course":"ph","room":"1.03","status":"CANCELLED","info":"12 ph 1.03 Entfall"},
              {"day":"Mittwoch","period":"5. Std","course":"E1","room":"3.01","status":"SUBSTITUTION","info":"12 E1 Vertr."}
            ]
        """.trimIndent()

        val lessons = PlanParser.parseWeeklyLessons(json)
        assertEquals(3, lessons.size)
        assertEquals("Montag", lessons[0].day)
        assertEquals(LessonStatus.NORMAL, lessons[0].status)
        assertEquals("2.10", lessons[0].room)

        assertEquals(LessonStatus.CANCELLED, lessons[1].status)
        assertEquals("ph", lessons[1].course)

        assertEquals(LessonStatus.SUBSTITUTION, lessons[2].status)
    }

    @Test
    fun `parseDiscoveredCourses filters blanks and keeps order`() {
        val list = PlanParser.parseDiscoveredCourses("""["ph", " ", "M3", "E1"]""")
        assertEquals(listOf("ph", "M3", "E1"), list)
    }

    @Test
    fun `parseCourseSuggestions and filterCourseSuggestions rank Leistungsfach and teacher options`() {
        val json = """
            [
              {"subject":"m1","teacher":"Sc","rooms":"1.04"},
              {"subject":"M1","teacher":"Ab","rooms":"1.01"},
              {"subject":"M2","teacher":"Cd","rooms":"1.02"},
              {"subject":"M3","teacher":"Ef","rooms":"1.03"},
              {"subject":"s3","teacher":"Hr","rooms":"SH1"},
              {"subject":"s3","teacher":"Mr","rooms":"SH2"}
            ]
        """.trimIndent()

        val all = PlanParser.parseCourseSuggestions(json)
        assertEquals(6, all.size)
        assertTrue(all[1].isLeistungsfach)
        assertFalse(all[0].isLeistungsfach)

        val mResults = PlanParser.filterCourseSuggestions("M", all)
        assertEquals(listOf("M1 (Ab)", "M2 (Cd)", "M3 (Ef)", "m1 (Sc)"), mResults.map { it.id })

        val s3Results = PlanParser.filterCourseSuggestions("s3", all)
        assertEquals(listOf("s3 (Hr)", "s3 (Mr)"), s3Results.map { it.id })

        val mrResults = PlanParser.filterCourseSuggestions("Mr", all)
        assertEquals(listOf("s3 (Mr)"), mrResults.map { it.id })
    }

    @Test
    fun `resolvePeriodTime extracts DOM times and falls back to default schedule`() {
        val fromDom = PlanParser.resolvePeriodTime("03 09:45 11:15")
        assertEquals("09:45", fromDom.startTime)
        assertEquals("11:15", fromDom.endTime)
        assertEquals("3. Std.", fromDom.periodLabel)

        val spanBlock = PlanParser.resolvePeriodTime("1-2 07:55 08:40")
        assertEquals("07:55", spanBlock.startTime)
        assertEquals("09:30", spanBlock.endTime)
        assertEquals("1.–2. Std.", spanBlock.periodLabel)

        val endTimeOnlyRescue = PlanParser.resolvePeriodTime("01 08:40")
        assertEquals("07:55", endTimeOnlyRescue.startTime)
        assertEquals("08:40", endTimeOnlyRescue.endTime)

        val fallbackSingle = PlanParser.resolvePeriodTime("5")
        assertEquals("11:30", fallbackSingle.startTime)
        assertEquals("12:15", fallbackSingle.endTime)
        assertEquals("5. Std.", fallbackSingle.periodLabel)

        val fallbackDouble = PlanParser.resolvePeriodTime("10 - 11")
        assertEquals("16:05", fallbackDouble.startTime)
        assertEquals("17:35", fallbackDouble.endTime)
        assertEquals("10.–11. Std.", fallbackDouble.periodLabel)
    }

    @Test
    fun `summarizeDayStart calculates delayed start when early lessons cancel`() {
        val lessons = listOf(
            com.monkee.iservplan.model.Lesson(
                day = "Montag",
                period = "01 07:55 08:40",
                course = "ph",
                subject = "ph",
                teacher = "",
                room = "1.03",
                status = LessonStatus.CANCELLED
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Montag",
                period = "03 09:45 11:15",
                course = "E1",
                subject = "E1",
                teacher = "",
                room = "3.01",
                status = LessonStatus.NORMAL
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Montag",
                period = "05 11:30 12:15",
                course = "M3",
                subject = "M3",
                teacher = "",
                room = "2.05",
                status = LessonStatus.NORMAL
            )
        )

        val summary = PlanParser.summarizeDayStart(lessons)
        assertEquals("09:45", summary?.startTime)
        assertEquals("E1", summary?.firstCourse)
        assertTrue(summary?.isDelayed == true)
        assertFalse(summary?.allCancelled == true)

        val allCancelledSummary = PlanParser.summarizeDayStart(
            lessons.map { it.copy(status = LessonStatus.CANCELLED) }
        )
        assertTrue(allCancelledSummary?.allCancelled == true)
    }

    @Test
    fun `buildAvailableDays preserves all weekdays and resolvePreferredDay picks today`() {
        val tuesdayMissingLessons = listOf(
            com.monkee.iservplan.model.Lesson("Montag", "01", "ph", "ph", "", "1.03", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Mittwoch", "03", "E1", "E1", "", "3.01", LessonStatus.NORMAL)
        )
        val days = PlanParser.buildAvailableDays(tuesdayMissingLessons)
        assertEquals(listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag"), days)

        val tuesday = java.time.LocalDate.of(2026, 12, 1) // Tuesday
        assertEquals("Dienstag", PlanParser.resolvePreferredDay(days, today = tuesday))

        val saturday = java.time.LocalDate.of(2026, 12, 5) // Saturday -> next school day Montag
        assertEquals("Montag", PlanParser.resolvePreferredDay(days, today = saturday))

        val dateOnlyDays = listOf("01.12.2026", "02.12.2026")
        assertEquals("01.12.2026", PlanParser.resolvePreferredDay(dateOnlyDays, today = tuesday))
    }

    @Test
    fun `calculateNextWakeAlarm handles cancellations, lead time, and day rollovers`() {
        val mondayTuesday = listOf(
            com.monkee.iservplan.model.Lesson("Montag", "01 07:55 08:40", "ph", "ph", "", "1.03", LessonStatus.CANCELLED),
            com.monkee.iservplan.model.Lesson("Montag", "03 09:45 11:15", "E1", "E1", "", "2.11", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Dienstag", "01 07:55 08:40", "M3", "M3", "", "2.05", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Mittwoch", "01 07:55 08:40", "EK", "EK", "", "2.11", LessonStatus.CANCELLED)
        )

        // Monday 06:00 -> 1st period cancelled, starts 09:45 minus 90 min = 08:15
        val earlyMonday = java.time.LocalDateTime.of(2026, 11, 30, 6, 0)
        val monAlarm = PlanParser.calculateNextWakeAlarm(mondayTuesday, leadMinutes = 90, now = earlyMonday)
        assertEquals("08:15", monAlarm?.wakeTimeText)
        assertEquals("Montag", monAlarm?.dayName)
        assertEquals("09:45", monAlarm?.schoolStartTime)
        assertEquals("E1", monAlarm?.firstCourse)
        assertTrue(monAlarm?.isDelayedByCancellation == true)

        // Monday 20:00 -> past Monday wake, schedules Tuesday 07:55 - 90 min = 06:25
        val mondayNight = java.time.LocalDateTime.of(2026, 11, 30, 20, 0)
        val tueAlarm = PlanParser.calculateNextWakeAlarm(mondayTuesday, leadMinutes = 90, now = mondayNight)
        assertEquals("06:25", tueAlarm?.wakeTimeText)
        assertEquals("Dienstag", tueAlarm?.dayName)
        assertEquals("07:55", tueAlarm?.schoolStartTime)
        assertFalse(tueAlarm?.isDelayedByCancellation == true)

        // Tuesday evening -> Wednesday is fully cancelled, skips to next Monday!
        val tuesdayNight = java.time.LocalDateTime.of(2026, 12, 1, 20, 0)
        val skipWed = PlanParser.calculateNextWakeAlarm(mondayTuesday, leadMinutes = 90, now = tuesdayNight)
        assertEquals("Montag", skipWed?.dayName)
        assertEquals("08:15", skipWed?.wakeTimeText)

        // Round-trip serialization preserves fields cleanly
        val roundTripped = PlanParser.parseWeeklyLessons(PlanParser.lessonsToJson(mondayTuesday))
        assertEquals(mondayTuesday.size, roundTripped.size)
        assertEquals("03 09:45 11:15", roundTripped[1].period)
        assertEquals(LessonStatus.CANCELLED, roundTripped[0].status)
    }

    @Test
    fun `calculateNextEveningCheckEpochMillis picks tonight before check hour and tomorrow after`() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val beforeTenPm = java.time.LocalDateTime.of(2026, 12, 1, 20, 50)
        val sameNight = java.time.Instant.ofEpochMilli(
            PlanParser.calculateNextEveningCheckEpochMillis(22, 0, now = beforeTenPm, zoneId = zone)
        ).atZone(zone).toLocalDateTime()
        assertEquals(java.time.LocalDateTime.of(2026, 12, 1, 22, 0), sameNight)

        val afterTenPm = java.time.LocalDateTime.of(2026, 12, 1, 22, 5)
        val nextNight = java.time.Instant.ofEpochMilli(
            PlanParser.calculateNextEveningCheckEpochMillis(22, 0, now = afterTenPm, zoneId = zone)
        ).atZone(zone).toLocalDateTime()
        assertEquals(java.time.LocalDateTime.of(2026, 12, 2, 22, 0), nextNight)
    }

    @Test
    fun `calculateNextBreakNotification triggers only after prior lesson and expires 5m after start`() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val lessons = listOf(
            // Period 1 cancelled -> E1 at 09:45 is first active lesson (must NOT trigger break before E1!)
            com.monkee.iservplan.model.Lesson("Montag", "01 07:55 08:40", "EK", "EK", "", "2.11", LessonStatus.CANCELLED),
            com.monkee.iservplan.model.Lesson("Montag", "03 09:45 10:30", "E1", "E1", "", "2.11", LessonStatus.NORMAL),
            // Back-to-back period 4 (0 min gap -> must NOT fire inside Doppelstunde!)
            com.monkee.iservplan.model.Lesson("Montag", "04 10:30 11:15", "E1", "E1", "", "2.11", LessonStatus.NORMAL),
            // Period 5 starts 11:30 -> 15 min break after E1 ends at 11:15 -> notify 11:15, cancel 11:35
            com.monkee.iservplan.model.Lesson("Montag", "05 11:30 12:15", "d3", "d3", "", "1.29", LessonStatus.ROOM_CHANGE),
            // Period 6 ends 13:05, Mittagspause -> Period 8 starts 14:20 -> >20m gap -> notify 14:05, cancel 14:25
            com.monkee.iservplan.model.Lesson("Montag", "06 12:20 13:05", "ph", "ph", "", "1.03", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Montag", "08 14:20 15:05", "M3", "M3", "", "2.05", LessonStatus.NORMAL)
        )

        // At 07:00 Monday: must NOT remind before E1 (no prior school!), instead schedules 11:15 break before d3!
        val earlyMon = java.time.LocalDateTime.of(2026, 11, 30, 7, 0)
        val firstBreak = PlanParser.calculateNextBreakNotification(lessons, now = earlyMon, zoneId = zone)
        assertEquals("11:15", firstBreak?.notifyTimeText)
        assertEquals("d3", firstBreak?.nextCourse)
        assertEquals("1.29", firstBreak?.nextRoom)
        assertEquals(LessonStatus.ROOM_CHANGE, firstBreak?.nextStatus)
        assertEquals("11:30", firstBreak?.nextStartTime)
        val expectedCancel1 = java.time.LocalDateTime.of(2026, 11, 30, 11, 35)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedCancel1, firstBreak?.cancelEpochMillis)

        // At 12:30 Monday (in period 6): next break is Mittagspause before M3 (14:20) -> notifies 14:05, cancels 14:25
        val noonMon = java.time.LocalDateTime.of(2026, 11, 30, 12, 30)
        val lunchBreak = PlanParser.calculateNextBreakNotification(lessons, now = noonMon, zoneId = zone)
        assertEquals("14:05", lunchBreak?.notifyTimeText)
        assertEquals("M3", lunchBreak?.nextCourse)
        assertEquals("2.05", lunchBreak?.nextRoom)
        val expectedCancel2 = java.time.LocalDateTime.of(2026, 11, 30, 14, 25)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedCancel2, lunchBreak?.cancelEpochMillis)
    }

    @Test
    fun `ab week calendar resets to A after every holiday and alternates across year boundaries`() {
        val holidays = com.monkee.iservplan.data.AbWeekCalendar.DEFAULT_HOLIDAYS

        // 1 & 2: Start of 2026/27 after Sommerferien (2026-09-14) = A, then B, then A
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 9, 16), holidays)
        )
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.B,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 9, 23), holidays)
        )
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 9, 30), holidays)
        )

        // 3: Before Herbstferien 2026 (2026-10-21) = B -> during Herbstferien = Holiday -> after (2026-11-04) = A
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.B,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 10, 21), holidays)
        )
        assertTrue(com.monkee.iservplan.data.AbWeekCalendar.isHoliday(java.time.LocalDate.of(2026, 10, 28), holidays))
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 11, 4), holidays)
        )

        // 4: Before Weihnachtsferien 2026/27 (2026-12-21, week 7 after Herbstferien) = B -> after (2027-01-13) = A!
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.B,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 12, 21), holidays)
        )
        assertTrue(com.monkee.iservplan.data.AbWeekCalendar.isHoliday(java.time.LocalDate.of(2026, 12, 31), holidays))
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 1, 13), holidays)
        )

        // 5: Before Osterferien 2027 (2027-03-17) -> after Osterferien (2027-04-07) = A!
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 4, 7), holidays)
        )
        // Before Pfingstferien 2027 (2027-05-12) = B -> after Pfingstferien (2027-06-02) = A!
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.B,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 5, 12), holidays)
        )
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 6, 2), holidays)
        )

        // 6: New school year 2027/28 after Sommerferien 2027 (ends 2027-09-11) -> 2027-09-15 = A, 2027-09-22 = B
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 9, 15), holidays)
        )
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.B,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 9, 22), holidays)
        )

        // 7: Year boundary inside a continuous period without holiday (custom period check)
        val noDecHoliday = listOf(
            com.monkee.iservplan.data.HolidayPeriod(
                "2026/27",
                com.monkee.iservplan.data.HolidayKind.HERBST,
                java.time.LocalDate.of(2026, 12, 14),
                java.time.LocalDate.of(2026, 12, 18)
            )
        )
        // 2026-12-21 = A, 2026-12-28 = B, 2027-01-04 = A (crosses Dec 31 -> Jan 1 cleanly)
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 12, 23), noDecHoliday)
        )
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.B,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2026, 12, 30), noDecHoliday)
        )
        assertEquals(
            com.monkee.iservplan.data.SchoolWeekType.A,
            com.monkee.iservplan.data.AbWeekCalendar.getWeekType(java.time.LocalDate.of(2027, 1, 6), noDecHoliday)
        )
    }

    @Test
    fun `wednesday AB filter handles dual courses, no-class option, holidays, and wake alarm`() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val holidays = com.monkee.iservplan.data.AbWeekCalendar.DEFAULT_HOLIDAYS
        val lessons = listOf(
            com.monkee.iservplan.model.Lesson("Mittwoch", "01 07:55 08:40", "ek", "ek", "", "1.10", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Mittwoch", "02 08:45 09:30", "ek", "ek", "", "1.10", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Mittwoch", "03 09:45 10:30", "M3", "M3", "", "2.05", LessonStatus.NORMAL)
        )
        // Student has "ek" in A-week and NO class ("") in B-week
        val config = com.monkee.iservplan.model.WednesdayAbConfig(
            enabled = true,
            weekACourse = "ek",
            weekBCourse = ""
        )

        // 2026-11-04 is Wednesday in A-week (first week after Herbstferien) -> wake at 06:25 for ek (07:55)
        val wedA = PlanParser.calculateNextWakeAlarm(
            lessons = lessons,
            leadMinutes = 90,
            now = java.time.LocalDateTime.of(2026, 11, 4, 5, 0),
            zoneId = zone,
            wednesdayAbConfig = config,
            holidays = holidays
        )
        assertEquals("06:25", wedA?.wakeTimeText)
        assertEquals("ek", wedA?.firstCourse)

        // 2026-11-11 is Wednesday in B-week -> no class in 1./2. period -> wake at 08:15 for M3 (09:45)!
        val wedB = PlanParser.calculateNextWakeAlarm(
            lessons = lessons,
            leadMinutes = 90,
            now = java.time.LocalDateTime.of(2026, 11, 11, 5, 0),
            zoneId = zone,
            wednesdayAbConfig = config,
            holidays = holidays
        )
        assertEquals("08:15", wedB?.wakeTimeText)
        assertEquals("M3", wedB?.firstCourse)

        // During Herbstferien (2026-10-27 Tuesday): skips Wed/Thu/Fri of holidays, wakes Monday 2026-11-02 (or Wed 2026-11-04 in this Wed-only fixture)!
        val duringHoliday = PlanParser.calculateNextWakeAlarm(
            lessons = lessons,
            leadMinutes = 90,
            now = java.time.LocalDateTime.of(2026, 10, 27, 8, 0),
            zoneId = zone,
            wednesdayAbConfig = config,
            holidays = holidays
        )
        assertEquals(java.time.LocalDate.of(2026, 11, 4), duringHoliday?.wakeDateTime?.toLocalDate())
        assertEquals("ek", duringHoliday?.firstCourse)
    }

    @Test
    fun `filterLessonsForCourses enforces strict case, course numbers, and teacher disambiguation`() {
        val allLessons = listOf(
            com.monkee.iservplan.model.Lesson(
                day = "Montag",
                period = "01 07:55 08:40",
                course = "E1",
                subject = "E1",
                teacher = "Ab",
                room = "2.10",
                status = LessonStatus.NORMAL,
                info = "12 E1 Ab 2.10"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Montag",
                period = "01 07:55 08:40",
                course = "e 1",
                subject = "e 1",
                teacher = "Cd",
                room = "1.05",
                status = LessonStatus.NORMAL,
                info = "12 e 1 Cd 1.05"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Dienstag",
                period = "03 09:45 10:30",
                course = "M3",
                subject = "M3",
                teacher = "Ef",
                room = "3.01",
                status = LessonStatus.CANCELLED,
                info = "12 M3 Ef 3.01 Entfall"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Dienstag",
                period = "03 09:45 10:30",
                course = "M1",
                subject = "M1",
                teacher = "Gh",
                room = "3.02",
                status = LessonStatus.NORMAL,
                info = "12 M1 Gh 3.02"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Mittwoch",
                period = "05 11:30 12:15",
                course = "s3",
                subject = "s3",
                teacher = "Mr",
                room = "SH1",
                status = LessonStatus.NORMAL,
                info = "12 s3 Mr SH1"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Mittwoch",
                period = "05 11:30 12:15",
                course = "s3",
                subject = "s3",
                teacher = "Hr",
                room = "SH2",
                status = LessonStatus.NORMAL,
                info = "12 s3 Hr SH2"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Donnerstag",
                period = "08 14:20 15:05",
                course = "PH",
                subject = "PH",
                teacher = "Xy",
                room = "P1",
                status = LessonStatus.NORMAL,
                info = "12 PH Xy P1"
            ),
            com.monkee.iservplan.model.Lesson(
                day = "Donnerstag",
                period = "08 14:20 15:05",
                course = "ph",
                subject = "ph",
                teacher = "Zz",
                room = "P2",
                status = LessonStatus.NORMAL,
                info = "12 ph Zz P2"
            )
        )

        val myPlan = PlanParser.filterLessonsForCourses(
            allLessons = allLessons,
            courses = listOf("E1", "M3", "s3 (Mr)", "ph")
        )
        assertEquals(4, myPlan.size)
        assertEquals(listOf("E1", "M3", "s3 (Mr)", "ph"), myPlan.map { it.course })

        val friendPlan = PlanParser.filterLessonsForCourses(
            allLessons = allLessons,
            courses = listOf("e1", "M1", "s3 (Hr)", "PH")
        )
        assertEquals(4, friendPlan.size)
        assertEquals(listOf("e1", "M1", "s3 (Hr)", "PH"), friendPlan.map { it.course })
    }

    @Test
    fun `lessonsToJson and parseWeeklyLessons preserve subject and teacher`() {
        val original = listOf(
            com.monkee.iservplan.model.Lesson(
                day = "Montag",
                period = "01 07:55 08:40",
                course = "s3",
                subject = "s3",
                teacher = "Mr",
                room = "SH1",
                status = LessonStatus.NORMAL,
                info = "12 s3 Mr SH1",
                date = "07.12.2026"
            )
        )
        val json = PlanParser.lessonsToJson(original)
        val parsed = PlanParser.parseWeeklyLessons(json)
        assertEquals(1, parsed.size)
        assertEquals("s3", parsed[0].subject)
        assertEquals("Mr", parsed[0].teacher)
        assertEquals("07.12.2026", parsed[0].date)
    }

    @Test
    fun `buildFilterScript scopes timetable filtering to timetable pages and cleans other pages`() {
        val script = JsInjector.buildFilterScript(
            courses = listOf("ph", "E1", "M3"),
            darkMode = false,
            hideNav = true
        )

        // Timetable filtering only runs on timetable pages; login, print and Files are cleaned.
        assertTrue(script.contains("function isPrintPage(doc)"))
        assertTrue(script.contains("function isTimetablePagePath()"))
        assertTrue(script.contains("path === '/iserv/timetable'"))
        assertTrue(script.contains("path === '/iserv/dsa-timetable/timetable'"))
        assertFalse(script.contains("path.indexOf('/plan')"))
        assertTrue(script.contains("if (isLoginPage(document) || isPrintPage(document) || !isPlanPage)"))
        assertTrue(script.contains("function saveInlineDisplay(el)"))
        assertTrue(script.contains("function restoreInlineDisplay(el)"))
        assertTrue(script.contains("data-isp-orig-display-priority"))
        assertTrue(script.contains("cleanupTimetableUi();"))
        assertTrue(script.contains("oldBanner.remove()"))
        assertTrue(script.contains("classList.remove('isp-has-banner')"))
        assertTrue(script.contains("unmarkAll(docsToClean[i])"))

        // Secondary table guard before MODE 2 substitution-list filtering
        assertTrue(script.contains("table.classList.contains('printerchoice')"))
        assertTrue(script.contains("table.closest('.print-job, form[name=\"print\"]')"))

        // Existing .isp-hide !important CSS rule for plan views remains intact
        assertTrue(script.contains(".isp-hide { display: none !important; }"))
    }

    @Test
    fun `print page fixtures contain 8 rooms and 24 profiles without isp-hide`() {
        val initialHtml = javaClass.classLoader!!
            .getResourceAsStream("iserv_print/print_page_initial.html")!!
            .bufferedReader().use { it.readText() }
        val allVisibleHtml = javaClass.classLoader!!
            .getResourceAsStream("iserv_print/print_page_all_visible.html")!!
            .bufferedReader().use { it.readText() }

        assertTrue(initialHtml.contains("table class=\"table printerchoice\""))
        assertTrue(initialHtml.contains("name=\"print\""))
        assertFalse(initialHtml.contains("isp-hide"))
        assertFalse(allVisibleHtml.contains("isp-hide"))

        val roomMatches = Regex("class=\"printerchoice-room other-room\"").findAll(allVisibleHtml).count()
        val printerMatches = Regex("class=\"printerchoice-printer other-room\"").findAll(allVisibleHtml).count()
        assertEquals(8, roomMatches)
        assertEquals(24, printerMatches)
        assertTrue(allVisibleHtml.contains("id=\"print_actions_allprinters\""))
        assertTrue(allVisibleHtml.contains("style=\"display: none;\""))
    }

    @Test
    fun `profiles json fixture preserves 24 ungrouped anonymized profiles`() {
        val jsonText = javaClass.classLoader!!
            .getResourceAsStream("iserv_print/profiles.json")!!
            .bufferedReader().use { it.readText() }
        val root = org.json.JSONObject(jsonText)
        val profiles = root.getJSONArray("profiles")
        assertEquals(24, profiles.length())
        assertEquals("PROFILE_01", profiles.getJSONObject(0).getString("placeholder"))
        assertEquals("PROFILE_24", profiles.getJSONObject(23).getString("placeholder"))
        assertFalse(root.getJSONObject("metadata").getBoolean("costAndCreditPresentInDom"))
    }

    @Test
    fun `buildSmartNavigateToFilesScript uses the real iserv files link instead of a guessed url`() {
        val script = JsInjector.buildSmartNavigateToFilesScript()

        assertTrue(script.contains("already_on_files"))
        assertTrue(script.contains("li.menu-item-file a[href*=\"/iserv/file/\"]"))
        assertTrue(script.contains("a[href*=\"/iserv/file/-/Files\"]"))
        assertTrue(script.contains("dateien"))
        assertTrue(script.contains("return 'not_found'"))
        assertFalse(script.contains("loadUrl"))
    }

    @Test
    fun `formatWeekDateRange builds clean range from lesson dates and falls back when empty`() {
        val lessons = listOf(
            com.monkee.iservplan.model.Lesson("Montag", "01", "s3", "s3", "", "SH1", LessonStatus.NORMAL, date = "07.12.2026"),
            com.monkee.iservplan.model.Lesson("Freitag", "06", "ph", "ph", "", "2.26", LessonStatus.NORMAL, date = "11.12.2026")
        )
        assertEquals("07.12.–11.12.2026", PlanParser.formatWeekDateRange(lessons, "08.12"))
        assertEquals("08.12", PlanParser.formatWeekDateRange(emptyList(), "08.12"))
    }

    @Test
    fun `mergeConsecutiveLessonsForDisplay merges consecutive slots and respects Mittagspause`() {
        val lessons = listOf(
            com.monkee.iservplan.model.Lesson("Montag", "01 07:55 08:40", "s3", "s3", "", "SH1", LessonStatus.NORMAL, "12 s3 SH1"),
            com.monkee.iservplan.model.Lesson("Montag", "02 08:45 09:30", "s3", "s3", "", "SH1", LessonStatus.NORMAL, "12 s3 SH1"),
            com.monkee.iservplan.model.Lesson("Montag", "06 12:20 13:05", "ch2", "ch2", "", "2.22", LessonStatus.NORMAL, "12 ch2 2.22"),
            com.monkee.iservplan.model.Lesson("Montag", "08 14:20 15:05", "ch2", "ch2", "", "2.22", LessonStatus.NORMAL, "12 ch2 2.22")
        )
        val merged = PlanParser.mergeConsecutiveLessonsForDisplay(lessons)
        assertEquals(3, merged.size)
        assertEquals("07:55", merged[0].startTime)
        assertEquals("09:30", merged[0].endTime)
        assertEquals("1.–2. Std.", merged[0].periodLabel)
        assertEquals(2, merged[0].slots.size)
        assertEquals("07:55", merged[0].slots[0].startTime)
        assertEquals("08:40", merged[0].slots[0].endTime)
        assertEquals("1. Std.", merged[0].slots[0].periodLabel)
        assertEquals("08:45", merged[0].slots[1].startTime)
        assertEquals("09:30", merged[0].slots[1].endTime)
        assertEquals("2. Std.", merged[0].slots[1].periodLabel)
        // Period 6 and Period 8 are separated by Mittagspause (7) -> must NOT merge!
        assertEquals("6. Std.", merged[1].periodLabel)
        assertEquals("8. Std.", merged[2].periodLabel)
    }

    @Test
    fun `isRedundantLessonInfo hides course and room repeats but keeps extra details`() {
        val plain = com.monkee.iservplan.model.Lesson("Montag", "01", "s3", "s3", "", "SH1", LessonStatus.NORMAL, "12 s3 SH1")
        assertTrue(PlanParser.isRedundantLessonInfo(plain))

        val extra = com.monkee.iservplan.model.Lesson(
            "Mittwoch", "03", "d3", "d3", "", "3.12", LessonStatus.CANCELLED,
            "12 d3 (Mc) 3.12 12 L (Mc) 2.12 Sondereinsatz Klausur"
        )
        assertFalse(PlanParser.isRedundantLessonInfo(extra))
    }

    @Test
    fun `isBreakTargetCancelled detects cancelled lesson in updated cached plan`() {
        val monMorning = java.time.LocalDateTime.of(2026, 11, 30, 11, 15)
        val cancelledPlan = listOf(
            com.monkee.iservplan.model.Lesson("Montag", "03 09:45 10:30", "E1", "E1", "", "2.11", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Montag", "05 11:30 12:15", "d3", "d3", "", "1.29", LessonStatus.CANCELLED)
        )
        assertTrue(
            PlanParser.isBreakTargetCancelled(
                lessons = cancelledPlan,
                nextStartTime = "11:30",
                nextCourse = "d3",
                now = monMorning
            )
        )

        val activePlan = listOf(
            com.monkee.iservplan.model.Lesson("Montag", "03 09:45 10:30", "E1", "E1", "", "2.11", LessonStatus.NORMAL),
            com.monkee.iservplan.model.Lesson("Montag", "05 11:30 12:15", "d3", "d3", "", "1.29", LessonStatus.NORMAL)
        )
        assertFalse(
            PlanParser.isBreakTargetCancelled(
                lessons = activePlan,
                nextStartTime = "11:30",
                nextCourse = "d3",
                now = monMorning
            )
        )
    }
}
