package com.monkee.iservplan.widget.art

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class ArtModelAndTypographyTest {

    private val zone = ZoneId.of("Europe/Berlin")

    private fun lesson(
        period: String,
        course: String,
        teacher: String = "Hr",
        room: String = "Raum 2.11",
        status: LessonStatus = LessonStatus.NORMAL
    ) = Lesson(
        day = "Montag",
        period = period,
        course = course,
        subject = course,
        teacher = teacher,
        room = room,
        status = status,
        date = ""
    )

    private fun snapshot(
        lessons: List<Lesson>,
        isStale: Boolean = false,
        cachedAtMillis: Long = 1_800_000_000_000L
    ): WidgetSnapshot = WidgetSnapshot(
        lessons = lessons,
        hasCourses = lessons.isNotEmpty(),
        hasCache = lessons.isNotEmpty(),
        planDate = "07.12.2026",
        cachedAtMillis = cachedAtMillis,
        wednesdayAbConfig = WednesdayAbConfig(),
        holidays = AbWeekCalendar.DEFAULT_HOLIDAYS,
        subjectColorMap = mapOf("gemeinschaftskunde" to 2, "mathematik" to 0),
        isStale = isStale
    )

    private fun info(lessons: List<Lesson>, now: LocalDateTime): WidgetScheduleEngine.NextLessonInfo {
        val snap = snapshot(lessons)
        return WidgetScheduleEngine.nextLesson(
            lessons = snap.lessons,
            now = now,
            zoneId = zone,
            wednesdayAbConfig = snap.wednesdayAbConfig,
            holidays = snap.holidays,
            hasCourses = snap.hasCourses,
            hasCache = snap.hasCache
        )
    }

    @Test
    fun `poster splits compound subjects into two lines and keeps short words whole`() {
        assertEquals(listOf("GEMEINSCHAFTS-", "KUNDE"), ArtTypography.posterLines("Gemeinschaftskunde"))
        assertEquals(listOf("MATHEMATIK"), ArtTypography.posterLines("Mathematik"))
        assertEquals(listOf("SOZIAL-", "KUNDE"), ArtTypography.posterLines("Sozialkunde"))
        assertEquals(listOf("KEIN", "PLAN"), ArtTypography.posterLines("Kein Plan"))
        assertEquals(listOf("WIRTSCHAFTS-", "WISSENSCHAFTEN"), ArtTypography.posterLines("Wirtschaftswissenschaften"))
    }

    @Test
    fun `editorial splits long compound subjects and preserves case`() {
        assertEquals(listOf("Gemeinschafts-", "kunde"), ArtTypography.editorialLines("Gemeinschaftskunde"))
        assertEquals(listOf("Mathematik"), ArtTypography.editorialLines("Mathematik"))
        assertEquals(listOf("Kein Plan"), ArtTypography.editorialLines("Kein Plan"))
        assertEquals(listOf("Wirtschafts-", "wissenschaften"), ArtTypography.editorialLines("Wirtschaftswissenschaften"))
    }

    @Test
    fun `in class model carries all visible data and never truncates the subject`() {
        val lessons = listOf(
            lesson("05 11:30 12:15", "Gemeinschaftskunde"),
            lesson("06 12:20 13:05", "Mathematik", "Mül", "2.10")
        )
        val now = LocalDateTime.of(2026, 12, 7, 11, 57, 54)
        val nowMillis = now.atZone(zone).toInstant().toEpochMilli()
        val info = info(lessons, now)
        val snap = snapshot(lessons)
        val model = ArtModelFactory.build(info, snap, ArtWidgetConfig(style = ArtStyle.COVER), ArtStyle.COVER, nowMillis)

        assertEquals("Gemeinschaftskunde", model.subject)
        assertEquals("LÄUFT", model.status)
        assertEquals("Hr · Raum 2.11", model.detail)
        assertEquals("11:30 – 12:15", model.topTime)
        assertEquals("Danach: Mathematik · 12:20", model.footer)
        assertEquals(62, model.progressPercent)
        assertNotNull(model.countdownTargetEpochMillis)
        assertTrue((model.countdownRemainingMillis ?: 0L) in 1_000_000L..1_200_000L)
        assertEquals("noch", model.countdownLabel)
        assertNull(model.staleLabel)
        assertEquals(LocalDate.of(2026, 12, 7), model.focusDate)
        assertEquals(0xFF6A47FF.toInt(), model.subjectColor)
        assertNotEquals("Cover accent should contrast with the violet cover field", model.subjectColor, model.visualAccent)
        val description = ArtModelFactory.description(model)
        assertTrue(description.contains("Gemeinschaftskunde"))
        assertTrue(description.contains("Hr · Raum 2.11"))
        assertTrue(description.contains("62 % Fortschritt"))
        assertTrue(description.contains("Danach: Mathematik · 12:20"))
        assertTrue(description.contains("Stil Cover"))
        assertFalse(description.contains("mit eigenem Foto"))
    }

    @Test
    fun `photo palette drives the cover accent and deep scrim tone`() {
        val lessons = listOf(lesson("05 11:30 12:15", "Gemeinschaftskunde"))
        val now = LocalDateTime.of(2026, 12, 7, 11, 57, 54)
        val info = info(lessons, now)
        val palette = ArtImagePalette(accent = 0xFFFF8A3D.toInt(), deep = 0xFF14101E.toInt(), soft = 0xFFFFC7A0.toInt())
        val config = ArtWidgetConfig(style = ArtStyle.COVER, imagePath = "/tmp/photo.jpg", palette = palette)
        val model = ArtModelFactory.build(info, snapshot(lessons), config, ArtStyle.COVER, now.atZone(zone).toInstant().toEpochMilli())
        assertEquals(palette.accent, model.visualAccent)
        assertEquals(palette.deep, model.deepTone)
        assertEquals(palette, model.palette)
        assertEquals("/tmp/photo.jpg", model.imagePath)
        assertTrue(ArtModelFactory.description(model).contains("mit eigenem Foto"))
    }

    @Test
    fun `poster keeps the subject colour even when a photo is configured`() {
        val lessons = listOf(lesson("05 11:30 12:15", "Gemeinschaftskunde"))
        val now = LocalDateTime.of(2026, 12, 7, 11, 57, 54)
        val info = info(lessons, now)
        val palette = ArtImagePalette(0xFFFF8A3D.toInt(), 0xFF14101E.toInt(), 0xFFFFC7A0.toInt())
        val config = ArtWidgetConfig(style = ArtStyle.POSTER, imagePath = "/tmp/photo.jpg", palette = palette)
        val model = ArtModelFactory.build(info, snapshot(lessons), config, ArtStyle.POSTER, now.atZone(zone).toInstant().toEpochMilli())
        assertEquals(model.subjectColor, model.visualAccent)
        assertFalse(ArtModelFactory.description(model).contains("mit eigenem Foto"))
    }

    @Test
    fun `cancelled lesson keeps its time range and shows Entfall without progress`() {
        val lessons = listOf(
            lesson("05 11:30 12:15", "Gemeinschaftskunde", status = LessonStatus.CANCELLED),
            lesson("06 12:20 13:05", "Mathematik", "Mül", "2.10")
        )
        val now = LocalDateTime.of(2026, 12, 7, 11, 0)
        val info = info(lessons, now)
        val model = ArtModelFactory.build(info, snapshot(lessons), ArtWidgetConfig(style = ArtStyle.POSTER), ArtStyle.POSTER, now.atZone(zone).toInstant().toEpochMilli())
        assertEquals("ENTFALL", model.status)
        assertEquals("11:30 – 12:15", model.topTime)
        assertNull(model.progressPercent)
        assertEquals("Hr · Raum 2.11", model.detail)
        assertTrue(model.footer.contains("Mathematik"))
        assertTrue(ArtModelFactory.description(model).contains("Entfall"))
    }

    @Test
    fun `no schedule state has no countdown and a helpful footer`() {
        val now = LocalDateTime.of(2026, 12, 7, 7, 0)
        val snap = WidgetSnapshot(
            lessons = emptyList(),
            hasCourses = false,
            hasCache = false,
            planDate = "",
            cachedAtMillis = 0L,
            wednesdayAbConfig = WednesdayAbConfig(),
            holidays = AbWeekCalendar.DEFAULT_HOLIDAYS,
            subjectColorMap = emptyMap(),
            isStale = false
        )
        val info = WidgetScheduleEngine.nextLesson(
            lessons = emptyList(), now = now, zoneId = zone,
            wednesdayAbConfig = snap.wednesdayAbConfig, holidays = snap.holidays,
            hasCourses = false, hasCache = false
        )
        val model = ArtModelFactory.build(info, snap, ArtWidgetConfig(style = ArtStyle.EDITORIAL), ArtStyle.EDITORIAL, now.atZone(zone).toInstant().toEpochMilli())
        assertEquals("Kein Plan", model.subject)
        assertEquals("KEIN PLAN", model.status)
        assertEquals("Kurse in SurfSkin wählen", model.detail)
        assertNull(model.countdownTargetEpochMillis)
        assertTrue(model.topTime.isBlank())
        assertFalse(model.footer.isBlank())
    }

    @Test
    fun `stale label reports days and unknown age without hiding anything`() {
        assertEquals("CACHE ALT · 2 TAGE", ArtModelFactory.staleLabel(true, 1_000_000_000_000L, 1_000_000_000_000L + 2 * 86_400_000L + 5_000L))
        assertEquals("CACHE ALT · 1 TAG", ArtModelFactory.staleLabel(true, 1_000_000_000_000L, 1_000_000_000_000L + 86_400_000L + 5_000L))
        assertEquals("CACHE ALT", ArtModelFactory.staleLabel(true, 0L, 1_000_000_000_000L))
        assertNull(ArtModelFactory.staleLabel(false, 1_000_000_000_000L, 1_000_000_000_000L + 25 * 3_600_000L))
    }

    @Test
    fun `stale cache is reflected in the rendered model and description`() {
        val lessons = listOf(lesson("05 11:30 12:15", "Gemeinschaftskunde"))
        val now = LocalDateTime.of(2026, 12, 7, 11, 57, 54)
        val info = info(lessons, now)
        val saved = 1_000_000_000_000L
        val snap = snapshot(lessons, isStale = true, cachedAtMillis = saved)
        val model = ArtModelFactory.build(info, snap, ArtWidgetConfig(style = ArtStyle.COVER), ArtStyle.COVER, saved + 2 * 86_400_000L + 10_000L)
        assertEquals("CACHE ALT · 2 TAGE", model.staleLabel)
        assertTrue(ArtModelFactory.description(model).contains("Cache alt"))
    }

    @Test
    fun `contrasting accent is deterministic and differs from base colour`() {
        val violet = 0xFF6A47FF.toInt()
        val accent = ArtColors.contrastingAccent(violet)
        assertEquals(accent, ArtColors.contrastingAccent(violet))
        assertTrue(ArtColors.luminance(accent) > 0.35f)
        assertNotEquals(violet, accent)
        assertTrue(ArtColors.luminance(0xFF111111.toInt()) < 0.2f)
    }
}
