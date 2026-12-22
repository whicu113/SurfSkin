package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
    fun `today micro header fits beside badge and leaves room for content`() {
        val snapshot = freshSnapshot()
        fun modelAt(now: LocalDateTime, snap: WidgetSnapshot, nowMillis: Long = now.atZone(zone).toInstant().toEpochMilli()): TodayArtModel {
            val data = WidgetScheduleEngine.todayTimetable(
                snap.lessons, now, snap.wednesdayAbConfig, snap.holidays, snap.hasCourses, snap.hasCache
            )
            return TodayArtModelFactory.build(data, snap, now, nowMillis)
        }
        val emptySnap = snapshot.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false)
        val stale = staleSnapshot()
        val states = listOf(
            "school" to modelAt(inClass, snapshot, inClassMillis),
            "free day" to modelAt(LocalDateTime.of(2026, 12, 12, 9, 0), snapshot),
            "after school" to modelAt(LocalDateTime.of(2026, 12, 7, 15, 0), snapshot),
            "no plan" to modelAt(inClass, emptySnap, inClassMillis),
            "stale" to modelAt(inClass, stale, inClassMillis)
        )
        assertNotNull("stale state missing", states.last().second.staleLabel)
        for ((name, model) in states) {
            for (width in listOf(110f, 180f)) {
                val painter = TodayTimetableArtPainter(context, width, 60f, ArtCanvasTier.MICRO)
                val layout = painter.microHeaderLayout(model)
                assertTrue("$name@$width header blank", layout.headerText.isNotBlank())
                assertTrue(
                    "$name@$width header '${layout.headerText}' at ${layout.headerSize}dp is ${layout.headerWidth} wide, max ${layout.headerMaxWidth}",
                    layout.headerWidth <= layout.headerMaxWidth + 0.5f
                )
                assertTrue(
                    "$name@$width header runs under badge: ${layout.headerX + layout.headerWidth} > ${layout.badgeLeft - 3.5f}",
                    layout.headerX + layout.headerWidth <= layout.badgeLeft - 3.5f
                )
                assertTrue(
                    "$name@$width content top ${layout.contentTop} overlaps badge bottom ${layout.badgeBottom}",
                    layout.contentTop >= layout.badgeBottom + 1.0f
                )
                assertTrue("$name@$width content top too low: ${layout.contentTop}", layout.contentTop < 46f)
                assertTrue("$name@$width badge leaves no header room: ${layout.headerMaxWidth}", layout.headerMaxWidth > 12f)
            }
        }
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
        // Default prefs: alarm is off.
        val offViews = SchoolAlarmArtRenderer.buildViews(
            context, snapshot, 61, options(180, 120), inClass, zone, inClassMillis
        )
        val offRoot = inflate(offViews, 180, 120)
        assertBitmapWithinLimits("Alarm off", imageBitmap(offRoot))
        assertClickable(offRoot)
        assertDescription(
            offRoot.findViewById(R.id.art_image),
            "Schulwecker Art", "Aus", "Wecker aus", "In SurfSkin aktivieren", "Mathematik"
        )
        assertFalse(offRoot.findViewById<ImageView>(R.id.art_image).contentDescription.toString().contains("Weckzeit 07:25"))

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
        val expectedModel = AlarmArtModelFactory.build(expectedInfo, snapshot, inClassMillis)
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
            assertDescription(image, "Schulwecker Art", "Weckzeit 07:25 Morgen", "Mathematik")
            assertFalse(image.contentDescription.toString().startsWith("Schulwecker Art, Aus"))
        }

        // Stale cache stays visible in the description and is rendered on the card.
        val staleViews = SchoolAlarmArtRenderer.buildViews(
            context, staleSnapshot(), 63, options(250, 180), inClass, zone, inClassMillis
        )
        val staleRoot = inflate(staleViews, 250, 180)
        assertBitmapWithinLimits("Alarm stale", imageBitmap(staleRoot))
        assertDescription(staleRoot.findViewById(R.id.art_image), "Schulwecker Art", "Cache alt", "Weckzeit 07:25")

        // Friday afternoon: the next wake-up is Monday. The label must not promise "tomorrow's first lesson".
        val friday = LocalDateTime.of(2026, 12, 11, 16, 0)
        val fridayMillis = friday.atZone(zone).toInstant().toEpochMilli()
        val fridayViews = SchoolAlarmArtRenderer.buildViews(
            context, snapshot, 64, options(250, 180), friday, zone, fridayMillis
        )
        val fridayRoot = inflate(fridayViews, 250, 180)
        assertBitmapWithinLimits("Alarm Friday", imageBitmap(fridayRoot))
        assertDescription(
            fridayRoot.findViewById(R.id.art_image), "Schulwecker Art", "Mo", "Weckzeit 07:25 Mo", "Wochenende"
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
        for (resId in listOf(
            R.xml.widget_today_art_info, R.xml.widget_next_break_art_info,
            R.xml.widget_school_alarm_art_info, R.xml.widget_weekly_art_info
        )) {
            val parser = parseProvider(resId)
            assertDpAttribute(parser, "minWidth", 110)
            assertDpAttribute(parser, "minHeight", 60)
            assertDpAttribute(parser, "minResizeWidth", 110)
            assertDpAttribute(parser, "minResizeHeight", 60)
            assertEquals(0, parser.getAttributeResourceValue(ns, "previewLayout", 0))
            assertEquals(0, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
            assertEquals(0, parser.getAttributeIntValue(ns, "targetCellHeight", 0))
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
        val providers = listOf(
            Triple(
                TodayTimetableArtWidgetProvider::class.java, R.xml.widget_today_art_info,
                Triple(R.layout.widget_preview_today_art, R.drawable.widget_today_art_preview, 3 to 2)
            ),
            Triple(
                NextBreakArtWidgetProvider::class.java, R.xml.widget_next_break_art_info,
                Triple(R.layout.widget_preview_break_art, R.drawable.widget_break_art_preview, 3 to 2)
            ),
            Triple(
                SchoolAlarmArtWidgetProvider::class.java, R.xml.widget_school_alarm_art_info,
                Triple(R.layout.widget_preview_alarm_art, R.drawable.widget_alarm_art_preview, 2 to 2)
            ),
            Triple(
                WeeklyTimetableArtWidgetProvider::class.java, R.xml.widget_weekly_art_info,
                Triple(R.layout.widget_preview_week_art, R.drawable.widget_week_art_preview, 4 to 3)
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

        providers.forEachIndexed { index, (receiverClass, xmlRes, previewTriple) ->
            val (previewLayout, previewDrawable, cells) = previewTriple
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
            assertDpAttribute(parser, "minWidth", 110)
            assertDpAttribute(parser, "minHeight", 60)
            assertDpAttribute(parser, "minResizeWidth", 110)
            assertDpAttribute(parser, "minResizeHeight", 60)
            val resizeRaw = parser.getAttributeValue(ns, "resizeMode")
            assertTrue("resizeMode=$resizeRaw", resizeRaw == "horizontal|vertical" || resizeRaw == "0x3" || parser.getAttributeIntValue(ns, "resizeMode", 0) == 3)
            assertEquals(1_800_000, parser.getAttributeIntValue(ns, "updatePeriodMillis", 0))
            assertNull(parser.getAttributeValue(ns, "configure"))
            assertTrue(parser.getAttributeResourceValue(ns, "description", 0) != 0)
            assertTrue(parser.getAttributeResourceValue(ns, "initialLayout", 0) != 0)
            val previewAttr = parser.getAttributeResourceValue(ns, "previewLayout", 0)
            assertEquals(previewLayout, previewAttr)
            assertEquals(cells.first, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
            assertEquals(cells.second, parser.getAttributeIntValue(ns, "targetCellHeight", 0))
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
