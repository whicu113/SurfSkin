package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.os.Bundle
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayKind
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetScheduleEngine.BreakPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.WeekDaySummary
import com.monkee.iservplan.widget.WidgetScheduleEngine.WeeklyTimetableData
import com.monkee.iservplan.widget.WidgetSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtVariantModelTest {
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 7, 9, 50)
    private val nowMillis: Long = now.atZone(zone).toInstant().toEpochMilli()
    private val freshCacheMillis: Long = nowMillis - 60_000L
    private val staleCacheMillis: Long = nowMillis - 2L * 60L * 60L * 1000L

    private fun lesson(
        day: String,
        period: String,
        course: String,
        status: LessonStatus = LessonStatus.NORMAL,
        teacher: String = "",
        room: String = ""
    ) = Lesson(day, period, course, course, teacher, room, status, "")

    private fun lessons(): List<Lesson> = listOf(
        lesson("Montag", "01 07:55 08:40", "Mathematik", teacher = "Mül", room = "2.10"),
        lesson("Montag", "02 08:45 09:30", "Englisch", teacher = "Mr", room = "1.04"),
        lesson("Montag", "03 09:45 10:30", "Physik", teacher = "Ab", room = "3.01"),
        lesson("Montag", "04 10:35 11:20", "Gemeinschaftskunde", teacher = "Hr", room = "Raum 2.11"),
        lesson("Montag", "05 11:30 12:15", "Deutsch", LessonStatus.CANCELLED, "Fr", "1.29"),
        lesson("Dienstag", "01 07:55 08:40", "Mathematik", teacher = "Mül", room = "2.10"),
        lesson("Dienstag", "02 08:45 09:30", "Englisch", teacher = "Mr", room = "1.04"),
        lesson("Freitag", "01 07:55 08:40", "Deutsch", teacher = "Fr", room = "1.29")
    )

    private fun snapshot(
        lessonList: List<Lesson> = lessons(),
        hasCourses: Boolean = true,
        hasCache: Boolean = true,
        stale: Boolean = false,
        abConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ) = WidgetSnapshot(
        lessons = lessonList,
        hasCourses = hasCourses,
        hasCache = hasCache,
        planDate = "07.12.2026",
        cachedAtMillis = if (hasCache) (if (stale) staleCacheMillis else freshCacheMillis) else 0L,
        wednesdayAbConfig = abConfig,
        holidays = holidays,
        subjectColorMap = mapOf("physik" to 4, "mathematik" to 0, "gemeinschaftskunde" to 2, "deutsch" to 1),
        isStale = stale && hasCache
    )

    @Test
    fun `canvas tiers and viewport fall back from small heights and bad options`() {
        assertEquals(ArtCanvasTier.MICRO, artCanvasTier(59f))
        assertEquals(ArtCanvasTier.MICRO, artCanvasTier(99.9f))
        assertEquals(ArtCanvasTier.COMPACT, artCanvasTier(100f))
        assertEquals(ArtCanvasTier.COMPACT, artCanvasTier(159.9f))
        assertEquals(ArtCanvasTier.LARGE, artCanvasTier(160f))
        assertEquals(ArtCanvasTier.LARGE, artCanvasTier(260f))

        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60)
        }
        val small = artViewport(opts, 220f, 130f)
        assertEquals(110f, small.widthDp, 0.01f)
        assertEquals(60f, small.heightDp, 0.01f)
        assertEquals(ArtCanvasTier.MICRO, small.tier)

        val empty = artViewport(null, 220f, 130f)
        assertEquals(220f, empty.widthDp, 0.01f)
        assertEquals(130f, empty.heightDp, 0.01f)
        assertEquals(ArtCanvasTier.COMPACT, empty.tier)

        val invalid = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, -5)
        }
        assertEquals(empty, artViewport(invalid, 220f, 130f))
    }

    @Test
    fun `weekday helpers map weekend to monday for the plan deep link`() {
        assertEquals("Mo", weekdayShortArt(LocalDate.of(2026, 12, 7)))
        assertEquals("Di", weekdayShortArt(LocalDate.of(2026, 12, 8)))
        assertEquals("Mi", weekdayShortArt(LocalDate.of(2026, 12, 9)))
        assertEquals("Do", weekdayShortArt(LocalDate.of(2026, 12, 10)))
        assertEquals("Fr", weekdayShortArt(LocalDate.of(2026, 12, 11)))
        assertEquals("Sa", weekdayShortArt(LocalDate.of(2026, 12, 12)))
        assertEquals("So", weekdayShortArt(LocalDate.of(2026, 12, 13)))
        assertEquals("Montag", planDayForArtDate(LocalDate.of(2026, 12, 7)))
        assertEquals("Dienstag", planDayForArtDate(LocalDate.of(2026, 12, 8)))
        assertEquals("Freitag", planDayForArtDate(LocalDate.of(2026, 12, 11)))
        assertEquals("Montag", planDayForArtDate(LocalDate.of(2026, 12, 12)))
        assertEquals("Montag", planDayForArtDate(LocalDate.of(2026, 12, 13)))
    }

    @Test
    fun `today model keeps full subjects and maps state and stale cache`() {
        val snap = snapshot()
        val data = WidgetScheduleEngine.todayTimetable(
            snap.lessons, now, snap.wednesdayAbConfig, snap.holidays, snap.hasCourses, snap.hasCache
        )
        val model = TodayArtModelFactory.build(data, snap, now, nowMillis)
        assertEquals("LÄUFT", model.headerBadge)
        assertEquals("Mo", model.weekdayShort)
        assertEquals("07.12.", model.dateLabel)
        assertNull(model.staleLabel)
        val current = model.items.first { it.isCurrent }
        assertEquals("Physik", current.subject)
        assertTrue(current.subjectColor != TodayArtStyle.CANCELLED)
        assertEquals("09:45", current.startTime)
        assertEquals("10:30", current.endTime)
        val longItem = model.items.first { it.subject == "Gemeinschaftskunde" }
        assertEquals("Gemeinschaftskunde", longItem.subject)
        assertTrue(longItem.subjectColor != TodayArtStyle.CANCELLED && longItem.subjectColor != TodayArtStyle.FREE_BLOCK)
        val cancelled = model.items.first { it.isCancelled }
        assertEquals("Deutsch", cancelled.subject)
        assertEquals(TodayArtStyle.CANCELLED, cancelled.subjectColor)

        val desc = TodayArtModelFactory.description(model)
        assertTrue(desc.startsWith("Heutiger Stundenplan Art, Mo, 07.12., Läuft"))
        assertTrue(desc.contains("Jetzt: 09:45 bis 10:30 Physik"))
        assertTrue(desc.contains("Gemeinschaftskunde"))
        assertTrue(desc.contains("Hr · Raum 2.11"))
        assertTrue(desc.contains("Deutsch"))
        assertFalse(desc.contains("Cache alt"))

        val staleModel = TodayArtModelFactory.build(data, snapshot(stale = true), now, nowMillis)
        assertTrue(staleModel.staleLabel.orEmpty().startsWith("CACHE ALT"))
        assertTrue(TodayArtModelFactory.description(staleModel).contains("Cache alt"))

        val emptySnap = snapshot(lessonList = emptyList(), hasCourses = false, hasCache = false)
        val emptyData = WidgetScheduleEngine.todayTimetable(
            emptySnap.lessons, now, emptySnap.wednesdayAbConfig, emptySnap.holidays, false, false
        )
        val emptyModel = TodayArtModelFactory.build(emptyData, emptySnap, now, nowMillis)
        assertTrue(emptyModel.items.isEmpty())
        assertEquals("KEIN PLAN", emptyModel.headerBadge)
        val emptyDesc = TodayArtModelFactory.description(emptyModel)
        assertTrue(emptyDesc.contains("Kein Plan"))
        assertTrue(emptyDesc.contains("Kein Stundenplan geladen"))
        assertTrue(emptyDesc.contains("Kurse in SurfSkin"))
    }

    @Test
    fun `break styles and model carry countdown target remaining time and stale label`() {
        assertTrue(BreakArtStyle.countdownSizeDp(110f, ArtCanvasTier.MICRO) < BreakArtStyle.countdownSizeDp(110f, ArtCanvasTier.COMPACT))
        assertTrue(BreakArtStyle.countdownSizeDp(110f, ArtCanvasTier.COMPACT) < BreakArtStyle.countdownSizeDp(110f, ArtCanvasTier.LARGE))
        assertTrue(BreakArtStyle.countdownSizeDp(250f, ArtCanvasTier.LARGE) > BreakArtStyle.countdownSizeDp(110f, ArtCanvasTier.LARGE))
        assertTrue(BreakArtStyle.countdownLabelSizeDp(ArtCanvasTier.MICRO) < BreakArtStyle.countdownLabelSizeDp(ArtCanvasTier.LARGE))
        assertTrue(BreakArtStyle.countdownDigitsWidth(17.5f) > 60f)
        assertTrue(BreakArtStyle.countdownLabelBlockDp(17.5f, ArtCanvasTier.COMPACT) > 9f)

        val snap = snapshot()
        val duringBreak = LocalDateTime.of(2026, 12, 7, 9, 34)
        val info = WidgetScheduleEngine.nextBreak(
            snap.lessons, duringBreak, zone, snap.wednesdayAbConfig, snap.holidays, snap.hasCourses, snap.hasCache
        )
        assertEquals(BreakPhase.ACTIVE, info.phase)
        val model = BreakArtModelFactory.build(info, snap, duringBreak.atZone(zone).toInstant().toEpochMilli())
        assertEquals("Pause", model.title)
        assertEquals(WidgetScheduleEngine.GapKind.REGULAR_BREAK, model.gapKind)
        val expectedTarget = LocalDateTime.of(2026, 12, 7, 9, 45).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedTarget, model.countdownTargetEpochMillis)
        assertNotNull(model.countdownRemainingMillis)
        assertTrue(model.countdownRemainingMillis!! in 10 * 60_000L..12 * 60_000L)
        assertTrue(model.nextText.contains("Physik"))
        assertTrue(model.detailText.contains("Physik"))
        assertNull(model.staleLabel)
        val desc = BreakArtModelFactory.description(model)
        assertTrue(desc.startsWith("Nächste Pause Art: Pause"))
        assertTrue(desc.contains("Countdown läuft"))
        assertTrue(desc.contains("Physik"))
        assertFalse(desc.contains("Cache alt"))

        val staleModel = BreakArtModelFactory.build(info, snapshot(stale = true), duringBreak.atZone(zone).toInstant().toEpochMilli())
        assertNotNull(staleModel.staleLabel)
        assertTrue(BreakArtModelFactory.description(staleModel).contains("Cache alt"))

        val emptySnap = snapshot(lessonList = emptyList(), hasCourses = false, hasCache = false)
        val noPlanInfo = WidgetScheduleEngine.nextBreak(
            emptySnap.lessons, now, zone, emptySnap.wednesdayAbConfig, emptySnap.holidays, false, false
        )
        val noPlan = BreakArtModelFactory.build(noPlanInfo, emptySnap, nowMillis)
        assertEquals(BreakPhase.NO_SCHEDULE, noPlan.phase)
        assertNull(noPlan.countdownTargetEpochMillis)
        assertNull(noPlan.countdownRemainingMillis)
        assertEquals("in", noPlan.countdownLabel)
        val noPlanDesc = BreakArtModelFactory.description(noPlan)
        assertTrue(noPlanDesc.contains("Kein Plan"))
        assertTrue(noPlanDesc.contains("Kurse in SurfSkin wählen"))
    }

    private fun alarmInfo(
        snap: WidgetSnapshot,
        whenNow: LocalDateTime = now,
        enabled: Boolean = true,
        exactAllowed: Boolean = true,
        armed: Boolean = true,
        holidays: List<HolidayPeriod> = snap.holidays
    ): WidgetScheduleEngine.AlarmWidgetInfo = WidgetScheduleEngine.alarmInfo(
        snap.lessons, whenNow, alarmEnabled = enabled, leadMinutes = 30,
        exactAlarmAllowed = exactAllowed, alarmArmedInSystem = armed, fullScreenAllowed = true,
        zoneId = zone, wednesdayAbConfig = snap.wednesdayAbConfig, holidays = holidays,
        hasCourses = snap.hasCourses, hasCache = snap.hasCache
    )

    @Test
    fun `alarm model builds wake time, truthful footers and never carries cache alt`() {
        assertEquals(7 to 25, AlarmArtStyle.parseTime("07:25"))
        assertEquals(0 to 5, AlarmArtStyle.parseTime(" 00:05 "))
        assertEquals(23 to 59, AlarmArtStyle.parseTime("23:59"))
        assertNull(AlarmArtStyle.parseTime("24:00"))
        assertNull(AlarmArtStyle.parseTime("07:60"))
        assertNull(AlarmArtStyle.parseTime("7:2"))
        assertNull(AlarmArtStyle.parseTime("—"))
        assertNull(AlarmArtStyle.parseTime(""))

        val snap = snapshot()
        val info = alarmInfo(snap)
        assertEquals(WidgetScheduleEngine.AlarmPhase.SCHEDULED, info.phase)
        val model = AlarmArtModelFactory.build(info, snap, nowMillis, now = now, zoneId = zone, leadMinutes = 30)
        assertEquals(AlarmArtState.ON, model.state)
        assertEquals(ArtStyle.COVER, model.style)
        assertEquals("07:25", model.wakeTime)
        assertEquals(7, model.wakeHour)
        assertEquals(25, model.wakeMinute)
        assertEquals("AKTIV", model.status)
        assertEquals("Morgen", model.wakeCaption)
        assertNull(model.warningLabel)
        assertEquals("1. STUNDE MORGEN", model.tomorrowLabel)
        assertTrue(model.tomorrowText.contains("07:55"))
        assertTrue(model.tomorrowText.contains("Mathematik"))
        assertEquals("30 Min. vor Schulbeginn", model.leadText)
        assertEquals("1. Stunde · 07:55 · Mathematik · 2.10", model.footerMain)
        assertEquals("1. STUNDE · 07:55", model.footerPrimary)
        assertEquals("Mathematik · Raum 2.10", model.footerSecondary)
        assertEquals("07:55 · Mathematik · Raum 2.10", model.footerEditorial)
        assertTrue(model.isActuallyScheduled)
        val desc = AlarmArtModelFactory.description(model)
        assertTrue(desc.startsWith("Schulwecker Art"))
        assertTrue(desc.contains("Stil Cover"))
        assertTrue(desc.contains("Aktiv"))
        assertTrue(desc.contains("Weckzeit 07:25 Morgen"))
        assertTrue(desc.contains("1. Stunde morgen: 07:55"))
        assertTrue(desc.contains(model.detailText))
        assertFalse(desc.contains("Cache alt"))

        // Stale cache must never leak into the new Schulwecker Art.
        val staleModel = AlarmArtModelFactory.build(info, snapshot(stale = true), nowMillis, now = now, zoneId = zone, leadMinutes = 30)
        assertFalse(AlarmArtModelFactory.description(staleModel).contains("Cache alt"))

        // Another style is carried in the model and description.
        val posterModel = AlarmArtModelFactory.build(
            info, snap, nowMillis, style = ArtStyle.POSTER, now = now, zoneId = zone, leadMinutes = 30
        )
        assertEquals(ArtStyle.POSTER, posterModel.style)
        assertTrue(AlarmArtModelFactory.description(posterModel).contains("Stil Poster"))
        assertFalse(AlarmArtModelFactory.description(posterModel).contains("mit eigenem Foto"))

        // Friday afternoon: next wake-up is Monday; label must not promise "tomorrow's first lesson".
        val fridayAfternoon = LocalDateTime.of(2026, 12, 11, 16, 0)
        val fridayInfo = alarmInfo(snap, whenNow = fridayAfternoon)
        val fridayModel = AlarmArtModelFactory.build(
            fridayInfo, snap, fridayAfternoon.atZone(zone).toInstant().toEpochMilli(),
            now = fridayAfternoon, zoneId = zone, leadMinutes = 30
        )
        assertEquals(AlarmArtState.ON, fridayModel.state)
        assertEquals("Mo", fridayModel.wakeCaption)
        assertEquals("Wochenende", fridayModel.tomorrowText)
        assertEquals("NÄCHSTER SCHULTAG", fridayModel.tomorrowLabel)
        assertEquals("Nächster Schultag · Wochenende", fridayModel.footerMain)
        assertTrue(AlarmArtModelFactory.description(fridayModel).contains("Nächster Schultag: Wochenende"))

        // Disabled: completely grey, but the possible wake time is shown if calculable.
        val disabledInfo = alarmInfo(snap, enabled = false, armed = false)
        val disabled = AlarmArtModelFactory.build(
            disabledInfo, snap, nowMillis, now = now, zoneId = zone, leadMinutes = 30,
            alarmEnabled = false, exactAlarmAllowed = true, alarmArmedInSystem = false
        )
        assertEquals(AlarmArtState.OFF, disabled.state)
        assertEquals("AUS", disabled.status)
        assertEquals("07:25", disabled.wakeTime)
        assertEquals(7, disabled.wakeHour)
        assertEquals(25, disabled.wakeMinute)
        assertEquals("Morgen", disabled.wakeCaption)
        assertNull(disabled.warningLabel)
        assertEquals("1. STUNDE MORGEN", disabled.tomorrowLabel)
        val disabledDesc = AlarmArtModelFactory.description(disabled)
        assertTrue(disabledDesc.contains("Stil Cover"))
        assertTrue(disabledDesc.contains("Aus"))
        assertTrue(disabledDesc.contains("Weckzeit 07:25 Morgen"))
        assertTrue(disabledDesc.contains("In SurfSkin aktivieren"))
        assertFalse(disabledDesc.contains("Cache alt"))

        // No plan at all: grey and "--:--" with a truthful footer.
        val emptySnap = snapshot(lessonList = emptyList(), hasCourses = false, hasCache = false)
        val noPlanInfo = alarmInfo(emptySnap)
        val noPlan = AlarmArtModelFactory.build(noPlanInfo, emptySnap, nowMillis, now = now, zoneId = zone, leadMinutes = 30)
        assertEquals(WidgetScheduleEngine.AlarmPhase.NO_UPCOMING_LESSON, noPlan.phase)
        assertEquals(AlarmArtState.OFF, noPlan.state)
        assertEquals("KEIN UNTERRICHT", noPlan.status)
        assertNull(noPlan.wakeHour)
        assertNull(noPlan.wakeMinute)
        assertEquals(AlarmArtStyle.NO_TIME, noPlan.wakeTime)
        assertEquals("", noPlan.wakeCaption)
        assertEquals("MORGEN", noPlan.tomorrowLabel)
        assertEquals("Kein Plan geladen", noPlan.tomorrowText)
        assertEquals("Kein Termin berechenbar", noPlan.footerMain)
        assertEquals("KEIN TERMIN", noPlan.footerPrimary)
        assertEquals("", noPlan.footerSecondary)
        assertEquals("Kein Termin berechenbar", noPlan.footerEditorial)
        val noPlanDesc = AlarmArtModelFactory.description(noPlan)
        assertTrue(noPlanDesc.contains("Kein Unterricht"))
        assertTrue(noPlanDesc.contains("Keine Weckzeit"))
        assertTrue(noPlanDesc.contains("Kein Plan geladen"))
        assertTrue(noPlanDesc.contains("Kurse in SurfSkin wählen"))
    }

    @Test
    fun `alarm model greys holidays weekends and schoolless days and marks real problems`() {
        val snap = snapshot()
        val emptySnap = snapshot(lessonList = emptyList(), hasCourses = false, hasCache = false)

        // Holidays with switch on and armed system alarm: grey, shows the possible wake time.
        val holidayPeriods = listOf(
            HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, LocalDate.of(2026, 12, 21), LocalDate.of(2027, 1, 5))
        )
        val holidayNow = LocalDateTime.of(2026, 12, 22, 9, 50)
        val holidayMillis = holidayNow.atZone(zone).toInstant().toEpochMilli()
        val holidaySnap = snapshot(holidays = holidayPeriods)
        val holidayInfo = alarmInfo(holidaySnap, whenNow = holidayNow)
        val holiday = AlarmArtModelFactory.build(
            holidayInfo, holidaySnap, holidayMillis, now = holidayNow, zoneId = zone, leadMinutes = 30
        )
        assertEquals(AlarmArtState.OFF, holiday.state)
        assertEquals("FERIEN", holiday.status)
        assertEquals("07:25", holiday.wakeTime)
        assertNotNull(holiday.wakeHour)
        assertNull(holiday.warningLabel)
        assertTrue(holiday.wakeCaption.isNotBlank())
        assertTrue(AlarmArtModelFactory.description(holiday).contains("Ferien"))

        // Weekend: grey with the next real wake time.
        val saturday = LocalDateTime.of(2026, 12, 12, 10, 0)
        val saturdayMillis = saturday.atZone(zone).toInstant().toEpochMilli()
        val saturdayInfo = alarmInfo(snap, whenNow = saturday)
        val saturdayModel = AlarmArtModelFactory.build(
            saturdayInfo, snap, saturdayMillis, now = saturday, zoneId = zone, leadMinutes = 30
        )
        assertEquals(AlarmArtState.OFF, saturdayModel.state)
        assertEquals("WOCHENENDE", saturdayModel.status)
        assertEquals("07:25", saturdayModel.wakeTime)
        assertEquals("Mo", saturdayModel.wakeCaption)
        assertNull(saturdayModel.warningLabel)
        assertEquals("NÄCHSTER SCHULTAG", saturdayModel.tomorrowLabel)
        assertEquals("Nächster Schultag · Wochenende", saturdayModel.footerMain)
        assertFalse(AlarmArtModelFactory.description(saturdayModel).contains("Cache alt"))

        // A school day without any lesson today: grey, next real wake time on Friday.
        val wednesday = LocalDateTime.of(2026, 12, 9, 9, 50)
        val wednesdayMillis = wednesday.atZone(zone).toInstant().toEpochMilli()
        val wednesdayInfo = alarmInfo(snap, whenNow = wednesday)
        val noLessonToday = AlarmArtModelFactory.build(
            wednesdayInfo, snap, wednesdayMillis, now = wednesday, zoneId = zone, leadMinutes = 30
        )
        assertEquals(AlarmArtState.OFF, noLessonToday.state)
        assertEquals("KEIN UNTERRICHT", noLessonToday.status)
        assertEquals("07:25", noLessonToday.wakeTime)
        assertEquals("Fr", noLessonToday.wakeCaption)
        assertNull(noLessonToday.warningLabel)

        // Enabled but exact-alarm permission missing: grey + warning, never ON.
        val permissionInfo = alarmInfo(snap, exactAllowed = false, armed = false)
        val permission = AlarmArtModelFactory.build(
            permissionInfo, snap, nowMillis, now = now, zoneId = zone, leadMinutes = 30,
            alarmEnabled = true, exactAlarmAllowed = false, alarmArmedInSystem = false
        )
        assertEquals(AlarmArtState.PROBLEM, permission.state)
        assertEquals("INAKTIV", permission.status)
        assertEquals("Berechtigung fehlt", permission.warningLabel)
        assertEquals("07:25", permission.wakeTime)
        assertTrue(AlarmArtModelFactory.description(permission).contains("Berechtigung fehlt"))

        // Enabled, permission granted, but the system alarm is not armed: grey + warning.
        val unarmedInfo = alarmInfo(snap, exactAllowed = true, armed = false)
        val unarmed = AlarmArtModelFactory.build(
            unarmedInfo, snap, nowMillis, now = now, zoneId = zone, leadMinutes = 30,
            alarmEnabled = true, exactAlarmAllowed = true, alarmArmedInSystem = false
        )
        assertEquals(AlarmArtState.PROBLEM, unarmed.state)
        assertEquals("Nicht gestellt", unarmed.warningLabel)
        assertTrue(AlarmArtModelFactory.description(unarmed).contains("Nicht gestellt"))

        // Permission missing and no calculable plan: still a problem with "--:--".
        val emptyPermInfo = alarmInfo(emptySnap, exactAllowed = false, armed = false)
        val emptyProblem = AlarmArtModelFactory.build(
            emptyPermInfo, emptySnap, nowMillis, now = now, zoneId = zone, leadMinutes = 30,
            alarmEnabled = true, exactAlarmAllowed = false, alarmArmedInSystem = false
        )
        assertEquals(AlarmArtState.PROBLEM, emptyProblem.state)
        assertEquals("Berechtigung fehlt", emptyProblem.warningLabel)
        assertEquals(AlarmArtStyle.NO_TIME, emptyProblem.wakeTime)
        assertEquals("Kein Termin berechenbar", emptyProblem.footerMain)
    }

    @Test
    fun `week model parses counts keeps full subjects and grows description`() {
        val monday = LocalDate.of(2026, 12, 7)
        fun day(
            offset: Long,
            subject: String,
            subline: String,
            courseKey: String = "",
            hour: String = "07:55",
            today: Boolean = false,
            holiday: Boolean = false,
            free: Boolean = false,
            cancellation: Boolean = false,
            change: Boolean = false
        ): WeekDaySummary {
            val date = monday.plusDays(offset)
            return WeekDaySummary(
                date = date,
                dayShort = weekdayShortArt(date),
                dayNumber = date.dayOfMonth.toString(),
                isToday = today,
                isHoliday = holiday,
                isFree = free,
                timeText = hour,
                subject = subject,
                subline = subline,
                courseKey = courseKey,
                hasCancellation = cancellation,
                hasChange = change
            )
        }
        val data = WeeklyTimetableData(
            title = "WOCHE",
            rangeLabel = "7.–11.12.",
            isNextWeek = false,
            days = listOf(
                day(0, "Physik", "6 Std.", "physik", today = true),
                day(1, "Mathematik", "3 Std. · 1 Entfall", "mathematik", cancellation = true),
                day(2, "Ferien", "Weihnachtsferien", holiday = true, free = true, hour = "—"),
                day(3, "Frei", "Keine Stunden", free = true, hour = "—"),
                day(4, "Gemeinschaftskunde", "2 Std. · 1 Änderung", "gemeinschaftskunde", change = true)
            )
        )
        val snap = snapshot(stale = true)
        val model = WeekArtModelFactory.build(data, snap, monday, nowMillis)
        assertEquals("WOCHE", model.title)
        assertEquals("7.–11.12.", model.rangeLabel)
        assertEquals("", model.abSuffix)
        assertEquals(5, model.days.size)
        assertEquals("MO", model.days[0].dayShort)
        assertEquals("7", model.days[0].dayNumber)
        assertTrue(model.days[0].isToday)
        assertEquals(6, model.days[0].lessonCount)
        assertEquals(ArtModelFactory.subjectColorFor("physik", snap.subjectColorMap), model.days[0].accent)
        assertEquals(3, model.days[1].lessonCount)
        assertTrue(model.days[1].hasCancellation)
        assertTrue(model.days[2].isHoliday)
        assertTrue(model.days[2].isFree)
        assertEquals(0xFFB9C1E6.toInt(), model.days[2].accent)
        assertEquals("Gemeinschaftskunde", model.days[4].subject)
        assertEquals(2, model.days[4].lessonCount)
        assertTrue(model.days[4].hasChange)
        assertEquals(ArtModelFactory.subjectColorFor("gemeinschaftskunde", snap.subjectColorMap), model.days[4].accent)
        assertNotNull(model.staleLabel)

        val desc = WeekArtModelFactory.description(model)
        assertTrue(desc.startsWith("Wochenplan Art, Woche, 7.–11.12."))
        assertTrue(desc.contains("MO 7: 07:55 Physik, 6 Std., heute"))
        assertTrue(desc.contains("DI 8: 07:55 Mathematik, 3 Std. · 1 Entfall"))
        assertTrue(desc.contains("MI 9: Ferien (Weihnachtsferien)"))
        assertTrue(desc.contains("DO 10: Frei (Keine Stunden)"))
        assertTrue(desc.contains("FR 11: 07:55 Gemeinschaftskunde, 2 Std. · 1 Änderung"))
        assertEquals(1, Regex(", heute").findAll(desc).count())
        assertTrue(desc.contains("Cache alt"))

        val nextWeek = WeekArtModelFactory.build(
            data.copy(title = "NÄCHSTE WOCHE", isNextWeek = true, days = data.days.map { it.copy(isToday = false) }),
            snap.copy(isStale = false),
            monday,
            nowMillis
        )
        assertEquals("NÄCHSTE WOCHE", nextWeek.title)
        assertTrue(nextWeek.isNextWeek)
        assertFalse(nextWeek.days.any { it.isToday })
        assertTrue(WeekArtModelFactory.description(nextWeek).startsWith("Wochenplan Art, Nächste Woche"))

        val abSnap = snapshot(
            abConfig = WednesdayAbConfig(enabled = true, weekACourse = "A", weekBCourse = "B"),
            holidays = emptyList()
        )
        val abModel = WeekArtModelFactory.build(data, abSnap, monday, nowMillis)
        assertTrue("abSuffix=${abModel.abSuffix}", abModel.abSuffix.matches(Regex(" · [AB]")))
        assertTrue(abModel.staleLabel == null)

        val holidayModel = WeekArtModelFactory.build(
            data.copy(days = data.days.map { it.copy(isHoliday = true, isFree = true, subject = "Ferien", subline = "Weihnachtsferien") }),
            snapshot(holidays = listOf(HolidayPeriod("2026/27", HolidayKind.WEIHNACHTEN, monday, monday.plusDays(4)))),
            monday,
            nowMillis
        )
        assertTrue(holidayModel.days.all { it.isHoliday && it.isFree })
    }

    @Test
    fun `count parsing handles missing suffix and zero cancellation edge case`() {
        val monday = LocalDate.of(2026, 12, 7)
        val base = WeekDaySummary(
            date = monday, dayShort = "Mo", dayNumber = "7", isToday = true, isHoliday = false,
            isFree = false, timeText = "07:55", subject = "Mathematik", subline = "1 Entfall",
            courseKey = "mathematik", hasCancellation = true, hasChange = false
        )
        val data = WeeklyTimetableData(
            title = "WOCHE", rangeLabel = "7.–11.12.", isNextWeek = false,
            days = (0L..4L).map { offset ->
                if (offset == 0L) base else base.copy(
                    date = monday.plusDays(offset), dayShort = weekdayShortArt(monday.plusDays(offset)),
                    dayNumber = monday.plusDays(offset).dayOfMonth.toString(), isToday = false,
                    hasCancellation = false, hasChange = false, subline = "2 Std."
                )
            }
        )
        val model = WeekArtModelFactory.build(data, snapshot(), monday, nowMillis)
        // No "N Std." in the subline but a cancellation exists: show 0 instead of hiding the flag.
        assertEquals(0, model.days[0].lessonCount)
        assertEquals(2, model.days[1].lessonCount)
    }
}
