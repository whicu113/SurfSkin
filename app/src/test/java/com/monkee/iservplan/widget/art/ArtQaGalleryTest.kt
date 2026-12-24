package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import com.monkee.iservplan.widget.WidgetDemoMode
import com.monkee.iservplan.widget.WidgetScheduleEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId

/**
 * Optional QA gallery: renders PNG previews of the Art widgets into the folder given by
 * the environment variable SURFSKIN_QA_DIR (subfolder SURFSKIN_QA_PHASE, default "after").
 * Normal test runs skip it when the variable is not set. Used for visual reviews.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtQaGalleryTest {
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val density = 3f

    private fun qaDir(): File? {
        val path = System.getenv("SURFSKIN_QA_DIR")?.trim().orEmpty()
        if (path.isEmpty()) return null
        val phase = System.getenv("SURFSKIN_QA_PHASE")?.trim().orEmpty().ifBlank { "after" }
        return File(path, phase).apply { mkdirs() }
    }

    private fun save(dir: File, name: String, widthDp: Float, heightDp: Float, block: (Canvas, Float, Float) -> Unit): Bitmap {
        val bitmap = ArtBitmapSurface.render(widthDp, heightDp, density) { canvas, w, h ->
            block(canvas, w, h)
        }
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return bitmap
    }

    private fun demoAlarmModel(
        enabled: Boolean,
        exactAllowed: Boolean,
        armed: Boolean,
        style: ArtStyle = ArtStyle.COVER,
        noPlan: Boolean = false,
        longNames: Boolean = false
    ): AlarmArtModel {
        val base = WidgetDemoMode.snapshot(zone)
        val baseWithNames = if (longNames) {
            base.copy(lessons = base.lessons.map { it.copy(course = "Gemeinschaftskunde", subject = "Gemeinschaftskunde", room = "Raum 2.11 (Neubau)") })
        } else {
            base
        }
        val snapshot = if (noPlan) baseWithNames.copy(lessons = emptyList(), hasCourses = false, hasCache = false, isStale = false) else baseWithNames
        val now = WidgetDemoMode.now()
        val millis = now.atZone(zone).toInstant().toEpochMilli()
        val info = WidgetScheduleEngine.alarmInfo(
            lessons = snapshot.lessons,
            now = now,
            alarmEnabled = enabled,
            leadMinutes = 30,
            exactAlarmAllowed = exactAllowed,
            alarmArmedInSystem = armed,
            fullScreenAllowed = true,
            zoneId = zone,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        return AlarmArtModelFactory.build(
            info, snapshot, millis, style = style, now = now, zoneId = zone, leadMinutes = 30,
            alarmEnabled = enabled, exactAlarmAllowed = exactAllowed, alarmArmedInSystem = armed
        )
    }

    private fun demoTodayModel(): TodayArtModel {
        val snapshot = WidgetDemoMode.snapshot(zone)
        val now = WidgetDemoMode.now()
        val millis = now.atZone(zone).toInstant().toEpochMilli()
        val data = WidgetScheduleEngine.todayTimetable(
            lessons = snapshot.lessons,
            now = now,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        return TodayArtModelFactory.build(data, snapshot, now, millis)
    }

    private fun demoWeekModel(): WeekArtModel {
        val snapshot = WidgetDemoMode.snapshot(zone)
        val now = WidgetDemoMode.now()
        val millis = now.atZone(zone).toInstant().toEpochMilli()
        val data = WidgetScheduleEngine.weeklyTimetable(
            lessons = snapshot.lessons,
            now = now.toLocalDate(),
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        return WeekArtModelFactory.build(data, snapshot, now.toLocalDate(), millis)
    }

    private fun demoBreakModel(): BreakArtModel {
        val snapshot = WidgetDemoMode.snapshot(zone)
        val now = WidgetDemoMode.now()
        val millis = now.atZone(zone).toInstant().toEpochMilli()
        val info = WidgetScheduleEngine.nextBreak(
            lessons = snapshot.lessons,
            now = now,
            zoneId = zone,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        return BreakArtModelFactory.build(info, snapshot, millis)
    }

    private fun demoNextLessonModel(style: ArtStyle): ArtLessonModel {
        val snapshot = WidgetDemoMode.snapshot(zone)
        val now = WidgetDemoMode.now()
        val millis = now.atZone(zone).toInstant().toEpochMilli()
        val info = WidgetScheduleEngine.nextLesson(
            lessons = snapshot.lessons,
            now = now,
            zoneId = zone,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        return ArtModelFactory.build(info, snapshot, ArtWidgetConfig(style = style), style, millis)
    }

    /** Synthetic stand-in photo (sky gradient, sun, hill) so photo variants can be reviewed offline. */
    private fun demoPhoto(): Bitmap {
        val bmp = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, 600f,
                intArrayOf(0xFF2B4C9B.toInt(), 0xFFE88A5C.toInt(), 0xFFF8D48B.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, 900f, 600f, sky)
        c.drawCircle(650f, 400f, 95f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE3A1.toInt() })
        val hill = Path().apply {
            moveTo(0f, 520f)
            cubicTo(180f, 400f, 330f, 470f, 500f, 430f)
            cubicTo(660f, 395f, 780f, 450f, 900f, 420f)
            lineTo(900f, 600f)
            lineTo(0f, 600f)
            close()
        }
        c.drawPath(hill, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF24324F.toInt() })
        return bmp
    }

    @Test
    fun renderAfterGallery() {
        val dir = qaDir() ?: return
        val context = ApplicationProvider.getApplicationContext<Context>()
        val photo = demoPhoto()
        try {
            // ── Alarm 1x1 (required before/after comparison) ──
            val states = listOf(
                "an" to demoAlarmModel(enabled = true, exactAllowed = true, armed = true),
                "aus" to demoAlarmModel(enabled = false, exactAllowed = true, armed = false),
                "problem" to demoAlarmModel(enabled = true, exactAllowed = false, armed = false)
            )
            for ((name, model) in states) {
                save(dir, "alarm_1x1_$name", 72f, 72f) { canvas, w, h ->
                    SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model)
                }
            }
            save(dir, "alarm_1x1_an_foto", 72f, 72f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, states[0].second, photo)
            }
            save(dir, "alarm_1x1_aus_foto", 72f, 72f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, states[1].second, photo)
            }
            save(dir, "alarm_1x1_problem_foto", 72f, 72f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, states[2].second, photo)
            }

            // ── Alarm 2x1 ──
            for ((name, model) in states) {
                save(dir, "alarm_2x1_$name", 160f, 70f) { canvas, w, h ->
                    SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model)
                }
            }
            save(dir, "alarm_2x1_an_foto", 160f, 70f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, states[0].second, photo)
            }

            // ── Alarm redesign: all styles and states across real footprints ──
            for (style in ArtStyle.entries) {
                val styleName = style.key
                val styleStates = listOf(
                    "an" to demoAlarmModel(true, true, true, style),
                    "aus" to demoAlarmModel(false, true, false, style),
                    "problem" to demoAlarmModel(true, false, false, style),
                    "kein_termin" to demoAlarmModel(true, true, true, style, noPlan = true)
                )
                for ((stateName, model) in styleStates) {
                    save(dir, "alarm_${styleName}_1x1_$stateName", 72f, 72f) { canvas, w, h ->
                        SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model)
                    }
                    save(dir, "alarm_${styleName}_2x1_$stateName", 160f, 70f) { canvas, w, h ->
                        SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model)
                    }
                    save(dir, "alarm_${styleName}_2x2_$stateName", 130f, 120f) { canvas, w, h ->
                        SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, model)
                    }
                    save(dir, "alarm_${styleName}_100x100_$stateName", 100f, 100f) { canvas, w, h ->
                        SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, model)
                    }
                    save(dir, "alarm_${styleName}_4x2_$stateName", 320f, 180f) { canvas, w, h ->
                        SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.LARGE).paint(canvas, model)
                    }
                    if (stateName == "an" || stateName == "problem") {
                        save(dir, "alarm_${styleName}_40_$stateName", 40f, 40f) { canvas, w, h ->
                            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model)
                        }
                    }
                }
                // Long lesson/room names at the narrowest compact footprints.
                val longModel = demoAlarmModel(true, true, true, style, longNames = true)
                save(dir, "alarm_${styleName}_100x100_lang", 100f, 100f) { canvas, w, h ->
                    SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, longModel)
                }
                save(dir, "alarm_${styleName}_130x120_lang", 130f, 120f) { canvas, w, h ->
                    SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, longModel)
                }
                save(dir, "alarm_${styleName}_2x1_lang", 160f, 70f) { canvas, w, h ->
                    SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, longModel)
                }
                if (style != ArtStyle.POSTER) {
                    val onModel = styleStates[0].second
                    val offModel = styleStates[1].second
                    for ((stateName, model) in listOf("an" to onModel, "aus" to offModel)) {
                        save(dir, "alarm_${styleName}_1x1_foto_$stateName", 72f, 72f) { canvas, w, h ->
                            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model, photo)
                        }
                        save(dir, "alarm_${styleName}_2x1_foto_$stateName", 160f, 70f) { canvas, w, h ->
                            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, model, photo)
                        }
                        save(dir, "alarm_${styleName}_2x2_foto_$stateName", 130f, 120f) { canvas, w, h ->
                            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, model, photo)
                        }
                        save(dir, "alarm_${styleName}_4x2_foto_$stateName", 320f, 180f) { canvas, w, h ->
                            SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.LARGE).paint(canvas, model, photo)
                        }
                    }
                }
            }

            // ── Alarm picker previews (rendered by the real painter) ──
            save(dir, "preview_alarm_style_cover", 180f, 120f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, demoAlarmModel(true, true, true, ArtStyle.COVER))
            }
            save(dir, "preview_alarm_style_poster", 180f, 120f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, demoAlarmModel(true, true, true, ArtStyle.POSTER))
            }
            save(dir, "preview_alarm_style_editorial", 180f, 120f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, demoAlarmModel(true, true, true, ArtStyle.EDITORIAL))
            }
            save(dir, "preview_alarm_2x2", 130f, 130f) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, demoAlarmModel(true, true, true, ArtStyle.COVER))
            }

            // ── Today ──
            val today = demoTodayModel()
            save(dir, "today_2x1", 160f, 70f) { canvas, w, h ->
                TodayTimetableArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, today)
            }
            save(dir, "today_2x1_foto", 160f, 70f) { canvas, w, h ->
                TodayTimetableArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, today, photo)
            }
            save(dir, "today_3x2_foto", 250f, 140f) { canvas, w, h ->
                TodayTimetableArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, today, photo)
            }

            // ── Week ──
            val week = demoWeekModel()
            save(dir, "week_2x1", 160f, 70f) { canvas, w, h ->
                WeeklyTimetableArtPainter(context, w, h, ArtCanvasTier.MICRO).paint(canvas, week)
            }
            save(dir, "week_4x3", 320f, 220f) { canvas, w, h ->
                WeeklyTimetableArtPainter(context, w, h, ArtCanvasTier.LARGE).paint(canvas, week)
            }
            save(dir, "week_4x3_foto", 320f, 220f) { canvas, w, h ->
                WeeklyTimetableArtPainter(context, w, h, ArtCanvasTier.LARGE).paint(canvas, week, photo)
            }

            // ── Break (digits normally come from the native Chronometer; preview shows a sample) ──
            val breakModel = demoBreakModel()
            save(dir, "break_3x2", 250f, 140f) { canvas, w, h ->
                NextBreakArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, breakModel, previewCountdownText = "39:51")
            }
            save(dir, "break_3x2_foto", 250f, 140f) { canvas, w, h ->
                NextBreakArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, breakModel, previewCountdownText = "39:51", photo = photo)
            }
            val breakNarrow = demoBreakModel()
            save(dir, "break_2x2", 110f, 120f) { canvas, w, h ->
                NextBreakArtPainter(context, w, h, ArtCanvasTier.COMPACT).paint(canvas, breakNarrow, previewCountdownText = "39:51")
            }

            // ── Next lesson (Poster) ──
            val poster = demoNextLessonModel(ArtStyle.POSTER)
            for ((name, w, h, compact) in listOf(
                listOf("next_lesson_poster_3x2", 250f, 140f, true),
                listOf("next_lesson_poster_4x3", 320f, 220f, false)
            )) {
                val label = name as String
                val width = w as Float
                val height = h as Float
                val bitmap = ArtBitmapRenderer.render(context, poster, width, height, density, compact as Boolean)
                FileOutputStream(File(dir, "$label.png")).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        } finally {
            photo.recycle()
        }
        assertTrue("QA gallery folder missing: ${dir.absolutePath}", dir.isDirectory)
    }
}
