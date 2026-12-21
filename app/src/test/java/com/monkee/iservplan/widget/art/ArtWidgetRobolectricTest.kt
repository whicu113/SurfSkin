package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.ParcelFileDescriptor
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import com.monkee.iservplan.R
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.widget.WidgetDataRepository
import com.monkee.iservplan.widget.WidgetSnapshot
import com.monkee.iservplan.widget.WidgetUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAppWidgetManager
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtWidgetRobolectricTest {

    private lateinit var context: Context
    private lateinit var prefs: PrefsManager
    private lateinit var originalTimeZone: TimeZone
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val inClass: LocalDateTime = LocalDateTime.of(2026, 12, 7, 11, 57, 54)

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        context = ApplicationProvider.getApplicationContext()
        prefs = PrefsManager(context)
        prefs.courses = listOf("Gemeinschaftskunde", "Mathematik")
        prefs.saveWeeklyPlan(
            listOf(
                Lesson("Montag", "05 11:30 12:15", "Gemeinschaftskunde", "Gemeinschaftskunde", "Hr", "Raum 2.11", LessonStatus.NORMAL, ""),
                Lesson("Montag", "06 12:20 13:05", "Mathematik", "Mathematik", "Mül", "2.10", LessonStatus.NORMAL, "")
            ),
            "07.12.2026"
        )
        prefs.subjectColorMap = mapOf("gemeinschaftskunde" to 2, "mathematik" to 0)
    }

    @org.junit.After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    private fun options(widthDp: Int, heightDp: Int): Bundle = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
    }

    private fun render(
        style: ArtStyle = ArtStyle.COVER,
        opts: Bundle = options(260, 170),
        now: LocalDateTime = inClass,
        nowMillis: Long = now.atZone(zone).toInstant().toEpochMilli(),
        widgetId: Int = 42,
        config: ArtWidgetConfig = ArtWidgetConfig(style = style),
        measure: Boolean = true
    ): ViewGroup {
        val snapshot = WidgetDataRepository.load(context, nowMillis = nowMillis, prefs = prefs)
        val views = NextLessonArtRenderer.buildViews(context, snapshot, widgetId, opts, now, zone, nowMillis, config)
        val parent = FrameLayout(context)
        val inflated = views.apply(context, parent) as ViewGroup
        if (measure) {
            val density = context.resources.displayMetrics.density
            val w = (opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 260) * density).toInt()
            val h = (opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170) * density).toInt()
            inflated.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            inflated.layout(0, 0, w, h)
        }
        return inflated
    }

    @Test
    fun `all three styles render compact and expanded with bitmap bounds and native chronometer`() {
        for (style in ArtStyle.entries) {
            for (opts in listOf(options(180, 120), options(260, 170), options(320, 220))) {
                val root = render(style = style, opts = opts)
                val image = root.findViewById<ImageView>(R.id.art_image)
                val drawable = image.drawable as? BitmapDrawable
                assertNotNull("$style at $opts has no bitmap", drawable)
                val bitmap = drawable!!.bitmap
                assertNotNull(bitmap)
                assertFalse(bitmap.isRecycled)
                val pixels = bitmap.width.toLong() * bitmap.height.toLong()
                assertTrue("$style bitmap too large: $pixels px", pixels <= ArtBitmapRenderer.MAX_BITMAP_PIXELS + 2_000L)
                assertTrue(bitmap.byteCount <= (ArtBitmapRenderer.MAX_BITMAP_PIXELS + 2_000) * 4)
                assertTrue(bitmap.width > 0 && bitmap.height > 0)

                val desc = image.contentDescription?.toString().orEmpty()
                assertTrue("$style desc missing subject: $desc", desc.contains("Gemeinschaftskunde"))
                assertTrue("$style desc missing room: $desc", desc.contains("Hr · Raum 2.11"))
                assertTrue("$style desc missing progress: $desc", desc.contains("62 % Fortschritt"))

                val chrono = root.findViewById<Chronometer>(R.id.art_countdown)
                assertEquals(View.VISIBLE, chrono.visibility)
                assertTrue("$style format=${chrono.format}", chrono.format.isNotBlank())
                assertTrue("$style chrono width=${chrono.width}", chrono.width > 0)
                assertTrue("$style chrono within root", chrono.right <= root.width + 1 && chrono.bottom <= root.height + 1)
                assertTrue(root.hasOnClickListeners())
                assertTrue(desc.contains("Stil "))
                val pending = root.findViewById<View>(R.id.widget_root).let { v ->
                    val shadow = Shadows.shadowOf(v)
                    shadow.onClickListener
                }
                assertNotNull("$style root has no click listener", pending)
            }
        }
    }

    @Test
    fun `poster and editorial chronometers use native number and italic formats`() {
        val poster = render(style = ArtStyle.POSTER)
        val posterChrono = poster.findViewById<Chronometer>(R.id.art_countdown)
        assertEquals("%s", posterChrono.format)
        assertEquals(View.VISIBLE, posterChrono.visibility)
        assertTrue(posterChrono.left > poster.width / 2)

        val compactPoster = render(style = ArtStyle.POSTER, opts = options(180, 120))
        val compactChrono = compactPoster.findViewById<Chronometer>(R.id.art_countdown)
        assertEquals("noch %s", compactChrono.format)
        assertTrue(compactChrono.right <= compactPoster.width + 1)

        val editorial = render(style = ArtStyle.EDITORIAL)
        val editorialChrono = editorial.findViewById<Chronometer>(R.id.art_countdown)
        assertEquals("noch %s", editorialChrono.format)
        assertEquals(View.VISIBLE, editorialChrono.visibility)
        assertTrue(editorialChrono.left > editorial.width / 2)

        val cover = render(style = ArtStyle.COVER)
        val coverChrono = cover.findViewById<Chronometer>(R.id.art_countdown)
        assertEquals("noch %s", coverChrono.format)
        assertTrue(coverChrono.left < cover.width / 2)
    }

    @Test
    fun `bitmap renderer enforces memory limit for very large widgets`() {
        val scale = ArtBitmapRenderer.bitmapScale(600f, 400f, 3f)
        assertTrue(scale < 1f)
        val compactScale = ArtBitmapRenderer.bitmapScale(180f, 120f, 2f)
        assertEquals(1f, compactScale, 0.0001f)

        val lessons = listOf(Lesson("Montag", "05 11:30 12:15", "Gemeinschaftskunde", "Gemeinschaftskunde", "Hr", "Raum 2.11", LessonStatus.NORMAL, ""))
        val snapshot = WidgetSnapshot(
            lessons = lessons, hasCourses = true, hasCache = true, planDate = "07.12.2026",
            cachedAtMillis = inClass.atZone(zone).toInstant().toEpochMilli(),
            wednesdayAbConfig = com.monkee.iservplan.model.WednesdayAbConfig(),
            holidays = com.monkee.iservplan.data.AbWeekCalendar.DEFAULT_HOLIDAYS,
            subjectColorMap = mapOf("gemeinschaftskunde" to 2), isStale = false
        )
        val info = com.monkee.iservplan.widget.WidgetScheduleEngine.nextLesson(
            lessons = lessons, now = inClass, zoneId = zone,
            wednesdayAbConfig = snapshot.wednesdayAbConfig, holidays = snapshot.holidays,
            hasCourses = true, hasCache = true
        )
        val model = ArtModelFactory.build(info, snapshot, ArtWidgetConfig(style = ArtStyle.EDITORIAL), ArtStyle.EDITORIAL, snapshot.cachedAtMillis)
        val bitmap = ArtBitmapRenderer.render(context, model, 600f, 400f, 3f, compact = false)
        val pixels = bitmap.width.toLong() * bitmap.height.toLong()
        assertTrue("pixels=$pixels", pixels <= ArtBitmapRenderer.MAX_BITMAP_PIXELS + 5_000L)
        assertTrue(bitmap.width <= ArtBitmapRenderer.MAX_BITMAP_DIMENSION)
        assertTrue(bitmap.height <= ArtBitmapRenderer.MAX_BITMAP_DIMENSION)
    }

    @Test
    fun `no schedule hides the native countdown and stale cache stays visible in description`() {
        prefs.courses = emptyList()
        prefs.cachedWeeklyLessonsJson = "[]"
        val root = render(style = ArtStyle.COVER, now = LocalDateTime.of(2026, 12, 7, 7, 0))
        assertEquals(View.GONE, root.findViewById<View>(R.id.art_countdown).visibility)
        val image = root.findViewById<ImageView>(R.id.art_image)
        assertTrue(image.contentDescription.toString().contains("Kein Plan"))
        assertNotNull((image.drawable as? BitmapDrawable)?.bitmap)

        setUp()
        val saved = prefs.cachedWeeklyLessonsSavedMillis
        val staleMillis = saved + 2L * 24L * 60L * 60L * 1000L + 60_000L
        val stale = render(style = ArtStyle.EDITORIAL, nowMillis = staleMillis)
        val staleDesc = stale.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
        assertTrue("description=$staleDesc", staleDesc.contains("Cache alt"))
        assertTrue(staleDesc.contains("Gemeinschaftskunde"))
    }

    @Test
    @Config(sdk = [26])
    fun `custom photo is stored in filesDir and removed with the instance`() {
        val widgetId = 77
        val bitmap = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        for (y in 0 until 160) {
            for (x in 0 until 240) {
                bitmap.setPixel(x, y, if (x > 120) Color.rgb(240, 120, 30) else Color.rgb(10, 20, 60))
            }
        }
        val file = ArtConfigStore.imageFile(context, widgetId)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val palette = ArtPaletteExtractor.extract(bitmap)
        // Also exercise the real Photo Picker import path through a content URI.
        val source = File(context.cacheDir, "picked_photo.jpg")
        FileOutputStream(source).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out) }
        TestPhotoProvider.sourceFile = source
        Robolectric.buildContentProvider(TestPhotoProvider::class.java)
            .create("com.monkee.iservplan.testphoto")
        val imported = ArtPhotoStore.importFromUri(
            context, widgetId, Uri.parse("content://com.monkee.iservplan.testphoto/photo.jpg")
        )
        bitmap.recycle()
        assertTrue(imported.path.startsWith(context.filesDir.absolutePath))
        assertTrue(File(imported.path).isFile)
        assertNotNull(imported.palette)
        val oldBytes = File(imported.path).readBytes()
        try {
            ArtPhotoStore.importFromUri(
                context, widgetId, Uri.parse("content://com.monkee.iservplan.testphoto/missing.jpg")
            )
            fail("invalid uri must throw")
        } catch (_: IOException) {
            // expected; existing photo must stay intact
        }
        assertTrue(File(imported.path).isFile)
        assertTrue(oldBytes.contentEquals(File(imported.path).readBytes()))
        ArtConfigStore.save(context, widgetId, ArtWidgetConfig(ArtStyle.COVER, imported.path, imported.palette))
        val loaded = ArtConfigStore.load(context, widgetId)
        assertEquals(ArtStyle.COVER, loaded.style)
        assertEquals(file.absolutePath, loaded.imagePath)
        assertNotNull(loaded.palette)
        assertTrue(file.exists())

        val root = render(
            style = ArtStyle.COVER,
            widgetId = widgetId,
            config = loaded
        )
        assertNotNull((root.findViewById<ImageView>(R.id.art_image).drawable as? BitmapDrawable)?.bitmap)
        val photoDesc = root.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
        assertTrue(photoDesc.contains("mit eigenem Foto"))
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.art_countdown).visibility)

        // Editorial also uses the photo; poster still renders.
        render(style = ArtStyle.EDITORIAL, widgetId = widgetId, config = loaded.copy(style = ArtStyle.EDITORIAL))
        render(style = ArtStyle.POSTER, widgetId = widgetId, config = loaded.copy(style = ArtStyle.POSTER))

        ArtConfigStore.remove(context, widgetId)
        assertFalse(file.exists())
        val after = ArtConfigStore.load(context, widgetId)
        assertEquals(ArtStyle.COVER, after.style)
        assertNull(after.imagePath)
        assertNull(after.palette)
    }

    @Test
    fun `hour-long countdown and narrow tall editorial render without clipping crashes`() {
        val morning = LocalDateTime.of(2026, 12, 7, 7, 0)
        for (style in listOf(ArtStyle.POSTER, ArtStyle.EDITORIAL, ArtStyle.COVER)) {
            for (opts in listOf(options(180, 120), options(180, 220), options(260, 170))) {
                val root = render(style = style, opts = opts, now = morning)
                val image = root.findViewById<ImageView>(R.id.art_image)
                assertNotNull("$style $opts", (image.drawable as? BitmapDrawable)?.bitmap)
                val chrono = root.findViewById<Chronometer>(R.id.art_countdown)
                val largePoster = style == ArtStyle.POSTER && opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) >= 160
                if (largePoster) {
                    assertEquals("%s", chrono.format)
                } else {
                    assertTrue("$style $opts countdown format=${chrono.format}", chrono.format.startsWith("noch "))
                }
                assertTrue("$style $opts chrono right", chrono.right <= root.width + 1)
            }
        }
        val saved = prefs.cachedWeeklyLessonsSavedMillis
        val staleMillis = saved + 2L * 24L * 60L * 60L * 1000L + 60_000L
        val staleTall = render(style = ArtStyle.EDITORIAL, opts = options(180, 220), nowMillis = staleMillis)
        val staleDesc = staleTall.findViewById<ImageView>(R.id.art_image).contentDescription.toString()
        assertTrue(staleDesc.contains("Cache alt"))
        assertNotNull((staleTall.findViewById<ImageView>(R.id.art_image).drawable as? BitmapDrawable)?.bitmap)
    }

    @Test
    fun `palette extractor derives accent deep and soft tones from a synthetic image`() {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        for (y in 0 until 80) {
            for (x in 0 until 120) {
                bitmap.setPixel(x, y, if (x > 70 && y > 10) Color.rgb(245, 130, 30) else Color.rgb(12, 18, 54))
            }
        }
        val palette = ArtPaletteExtractor.extract(bitmap)
        bitmap.recycle()
        assertTrue(Color.red(palette.accent) > Color.blue(palette.accent))
        assertTrue(ArtColors.luminance(palette.accent) > 0.35f)
        assertTrue(ArtColors.luminance(palette.deep) < 0.22f)
        assertTrue(ArtColors.luminance(palette.soft) > ArtColors.luminance(palette.accent))
    }

    @Test
    fun `preview layout and provider metadata register the art widget and configuration activity`() {
        val preview = android.widget.RemoteViews(context.packageName, R.layout.widget_preview_next_lesson_art)
        val parent = FrameLayout(context)
        val inflated = preview.apply(context, parent) as ViewGroup
        assertTrue(inflated.childCount > 0)

        val receiverClass = NextLessonArtWidgetProvider::class.java
        val receivers = context.packageManager.queryBroadcastReceivers(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(context.packageName),
            PackageManager.MATCH_ALL
        ).mapNotNull { it.activityInfo?.name }.toSet()
        assertTrue(receivers.contains(receiverClass.name))
        val info = context.packageManager.getReceiverInfo(ComponentName(context, receiverClass), PackageManager.GET_META_DATA)
        assertFalse(info.exported)
        assertTrue((info.metaData?.getInt("android.appwidget.provider", 0) ?: 0) != 0)

        val activityInfo = context.packageManager.getActivityInfo(
            ComponentName(context, NextLessonArtWidgetConfigureActivity::class.java),
            0
        )
        assertTrue("config activity must be launchable by the launcher", activityInfo.exported)

        val parser = context.resources.getXml(R.xml.widget_next_lesson_art_info)
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.START_TAG && event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            event = parser.next()
        }
        assertEquals("appwidget-provider", parser.name)
        val ns = "http://schemas.android.com/apk/res/android"
        assertEquals(
            NextLessonArtWidgetConfigureActivity::class.java.name,
            parser.getAttributeValue(ns, "configure")
        )
        assertTrue(parser.getAttributeResourceValue(ns, "initialLayout", 0) != 0)
        assertTrue(parser.getAttributeResourceValue(ns, "previewLayout", 0) != 0)
        assertEquals(3, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
        assertEquals(2, parser.getAttributeIntValue(ns, "targetCellHeight", 0))
        assertEquals(1_800_000, parser.getAttributeIntValue(ns, "updatePeriodMillis", 0))
    }

    @Test
    @Config(sdk = [26])
    fun `api 26 base metadata has no v31 preview and still renders`() {
        val parser = context.resources.getXml(R.xml.widget_next_lesson_art_info)
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.START_TAG && event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            event = parser.next()
        }
        val ns = "http://schemas.android.com/apk/res/android"
        assertEquals(0, parser.getAttributeResourceValue(ns, "previewLayout", 0))
        assertEquals(0, parser.getAttributeIntValue(ns, "targetCellWidth", 0))
        assertTrue(parser.getAttributeValue(ns, "configure")?.endsWith("NextLessonArtWidgetConfigureActivity") == true)
        val root = render(style = ArtStyle.COVER, opts = options(180, 120))
        assertTrue(root.childCount > 0)
    }

    @Test
    fun `provider lifecycle updates widgets refreshes through hub and cleans up on delete`() {
        ShadowAppWidgetManager.reset()
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = Shadows.shadowOf(manager)
        val id = shadowManager.createWidget(
            NextLessonArtWidgetProvider::class.java,
            R.layout.widget_preview_next_lesson_art
        )
        val file = ArtConfigStore.imageFile(context, id)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            val bmp = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            bmp.recycle()
        }
        ArtConfigStore.save(
            context, id,
            ArtWidgetConfig(ArtStyle.EDITORIAL, file.absolutePath, ArtImagePalette(0xFFFF8A60.toInt(), 0xFF101018.toInt(), 0xFFFFC7B0.toInt()))
        )

        NextLessonArtWidgetProvider().onUpdate(context, manager, intArrayOf(id))
        assertNotNull(shadowManager.getViewFor(id))

        WidgetUpdateManager.refreshAll(context)
        assertNotNull(shadowManager.getViewFor(id))

        NextLessonArtWidgetProvider().onDeleted(context, intArrayOf(id))
        assertFalse(file.exists())
        assertEquals(ArtStyle.COVER, ArtConfigStore.load(context, id).style)
    }

    class TestPhotoProvider : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun getType(uri: Uri): String = "image/jpeg"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (uri.lastPathSegment != "photo.jpg") throw java.io.FileNotFoundException("missing")
            val file = sourceFile ?: throw java.io.FileNotFoundException("no source")
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        companion object {
            var sourceFile: File? = null
        }
    }
}
