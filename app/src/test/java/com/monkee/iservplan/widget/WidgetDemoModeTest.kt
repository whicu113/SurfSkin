package com.monkee.iservplan.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.monkee.iservplan.R
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.widget.WidgetScheduleEngine.AlarmPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.BreakPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.NextLessonPhase
import com.monkee.iservplan.widget.WidgetScheduleEngine.TodayItemKind
import com.monkee.iservplan.widget.art.NextBreakArtWidgetProvider
import com.monkee.iservplan.widget.art.NextLessonArtWidgetProvider
import com.monkee.iservplan.widget.art.SchoolAlarmArtWidgetProvider
import com.monkee.iservplan.widget.art.TodayTimetableArtWidgetProvider
import com.monkee.iservplan.widget.art.WeeklyTimetableArtWidgetProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowAppWidgetManager
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetDemoModeTest {

    private lateinit var context: Context
    private lateinit var prefs: PrefsManager
    private lateinit var originalTimeZone: TimeZone
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        context = ApplicationProvider.getApplicationContext()
        WidgetDemoMode.setEnabled(context, false)
        prefs = PrefsManager(context)
        prefs.courses = listOf("Mathematik")
        prefs.alarmEnabled = false
        prefs.alarmLeadMinutes = 15
        prefs.saveWeeklyPlan(realWeek(), "07.12.2026")
    }

    @After
    fun tearDown() {
        WidgetDemoMode.setEnabled(context, false)
        TimeZone.setDefault(originalTimeZone)
    }

    private fun realWeek(): List<Lesson> = listOf(
        Lesson(
            day = "Mittwoch",
            period = "01 07:55 08:40",
            course = "Mathematik",
            subject = "Mathematik",
            teacher = "Mül",
            room = "2.10",
            status = LessonStatus.NORMAL,
            date = ""
        )
    )

    @Suppress("DEPRECATION")
    private fun refreshAlarms(): List<ShadowAlarmManager.ScheduledAlarm> {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Shadows.shadowOf(alarmManager).scheduledAlarms.filter { alarm ->
            val intent = Shadows.shadowOf(alarm.operation).savedIntent
            intent.action == WidgetDestinations.ACTION_REFRESH &&
                intent.component?.className == WidgetUpdateReceiver::class.java.name
        }
    }

    private fun demoSnapshot(): WidgetSnapshot = WidgetDataRepository.load(context, prefs = prefs)

    private fun artDescription(view: ViewGroup): String =
        view.findViewById<ImageView>(R.id.art_image).contentDescription?.toString().orEmpty()

    @Test
    fun `demo mode feeds a coherent full school day without touching real prefs or alarms`() {
        val realJson = prefs.cachedWeeklyLessonsJson
        val realSaved = prefs.cachedWeeklyLessonsSavedMillis

        WidgetDemoMode.setEnabled(context, true)
        assertTrue(WidgetDemoMode.isEnabled(context))

        val clock = WidgetDemoMode.clock(context)
        assertEquals(LocalDateTime.of(2026, 12, 16, 11, 35), clock.now)
        assertEquals("Europe/Berlin", clock.zoneId.id)
        assertEquals(clock.now.atZone(zone).toInstant().toEpochMilli(), clock.nowMillis)

        val snapshot = demoSnapshot()
        assertTrue(snapshot.hasCourses)
        assertTrue(snapshot.hasCache)
        assertFalse(snapshot.isStale)
        assertTrue(snapshot.lessons.any { it.subject == "Gemeinschaftskunde" })

        val next = WidgetScheduleEngine.nextLesson(
            snapshot.lessons, clock.now, clock.zoneId, snapshot.wednesdayAbConfig,
            snapshot.holidays, snapshot.hasCourses, snapshot.hasCache
        )
        assertEquals(NextLessonPhase.IN_CLASS, next.phase)
        assertEquals("LÄUFT", next.statusLabel)
        assertEquals("Gemeinschaftskunde", next.subject)
        assertEquals("12:15", next.timeText)
        assertNotNull(next.countdownTargetEpochMillis)
        assertEquals("Danach: Biologie · 14:20", next.footerText)

        val today = WidgetScheduleEngine.todayTimetable(
            snapshot.lessons, clock.now, snapshot.wednesdayAbConfig,
            snapshot.holidays, snapshot.hasCourses, snapshot.hasCache
        )
        assertEquals("LÄUFT", today.headerBadge)
        val current = today.items.first { it.isCurrent }
        assertEquals("Gemeinschaftskunde", current.subject)
        assertTrue(today.items.any { it.subject == "Geschichte" && it.isCancelled && it.statusLabel == "Entfall" })
        val lunch = today.items.first { it.kind == TodayItemKind.FREE && it.subject == "Mittagspause" }
        assertEquals("12:15", lunch.startTime)
        assertEquals("14:20", lunch.endTime)
        assertEquals("125 Min. · danach Biologie", lunch.subtitle)

        val nextBreak = WidgetScheduleEngine.nextBreak(
            snapshot.lessons, clock.now, clock.zoneId, snapshot.wednesdayAbConfig,
            snapshot.holidays, snapshot.hasCourses, snapshot.hasCache
        )
        assertEquals(BreakPhase.UPCOMING, nextBreak.phase)
        assertEquals("Mittagspause", nextBreak.title)
        assertEquals("12:15", nextBreak.timeText)
        assertEquals("125 Min.", nextBreak.durationText)
        assertEquals("Danach: Biologie · 14:20", nextBreak.nextText)
        assertEquals("Zwischen Gemeinschaftskunde und Biologie", nextBreak.detailText)
        assertNotNull(nextBreak.countdownTargetEpochMillis)
        // Today's lunch and NextBreak describe the same gap.
        assertEquals(nextBreak.timeText, lunch.startTime)
        assertTrue(lunch.subtitle.startsWith(nextBreak.durationText))

        val week = WidgetScheduleEngine.weeklyTimetable(
            snapshot.lessons, clock.now.toLocalDate(), snapshot.wednesdayAbConfig,
            snapshot.holidays, snapshot.hasCourses, snapshot.hasCache
        )
        val wednesday = week.days.first { it.dayShort == "MI" }
        assertTrue(wednesday.isToday)
        assertTrue(wednesday.hasCancellation)
        assertTrue(wednesday.subline.contains("1 Entfall"))
        assertTrue(week.days.first { it.dayShort == "DI" }.hasChange)

        val alarmInputs = WidgetDemoMode.alarmInputs(context) { prefs }
        assertTrue(alarmInputs.alarmEnabled)
        assertEquals(30, alarmInputs.leadMinutes)
        assertTrue(alarmInputs.exactAlarmAllowed)
        assertTrue(alarmInputs.alarmArmedInSystem)
        assertTrue(alarmInputs.fullScreenAllowed)
        val alarm = WidgetScheduleEngine.alarmInfo(
            lessons = snapshot.lessons,
            now = clock.now,
            alarmEnabled = alarmInputs.alarmEnabled,
            leadMinutes = alarmInputs.leadMinutes,
            exactAlarmAllowed = alarmInputs.exactAlarmAllowed,
            alarmArmedInSystem = alarmInputs.alarmArmedInSystem,
            fullScreenAllowed = alarmInputs.fullScreenAllowed,
            zoneId = clock.zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        assertEquals(AlarmPhase.SCHEDULED, alarm.phase)
        assertEquals("AKTIV", alarm.statusLabel)
        assertEquals("07:25", alarm.wakeTime)
        assertEquals("Morgen", alarm.wakeCaption)
        assertTrue(alarm.isActuallyScheduled)
        assertTrue(alarm.tomorrowText.startsWith("07:55 · Deutsch"))

        // Demo mode must not schedule widget refresh alarms.
        WidgetUpdateScheduler.scheduleNext(context)
        assertTrue(refreshAlarms().isEmpty())

        // Real preferences and alarm settings stay untouched.
        assertEquals(listOf("Mathematik"), prefs.courses)
        assertEquals(realJson, prefs.cachedWeeklyLessonsJson)
        assertEquals(realSaved, prefs.cachedWeeklyLessonsSavedMillis)
        assertFalse(prefs.alarmEnabled)
        assertEquals(15, prefs.alarmLeadMinutes)

        // Switching off resets everything and returns the real snapshot and real alarm inputs.
        WidgetDemoMode.setEnabled(context, false)
        assertFalse(WidgetDemoMode.isEnabled(context))
        val realSnapshot = WidgetDataRepository.load(context, nowMillis = clock.nowMillis, prefs = prefs)
        assertTrue(realSnapshot.lessons.isNotEmpty())
        assertTrue(realSnapshot.lessons.none { it.subject == "Gemeinschaftskunde" })
        val realAlarmInputs = WidgetDemoMode.alarmInputs(context) { prefs }
        assertFalse(realAlarmInputs.alarmEnabled)
        assertEquals(15, realAlarmInputs.leadMinutes)
        assertEquals(listOf("Mathematik"), prefs.courses)
        assertEquals(realJson, prefs.cachedWeeklyLessonsJson)
    }

    @Test
    fun `demo mode drives all ten widgets, cancels the refresh alarm and resets when switched off`() {
        ShadowAppWidgetManager.reset()
        // A pending transition alarm from real data is cancelled when demo mode takes over.
        WidgetUpdateScheduler.scheduleNext(context)
        assertEquals(1, refreshAlarms().size)

        WidgetDemoMode.setEnabled(context, true)
        WidgetUpdateScheduler.scheduleNext(context)
        assertTrue(refreshAlarms().isEmpty())

        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = Shadows.shadowOf(manager)

        fun create(provider: Class<out AppWidgetProvider>, layout: Int): Int =
            shadowManager.createWidget(provider, layout)

        // ── Classic widgets ───────────────────────────────────────────────
        val nextId = create(NextLessonWidgetProvider::class.java, R.layout.widget_next_lesson_expanded)
        NextLessonWidgetProvider().onUpdate(context, manager, intArrayOf(nextId))
        val nextView = shadowManager.getViewFor(nextId) as ViewGroup
        assertEquals("Gemeinschaftskunde", nextView.text(R.id.nl_subject))
        assertEquals("LÄUFT", nextView.text(R.id.nl_status_pill))
        assertEquals("Danach: Biologie · 14:20", nextView.text(R.id.nl_footer))

        val todayId = create(TodayTimetableWidgetProvider::class.java, R.layout.widget_today_timetable)
        TodayTimetableWidgetProvider().onUpdate(context, manager, intArrayOf(todayId))
        val todayView = shadowManager.getViewFor(todayId) as ViewGroup
        assertEquals("LÄUFT", todayView.text(R.id.today_header_badge))
        assertEquals("Gemeinschaftskunde", todayView.text(R.id.today_subject_1))
        assertEquals("Mittagspause", todayView.text(R.id.today_subject_2))
        assertEquals("125 Min. · danach Biologie", todayView.text(R.id.today_subtitle_2))
        assertEquals("Biologie", todayView.text(R.id.today_subject_3))
        assertEquals("Geschichte", todayView.text(R.id.today_subject_4))
        assertEquals("Entfall", todayView.text(R.id.today_status_4))

        val breakId = create(NextBreakWidgetProvider::class.java, R.layout.widget_next_break_expanded)
        NextBreakWidgetProvider().onUpdate(context, manager, intArrayOf(breakId))
        val breakView = shadowManager.getViewFor(breakId) as ViewGroup
        assertEquals("Mittagspause", breakView.text(R.id.nb_title))
        assertEquals("12:15", breakView.text(R.id.nb_main_time))
        assertEquals("125 Min.", breakView.text(R.id.nb_duration))
        assertEquals("Danach: Biologie · 14:20", breakView.text(R.id.nb_next_text))

        val alarmId = create(SchoolAlarmWidgetProvider::class.java, R.layout.widget_school_alarm_expanded)
        SchoolAlarmWidgetProvider().onUpdate(context, manager, intArrayOf(alarmId))
        val alarmView = shadowManager.getViewFor(alarmId) as ViewGroup
        assertEquals("AKTIV", alarmView.text(R.id.al_status_pill))
        assertEquals("07:25", alarmView.text(R.id.al_main_time))
        assertEquals("30 Min. vor Schulbeginn", alarmView.text(R.id.al_detail_text))
        assertEquals("07:55 · Deutsch · 1.29", alarmView.text(R.id.al_tomorrow_text))

        val weekId = create(WeeklyTimetableWidgetProvider::class.java, R.layout.widget_weekly_timetable)
        WeeklyTimetableWidgetProvider().onUpdate(context, manager, intArrayOf(weekId))
        val weekView = shadowManager.getViewFor(weekId) as ViewGroup
        assertEquals("16", weekView.text(R.id.wk_date_3))
        assertEquals("Mathematik", weekView.text(R.id.wk_subject_3))
        assertEquals("6 Std. · 1 Entfall", weekView.text(R.id.wk_sub_3))
        assertEquals("3 Std. · 1 Änderung", weekView.text(R.id.wk_sub_2))

        // ── Art widgets ───────────────────────────────────────────────────
        val nextArtId = create(NextLessonArtWidgetProvider::class.java, R.layout.widget_next_lesson_art_cover)
        NextLessonArtWidgetProvider().onUpdate(context, manager, intArrayOf(nextArtId))
        val nextArtDesc = artDescription(shadowManager.getViewFor(nextArtId) as ViewGroup)
        assertTrue(nextArtDesc, nextArtDesc.contains("Gemeinschaftskunde"))
        assertTrue(nextArtDesc, nextArtDesc.contains("Hr · 2.11"))
        assertTrue(nextArtDesc, nextArtDesc.contains("Stil "))

        val todayArtId = create(TodayTimetableArtWidgetProvider::class.java, R.layout.widget_today_art)
        TodayTimetableArtWidgetProvider().onUpdate(context, manager, intArrayOf(todayArtId))
        val todayArtDesc = artDescription(shadowManager.getViewFor(todayArtId) as ViewGroup)
        assertTrue(todayArtDesc, todayArtDesc.contains("Heutiger Stundenplan Art, Mi, 16.12."))
        assertTrue(todayArtDesc, todayArtDesc.contains("Jetzt: 11:30 bis 12:15 Gemeinschaftskunde"))
        assertTrue(todayArtDesc, todayArtDesc.contains("Mittagspause"))
        assertTrue(todayArtDesc, todayArtDesc.contains("Geschichte, Hr · 2.11, Entfall"))

        val breakArtId = create(NextBreakArtWidgetProvider::class.java, R.layout.widget_break_art)
        NextBreakArtWidgetProvider().onUpdate(context, manager, intArrayOf(breakArtId))
        val breakArtDesc = artDescription(shadowManager.getViewFor(breakArtId) as ViewGroup)
        assertTrue(breakArtDesc, breakArtDesc.contains("Nächste Pause Art: Mittagspause"))
        assertTrue(breakArtDesc, breakArtDesc.contains("12:15 Beginn"))
        assertTrue(breakArtDesc, breakArtDesc.contains("125 Min."))
        assertTrue(breakArtDesc, breakArtDesc.contains("Countdown läuft"))
        assertTrue(breakArtDesc, breakArtDesc.contains("Danach: Biologie · 14:20"))

        val alarmArtId = create(SchoolAlarmArtWidgetProvider::class.java, R.layout.widget_alarm_art)
        SchoolAlarmArtWidgetProvider().onUpdate(context, manager, intArrayOf(alarmArtId))
        val alarmArtDesc = artDescription(shadowManager.getViewFor(alarmArtId) as ViewGroup)
        assertTrue(alarmArtDesc, alarmArtDesc.contains("Schulwecker Art"))
        assertTrue(alarmArtDesc, alarmArtDesc.contains("Aktiv"))
        assertTrue(alarmArtDesc, alarmArtDesc.contains("Weckzeit 07:25 Morgen"))
        assertTrue(alarmArtDesc, alarmArtDesc.contains("Deutsch"))

        val weekArtId = create(WeeklyTimetableArtWidgetProvider::class.java, R.layout.widget_week_art)
        WeeklyTimetableArtWidgetProvider().onUpdate(context, manager, intArrayOf(weekArtId))
        val weekArtDesc = artDescription(shadowManager.getViewFor(weekArtId) as ViewGroup)
        assertTrue(weekArtDesc, weekArtDesc.contains("Wochenplan Art, Woche, 14.–18.12."))
        assertTrue(weekArtDesc, weekArtDesc.contains("MI 16: 07:55 Mathematik, 6 Std. · 1 Entfall, heute"))
        assertTrue(weekArtDesc, weekArtDesc.contains("DI 15: 07:55 Englisch, 3 Std. · 1 Änderung"))

        // Real alarm prefs were never enabled by the demo, and no refresh alarm was scheduled.
        assertFalse(prefs.alarmEnabled)
        assertTrue(refreshAlarms().isEmpty())

        // ── Switching off resets every widget to real data ────────────────
        WidgetDemoMode.setEnabled(context, false)

        NextLessonWidgetProvider().onUpdate(context, manager, intArrayOf(nextId))
        assertFalse((shadowManager.getViewFor(nextId) as ViewGroup).text(R.id.nl_subject).contains("Gemeinschaftskunde"))

        TodayTimetableWidgetProvider().onUpdate(context, manager, intArrayOf(todayId))
        val realTodayView = shadowManager.getViewFor(todayId) as ViewGroup
        for (index in 1..7) {
            val rowId = context.resources.getIdentifier("today_row_$index", "id", context.packageName)
            if (rowId == 0) continue
            val row = realTodayView.findViewById<android.view.View>(rowId) ?: continue
            if (row.visibility != android.view.View.VISIBLE) continue
            val subjectId = context.resources.getIdentifier("today_subject_$index", "id", context.packageName)
            val any = realTodayView.findViewById<TextView>(subjectId)?.text?.toString().orEmpty()
            assertFalse("real Today still shows demo subject '$any'", any.contains("Gemeinschaftskunde") || any == "Mittagspause")
        }

        NextBreakWidgetProvider().onUpdate(context, manager, intArrayOf(breakId))
        val realBreakView = shadowManager.getViewFor(breakId) as ViewGroup
        assertFalse(realBreakView.text(R.id.nb_title) == "Mittagspause")
        assertFalse(realBreakView.text(R.id.nb_next_text).contains("Biologie"))

        SchoolAlarmWidgetProvider().onUpdate(context, manager, intArrayOf(alarmId))
        val realAlarmView = shadowManager.getViewFor(alarmId) as ViewGroup
        assertEquals("AUS", realAlarmView.text(R.id.al_status_pill))
        assertEquals("—", realAlarmView.text(R.id.al_main_time))

        WeeklyTimetableWidgetProvider().onUpdate(context, manager, intArrayOf(weekId))
        val realWeekView = shadowManager.getViewFor(weekId) as ViewGroup
        assertFalse(realWeekView.text(R.id.wk_subject_2).contains("Englisch"))
        assertFalse(realWeekView.text(R.id.wk_sub_3).contains("Entfall"))

        NextLessonArtWidgetProvider().onUpdate(context, manager, intArrayOf(nextArtId))
        assertFalse(artDescription(shadowManager.getViewFor(nextArtId) as ViewGroup).contains("Gemeinschaftskunde"))
        TodayTimetableArtWidgetProvider().onUpdate(context, manager, intArrayOf(todayArtId))
        val realTodayArtDesc = artDescription(shadowManager.getViewFor(todayArtId) as ViewGroup)
        assertFalse(realTodayArtDesc.contains("Gemeinschaftskunde"))
        assertFalse(realTodayArtDesc.contains("Mittagspause"))
        NextBreakArtWidgetProvider().onUpdate(context, manager, intArrayOf(breakArtId))
        assertFalse(artDescription(shadowManager.getViewFor(breakArtId) as ViewGroup).contains("Mittagspause"))
        SchoolAlarmArtWidgetProvider().onUpdate(context, manager, intArrayOf(alarmArtId))
        val realAlarmArtDesc = artDescription(shadowManager.getViewFor(alarmArtId) as ViewGroup)
        assertTrue(realAlarmArtDesc, realAlarmArtDesc.contains("Schulwecker Art"))
        assertTrue(realAlarmArtDesc, realAlarmArtDesc.contains("Stil Cover"))
        assertTrue(realAlarmArtDesc, realAlarmArtDesc.contains("Aus"))
        assertTrue(realAlarmArtDesc, realAlarmArtDesc.contains("In SurfSkin aktivieren"))
        WeeklyTimetableArtWidgetProvider().onUpdate(context, manager, intArrayOf(weekArtId))
        val realWeekArtDesc = artDescription(shadowManager.getViewFor(weekArtId) as ViewGroup)
        assertFalse(realWeekArtDesc.contains("1 Änderung"))
        assertFalse(realWeekArtDesc.contains("Gemeinschaftskunde"))

        // Normal transition scheduling resumes with real data.
        assertEquals(1, refreshAlarms().size)
    }

    private fun ViewGroup.text(id: Int): String = findViewById<TextView>(id).text.toString()
}
