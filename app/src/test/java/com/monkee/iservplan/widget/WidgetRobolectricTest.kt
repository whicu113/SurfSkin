package com.monkee.iservplan.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.monkee.iservplan.MainActivity
import com.monkee.iservplan.R
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.data.communication.CommunicationDestinations
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.model.LessonStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowAppWidgetManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetRobolectricTest {

    private lateinit var context: Context
    private lateinit var prefs: PrefsManager
    private lateinit var originalTimeZone: TimeZone

    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val mondayMorning: LocalDateTime = LocalDateTime.of(2026, 12, 7, 7, 0)

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        context = ApplicationProvider.getApplicationContext()
        prefs = PrefsManager(context)
        prefs.courses = listOf("Mathematik", "Englisch", "Physik", "Deutsch", "Biologie")
        prefs.saveWeeklyPlan(baseWeek(), "07.12.2026")
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    private fun baseWeek(): List<Lesson> = listOf(
        lesson("Montag", "01 07:55 08:40", "Mathematik", "Mül", "2.10"),
        lesson("Montag", "02 08:45 09:30", "Englisch", "Mr", "1.04"),
        lesson("Montag", "03 09:45 10:30", "Physik", "Ab", "3.01"),
        lesson("Montag", "05 11:30 12:15", "Deutsch", "Fr", "1.29"),
        lesson("Montag", "08 14:20 15:05", "Biologie", "Bio", "2.22"),
        lesson("Dienstag", "01 07:55 08:40", "M3", "Ef", "2.05"),
        lesson("Dienstag", "03 09:45 10:30", "Geschichte", "Hr", "2.11")
    )

    private fun lesson(
        day: String,
        period: String,
        course: String,
        teacher: String = "",
        room: String = "",
        status: LessonStatus = LessonStatus.NORMAL
    ) = Lesson(
        day = day,
        period = period,
        course = course,
        subject = course,
        teacher = teacher,
        room = room,
        status = status,
        date = ""
    )

    private fun options(width: Int, height: Int): Bundle = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
    }

    private fun expandedOptions(): Bundle = options(320, 220)

    private fun render(
        kind: WidgetKind,
        now: LocalDateTime = mondayMorning,
        opts: Bundle = expandedOptions(),
        nowMillis: Long = now.atZone(zone).toInstant().toEpochMilli(),
        widgetId: Int = 42
    ): ViewGroup {
        val snapshot = WidgetDataRepository.load(context, nowMillis = nowMillis, prefs = prefs)
        val views = WidgetRenderer.buildViews(context, snapshot, prefs, kind, widgetId, opts, now, zone)
        val parent = FrameLayout(context)
        return views.apply(context, parent) as ViewGroup
    }

    private fun ViewGroup.text(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    // ── Rendering and inflating all widgets ───────────────────────────────

    @Test
    fun `all widget kinds render deterministic data in compact and expanded layouts`() {
        for (kind in WidgetKind.entries) {
            for (opts in listOf(options(250, 110), expandedOptions())) {
                val inflated = render(kind, opts = opts)
                assertTrue("$kind did not inflate", inflated.childCount > 0)
                assertEquals(View.VISIBLE, inflated.visibility)
            }
        }

        val nextLesson = render(WidgetKind.NEXT_LESSON)
        assertEquals("NÄCHSTE STUNDE", nextLesson.text(R.id.nl_header_label))
        assertEquals("Mathematik", nextLesson.text(R.id.nl_subject))
        assertEquals("Mül · 2.10", nextLesson.text(R.id.nl_detail))
        assertEquals("07:55", nextLesson.text(R.id.nl_time))
        assertEquals("Beginn", nextLesson.text(R.id.nl_time_caption))
        assertEquals("Danach: Englisch · 08:45", nextLesson.text(R.id.nl_footer))
        assertTrue(nextLesson.findViewById<View>(R.id.nl_subject_bar).background != null)
        val nextCountdown = nextLesson.findViewById<Chronometer>(R.id.nl_countdown)
        assertEquals(View.VISIBLE, nextCountdown.visibility)
        assertTrue(nextCountdown.format.startsWith("noch"))
        assertEquals(View.GONE, nextLesson.findViewById<View>(R.id.nl_progress_wrap).visibility)
        assertTrue(nextLesson.hasOnClickListeners())

        val today = render(WidgetKind.TODAY_TIMETABLE, now = LocalDateTime.of(2026, 12, 7, 8, 10), opts = options(250, 180))
        assertEquals("HEUTE", today.text(R.id.today_day_label))
        assertEquals("Mo, 07.12.", today.text(R.id.today_date_label))
        assertEquals("LÄUFT", today.text(R.id.today_header_badge))
        assertEquals("Mathematik", today.text(R.id.today_subject_1))
        assertEquals("Mül · 2.10", today.text(R.id.today_subtitle_1))
        assertNotNull(today.findViewById<View>(R.id.today_row_1).background)
        assertTrue(today.findViewById<View>(R.id.today_refresh).hasOnClickListeners())

        val nextBreak = render(WidgetKind.NEXT_BREAK, now = LocalDateTime.of(2026, 12, 7, 8, 0))
        assertEquals("Pause", nextBreak.text(R.id.nb_title))
        assertEquals("08:40", nextBreak.text(R.id.nb_main_time))
        assertEquals("Beginn", nextBreak.text(R.id.nb_time_caption))
        assertEquals("Danach: Englisch · 08:45", nextBreak.text(R.id.nb_next_text))
        assertEquals("Zwischen Mathematik und Englisch", nextBreak.text(R.id.nb_detail_text))
        val breakCountdown = nextBreak.findViewById<Chronometer>(R.id.nb_countdown)
        assertEquals(View.VISIBLE, breakCountdown.visibility)
        assertTrue(breakCountdown.format.startsWith("in"))

        prefs.alarmEnabled = false
        val alarm = render(WidgetKind.SCHOOL_ALARM, now = LocalDateTime.of(2026, 12, 7, 20, 0), opts = options(180, 110))
        assertEquals("SCHULWECKER", alarm.text(R.id.al_header_label))
        assertEquals("AUS", alarm.text(R.id.al_status_pill))
        assertEquals("—", alarm.text(R.id.al_main_time))
        assertEquals("MORGEN", alarm.text(R.id.al_tomorrow_label))
        assertEquals("07:55 · M3 · 2.05", alarm.text(R.id.al_tomorrow_text))
        assertEquals("In SurfSkin aktivieren", alarm.text(R.id.al_detail_text))

        val alarmExpanded = render(WidgetKind.SCHOOL_ALARM, now = LocalDateTime.of(2026, 12, 7, 20, 0))
        assertEquals("1. STUNDE MORGEN", alarmExpanded.text(R.id.al_tomorrow_label))

        val weekly = render(WidgetKind.WEEKLY_TIMETABLE, now = LocalDateTime.of(2026, 12, 7, 7, 0))
        assertEquals("WOCHE", weekly.text(R.id.wk_title))
        assertEquals("7.–11.12.", weekly.text(R.id.wk_range))
        assertEquals("MO", weekly.text(R.id.wk_day_1))
        assertEquals("7", weekly.text(R.id.wk_date_1))
        assertEquals("07:55", weekly.text(R.id.wk_time_1))
        assertEquals("Mathematik", weekly.text(R.id.wk_subject_1))
        assertEquals("5 Std.", weekly.text(R.id.wk_sub_1))
        assertEquals("DI", weekly.text(R.id.wk_day_2))
        assertEquals("M3", weekly.text(R.id.wk_subject_2))
    }

    @Test
    fun `weekly title names the A or B week when wednesday filtering is enabled`() {
        prefs.wednesdayAbConfig = WednesdayAbConfig(
            enabled = true,
            weekACourse = "Mathematik",
            weekBCourse = "Physik"
        )
        val now = LocalDateTime.of(2026, 12, 7, 7, 0)
        val weekly = render(WidgetKind.WEEKLY_TIMETABLE, now = now)
        val weekType = AbWeekCalendar.getWeekType(LocalDate.of(2026, 12, 7), prefs.holidays).name
        assertEquals("WOCHE · $weekType", weekly.text(R.id.wk_title))
    }

    @Test
    fun `long next lesson subject steps down in size instead of only truncating`() {
        val now = LocalDateTime.of(2026, 12, 7, 7, 0)
        val shortSubject = render(WidgetKind.NEXT_LESSON, now = now)
            .findViewById<TextView>(R.id.nl_subject)
        prefs.saveWeeklyPlan(
            listOf(lesson("Montag", "01 07:55 08:40", "Gemeinschaftskunde", "Hr", "2.11")),
            "07.12.2026"
        )
        val longSubject = render(WidgetKind.NEXT_LESSON, now = now)
            .findViewById<TextView>(R.id.nl_subject)
        assertEquals("Gemeinschaftskunde", longSubject.text.toString())
        assertTrue(longSubject.textSize < shortSubject.textSize)
        val twentySp = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            20f,
            context.resources.displayMetrics
        )
        assertTrue(longSubject.textSize <= twentySp + 0.5f)
    }

    @Test
    fun `in class expanded next lesson shows progress and compact hides it`() {
        val inClass = LocalDateTime.of(2026, 12, 7, 8, 10)
        val expanded = render(WidgetKind.NEXT_LESSON, now = inClass)
        assertEquals("LÄUFT", expanded.text(R.id.nl_status_pill))
        assertEquals("bis", expanded.text(R.id.nl_time_caption))
        assertEquals("08:40", expanded.text(R.id.nl_time))
        assertEquals(View.VISIBLE, expanded.findViewById<View>(R.id.nl_progress_wrap).visibility)
        assertEquals("33 %", expanded.text(R.id.nl_progress_percent))

        val compact = render(WidgetKind.NEXT_LESSON, now = inClass, opts = options(180, 110))
        assertEquals(View.GONE, compact.findViewById<View>(R.id.nl_progress_wrap).visibility)
        assertEquals(dp(12), compact.paddingLeft)
        assertEquals(dp(16), expanded.paddingLeft)

        // A wide but short widget must stay compact, otherwise the expanded title/countdown row clips.
        val wideShort = render(WidgetKind.NEXT_LESSON, now = inClass, opts = options(340, 120))
        assertEquals(dp(12), wideShort.paddingLeft)
        assertEquals(View.GONE, wideShort.findViewById<View>(R.id.nl_progress_wrap).visibility)
    }

    @Test
    fun `widget content fits inside declared minimum sizes without vertical clipping`() {
        val now = LocalDateTime.of(2026, 12, 7, 8, 10)
        val sizes = listOf(
            WidgetKind.NEXT_LESSON to (180 to 120),
            WidgetKind.NEXT_BREAK to (180 to 120),
            WidgetKind.SCHOOL_ALARM to (180 to 120),
            WidgetKind.TODAY_TIMETABLE to (250 to 180),
            WidgetKind.TODAY_TIMETABLE to (220 to 110),
            WidgetKind.WEEKLY_TIMETABLE to (250 to 220)
        )
        for ((kind, wh) in sizes) {
            val (wDp, hDp) = wh
            val root = render(kind, now = now, opts = options(wDp, hDp))
            val width = dp(wDp)
            val height = dp(hDp)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, width, height)
            for (index in 0 until root.childCount) {
                val child = root.getChildAt(index)
                if (child.visibility == View.GONE) continue
                assertTrue(
                    "$kind at ${wDp}x${hDp}dp clips child $index: bottom=${child.bottom} > $height",
                    child.bottom <= height + 1
                )
            }
            // Expanded layouts (in-class with progress) need room for all content and must
            // never collapse or clip the footer/progress block.
            if (kind == WidgetKind.NEXT_LESSON) {
                val expanded = render(kind, now = now, opts = options(320, 280))
                val eW = dp(320)
                val eH = dp(280)
                expanded.measure(
                    View.MeasureSpec.makeMeasureSpec(eW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(eH, View.MeasureSpec.EXACTLY)
                )
                expanded.layout(0, 0, eW, eH)
                val bounds = (0 until expanded.childCount).joinToString { i ->
                    val c = expanded.getChildAt(i)
                    "$i:${c.javaClass.simpleName}[${c.top}..${c.bottom}]"
                }
                for (index in 0 until expanded.childCount) {
                    val child = expanded.getChildAt(index)
                    if (child.visibility == View.GONE) continue
                    assertTrue("expanded next lesson clips child $index (h=$eH, $bounds)", child.bottom <= eH + 1)
                }
                assertTrue(
                    "expanded next lesson collapsed footer/progress",
                    expanded.findViewById<View>(R.id.nl_footer).height > 0 &&
                        expanded.findViewById<View>(R.id.nl_progress_wrap).height > 0
                )
            }
        }
    }

    @Test
    fun `weekend and holiday render intentional empty states`() {
        val saturday = LocalDateTime.of(2026, 12, 12, 10, 0)
        val nextLesson = render(WidgetKind.NEXT_LESSON, now = saturday)
        assertEquals("WOCHENENDE", nextLesson.text(R.id.nl_status_pill))
        assertEquals("Mathematik", nextLesson.text(R.id.nl_subject))
        assertEquals("Mo", nextLesson.text(R.id.nl_time_caption))
        assertEquals(View.GONE, nextLesson.findViewById<View>(R.id.nl_countdown).visibility)

        val today = render(WidgetKind.TODAY_TIMETABLE, now = saturday, opts = options(250, 180))
        assertEquals("0 STD.", today.text(R.id.today_header_badge))
        assertEquals("Wochenende", today.text(R.id.today_empty_title))
        assertEquals(View.VISIBLE, today.findViewById<View>(R.id.today_empty).visibility)

        val weekly = render(WidgetKind.WEEKLY_TIMETABLE, now = saturday)
        assertEquals("NÄCHSTE WOCHE", weekly.text(R.id.wk_title))
        assertEquals("14.–18.12.", weekly.text(R.id.wk_range))
    }

    @Test
    fun `no courses or cache shows helpful empty states in every widget`() {
        prefs.courses = emptyList()
        prefs.cachedWeeklyLessonsJson = "[]"

        val nextLesson = render(WidgetKind.NEXT_LESSON)
        assertEquals("KEIN PLAN", nextLesson.text(R.id.nl_status_pill))
        assertEquals("Kein Plan", nextLesson.text(R.id.nl_subject))
        assertEquals("Kurse in SurfSkin wählen", nextLesson.text(R.id.nl_detail))
        assertEquals(View.GONE, nextLesson.findViewById<View>(R.id.nl_countdown).visibility)

        val today = render(WidgetKind.TODAY_TIMETABLE, opts = options(250, 180))
        assertEquals("KEIN PLAN", today.text(R.id.today_header_badge))
        assertEquals("Kein Stundenplan geladen", today.text(R.id.today_empty_title))
        assertEquals("Wähle deine Kurse in SurfSkin.", today.text(R.id.today_empty_subtitle))

        val nextBreak = render(WidgetKind.NEXT_BREAK)
        assertEquals("KEIN PLAN", nextBreak.text(R.id.nb_status_pill))
        assertEquals("Kein Plan", nextBreak.text(R.id.nb_title))
        assertEquals("Kurse in SurfSkin wählen", nextBreak.text(R.id.nb_next_text))

        prefs.alarmEnabled = false
        val alarm = render(WidgetKind.SCHOOL_ALARM)
        assertEquals("Kein Plan geladen", alarm.text(R.id.al_tomorrow_text))

        val weekly = render(WidgetKind.WEEKLY_TIMETABLE)
        assertEquals("Kein Plan", weekly.text(R.id.wk_subject_1))
        assertEquals("Kurse wählen", weekly.text(R.id.wk_sub_1))
    }

    @Test
    fun `today timetable limits rows from widget height options`() {
        val now = LocalDateTime.of(2026, 12, 7, 7, 0)
        val oneRow = render(WidgetKind.TODAY_TIMETABLE, now = now, opts = options(250, 100))
        assertEquals(View.VISIBLE, oneRow.findViewById<View>(R.id.today_row_1).visibility)
        assertEquals(View.GONE, oneRow.findViewById<View>(R.id.today_row_2).visibility)
        assertEquals(View.GONE, oneRow.findViewById<View>(R.id.today_row_7).visibility)

        val defaultRows = render(WidgetKind.TODAY_TIMETABLE, now = now, opts = Bundle())
        assertEquals(View.VISIBLE, defaultRows.findViewById<View>(R.id.today_row_5).visibility)
        // Monday has 6 timeline items including the lunch free period.
        assertEquals(View.GONE, defaultRows.findViewById<View>(R.id.today_row_6).visibility)

        val tall = render(WidgetKind.TODAY_TIMETABLE, now = now, opts = options(250, 300))
        assertEquals(View.VISIBLE, tall.findViewById<View>(R.id.today_row_6).visibility)
        assertEquals(View.GONE, tall.findViewById<View>(R.id.today_row_7).visibility)
    }

    @Test
    fun `stale cache is visibly marked in every widget without hiding the data`() {
        val now = LocalDateTime.of(2026, 12, 7, 7, 0)
        val staleMillis = prefs.cachedWeeklyLessonsSavedMillis + 25L * 60L * 60L * 1000L

        val nextLesson = render(WidgetKind.NEXT_LESSON, now = now, nowMillis = staleMillis)
        assertEquals("Mathematik", nextLesson.text(R.id.nl_subject))
        assertTrue(nextLesson.text(R.id.nl_footer).startsWith("Cache alt"))

        val today = render(WidgetKind.TODAY_TIMETABLE, now = now, nowMillis = staleMillis)
        assertEquals(View.VISIBLE, today.findViewById<View>(R.id.today_stale_badge).visibility)

        val nextBreak = render(WidgetKind.NEXT_BREAK, now = LocalDateTime.of(2026, 12, 7, 8, 0), nowMillis = staleMillis)
        assertTrue(nextBreak.text(R.id.nb_detail_text).startsWith("Cache alt"))

        prefs.alarmEnabled = false
        val alarm = render(WidgetKind.SCHOOL_ALARM, now = LocalDateTime.of(2026, 12, 7, 20, 0), nowMillis = staleMillis)
        assertTrue(alarm.text(R.id.al_detail_text).startsWith("Cache alt"))

        val weekly = render(WidgetKind.WEEKLY_TIMETABLE, now = now, nowMillis = staleMillis)
        assertEquals(View.VISIBLE, weekly.findViewById<View>(R.id.wk_stale_badge).visibility)
    }

    @Test
    fun `repository marks unknown cache age as stale and uses background sync fallback`() {
        // Cache written without saveWeeklyPlan has no save timestamp yet.
        context.getSharedPreferences("iservplan_prefs", Context.MODE_PRIVATE).edit()
            .remove("cached_weekly_lessons_saved_millis")
            .commit()
        prefs.cachedWeeklyLessonsJson = com.monkee.iservplan.data.PlanParser.lessonsToJson(baseWeek())
        val unknownAge = WidgetDataRepository.load(context, prefs = prefs)
        assertTrue(unknownAge.hasCache)
        assertEquals(0L, unknownAge.cachedAtMillis)
        assertTrue(unknownAge.isStale)

        val nowMillis = 2_000_000_000_000L
        prefs.lastBackgroundSyncMillis = nowMillis - 25L * 60L * 60L * 1000L
        val freshByBackground = WidgetDataRepository.load(context, nowMillis = nowMillis - 25L * 60L * 60L * 1000L + 1000L, prefs = prefs)
        assertEquals(nowMillis - 25L * 60L * 60L * 1000L, freshByBackground.cachedAtMillis)
        assertFalse(freshByBackground.isStale)
    }

    @Test
    fun `alarm widget shows permission and unarmed states without claiming an alarm`() {
        prefs.alarmEnabled = true
        prefs.alarmLeadMinutes = 90
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        try {
            val noPermission = render(
                WidgetKind.SCHOOL_ALARM,
                now = LocalDateTime.of(2026, 12, 7, 20, 0),
                opts = options(180, 110)
            )
            assertEquals("INAKTIV", noPermission.text(R.id.al_status_pill))
            assertEquals("06:25", noPermission.text(R.id.al_main_time))
            assertEquals("Morgen", noPermission.text(R.id.al_time_caption))
            assertTrue(noPermission.text(R.id.al_detail_text).contains("Exakte Alarme"))
        } finally {
            ShadowAlarmManager.setCanScheduleExactAlarms(true)
        }

        val unarmed = render(
            WidgetKind.SCHOOL_ALARM,
            now = LocalDateTime.of(2026, 12, 7, 20, 0),
            opts = options(180, 110)
        )
        assertEquals("INAKTIV", unarmed.text(R.id.al_status_pill))
        assertEquals("06:25", unarmed.text(R.id.al_main_time))
        assertTrue(unarmed.text(R.id.al_detail_text).contains("nicht gestellt"))
    }

    @Test
    fun `widget preview layouts inflate with RemoteViews and use truncation rules`() {
        for (preview in listOf(
            R.layout.widget_preview_next_lesson,
            R.layout.widget_preview_today_timetable,
            R.layout.widget_preview_next_break,
            R.layout.widget_preview_school_alarm,
            R.layout.widget_preview_weekly_timetable
        )) {
            val views = android.widget.RemoteViews(context.packageName, preview)
            val parent = FrameLayout(context)
            val inflated = views.apply(context, parent) as ViewGroup
            assertTrue("preview $preview did not inflate", inflated.childCount > 0)
        }

        val next = render(WidgetKind.NEXT_LESSON)
        for (id in listOf(R.id.nl_subject, R.id.nl_detail, R.id.nl_footer)) {
            val view = next.findViewById<TextView>(id)
            assertEquals(1, view.maxLines)
            assertEquals(android.text.TextUtils.TruncateAt.END, view.ellipsize)
        }
        val today = render(WidgetKind.TODAY_TIMETABLE, now = LocalDateTime.of(2026, 12, 7, 8, 10), opts = options(250, 180))
        for (id in listOf(R.id.today_subject_1, R.id.today_subtitle_1)) {
            val view = today.findViewById<TextView>(id)
            assertEquals(1, view.maxLines)
            assertEquals(android.text.TextUtils.TruncateAt.END, view.ellipsize)
        }
        val weekly = render(WidgetKind.WEEKLY_TIMETABLE, now = LocalDateTime.of(2026, 12, 7, 7, 0))
        for (id in listOf(R.id.wk_subject_1, R.id.wk_sub_1)) {
            val view = weekly.findViewById<TextView>(id)
            assertEquals(1, view.maxLines)
            assertEquals(android.text.TextUtils.TruncateAt.END, view.ellipsize)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun `night theme resources resolve for widget rendering`() {
        val views = render(WidgetKind.NEXT_LESSON)
        val subject = views.findViewById<TextView>(R.id.nl_subject)
        assertEquals(ContextCompat.getColor(context, R.color.widget_ink), subject.currentTextColor)
        assertEquals(0xFFF2F2EE.toInt(), subject.currentTextColor)
        assertNotNull(views.background)
    }

    // ── Deep links and PendingIntents ─────────────────────────────────────

    @Test
    fun `widget pending intents are explicit immutable and carry safe extras`() {
        val plan = WidgetNavigation.planPendingIntent(context, "Dienstag", 6123)
        val planShadow = Shadows.shadowOf(plan)
        assertTrue(planShadow.isActivity)
        assertTrue(planShadow.isImmutable)
        assertEquals(PendingIntentFlags.IMMUTABLE, planShadow.flags and PendingIntentFlags.IMMUTABLE)
        assertEquals(6123, planShadow.requestCode)
        val planIntent = planShadow.savedIntent
        assertEquals(MainActivity::class.java.name, planIntent.component?.className)
        assertEquals(context.packageName, planIntent.component?.packageName)
        assertEquals("surfskin://widget/plan/Dienstag", planIntent.dataString)
        assertEquals(WidgetDestinations.PLAN, planIntent.getStringExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION))
        assertEquals("Dienstag", planIntent.getStringExtra(WidgetDestinations.EXTRA_PLAN_DAY))
        assertTrue(planIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(planIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertTrue(planIntent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)

        val alarm = WidgetNavigation.alarmSettingsPendingIntent(context)
        val alarmShadow = Shadows.shadowOf(alarm)
        assertTrue(alarmShadow.isActivity)
        assertTrue(alarmShadow.isImmutable)
        val alarmIntent = alarmShadow.savedIntent
        assertEquals(MainActivity::class.java.name, alarmIntent.component?.className)
        assertEquals("surfskin://widget/alarm-settings", alarmIntent.dataString)
        assertEquals(WidgetDestinations.ALARM_SETTINGS, alarmIntent.getStringExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION))
        assertNull(alarmIntent.getStringExtra(WidgetDestinations.EXTRA_PLAN_DAY))

        val refresh42 = WidgetNavigation.refreshPendingIntent(context, 42)
        val refresh42Shadow = Shadows.shadowOf(refresh42)
        assertTrue(refresh42Shadow.isBroadcast)
        assertTrue(refresh42Shadow.isImmutable)
        val refreshIntent = refresh42Shadow.savedIntent
        assertEquals(WidgetUpdateReceiver::class.java.name, refreshIntent.component?.className)
        assertEquals(WidgetDestinations.ACTION_REFRESH, refreshIntent.action)
        assertEquals("surfskin://widget/refresh/42", refreshIntent.dataString)
        assertEquals(42, refreshIntent.getIntExtra(WidgetDestinations.EXTRA_WIDGET_ID, -1))
        assertNull(refreshIntent.component?.packageName?.takeIf { it != context.packageName })

        val refresh43 = WidgetNavigation.refreshPendingIntent(context, 43)
        assertNotEquals(refresh42, refresh43)
        assertEquals("surfskin://widget/refresh/43", Shadows.shadowOf(refresh43).savedIntent.dataString)

        val otherDay = WidgetNavigation.dayPendingIntent(context, "Montag")
        assertEquals("Montag", Shadows.shadowOf(otherDay).savedIntent.getStringExtra(WidgetDestinations.EXTRA_PLAN_DAY))
    }

    // ── Provider lifecycle, scheduling, receivers ─────────────────────────

    @Suppress("DEPRECATION") // Robolectric 4.14 exposes the PendingIntent only via this deprecated field.
    private fun refreshAlarms(): List<ShadowAlarmManager.ScheduledAlarm> {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Shadows.shadowOf(alarmManager).scheduledAlarms.filter { alarm ->
            val intent = Shadows.shadowOf(alarm.operation).savedIntent
            intent.action == WidgetDestinations.ACTION_REFRESH &&
                intent.component?.className == WidgetUpdateReceiver::class.java.name
        }
    }

    @Test
    fun `providers update widgets and schedule exactly one transition alarm`() {
        ShadowAppWidgetManager.reset()
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = Shadows.shadowOf(manager)
        val nextId = shadowManager.createWidget(
            NextLessonWidgetProvider::class.java,
            R.layout.widget_next_lesson_compact
        )
        val todayId = shadowManager.createWidget(
            TodayTimetableWidgetProvider::class.java,
            R.layout.widget_today_timetable
        )
        val nextIds = manager.getAppWidgetIds(ComponentName(context, NextLessonWidgetProvider::class.java))
        val todayIds = manager.getAppWidgetIds(ComponentName(context, TodayTimetableWidgetProvider::class.java))
        assertTrue(nextIds.contains(nextId))
        assertTrue(todayIds.contains(todayId))

        NextLessonWidgetProvider().onUpdate(context, manager, intArrayOf(nextId))
        val nextView = shadowManager.getViewFor(nextId)
        assertNotNull(nextView)
        val scheduled = refreshAlarms()
        assertEquals(1, scheduled.size)
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, scheduled.first().getType())
        assertTrue(scheduled.first().triggerAtMs > 0L)

        // Resizing updates only and does not duplicate the shared transition alarm.
        NextLessonWidgetProvider().onAppWidgetOptionsChanged(context, manager, nextId, expandedOptions())
        assertEquals(1, refreshAlarms().size)

        // Removing all instances of one provider must not cancel the shared update alarm
        // while widgets of another provider still exist.
        NextLessonWidgetProvider().onDisabled(context)
        assertEquals(1, refreshAlarms().size)

    }

    @Test
    fun `disabling a provider with no remaining widgets cancels the transition alarm`() {
        ShadowAppWidgetManager.reset()
        WidgetUpdateScheduler.scheduleNext(context)
        assertEquals(1, refreshAlarms().size)
        TodayTimetableWidgetProvider().onDisabled(context)
        assertTrue(refreshAlarms().isEmpty())
    }

    @Test
    fun `update receiver refreshes for boot time date timezone package and refresh actions`() {
        ShadowAppWidgetManager.reset()
        val manager = AppWidgetManager.getInstance(context)
        Shadows.shadowOf(manager).createWidget(
            NextBreakWidgetProvider::class.java,
            R.layout.widget_next_break_compact
        )
        val receiver = WidgetUpdateReceiver()
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            WidgetDestinations.ACTION_REFRESH
        )
        for (action in actions) {
            receiver.onReceive(context, Intent(action))
            assertEquals("no transition alarm after $action", 1, refreshAlarms().size)
        }
        // Unknown actions do nothing.
        receiver.onReceive(context, Intent(Intent.ACTION_BATTERY_LOW))
        assertEquals(1, refreshAlarms().size)
    }

    // ── Manifest and provider metadata ────────────────────────────────────

    @Test
    fun `manifest registers five safe widget providers and the refresh receiver`() {
        val providerClasses = listOf(
            NextLessonWidgetProvider::class.java,
            TodayTimetableWidgetProvider::class.java,
            NextBreakWidgetProvider::class.java,
            SchoolAlarmWidgetProvider::class.java,
            WeeklyTimetableWidgetProvider::class.java
        )
        val updateReceivers = context.packageManager.queryBroadcastReceivers(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(context.packageName),
            PackageManager.MATCH_ALL
        ).mapNotNull { it.activityInfo?.name }.toSet()
        for (providerClass in providerClasses) {
            assertTrue("${providerClass.simpleName} missing APPWIDGET_UPDATE filter", updateReceivers.contains(providerClass.name))
            val info = context.packageManager.getReceiverInfo(
                ComponentName(context, providerClass),
                PackageManager.GET_META_DATA
            )
            assertFalse("${providerClass.simpleName} must not be exported", info.exported)
            val providerRes = info.metaData?.getInt("android.appwidget.provider", 0) ?: 0
            assertTrue("${providerClass.simpleName} has no provider metadata", providerRes != 0)
        }

        val updateInfo = context.packageManager.getReceiverInfo(
            ComponentName(context, WidgetUpdateReceiver::class.java),
            0
        )
        assertFalse(updateInfo.exported)
        for (action in listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            WidgetDestinations.ACTION_REFRESH
        )) {
            val receivers = context.packageManager.queryBroadcastReceivers(
                Intent(action).setPackage(context.packageName),
                PackageManager.MATCH_ALL
            ).mapNotNull { it.activityInfo?.name }.toSet()
            assertTrue("missing receiver for $action", receivers.contains(WidgetUpdateReceiver::class.java.name))
        }
    }

    private fun assertProviderXml(resId: Int, expectApi31: Boolean) {
        val parser = context.resources.getXml(resId)
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.START_TAG && event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            event = parser.next()
        }
        assertEquals("appwidget-provider", parser.name)
        val ns = "http://schemas.android.com/apk/res/android"
        assertTrue(parser.getAttributeResourceValue(ns, "initialLayout", 0) != 0)
        assertTrue(parser.getAttributeResourceValue(ns, "description", 0) != 0)
        assertEquals(1_800_000, parser.getAttributeIntValue(ns, "updatePeriodMillis", 0))
        assertEquals(3, parser.getAttributeIntValue(ns, "resizeMode", 0) and 3)
        val density = context.resources.displayMetrics.density
        val dims = context.resources.obtainAttributes(
            parser,
            intArrayOf(
                android.R.attr.minWidth,
                android.R.attr.minHeight,
                android.R.attr.minResizeWidth,
                android.R.attr.minResizeHeight
            )
        )
        try {
            val minWidth = dims.getDimension(0, 0f) / density
            val minHeight = dims.getDimension(1, 0f) / density
            val minResizeWidth = dims.getDimension(2, 0f) / density
            val minResizeHeight = dims.getDimension(3, 0f) / density
            assertTrue("minWidth=$minWidth", minWidth >= 180f)
            assertTrue("minHeight=$minHeight", minHeight >= 110f)
            assertTrue("minResizeWidth=$minResizeWidth", minResizeWidth >= 180f)
            assertTrue("minResizeHeight=$minResizeHeight", minResizeHeight >= 110f)
        } finally {
            dims.recycle()
        }
        if (expectApi31) {
            assertTrue(parser.getAttributeResourceValue(ns, "previewLayout", 0) != 0)
            assertTrue(parser.getAttributeIntValue(ns, "targetCellWidth", 0) > 0)
            assertTrue(parser.getAttributeIntValue(ns, "targetCellHeight", 0) > 0)
        } else {
            assertEquals(0, parser.getAttributeResourceValue(ns, "previewLayout", 0))
            assertEquals(0, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
        }
    }

    @Test
    fun `provider metadata exposes previews and targets on api 31 and later`() {
        for (resId in listOf(
            R.xml.widget_next_lesson_info,
            R.xml.widget_today_timetable_info,
            R.xml.widget_next_break_info,
            R.xml.widget_school_alarm_info,
            R.xml.widget_weekly_timetable_info
        )) {
            assertProviderXml(resId, expectApi31 = true)
        }
    }

    @Test
    @Config(sdk = [26])
    fun `api 26 uses base provider metadata and inflates all widget layouts`() {
        for (resId in listOf(
            R.xml.widget_next_lesson_info,
            R.xml.widget_today_timetable_info,
            R.xml.widget_next_break_info,
            R.xml.widget_school_alarm_info,
            R.xml.widget_weekly_timetable_info
        )) {
            assertProviderXml(resId, expectApi31 = false)
        }
        for (kind in WidgetKind.entries) {
            val inflated = render(kind, opts = options(250, 110))
            assertTrue("$kind did not inflate on API 26", inflated.childCount > 0)
        }
    }

    private object PendingIntentFlags {
        const val IMMUTABLE = android.app.PendingIntent.FLAG_IMMUTABLE
    }
}
