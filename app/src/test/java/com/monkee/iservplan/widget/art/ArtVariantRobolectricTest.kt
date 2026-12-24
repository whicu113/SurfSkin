package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import com.monkee.iservplan.R
import com.monkee.iservplan.alarm.SchoolAlarmScheduler
import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.widget.WidgetDataRepository
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import com.monkee.iservplan.widget.WidgetUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAppWidgetManager
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtVariantRobolectricTest {
    private lateinit var context: Context
    private lateinit var prefs: PrefsManager
    private lateinit var originalTimeZone: TimeZone
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val inClass: LocalDateTime = LocalDateTime.of(2026, 12, 7, 9, 50)
    private val duringBreak: LocalDateTime = LocalDateTime.of(2026, 12, 7, 9, 34)
    private val inClassMillis: Long = inClass.atZone(zone).toInstant().toEpochMilli()
    private val breakMillis: Long = duringBreak.atZone(zone).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        context = ApplicationProvider.getApplicationContext()
        prefs = PrefsManager(context)
        prefs.courses = listOf("Gemeinschaftskunde", "Mathematik", "Englisch", "Physik", "Deutsch", "Biologie")
        prefs.subjectColorMap = mapOf(
            "gemeinschaftskunde" to 2, "mathematik" to 0, "englisch" to 3,
            "physik" to 4, "deutsch" to 1, "biologie" to 5
        )
        prefs.saveWeeklyPlan(week(), "07.12.2026")
    }

    @org.junit.After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    private fun lesson(
        day: String,
        period: String,
        course: String,
        status: LessonStatus = LessonStatus.NORMAL,
        teacher: String = "",
        room: String = ""
    ) = Lesson(day, period, course, course, teacher, room, status, "")

    private fun week(): List<Lesson> = listOf(
        lesson("Montag", "01 07:55 08:40", "Mathematik", teacher = "Mül", room = "2.10"),
        lesson("Montag", "02 08:45 09:30", "Englisch", teacher = "Mr", room = "1.04"),
        lesson("Montag", "03 09:45 10:30", "Physik", teacher = "Ab", room = "3.01"),
        lesson("Montag", "04 10:35 11:20", "Gemeinschaftskunde", teacher = "Hr", room = "Raum 2.11"),
        lesson("Montag", "05 11:30 12:15", "Deutsch", LessonStatus.CANCELLED, "Fr", "1.29"),
        lesson("Dienstag", "01 07:55 08:40", "Mathematik", teacher = "Mül", room = "2.10"),
        lesson("Dienstag", "02 08:45 09:30", "Geschichte", LessonStatus.CANCELLED, "Hr", "2.11"),
        lesson("Mittwoch", "01 07:55 08:40", "Englisch", teacher = "Mr", room = "1.04"),
        lesson("Donnerstag", "01 07:55 08:40", "Physik", LessonStatus.ROOM_CHANGE, "Ab", "3.01"),
        lesson("Freitag", "01 07:55 08:40", "Gemeinschaftskunde", teacher = "Hr", room = "Raum 2.11")
    )

    private fun freshSnapshot(): WidgetSnapshot =
        WidgetDataRepository.load(context, nowMillis = prefs.cachedWeeklyLessonsSavedMillis, prefs = prefs)

    private fun staleSnapshot(): WidgetSnapshot {
        val staleAt = prefs.cachedWeeklyLessonsSavedMillis + 25L * 60L * 60L * 1000L
        return WidgetDataRepository.load(context, nowMillis = staleAt, prefs = prefs)
    }

    private fun options(widthDp: Int, heightDp: Int): Bundle = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
    }

    private fun inflate(views: android.widget.RemoteViews, widthDp: Int, heightDp: Int): ViewGroup {
        val parent = FrameLayout(context)
        val root = views.apply(context, parent) as ViewGroup
        val density = context.resources.displayMetrics.density
        val w = (widthDp * density).roundToInt().coerceAtLeast(1)
        val h = (heightDp * density).roundToInt().coerceAtLeast(1)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
        return root
    }

    private fun imageBitmap(root: ViewGroup): Bitmap {
        val image = root.findViewById<ImageView>(R.id.art_image)
        assertNotNull("art_image not inflated", image)
        val drawable = image.drawable as? BitmapDrawable
        assertNotNull("art_image has no bitmap drawable", drawable)
        val bitmap = drawable!!.bitmap
        assertNotNull(bitmap)
        assertFalse(bitmap.isRecycled)
        return bitmap
    }

    private fun assertBitmapWithinLimits(label: String, bitmap: Bitmap, requirePainted: Boolean = true) {
        assertTrue("$label width=${bitmap.width}", bitmap.width in 1..ArtBitmapRenderer.MAX_BITMAP_DIMENSION)
        assertTrue("$label height=${bitmap.height}", bitmap.height in 1..ArtBitmapRenderer.MAX_BITMAP_DIMENSION)
        val pixels = bitmap.width.toLong() * bitmap.height.toLong()
        assertTrue("$label pixels=$pixels", pixels <= ArtBitmapRenderer.MAX_BITMAP_PIXELS + 2_000L)
        if (requirePainted) {
            val colors = HashSet<Int>()
            val stepX = (bitmap.width / 24).coerceAtLeast(1)
            val stepY = (bitmap.height / 18).coerceAtLeast(1)
            var y = 0
            while (y < bitmap.height) {
                var x = 0
                while (x < bitmap.width) {
                    colors.add(bitmap.getPixel(x, y))
                    x += stepX
                }
                y += stepY
            }
            assertTrue("$label looks blank: ${colors.size} colours", colors.size >= 4)
        }
    }

    private fun assertClickable(root: ViewGroup) {
        val clickable = root.findViewById<View>(R.id.widget_root)
        assertNotNull("widget_root missing", clickable)
        assertTrue("widget_root has no click listener", root.hasOnClickListeners() || clickable.hasOnClickListeners())
        assertNotNull("root click listener not attached", Shadows.shadowOf(clickable).onClickListener)
    }

    private fun assertDescription(image: ImageView, vararg parts: String) {
        val desc = image.contentDescription?.toString().orEmpty()
        assertTrue("description blank", desc.isNotBlank())
        for (part in parts) {
            assertTrue("description missing '$part': $desc", desc.contains(part))
        }
    }

    // ── Today ────────────────────────────────────────────────────────────

    @Test
    fun `today renderer renders micro to large and keeps complete names and stale note`() {
        val snapshot = freshSnapshot()
        val sizes = listOf(110 to 60, 180 to 60, 110 to 120, 180 to 120, 250 to 180, 320 to 220)
        for ((w, h) in sizes) {
            val views = TodayTimetableArtRenderer.buildViews(
                context, snapshot, 41, options(w, h), inClass, zone, inClassMillis
            )
            val root = inflate(views, w, h)
            val bitmap = imageBitmap(root)
            assertBitmapWithinLimits("Today ${w}x$h", bitmap)
            assertClickable(root)
            assertDescription(
                root.findViewById(R.id.art_image),
                "Heutiger Stundenplan Art", "Mo", "07.12.", "Physik", "Gemeinschaftskunde", "Jetzt: 09:45 bis 10:30 Physik"
            )
            assertFalse(root.findViewById<ImageView>(R.id.art_image).contentDescription.toString().contains("Cache alt"))
        }

        val staleViews = TodayTimetableArtRenderer.buildViews(
            context, staleSnapshot(), 42, options(250, 180), inClass, zone, inClassMillis
        )
        val staleRoot = inflate(staleViews, 250, 180)
        assertBitmapWithinLimits("Today stale", imageBitmap(staleRoot))
        assertDescription(staleRoot.findViewById(R.id.art_image), "Gemeinschaftskunde", "Cache alt")

        val emptySnapshot = snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false)
        for ((w, h) in listOf(110 to 60, 180 to 120)) {
            val emptyViews = TodayTimetableArtRenderer.buildViews(
                context, emptySnapshot, 43, options(w, h), inClass, zone, inClassMillis
            )
            val emptyRoot = inflate(emptyViews, w, h)
            assertBitmapWithinLimits("Today empty ${w}x$h", imageBitmap(emptyRoot))
            assertDescription(emptyRoot.findViewById(R.id.art_image), "Kein Plan", "Kein Stundenplan geladen", "Kurse in SurfSkin")
        }

        assertEquals(21100 + 41, TodayTimetableArtRenderer.requestCode(41))
        assertEquals(21100 + 41, TodayTimetableArtRenderer.requestCode(0x2000 + 41))
        assertEquals(TodayTimetableArtRenderer.REQUEST_CODE_BASE + 0x1FFF, TodayTimetableArtRenderer.requestCode(8191))
        assertTrue(NextBreakArtRenderer.requestCode(41) != TodayTimetableArtRenderer.requestCode(41))
    }

    @Test
    fun `today micro shows one statement and danach label instead of plus counter`() {
        val snapshot = freshSnapshot()
        fun modelAt(now: LocalDateTime, snap: WidgetSnapshot = snapshot): TodayArtModel {
            val data = WidgetScheduleEngine.todayTimetable(
                snap.lessons, now, snap.wednesdayAbConfig, snap.holidays, snap.hasCourses, snap.hasCache
            )
            return TodayArtModelFactory.build(data, snap, now, now.atZone(zone).toInstant().toEpochMilli())
        }
        // Monday 09:50: Physik is running; the next active lesson is Gemeinschaftskunde.
        val running = TodayArtModelFactory.microFocus(modelAt(inClass))
        assertNotNull("running focus missing", running)
        assertTrue(running!!.item.isCurrent)
        assertEquals("Physik", running.item.subject)
        assertEquals("danach: Gemeinschaftskunde", running.label)
        assertFalse(running.label!!.startsWith("+") || running.label!!.contains("+"))

        // Before school on Monday: next lesson plus its start time as the single short label.
        val beforeSchool = TodayArtModelFactory.microFocus(modelAt(LocalDateTime.of(2026, 12, 7, 7, 30)))
        assertNotNull(beforeSchool)
        assertFalse(beforeSchool!!.item.isCurrent)
        assertEquals("Mathematik", beforeSchool.item.subject)
        assertEquals("ab 07:55", beforeSchool.label)

        // Weekend / no plan have a clear empty title and no focus item.
        val weekend = modelAt(LocalDateTime.of(2026, 12, 12, 10, 0))
        assertNull(TodayArtModelFactory.microFocus(weekend))
        assertEquals("Wochenende", TodayArtModelFactory.microEmptyTitle(weekend))
        val noPlanSnap = snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false)
        val noPlan = modelAt(inClass, noPlanSnap)
        assertNull(TodayArtModelFactory.microFocus(noPlan))
        assertEquals("Kein Plan", TodayArtModelFactory.microEmptyTitle(noPlan))

        // Rendering the 2x1 strip works for every state, stale included.
        val states = listOf(
            "running" to snapshot,
            "weekend" to snapshot
        )
        for ((name, snap) in states) {
            val at = if (name == "weekend") LocalDateTime.of(2026, 12, 12, 10, 0) else inClass
            val millis = at.atZone(zone).toInstant().toEpochMilli()
            for ((w, h) in listOf(110 to 60, 160 to 70, 180 to 60)) {
                val root = inflate(
                    TodayTimetableArtRenderer.buildViews(context, snap, 44, options(w, h), at, zone, millis), w, h
                )
                assertBitmapWithinLimits("Today micro $name ${w}x$h", imageBitmap(root))
            }
        }
        val stale = staleSnapshot()
        val staleRoot = inflate(
            TodayTimetableArtRenderer.buildViews(context, stale, 45, options(110, 60), inClass, zone, inClassMillis), 110, 60
        )
        assertBitmapWithinLimits("Today micro stale", imageBitmap(staleRoot))
        assertDescription(staleRoot.findViewById(R.id.art_image), "Cache alt")
    }

    // ── Next break ───────────────────────────────────────────────────────

    @Test
    fun `break renderer drives native chronometer at bottom left and hides it without target`() {
        val snapshot = freshSnapshot()
        val info = WidgetScheduleEngine.nextBreak(
            snapshot.lessons, duringBreak, zone, snapshot.wednesdayAbConfig, snapshot.holidays,
            snapshot.hasCourses, snapshot.hasCache
        )
        val model = BreakArtModelFactory.build(info, snapshot, breakMillis)
        val expectedRemaining = model.countdownTargetEpochMillis!! - breakMillis
        assertTrue("expected a running countdown", expectedRemaining in 10 * 60_000L..12 * 60_000L)

        for ((w, h) in listOf(110 to 60, 110 to 120, 180 to 120, 250 to 180)) {
            val views = NextBreakArtRenderer.buildViews(
                context, snapshot, 51, options(w, h), duringBreak, zone, breakMillis
            )
            val root = inflate(views, w, h)
            assertBitmapWithinLimits("Break ${w}x$h", imageBitmap(root))
            assertClickable(root)
            assertDescription(
                root.findViewById(R.id.art_image),
                "Nächste Pause Art: Pause", "Countdown läuft", "Physik"
            )
            val chrono = root.findViewById<Chronometer>(R.id.art_countdown)
            assertNotNull(chrono)
            assertEquals(View.VISIBLE, chrono.visibility)
            assertEquals("%s", chrono.format)
            assertTrue("countdown flag off", chrono.isCountDown)
            val shownRemaining = chrono.base - SystemClock.elapsedRealtime()
            assertTrue("shownRemaining=$shownRemaining expected=$expectedRemaining", abs(shownRemaining - expectedRemaining) <= 2_000L)
            val density = context.resources.displayMetrics.density
            val expectedSizeDp = BreakArtStyle.countdownSizeDp(w.toFloat(), artCanvasTier(h.toFloat()))
            assertEquals(expectedSizeDp * density, chrono.textSize, 0.75f * density)
            assertEquals(BreakArtStyle.COUNTDOWN, chrono.currentTextColor)
            // Bottom-left anchor inside the card, with the layout's 12 dp / 10 dp margins.
            assertTrue("left=${chrono.left} width=${root.width}", chrono.left < root.width / 2)
            assertTrue("top=${chrono.top} bottom=${chrono.bottom} height=${root.height}", chrono.top > root.height / 2)
            assertTrue("right=${chrono.right} width=${root.width}", chrono.right <= root.width + 1)
            assertTrue("bottom=${chrono.bottom} height=${root.height}", chrono.bottom <= root.height + 1)
            assertEquals(12f * density, chrono.left.toFloat(), 2.5f * density)
            assertTrue("chrono bottom margin", root.height - chrono.bottom <= 12f * density)
        }

        // Hour-long countdown before school still fits all inspected widths.
        val early = LocalDateTime.of(2026, 12, 7, 7, 30)
        val earlyMillis = early.atZone(zone).toInstant().toEpochMilli()
        val earlyInfo = WidgetScheduleEngine.nextBreak(
            snapshot.lessons, early, zone, snapshot.wednesdayAbConfig, snapshot.holidays,
            snapshot.hasCourses, snapshot.hasCache
        )
        val earlyModel = BreakArtModelFactory.build(earlyInfo, snapshot, earlyMillis)
        assertNotNull("expected morning countdown target", earlyModel.countdownTargetEpochMillis)
        assertTrue(earlyModel.countdownTargetEpochMillis!! - earlyMillis >= 60 * 60_000L)
        for ((w, h) in listOf(110 to 60, 110 to 120, 180 to 120)) {
            val views = NextBreakArtRenderer.buildViews(
                context, snapshot, 52, options(w, h), early, zone, earlyMillis
            )
            val root = inflate(views, w, h)
            val chrono = root.findViewById<Chronometer>(R.id.art_countdown)
            assertEquals(View.VISIBLE, chrono.visibility)
            assertEquals("%s", chrono.format)
            val remaining = chrono.base - SystemClock.elapsedRealtime()
            assertTrue("${w}x$h remaining=$remaining", remaining > 55 * 60_000L)
            assertTrue("${w}x$h chrono right=${chrono.right} > width=${root.width}", chrono.right <= root.width + 1)
            assertTrue(chrono.bottom <= root.height + 1)
        }

        // After school, on weekends and without a plan the target is null and Chronometer is gone.
        for ((label, now, snap) in listOf(
            Triple("finished", LocalDateTime.of(2026, 12, 7, 15, 0), snapshot),
            Triple("weekend", LocalDateTime.of(2026, 12, 12, 10, 0), snapshot),
            Triple("no plan", inClass, snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false))
        )) {
            val millis = now.atZone(zone).toInstant().toEpochMilli()
            for ((w, h) in listOf(110 to 60, 180 to 120)) {
                val views = NextBreakArtRenderer.buildViews(
                    context, snap, 53, options(w, h), now, zone, millis
                )
                val root = inflate(views, w, h)
                assertBitmapWithinLimits("Break $label ${w}x$h", imageBitmap(root))
                assertEquals("$label ${w}x$h chronometer should be hidden", View.GONE, root.findViewById<View>(R.id.art_countdown).visibility)
                val desc = root.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
                assertFalse("$label must not claim a live countdown: $desc", desc.contains("Countdown läuft"))
            }
        }
        val noPlanViews = NextBreakArtRenderer.buildViews(
            context, snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false),
            54, options(180, 120), inClass, zone, inClassMillis
        )
        assertDescription(inflate(noPlanViews, 180, 120).findViewById(R.id.art_image), "Kein Plan", "Kurse in SurfSkin wählen")

        val staleViews = NextBreakArtRenderer.buildViews(
            context, staleSnapshot(), 55, options(250, 180), duringBreak, zone, breakMillis
        )
        val staleRoot = inflate(staleViews, 250, 180)
        assertBitmapWithinLimits("Break stale", imageBitmap(staleRoot))
        assertDescription(staleRoot.findViewById(R.id.art_image), "Nächste Pause Art", "Cache alt", "Physik")

        assertEquals(21200 + 51, NextBreakArtRenderer.requestCode(51))
        assertEquals(21200 + 51, NextBreakArtRenderer.requestCode(0x2000 + 51))
        assertEquals(3, setOf(
            TodayTimetableArtRenderer.requestCode(51),
            NextBreakArtRenderer.requestCode(51),
            WeeklyTimetableArtRenderer.requestCode(51)
        ).size)
        assertTrue(NextBreakArtRenderer.REQUEST_CODE_BASE > TodayTimetableArtRenderer.REQUEST_CODE_BASE)
    }

    // ── School alarm ─────────────────────────────────────────────────────

    @Test
    fun `alarm renderer follows prefs and system state and opens alarm settings`() {
        val snapshot = freshSnapshot()
        prefs.alarmLeadMinutes = 30
        // Default prefs: alarm is off.
        val offViews = SchoolAlarmArtRenderer.buildViews(
            context, snapshot, 61, options(180, 120), inClass, zone, inClassMillis
        )
        val offRoot = inflate(offViews, 180, 120)
        assertBitmapWithinLimits("Alarm off", imageBitmap(offRoot))
        assertClickable(offRoot)
        assertDescription(
            offRoot.findViewById(R.id.art_image),
            "Schulwecker Art", "Stil Cover", "Aus", "Weckzeit 07:25 Morgen", "In SurfSkin aktivieren", "Mathematik"
        )
        assertFalse(offRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString().contains("Cache alt"))

        // Enable the alarm; the renderer must pass prefs and the real system state into the engine.
        prefs.alarmEnabled = true
        prefs.alarmLeadMinutes = 30
        val expectedInfo = WidgetScheduleEngine.alarmInfo(
            lessons = snapshot.lessons,
            now = inClass,
            alarmEnabled = prefs.alarmEnabled,
            leadMinutes = prefs.alarmLeadMinutes,
            exactAlarmAllowed = SchoolAlarmScheduler.canScheduleExactAlarms(context),
            alarmArmedInSystem = SchoolAlarmScheduler.isAlarmArmedInSystem(context),
            fullScreenAllowed = SchoolAlarmScheduler.canUseFullScreenIntent(context),
            zoneId = zone,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val expectedModel = AlarmArtModelFactory.build(
            expectedInfo, snapshot, inClassMillis, style = ArtStyle.COVER, now = inClass, zoneId = zone,
            leadMinutes = prefs.alarmLeadMinutes, alarmEnabled = prefs.alarmEnabled,
            exactAlarmAllowed = SchoolAlarmScheduler.canScheduleExactAlarms(context),
            alarmArmedInSystem = SchoolAlarmScheduler.isAlarmArmedInSystem(context)
        )
        val expectedDesc = AlarmArtModelFactory.description(expectedModel)
        for ((w, h) in listOf(110 to 60, 110 to 120, 180 to 120, 250 to 180)) {
            val views = SchoolAlarmArtRenderer.buildViews(
                context, snapshot, 62, options(w, h), inClass, zone, inClassMillis
            )
            val root = inflate(views, w, h)
            assertBitmapWithinLimits("Alarm on ${w}x$h", imageBitmap(root))
            assertClickable(root)
            val image = root.findViewById<ImageView>(R.id.art_image)
            assertEquals(expectedDesc, image.contentDescription.toString())
            assertDescription(image, "Schulwecker Art", "Stil Cover", "Weckzeit 07:25 Morgen", "Mathematik")
            assertFalse(image.contentDescription.toString().startsWith("Schulwecker Art, Aus"))
        }

        // Stale cache never gets a "Cache alt" label in Schulwecker Art, in any size.
        val staleViews = SchoolAlarmArtRenderer.buildViews(
            context, staleSnapshot(), 63, options(250, 180), inClass, zone, inClassMillis
        )
        val staleRoot = inflate(staleViews, 250, 180)
        assertBitmapWithinLimits("Alarm stale", imageBitmap(staleRoot))
        assertDescription(staleRoot.findViewById(R.id.art_image), "Schulwecker Art", "Weckzeit 07:25")
        assertFalse(staleRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString().contains("Cache alt"))
        for ((w, h) in listOf(72 to 72, 110 to 60, 110 to 120)) {
            val views = SchoolAlarmArtRenderer.buildViews(
                context, staleSnapshot(), 63, options(w, h), inClass, zone, inClassMillis
            )
            val root = inflate(views, w, h)
            val desc = root.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
            assertFalse("Alarm stale ${w}x$h claims Cache alt: $desc", desc.contains("Cache alt"))
        }

        // Friday afternoon: the next wake-up is Monday. The label must not promise "tomorrow's first lesson".
        val friday = LocalDateTime.of(2026, 12, 11, 16, 0)
        val fridayMillis = friday.atZone(zone).toInstant().toEpochMilli()
        val fridayViews = SchoolAlarmArtRenderer.buildViews(
            context, snapshot, 64, options(250, 180), friday, zone, fridayMillis
        )
        val fridayRoot = inflate(fridayViews, 250, 180)
        assertBitmapWithinLimits("Alarm Friday", imageBitmap(fridayRoot))
        assertDescription(
            fridayRoot.findViewById(R.id.art_image), "Schulwecker Art", "Mo", "Weckzeit 07:25 Mo", "Wochenende", "Nächster Schultag"
        )
        assertFalse(fridayRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString().contains("1. Stunde morgen: Wochenende"))

        // No cache: renderer still works and reports the missing plan.
        val empty = snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false)
        val emptyViews = SchoolAlarmArtRenderer.buildViews(
            context, empty, 65, options(180, 120), inClass, zone, inClassMillis
        )
        val emptyRoot = inflate(emptyViews, 180, 120)
        assertBitmapWithinLimits("Alarm empty", imageBitmap(emptyRoot))
        assertDescription(emptyRoot.findViewById(R.id.art_image), "Schulwecker Art", "Kein Plan geladen", "Kurse in SurfSkin")
    }

    // ── Weekly timetable ─────────────────────────────────────────────────

    @Test
    fun `week renderer draws all footprints with complete subjects and today description`() {
        val snapshot = freshSnapshot()
        val monday = inClass.toLocalDate()
        for ((w, h) in listOf(110 to 60, 180 to 60, 110 to 120, 180 to 120, 160 to 160, 250 to 180, 320 to 220)) {
            val views = WeeklyTimetableArtRenderer.buildViews(
                context, snapshot, 71, options(w, h), inClass, zone, inClassMillis
            )
            val root = inflate(views, w, h)
            assertBitmapWithinLimits("Week ${w}x$h", imageBitmap(root))
            assertClickable(root)
            assertDescription(
                root.findViewById(R.id.art_image),
                "Wochenplan Art, Woche", "7.–11.12.", "MO 7", "heute", "Mathematik", "Gemeinschaftskunde",
                "DI 8", "Entfall", "DO 10", "Änderung"
            )
        }
        val staleViews = WeeklyTimetableArtRenderer.buildViews(
            context, staleSnapshot(), 72, options(250, 180), inClass, zone, inClassMillis
        )
        val staleRoot = inflate(staleViews, 250, 180)
        assertBitmapWithinLimits("Week stale", imageBitmap(staleRoot))
        assertDescription(staleRoot.findViewById(R.id.art_image), "Wochenplan Art", "Cache alt", "Gemeinschaftskunde")

        val saturday = LocalDateTime.of(2026, 12, 12, 10, 0)
        val saturdayMillis = saturday.atZone(zone).toInstant().toEpochMilli()
        for ((w, h) in listOf(180 to 120, 250 to 180, 320 to 220)) {
            val nextWeekViews = WeeklyTimetableArtRenderer.buildViews(
                context, snapshot, 73, options(w, h), saturday, zone, saturdayMillis
            )
            val root = inflate(nextWeekViews, w, h)
            val desc = root.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
            assertTrue("$w×$h desc=$desc", desc.startsWith("Wochenplan Art, Nächste Woche"))
            assertTrue(desc.contains("14.–18.12."))
            assertFalse(desc.contains(", heute"))
            assertBitmapWithinLimits("Week next ${w}x$h", imageBitmap(root))
        }

        val empty = snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false)
        for ((w, h) in listOf(110 to 60, 180 to 120)) {
            val views = WeeklyTimetableArtRenderer.buildViews(
                context, empty, 74, options(w, h), inClass, zone, inClassMillis
            )
            val root = inflate(views, w, h)
            assertBitmapWithinLimits("Week empty ${w}x$h", imageBitmap(root))
            assertDescription(root.findViewById(R.id.art_image), "Wochenplan Art", "Kein Plan", "Kurse wählen")
        }

        assertEquals(21300 + 71, WeeklyTimetableArtRenderer.requestCode(71))
        assertEquals(21300 + 71, WeeklyTimetableArtRenderer.requestCode(0x2000 + 71))
        assertTrue(WeeklyTimetableArtRenderer.REQUEST_CODE_BASE > NextBreakArtRenderer.REQUEST_CODE_BASE)
    }

    // ── Limits, API 26, metadata, lifecycle ──────────────────────────────

    @Test
    fun `oversized widgets stay inside bitmap memory and dimension limits`() {
        val snapshot = freshSnapshot()
        val cases: List<Pair<String, (Bundle) -> android.widget.RemoteViews>> = listOf(
            "today" to { o -> TodayTimetableArtRenderer.buildViews(context, snapshot, 81, o, inClass, zone, inClassMillis) },
            "break" to { o -> NextBreakArtRenderer.buildViews(context, snapshot, 82, o, inClass, zone, inClassMillis) },
            "alarm" to { o -> SchoolAlarmArtRenderer.buildViews(context, snapshot, 83, o, inClass, zone, inClassMillis) },
            "week" to { o -> WeeklyTimetableArtRenderer.buildViews(context, snapshot, 84, o, inClass, zone, inClassMillis) }
        )
        for ((label, build) in cases) {
            for ((w, h) in listOf(900 to 700, 1400 to 60, 60 to 900)) {
                val views = build(options(w, h))
                val root = inflate(views, w.coerceAtMost(900), h.coerceAtMost(700))
                // The RemoteViews bitmap is capped independently of the inflated view bounds.
                val bitmap = (root.findViewById<ImageView>(R.id.art_image).drawable as BitmapDrawable).bitmap
                assertBitmapWithinLimits("$label ${w}x$h", bitmap)
                if (w > 1024 || h > 1024) {
                    assertTrue("$label ${w}x$h side too large: ${bitmap.width}x${bitmap.height}",
                        bitmap.width <= ArtBitmapRenderer.MAX_BITMAP_DIMENSION && bitmap.height <= ArtBitmapRenderer.MAX_BITMAP_DIMENSION)
                }
            }
        }
    }

    @Test
    @Config(sdk = [26])
    fun `api 26 renders all four variants and uses base metadata without previews`() {
        val snapshot = freshSnapshot()
        val today = inflate(
            TodayTimetableArtRenderer.buildViews(context, snapshot, 91, options(180, 120), inClass, zone, inClassMillis),
            180, 120
        )
        assertBitmapWithinLimits("Today API 26", imageBitmap(today), requirePainted = false)
        assertClickable(today)

        val breakRoot = inflate(
            NextBreakArtRenderer.buildViews(context, snapshot, 92, options(180, 120), duringBreak, zone, breakMillis),
            180, 120
        )
        assertBitmapWithinLimits("Break API 26", imageBitmap(breakRoot), requirePainted = false)
        assertEquals(View.VISIBLE, breakRoot.findViewById<View>(R.id.art_countdown).visibility)
        assertEquals("%s", breakRoot.findViewById<Chronometer>(R.id.art_countdown).format)

        val alarmRoot = inflate(
            SchoolAlarmArtRenderer.buildViews(context, snapshot, 93, options(180, 120), inClass, zone, inClassMillis),
            180, 120
        )
        assertBitmapWithinLimits("Alarm API 26", imageBitmap(alarmRoot), requirePainted = false)

        val weekRoot = inflate(
            WeeklyTimetableArtRenderer.buildViews(context, snapshot, 94, options(320, 220), inClass, zone, inClassMillis),
            320, 220
        )
        assertBitmapWithinLimits("Week API 26", imageBitmap(weekRoot), requirePainted = false)

        val ns = "http://schemas.android.com/apk/res/android"
        val baseSpecs = listOf(
            Triple(R.xml.widget_today_art_info, 110, "TodayTimetableArtWidgetConfigureActivity"),
            Triple(R.xml.widget_next_break_art_info, 110, "NextBreakArtWidgetConfigureActivity"),
            Triple(R.xml.widget_school_alarm_art_info, 40, "SchoolAlarmArtWidgetConfigureActivity"),
            Triple(R.xml.widget_weekly_art_info, 110, "WeeklyTimetableArtWidgetConfigureActivity")
        )
        for ((resId, minDp, configureClass) in baseSpecs) {
            val parser = parseProvider(resId)
            assertDpAttribute(parser, "minWidth", minDp)
            assertDpAttribute(parser, "minHeight", if (minDp == 40) 40 else 60)
            assertDpAttribute(parser, "minResizeWidth", minDp)
            assertDpAttribute(parser, "minResizeHeight", if (minDp == 40) 40 else 60)
            assertEquals(0, parser.getAttributeResourceValue(ns, "previewLayout", 0))
            assertEquals(0, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
            assertEquals(0, parser.getAttributeIntValue(ns, "targetCellHeight", 0))
            val configure = parser.getAttributeValue(ns, "configure").orEmpty()
            assertTrue("configure=$configure", configure.endsWith(configureClass))
            assertTrue(parser.getAttributeResourceValue(ns, "initialLayout", 0) != 0)
            assertTrue(parser.getAttributeResourceValue(ns, "description", 0) != 0)
        }
    }

    private fun assertDpAttribute(parser: android.content.res.XmlResourceParser, attr: String, expectedDp: Int) {
        val raw = parser.getAttributeValue("http://schemas.android.com/apk/res/android", attr).orEmpty()
        assertTrue("$attr expected ${expectedDp}dp but was '$raw'", raw.startsWith("$expectedDp") && (raw.endsWith("dp") || raw.endsWith("dip")))
    }

    private fun parseProvider(resId: Int): android.content.res.XmlResourceParser {
        val parser = context.resources.getXml(resId)
        var event = parser.eventType
        while (event != XmlPullParser.START_TAG && event != XmlPullParser.END_DOCUMENT) {
            event = parser.next()
        }
        assertEquals("appwidget-provider", parser.name)
        return parser
    }

    @Test
    fun `manifest metadata previews and layouts register four small independent variants`() {
        data class ProviderSpec(
            val receiverClass: Class<*>,
            val xmlRes: Int,
            val previewLayout: Int,
            val previewDrawable: Int,
            val cells: Pair<Int, Int>,
            val minDp: Int,
            val configureClass: String
        )
        val providers = listOf(
            ProviderSpec(
                TodayTimetableArtWidgetProvider::class.java, R.xml.widget_today_art_info,
                R.layout.widget_preview_today_art, R.drawable.widget_today_art_preview, 3 to 2, 110,
                "TodayTimetableArtWidgetConfigureActivity"
            ),
            ProviderSpec(
                NextBreakArtWidgetProvider::class.java, R.xml.widget_next_break_art_info,
                R.layout.widget_preview_break_art, R.drawable.widget_break_art_preview, 3 to 2, 110,
                "NextBreakArtWidgetConfigureActivity"
            ),
            ProviderSpec(
                SchoolAlarmArtWidgetProvider::class.java, R.xml.widget_school_alarm_art_info,
                R.layout.widget_preview_alarm_art, R.drawable.widget_alarm_art_preview, 2 to 2, 40,
                "SchoolAlarmArtWidgetConfigureActivity"
            ),
            ProviderSpec(
                WeeklyTimetableArtWidgetProvider::class.java, R.xml.widget_weekly_art_info,
                R.layout.widget_preview_week_art, R.drawable.widget_week_art_preview, 4 to 3, 110,
                "WeeklyTimetableArtWidgetConfigureActivity"
            )
        )
        val receivers = context.packageManager.queryBroadcastReceivers(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(context.packageName),
            PackageManager.MATCH_ALL
        ).mapNotNull { it.activityInfo?.name }.toSet()

        val expectedLabels = listOf(
            "SurfSkin – Heutiger Stundenplan Art",
            "SurfSkin – Nächste Pause Art",
            "SurfSkin – Schulwecker Art",
            "SurfSkin – Wochenplan Art"
        )
        val expectedPreviewSizes = listOf(480 to 320, 480 to 320, 320 to 320, 640 to 480)
        val ns = "http://schemas.android.com/apk/res/android"

        providers.forEachIndexed { index, spec ->
            val receiverClass = spec.receiverClass
            val xmlRes = spec.xmlRes
            val previewLayout = spec.previewLayout
            val previewDrawable = spec.previewDrawable
            val cells = spec.cells
            assertTrue("${receiverClass.simpleName} not in manifest", receivers.contains(receiverClass.name))
            val info = context.packageManager.getReceiverInfo(
                ComponentName(context, receiverClass), PackageManager.GET_META_DATA
            )
            assertFalse("${receiverClass.simpleName} must not be exported", info.exported)
            assertTrue((info.metaData?.getInt("android.appwidget.provider", 0) ?: 0) != 0)
            assertEquals(expectedLabels[index], info.loadLabel(context.packageManager).toString())

            // Picker preview layout + static PNG exist and decode to their expected size.
            val preview = inflate(android.widget.RemoteViews(context.packageName, previewLayout), cells.first * 110, cells.second * 60)
            assertTrue("${receiverClass.simpleName} preview layout empty", preview.childCount > 0)
            val previewImage = preview.getChildAt(0) as ImageView
            assertNotNull(previewImage.drawable)
            val decoded = BitmapFactory.decodeResource(context.resources, previewDrawable)
            assertNotNull("preview PNG missing", decoded)
            assertEquals(expectedPreviewSizes[index].first, decoded.width)
            assertEquals(expectedPreviewSizes[index].second, decoded.height)
            decoded.recycle()

            // Provider XML resolves to the v31 variant on API 34.
            val parser = parseProvider(xmlRes)
            assertDpAttribute(parser, "minWidth", spec.minDp)
            assertDpAttribute(parser, "minHeight", if (spec.minDp == 40) 40 else 60)
            assertDpAttribute(parser, "minResizeWidth", spec.minDp)
            assertDpAttribute(parser, "minResizeHeight", if (spec.minDp == 40) 40 else 60)
            val resizeRaw = parser.getAttributeValue(ns, "resizeMode")
            assertTrue("resizeMode=$resizeRaw", resizeRaw == "horizontal|vertical" || resizeRaw == "0x3" || parser.getAttributeIntValue(ns, "resizeMode", 0) == 3)
            assertEquals(1_800_000, parser.getAttributeIntValue(ns, "updatePeriodMillis", 0))
            val configure = parser.getAttributeValue(ns, "configure").orEmpty()
            assertTrue("configure=$configure", configure.endsWith(spec.configureClass))
            val features = parser.getAttributeValue(ns, "widgetFeatures").orEmpty()
            assertTrue("widgetFeatures=$features", features.contains("reconfigurable") || parser.getAttributeIntValue(ns, "widgetFeatures", 0) != 0)
            assertTrue(parser.getAttributeResourceValue(ns, "description", 0) != 0)
            assertTrue(parser.getAttributeResourceValue(ns, "initialLayout", 0) != 0)
            val previewAttr = parser.getAttributeResourceValue(ns, "previewLayout", 0)
            assertEquals(previewLayout, previewAttr)
            assertEquals(cells.first, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
            assertEquals(cells.second, parser.getAttributeIntValue(ns, "targetCellHeight", 0))
        }

        // Each variant registers its own configure activity for APPWIDGET_CONFIGURE.
        val configureActivities = context.packageManager.queryIntentActivities(
            Intent("android.appwidget.action.APPWIDGET_CONFIGURE").setPackage(context.packageName),
            PackageManager.MATCH_ALL
        ).mapNotNull { it.activityInfo?.name }.toSet()
        val expectedConfigure = listOf(
            NextLessonArtWidgetConfigureActivity::class.java,
            TodayTimetableArtWidgetConfigureActivity::class.java,
            NextBreakArtWidgetConfigureActivity::class.java,
            SchoolAlarmArtWidgetConfigureActivity::class.java,
            WeeklyTimetableArtWidgetConfigureActivity::class.java
        )
        for (clazz in expectedConfigure) {
            assertTrue("${clazz.simpleName} not registered for APPWIDGET_CONFIGURE", configureActivities.contains(clazz.name))
            val info = context.packageManager.getActivityInfo(ComponentName(context, clazz), 0)
            assertTrue("${clazz.simpleName} must be exported", info.exported)
        }

        // Strings exist for picker labels and descriptions.
        assertTrue(context.getString(R.string.widget_today_art_description).contains("2×1"))
        assertTrue(context.getString(R.string.widget_next_break_art_description).contains("2×1"))
        assertTrue(context.getString(R.string.widget_school_alarm_art_description).contains("2×1"))
        assertTrue(context.getString(R.string.widget_weekly_art_description).contains("2×1"))
    }

    @Test
    fun `providers update independently through the hub and handle resize and enable callbacks`() {
        ShadowAppWidgetManager.reset()
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = Shadows.shadowOf(manager)
        val providers = listOf(
            TodayTimetableArtWidgetProvider() to Triple(
                TodayTimetableArtWidgetProvider::class.java, R.layout.widget_preview_today_art, R.layout.widget_preview_today_art
            ),
            NextBreakArtWidgetProvider() to Triple(
                NextBreakArtWidgetProvider::class.java, R.layout.widget_preview_break_art, R.layout.widget_preview_break_art
            ),
            SchoolAlarmArtWidgetProvider() to Triple(
                SchoolAlarmArtWidgetProvider::class.java, R.layout.widget_preview_alarm_art, R.layout.widget_preview_alarm_art
            ),
            WeeklyTimetableArtWidgetProvider() to Triple(
                WeeklyTimetableArtWidgetProvider::class.java, R.layout.widget_preview_week_art, R.layout.widget_preview_week_art
            )
        )
        val ids = providers.map { (_, spec) -> shadowManager.createWidget(spec.first, spec.second) }
        assertEquals(4, ids.toSet().size)
        providers.forEachIndexed { index, (provider, _) ->
            provider.onUpdate(context, manager, intArrayOf(ids[index]))
            assertNotNull("onUpdate did not render ${provider.javaClass.simpleName}", shadowManager.getViewFor(ids[index]))
        }

        WidgetUpdateManager.refreshAll(context)
        ids.forEach { id -> assertNotNull("refreshAll lost widget $id", shadowManager.getViewFor(id)) }

        providers.forEachIndexed { index, (provider, _) ->
            provider.onAppWidgetOptionsChanged(context, manager, ids[index], options(110, 120))
            assertNotNull("resize lost widget ${provider.javaClass.simpleName}", shadowManager.getViewFor(ids[index]))
            provider.onEnabled(context)
            provider.onDisabled(context)
        }
        WidgetUpdateManager.refreshAll(context)
        ids.forEach { id -> assertNotNull("hub refresh after callbacks lost widget $id", shadowManager.getViewFor(id)) }
    }

    // ── Rework checks: alarm 1x1, photos, week blocks, poster typography ──

    private fun alarmInfo(
        snapshot: WidgetSnapshot,
        enabled: Boolean,
        exactAllowed: Boolean,
        armed: Boolean,
        now: LocalDateTime = inClass,
        holidays: List<HolidayPeriod> = snapshot.holidays
    ): WidgetScheduleEngine.AlarmWidgetInfo = WidgetScheduleEngine.alarmInfo(
        lessons = snapshot.lessons,
        now = now,
        alarmEnabled = enabled,
        leadMinutes = 30,
        exactAlarmAllowed = exactAllowed,
        alarmArmedInSystem = armed,
        fullScreenAllowed = true,
        zoneId = zone,
        wednesdayAbConfig = snapshot.wednesdayAbConfig,
        holidays = holidays,
        hasCourses = snapshot.hasCourses,
        hasCache = snapshot.hasCache
    )

    private fun colourSaturation(color: Int): Float {
        val max = maxOf(Color.red(color), Color.green(color), Color.blue(color))
        val min = minOf(Color.red(color), Color.green(color), Color.blue(color))
        return if (max == 0) 0f else (max - min).toFloat() / max.toFloat()
    }

    private fun saturatedFraction(bitmap: Bitmap): Float {
        var total = 0
        var coloured = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val c = bitmap.getPixel(x, y)
                if (Color.alpha(c) > 0) {
                    total++
                    if (colourSaturation(c) > 0.20f) coloured++
                }
                x += 2
            }
            y += 2
        }
        return if (total == 0) 0f else coloured.toFloat() / total.toFloat()
    }

    @Test
    fun `alarm 1x1 and 2x1 use the style font, grey off and problem, and warn without colouring`() {
        val snapshot = freshSnapshot()
        fun model(
            enabled: Boolean = true,
            exactAllowed: Boolean = true,
            armed: Boolean = true,
            style: ArtStyle = ArtStyle.COVER
        ) = AlarmArtModelFactory.build(
            alarmInfo(snapshot, enabled, exactAllowed, armed), snapshot, inClassMillis,
            style = style, now = inClass, zoneId = zone, leadMinutes = 30,
            alarmEnabled = enabled, exactAlarmAllowed = exactAllowed, alarmArmedInSystem = armed
        )
        val on = model()
        val off = model(enabled = false, armed = false)
        val problem = model(exactAllowed = false, armed = false)
        assertEquals(AlarmArtState.ON, on.state)
        assertEquals(AlarmArtState.OFF, off.state)
        assertEquals(AlarmArtState.PROBLEM, problem.state)
        assertEquals("Schulwecker an", AlarmArtModelFactory.iconDescription(on))
        assertEquals("Schulwecker aus", AlarmArtModelFactory.iconDescription(off))
        assertEquals("Schulwecker Problem", AlarmArtModelFactory.iconDescription(problem))
        // Disabled shows the possible wake time, not a dash.
        assertEquals("07:25", off.wakeTime)
        assertEquals("Morgen", off.wakeCaption)
        assertEquals("07:25", problem.wakeTime)
        assertEquals("Berechtigung fehlt", problem.warningLabel)
        assertEquals("07:25", on.wakeTime)
        assertEquals("Morgen", on.wakeCaption)

        // Explicitly no plan while enabled: grey with "--:--".
        val emptySnap = snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false)
        val noLessonInfo = WidgetScheduleEngine.alarmInfo(
            emptySnap.lessons, inClass, alarmEnabled = true, leadMinutes = 30,
            exactAlarmAllowed = true, alarmArmedInSystem = true, fullScreenAllowed = true,
            zoneId = zone, wednesdayAbConfig = emptySnap.wednesdayAbConfig, holidays = emptySnap.holidays,
            hasCourses = false, hasCache = false
        )
        val noLesson = AlarmArtModelFactory.build(
            noLessonInfo, emptySnap, inClassMillis, style = ArtStyle.COVER, now = inClass, zoneId = zone, leadMinutes = 30,
            alarmEnabled = true, exactAlarmAllowed = true, alarmArmedInSystem = true
        )
        assertEquals(AlarmArtState.OFF, noLesson.state)
        assertEquals("KEIN UNTERRICHT", noLesson.status)
        assertEquals(AlarmArtStyle.NO_TIME, noLesson.wakeTime)
        assertEquals("Kein Termin berechenbar", noLesson.footerMain)

        val density = context.resources.displayMetrics.density
        fun renderIcon(m: AlarmArtModel): Bitmap = ArtBitmapSurface.render(72f, 72f, density) { c, w, h ->
            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(c, m)
        }
        fun renderStrip(m: AlarmArtModel): Bitmap = ArtBitmapSurface.render(160f, 70f, density) { c, w, h ->
            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(c, m)
        }

        // Every style follows the colour logic in 1x1 and 2x1; Poster has the strongest colour field.
        for (style in ArtStyle.entries) {
            val onM = model(style = style)
            val offM = model(enabled = false, armed = false, style = style)
            val probM = model(exactAllowed = false, armed = false, style = style)
            val noneM = noLesson.copy(style = style)
            for ((name, m) in listOf("on" to onM, "off" to offM, "problem" to probM, "none" to noneM)) {
                val icon = renderIcon(m)
                val strip = renderStrip(m)
                assertBitmapWithinLimits("Alarm $style 1x1 $name", icon)
                assertBitmapWithinLimits("Alarm $style 2x1 $name", strip)
                val iconSat = saturatedFraction(icon)
                val stripSat = saturatedFraction(strip)
                when (name) {
                    "on" -> {
                        val floor = if (style == ArtStyle.EDITORIAL) 0.02f else 0.05f
                        assertTrue("$style 1x1 on must be coloured, sat=$iconSat", iconSat > floor)
                        assertTrue("$style 2x1 on must be coloured, sat=$stripSat", stripSat > floor)
                    }
                    "off", "none" -> {
                        assertTrue("$style 1x1 $name must be grey, sat=$iconSat", iconSat < 0.002f)
                        assertTrue("$style 2x1 $name must be grey, sat=$stripSat", stripSat < 0.002f)
                    }
                    "problem" -> {
                        assertTrue("$style 1x1 problem sat=$iconSat", iconSat in 0.0004f..0.06f)
                        assertTrue("$style 2x1 problem sat=$stripSat", stripSat in 0.0004f..0.06f)
                    }
                }
            }
        }

        // Minimum 1x1 footprint (40x40 dp): readable warning triangle and clean grey states everywhere.
        fun renderMinIcon(m: AlarmArtModel): Bitmap = ArtBitmapSurface.render(40f, 40f, density) { c, w, h ->
            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(c, m)
        }
        for (style in ArtStyle.entries) {
            val onM = model(style = style)
            val offM = model(enabled = false, armed = false, style = style)
            val probM = model(exactAllowed = false, armed = false, style = style)
            val noneM = noLesson.copy(style = style)
            for ((name, m) in listOf("on" to onM, "off" to offM, "problem" to probM, "none" to noneM)) {
                val icon = renderMinIcon(m)
                assertBitmapWithinLimits("Alarm $style 40x40 $name", icon)
                val sat = saturatedFraction(icon)
                when (name) {
                    "on" -> assertTrue("$style 40x40 on must be coloured, sat=$sat", sat > 0.02f)
                    "off", "none" -> assertTrue("$style 40x40 $name must be grey, sat=$sat", sat < 0.002f)
                    "problem" -> assertTrue("$style 40x40 problem sat=$sat", sat in 0.0004f..0.06f)
                }
            }
        }

        // The new style fonts also run in 1x1: every style renders visibly differently there.
        val icons = ArtStyle.entries.associateWith { renderIcon(model(style = it)) }
        for (a in ArtStyle.entries) {
            for (b in ArtStyle.entries) {
                if (a != b) assertFalse("$a and $b 1x1 look identical", icons.getValue(a).sameAs(icons.getValue(b)))
            }
        }
        val strips = ArtStyle.entries.associateWith { renderStrip(model(style = it)) }
        for (a in ArtStyle.entries) {
            for (b in ArtStyle.entries) {
                if (a != b) assertFalse("$a and $b 2x1 look identical", strips.getValue(a).sameAs(strips.getValue(b)))
            }
        }

        // Widget renderer reports the state in the 1x1 contentDescription (no text, no time).
        prefs.alarmEnabled = false
        val offRoot = inflate(
            SchoolAlarmArtRenderer.buildViews(context, snapshot, 102, options(72, 72), inClass, zone, inClassMillis), 72, 72
        )
        assertBitmapWithinLimits("Alarm 1x1 off render", imageBitmap(offRoot))
        val offImage = offRoot.findViewById<ImageView>(R.id.art_image)
        assertEquals("Schulwecker aus", offImage.contentDescription.toString())
    }

    @Test
    fun `alarm styles differ by layout, poster ignores photos and off photos turn grey`() {
        val snapshot = freshSnapshot()
        prefs.alarmEnabled = true
        prefs.alarmLeadMinutes = 30
        val photoFile = File(context.cacheDir, "alarm_style_photo_test.png")
        val source = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        val sc = Canvas(source)
        sc.drawColor(Color.rgb(40, 120, 220))
        sc.drawCircle(180f, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 190, 60) })
        FileOutputStream(photoFile).use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
        source.recycle()
        val path = photoFile.absolutePath
        try {
            val plain = mapOf(
                ArtStyle.COVER to ArtWidgetConfig(style = ArtStyle.COVER),
                ArtStyle.POSTER to ArtWidgetConfig(style = ArtStyle.POSTER),
                ArtStyle.EDITORIAL to ArtWidgetConfig(style = ArtStyle.EDITORIAL)
            )
            val withPhoto = plain.mapValues { (style, cfg) -> cfg.copy(imagePath = path) }
            // 1x1, 2x1, compact and both large shapes: photo truthfulness must hold in every footprint.
            val footprints = listOf(72 to 72, 160 to 70, 130 to 120, 250 to 180, 320 to 180)
            for (style in ArtStyle.entries) {
                for ((w, h) in footprints) {
                    val plainRoot = inflate(
                        SchoolAlarmArtRenderer.buildViews(context, snapshot, 121, options(w, h), inClass, zone, inClassMillis, plain.getValue(style)),
                        w, h
                    )
                    val photoRoot = inflate(
                        SchoolAlarmArtRenderer.buildViews(context, snapshot, 121, options(w, h), inClass, zone, inClassMillis, withPhoto.getValue(style)),
                        w, h
                    )
                    val plainBitmap = imageBitmap(plainRoot)
                    val photoBitmap = imageBitmap(photoRoot)
                    assertBitmapWithinLimits("Alarm $style ${w}x$h plain", plainBitmap)
                    assertBitmapWithinLimits("Alarm $style ${w}x$h photo", photoBitmap)
                    val plainDesc = plainRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
                    val photoDesc = photoRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
                    if (w < 100) {
                        // 1x1 description is state-only, never a photo claim.
                        assertFalse("$style 1x1 plain desc should not claim a photo: $plainDesc", plainDesc.contains("mit eigenem Foto"))
                        assertFalse("$style 1x1 photo desc should not claim a photo: $photoDesc", photoDesc.contains("mit eigenem Foto"))
                    } else {
                        assertTrue("$style ${w}x$h description misses style: $plainDesc", plainDesc.contains("Stil "))
                        assertFalse("$style ${w}x$h plain claims a photo", plainDesc.contains("mit eigenem Foto"))
                        if (style == ArtStyle.POSTER) {
                            assertFalse("Poster ${w}x$h must not claim a photo: $photoDesc", photoDesc.contains("mit eigenem Foto"))
                        } else {
                            assertTrue("$style ${w}x$h photo description missing marker: $photoDesc", photoDesc.contains("mit eigenem Foto"))
                        }
                    }
                    if (style == ArtStyle.POSTER) {
                        assertTrue("Poster ${w}x$h must ignore the photo", plainBitmap.sameAs(photoBitmap))
                    } else {
                        assertFalse("$style ${w}x$h photo did not change the bitmap", plainBitmap.sameAs(photoBitmap))
                    }
                }
            }

            // Large plain styles are clearly distinct designs, not only colour swaps.
            val big = ArtStyle.entries.associateWith { style ->
                imageBitmap(
                    inflate(
                        SchoolAlarmArtRenderer.buildViews(context, snapshot, 122, options(320, 200), inClass, zone, inClassMillis, plain.getValue(style)),
                        320, 200
                    )
                )
            }
            for (a in ArtStyle.entries) {
                for (b in ArtStyle.entries) {
                    if (a != b) assertFalse("$a and $b large look identical", big.getValue(a).sameAs(big.getValue(b)))
                }
            }

            // Off / problem photos are grayscale for Cover and Editorial, even in 1x1.
            prefs.alarmEnabled = false
            val photoBitmap = BitmapFactory.decodeFile(path)
            assertNotNull(photoBitmap)
            val density = context.resources.displayMetrics.density
            for (style in listOf(ArtStyle.COVER, ArtStyle.EDITORIAL)) {
                val offM = AlarmArtModelFactory.build(
                    alarmInfo(snapshot, enabled = false, exactAllowed = true, armed = false), snapshot, inClassMillis,
                    style = style, now = inClass, zoneId = zone, leadMinutes = 30,
                    alarmEnabled = false, exactAlarmAllowed = true, alarmArmedInSystem = false
                )
                val offBmp = ArtBitmapSurface.render(72f, 72f, density) { c, w, h ->
                    SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(c, offM, photoBitmap)
                }
                assertTrue("$style off photo must be grey", saturatedFraction(offBmp) < 0.002f)
            }
            photoBitmap.recycle()

            // Poster painter itself ignores a passed photo as well, at every size.
            val posterOn = AlarmArtModelFactory.build(
                alarmInfo(snapshot, true, true, true), snapshot, inClassMillis,
                style = ArtStyle.POSTER, now = inClass, zoneId = zone, leadMinutes = 30,
                alarmEnabled = true, exactAlarmAllowed = true, alarmArmedInSystem = true
            )
            val decoded = BitmapFactory.decodeFile(path)
            assertNotNull(decoded)
            for ((w, h, tier) in listOf(Triple(72f, 72f, ArtCanvasTier.MICRO), Triple(160f, 70f, ArtCanvasTier.MICRO), Triple(250f, 180f, ArtCanvasTier.LARGE))) {
                val a = ArtBitmapSurface.render(w, h, density) { c, cw, ch -> SchoolAlarmArtPainter(context, cw, ch, tier).paint(c, posterOn, null) }
                val b = ArtBitmapSurface.render(w, h, density) { c, cw, ch -> SchoolAlarmArtPainter(context, cw, ch, tier).paint(c, posterOn, decoded) }
                assertTrue("Poster ${w}x$h changed with a photo", a.sameAs(b))
            }
            decoded.recycle()

            // Store keeps the photo when the style changes per instance.
            val palette = ArtImagePalette(0xFF203060.toInt(), 0xFF101020.toInt(), 0xFF404080.toInt())
            ArtConfigStore.save(context, 12345, plain.getValue(ArtStyle.COVER).copy(imagePath = path, palette = palette))
            val stored = ArtConfigStore.load(context, 12345)
            ArtConfigStore.save(context, 12345, stored.copy(style = ArtStyle.POSTER))
            val switched = ArtConfigStore.load(context, 12345)
            assertEquals(ArtStyle.POSTER, switched.style)
            assertEquals(path, switched.imagePath)
            ArtConfigStore.remove(context, 12345)
        } finally {
            photoFile.delete()
        }
    }

    @Test
    fun `alarm configure offers three styles and no longer mentions Nachtuhr`() {
        assertEquals(3, SCHOOL_ALARM_STYLE_OPTIONS.size)
        assertEquals(listOf(ArtStyle.COVER, ArtStyle.POSTER, ArtStyle.EDITORIAL), SCHOOL_ALARM_STYLE_OPTIONS.map { it.style })
        for (option in SCHOOL_ALARM_STYLE_OPTIONS) {
            assertTrue(context.getString(option.labelRes).isNotBlank())
            assertTrue(context.getString(option.descriptionRes).isNotBlank())
            assertNotNull(context.getDrawable(option.previewRes))
        }
        val subtitle = context.getString(R.string.widget_school_alarm_art_config_subtitle)
        assertFalse(subtitle.contains("Nachtuhr"))
        val description = context.getString(R.string.widget_school_alarm_art_description)
        assertFalse(description.contains("Nachtuhr"))
        assertTrue(description.contains("Cover"))
        assertTrue(description.contains("Poster"))
        assertTrue(description.contains("Editorial"))
    }

    @Test
    fun `all four art widgets accept an optional photo and keep their design without one`() {
        val snapshot = freshSnapshot()
        val photoFile = File(context.cacheDir, "art_widget_photo_test.png")
        val source = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        val sourceCanvas = Canvas(source)
        sourceCanvas.drawColor(Color.rgb(40, 120, 220))
        sourceCanvas.drawCircle(180f, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 190, 60) })
        FileOutputStream(photoFile).use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
        source.recycle()
        val cfg = ArtWidgetConfig(imagePath = photoFile.absolutePath, palette = null)

        val builders: List<Triple<String, (Bundle, ArtWidgetConfig) -> android.widget.RemoteViews, Pair<Int, Int>>> = listOf(
            Triple("today", { o, cf -> TodayTimetableArtRenderer.buildViews(context, snapshot, 111, o, inClass, zone, inClassMillis, cf) }, 250 to 140),
            Triple("break", { o, cf -> NextBreakArtRenderer.buildViews(context, snapshot, 112, o, duringBreak, zone, breakMillis, cf) }, 250 to 140),
            Triple("alarm", { o, cf -> SchoolAlarmArtRenderer.buildViews(context, snapshot, 113, o, inClass, zone, inClassMillis, cf) }, 180 to 120),
            Triple("week", { o, cf -> WeeklyTimetableArtRenderer.buildViews(context, snapshot, 114, o, inClass, zone, inClassMillis, cf) }, 320 to 220)
        )
        for ((name, build, size) in builders) {
            val plainRoot = inflate(build(options(size.first, size.second), ArtWidgetConfig()), size.first, size.second)
            val photoRoot = inflate(build(options(size.first, size.second), cfg), size.first, size.second)
            val plain = imageBitmap(plainRoot)
            val withPhoto = imageBitmap(photoRoot)
            assertBitmapWithinLimits("$name plain", plain)
            assertBitmapWithinLimits("$name photo", withPhoto)
            val photoDesc = photoRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
            assertTrue("$name photo description missing marker: $photoDesc", photoDesc.contains("mit eigenem Foto"))
            val plainDesc = plainRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
            assertFalse("$name plain must not claim a photo: $plainDesc", plainDesc.contains("mit eigenem Foto"))
            assertFalse("$name photo did not change the bitmap", plain.sameAs(withPhoto))
        }

        // Alarm 1x1 with photo: on = coloured, off = completely grey including the photo.
        val onModel = AlarmArtModelFactory.build(alarmInfo(snapshot, true, true, true), snapshot, inClassMillis)
        val offModel = AlarmArtModelFactory.build(alarmInfo(snapshot, false, true, false), snapshot, inClassMillis)
        val photoBitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
        assertNotNull("test photo missing", photoBitmap)
        val density = context.resources.displayMetrics.density
        fun iconWithPhoto(model: AlarmArtModel): Bitmap = ArtBitmapSurface.render(72f, 72f, density) { c, w, h ->
            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(c, model, photoBitmap)
        }
        val onPhoto = iconWithPhoto(onModel)
        val offPhoto = iconWithPhoto(offModel)
        val onSat = saturatedFraction(onPhoto)
        val offSat = saturatedFraction(offPhoto)
        assertTrue("an with photo must stay coloured, sat=$onSat", onSat > 0.05f)
        assertTrue("aus with photo must be grey, sat=$offSat", offSat < 0.002f)
        val offPhotoRoot = inflate(
            SchoolAlarmArtRenderer.buildViews(context, snapshot, 116, options(72, 72), inClass, zone, inClassMillis, cfg), 72, 72
        )
        assertEquals("Schulwecker aus", offPhotoRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString())
        photoBitmap.recycle()
        photoFile.delete()
    }

    @Test
    fun `week model fills lesson blocks and 2x1 shows only today`() {
        val snapshot = freshSnapshot()
        val monday = inClass.toLocalDate()
        val data = WidgetScheduleEngine.weeklyTimetable(
            snapshot.lessons, monday, snapshot.wednesdayAbConfig, snapshot.holidays, snapshot.hasCourses, snapshot.hasCache
        )
        val model = WeekArtModelFactory.build(data, snapshot, monday, inClassMillis)
        val mon = model.days.first { it.isToday }
        assertEquals("11:20", mon.endTimeText)
        assertEquals(5, mon.lessons.size)
        assertEquals("Deutsch", mon.lessons.last().subject)
        assertTrue(mon.lessons.last().isCancelled)
        assertFalse(mon.lessons.first().isCancelled)
        assertEquals("1 Entfall", mon.changeSummary)
        val thursday = model.days.first { it.dayShort == "DO" }
        assertTrue(thursday.lessons.any { it.hasChange })
        assertEquals("1 Änderung", thursday.changeSummary)
        val micro = WeekArtModelFactory.microContent(model)
        assertEquals("MO 7", micro.kicker)
        assertEquals("07:55–11:20", micro.hero)
        assertEquals("1 Entfall", micro.label)

        val saturday = LocalDateTime.of(2026, 12, 12, 10, 0)
        val satMillis = saturday.atZone(zone).toInstant().toEpochMilli()
        val nextData = WidgetScheduleEngine.weeklyTimetable(
            snapshot.lessons, saturday.toLocalDate(), snapshot.wednesdayAbConfig, snapshot.holidays,
            snapshot.hasCourses, snapshot.hasCache
        )
        val nextModel = WeekArtModelFactory.build(nextData, snapshot, saturday.toLocalDate(), satMillis)
        assertTrue(nextModel.days.none { it.isToday })
        val nextMicro = WeekArtModelFactory.microContent(nextModel)
        assertEquals("14.–18.12.", nextMicro.hero)
        assertNull(nextMicro.label)

        for ((w, h) in listOf(110 to 60, 160 to 70, 320 to 220)) {
            val root = inflate(
                WeeklyTimetableArtRenderer.buildViews(context, snapshot, 121, options(w, h), inClass, zone, inClassMillis), w, h
            )
            assertBitmapWithinLimits("Week rework ${w}x$h", imageBitmap(root))
        }
    }

    @Test
    fun `next lesson splits Gemeinschaftskunde as one unit and poster still renders`() {
        assertEquals(listOf("GEMEINSCHAFTS-", "KUNDE"), ArtTypography.posterLines("Gemeinschaftskunde"))
        assertEquals(listOf("Gemeinschafts-", "kunde"), ArtTypography.hyphenSplit("Gemeinschaftskunde"))
        assertEquals(listOf("Gemeinschafts-", "kunde"), ArtTypography.editorialLines("Gemeinschaftskunde"))
        val txt = ArtText(context)
        val paint = txt.paint(20f, txt.sgBold, Color.BLACK)
        val lines = txt.fitOrWrap(paint, "Gemeinschaftskunde", 60f, 20f, 8f, tracking = -0.1f)
        assertEquals(listOf("Gemeinschafts-", "kunde"), lines)

        val snapshot = freshSnapshot()
        val posterNow = LocalDateTime.of(2026, 12, 7, 10, 45)
        val posterMillis = posterNow.atZone(zone).toInstant().toEpochMilli()
        val info = WidgetScheduleEngine.nextLesson(
            snapshot.lessons, posterNow, zone, snapshot.wednesdayAbConfig, snapshot.holidays,
            snapshot.hasCourses, snapshot.hasCache
        )
        val model = ArtModelFactory.build(info, snapshot, ArtWidgetConfig(style = ArtStyle.POSTER), ArtStyle.POSTER, posterMillis)
        assertEquals("Gemeinschaftskunde", model.subject)
        for ((w, h, compact) in listOf(Triple(250f, 140f, true), Triple(320f, 220f, false))) {
            val bitmap = ArtBitmapRenderer.render(context, model, w, h, context.resources.displayMetrics.density, compact)
            assertBitmapWithinLimits("NextLesson poster ${w}x$h", bitmap)
        }
    }

    @Test
    fun `deleting an art widget removes its photo config`() {
        val provider = TodayTimetableArtWidgetProvider()
        val file = File(ArtConfigStore.imageDir(context), "art_1001.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        ArtConfigStore.save(context, 1001, ArtWidgetConfig(style = ArtStyle.EDITORIAL, imagePath = file.absolutePath, palette = ArtImagePalette(1, 2, 3)))
        ArtConfigStore.save(context, 1002, ArtWidgetConfig(style = ArtStyle.COVER, imagePath = file.absolutePath, palette = ArtImagePalette(1, 2, 3)))
        provider.onDeleted(context, intArrayOf(1001, 1002))
        assertFalse("photo file not deleted", file.exists())
        assertEquals(ArtStyle.COVER, ArtConfigStore.load(context, 1001).style)
        assertNull(ArtConfigStore.load(context, 1001).imagePath)
        assertNull(ArtConfigStore.load(context, 1002).imagePath)
    }

    // ── Shared typography helpers ────────────────────────────────────────

    @Test
    fun `separator wrapping keeps dots off line edges and preserves complete words`() {
        val txt = ArtText(context)
        val paint = txt.paint(8f, txt.inter, Color.BLACK)
        val samples = listOf(
            "Danach: Gemeinschaftskunde · 10:35",
            "1. Stunde morgen · 07:55 · Mathematik · 2.10",
            "3 Std. · 1 Entfall · 1 Änderung",
            "Nächste Pause am Mo um 08:40"
        )
        for (sample in samples) {
            for (width in listOf(34f, 46f, 64f, 90f, 140f)) {
                for (maxLines in 1..3) {
                    val lines = txt.segmentLines(paint, sample, width, maxLines, 8f, 5.4f, tracking = 0.05f)
                    assertTrue("no lines for '$sample' @ $width", lines.isNotEmpty())
                    for (line in lines) {
                        val trimmed = line.trim()
                        assertFalse("dangling dot at start: '$line'", trimmed.startsWith("·"))
                        assertFalse("dangling dot at end: '$line'", trimmed.endsWith("·"))
                        assertTrue(
                            "line overflowing '$line' (${txt.width(paint, line, 0.05f)} > $width)",
                            txt.width(paint, line, 0.05f) <= width + 0.8f
                        )
                    }
                    // Reassembling the lines (dropping hyphen/newline/space) preserves every letter.
                    val reassembled = lines.joinToString("").replace("-", "").filter { it.isLetterOrDigit() || it == ':' }
                    val expected = sample.replace(Regex("[^\\p{L}\\p{N}:]"), "")
                    assertEquals("lost text for '$sample' @ $width lines=$lines", expected, reassembled)
                }
            }
        }
    }

    @Test
    fun `long subject hyphenation is complete and avoids raw consonant heaps`() {
        val txt = ArtText(context)
        val paint = txt.paint(9f, txt.sgBold, Color.BLACK)
        fun check(width: Float, p: Paint, lines: List<String>) {
            assertTrue(lines.isNotEmpty())
            val size = p.textSize
            val probe = txt.paint(size, txt.sgBold, Color.BLACK)
            val letters = lines.joinToString("").replace("-", "").filter { it.isLetter() }
            assertEquals("letters lost at width $width: $lines", "Gemeinschaftskunde", letters)
            for (rest in lines.drop(1)) {
                assertFalse("bad split at width $width: $lines", rest.startsWith("aftskunde") || rest.startsWith("tskunde"))
            }
            for (line in lines) {
                assertTrue("line too wide at $width (size $size): '$line' ${txt.width(probe, line, -0.05f)}", txt.width(probe, line, -0.05f) <= width + 0.9f)
            }
        }
        for (width in listOf(32f, 42f, 56f, 80f)) {
            paint.textSize = 9f
            val linesTwo = txt.paragraphLines(paint, "Gemeinschaftskunde", width, 2, 8.2f, 6.2f, tracking = -0.05f)
            check(width, paint, linesTwo)
            paint.textSize = 9f
            val linesBlock = txt.fitParagraphBlock(paint, "Gemeinschaftskunde", width, 64f, 3, 11.6f, 6.2f, tracking = -0.05f)
            check(width, paint, linesBlock)
        }
        paint.textSize = 9f
        assertEquals("Gemein-", txt.paragraphLines(paint, "Gemeinschaftskunde", 56f, 2, 8.2f, 6.2f, tracking = -0.05f).first())
        paint.textSize = 9f
        val mathLines = txt.paragraphLines(paint, "Mathematik", 32f, 2, 11.6f, 7.0f, tracking = -0.05f)
        val mathProbe = txt.paint(paint.textSize, txt.sgBold, Color.BLACK)
        assertEquals("Mathematik", mathLines.joinToString("").replace("-", ""))
        for (line in mathLines) {
            assertTrue("math line too wide: '$line'", txt.width(mathProbe, line, -0.05f) <= 32f + 0.9f)
        }
    }
}
