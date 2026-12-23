package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.monkee.iservplan.R
import com.monkee.iservplan.widget.WidgetDataRepository
import com.monkee.iservplan.widget.WidgetDemoMode
import com.monkee.iservplan.widget.WidgetNavigation
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Renders the art widget instances. Data comes from the unchanged [WidgetScheduleEngine];
 * each instance adds its own style and optional photo on top.
 */
object NextLessonArtRenderer {

    fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        if (appWidgetIds.isEmpty()) return
        val clock = WidgetDemoMode.clock(appContext)
        val now = clock.now
        val zone = clock.zoneId
        val nowMillis = clock.nowMillis
        val snapshot = WidgetDataRepository.load(appContext, nowMillis = nowMillis)
        for (id in appWidgetIds) {
            runCatching {
                val options = appWidgetManager.getAppWidgetOptions(id)
                val config = ArtConfigStore.load(appContext, id)
                val views = buildViews(appContext, snapshot, id, options, now, zone, nowMillis, config)
                appWidgetManager.updateAppWidget(id, views)
            }.onFailure { Log.w("NextLessonArtRenderer", "updateAll failed id=$id", it) }
        }
    }

    fun update(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val appContext = context.applicationContext
        val clock = WidgetDemoMode.clock(appContext)
        val now = clock.now
        val nowMillis = clock.nowMillis
        runCatching {
            val snapshot = WidgetDataRepository.load(appContext, nowMillis = nowMillis)
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val config = ArtConfigStore.load(appContext, appWidgetId)
            val views = buildViews(appContext, snapshot, appWidgetId, options, now, clock.zoneId, nowMillis, config)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }.onFailure { Log.w("NextLessonArtRenderer", "update failed id=$appWidgetId", it) }
    }

    internal fun buildViews(
        context: Context,
        snapshot: WidgetSnapshot,
        appWidgetId: Int,
        options: Bundle,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
        config: ArtWidgetConfig = ArtConfigStore.load(context, appWidgetId)
    ): RemoteViews {
        val info = WidgetScheduleEngine.nextLesson(
            lessons = snapshot.lessons,
            now = now,
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )

        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            .takeIf { it > 0 }?.toFloat() ?: DEFAULT_WIDTH_DP
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            .takeIf { it > 0 }?.toFloat() ?: DEFAULT_HEIGHT_DP
        val compact = heightDp < COMPACT_HEIGHT_THRESHOLD_DP
        val density = context.resources.displayMetrics.density

        val style = config.style
        val imagePath = config.imagePath?.takeIf { File(it).isFile }
        val loadPhoto = imagePath != null && style != ArtStyle.POSTER
        val photo: Bitmap? = if (loadPhoto) {
            ArtPhotoStore.loadPreviewFromFile(imagePath!!, maxDimension = 1024)
        } else {
            null
        }
        val resolvedImagePath = if (loadPhoto && photo != null) imagePath else null
        val palette = if (resolvedImagePath != null && photo != null) {
            config.palette ?: ArtPaletteExtractor.extract(photo)
        } else {
            null
        }
        val effectiveConfig = ArtWidgetConfig(
            style = style,
            imagePath = resolvedImagePath,
            palette = palette
        )
        val model = ArtModelFactory.build(info, snapshot, effectiveConfig, style, nowMillis)

        val bitmap: Bitmap = try {
            ArtBitmapRenderer.render(context, model, widthDp, heightDp, density, compact, photo)
        } finally {
            if (photo != null && !photo.isRecycled) photo.recycle()
        }

        val layout = when (style) {
            ArtStyle.COVER -> R.layout.widget_next_lesson_art_cover
            ArtStyle.POSTER -> R.layout.widget_next_lesson_art_poster
            ArtStyle.EDITORIAL -> R.layout.widget_next_lesson_art_editorial
        }
        val views = RemoteViews(context.packageName, layout)
        views.setImageViewBitmap(R.id.art_image, bitmap)
        views.setContentDescription(R.id.art_image, ArtModelFactory.description(model))

        val countdownTarget = model.countdownTargetEpochMillis
        if (countdownTarget == null) {
            views.setViewVisibility(R.id.art_countdown, View.GONE)
        } else {
            val hasPhoto = resolvedImagePath != null && photo != null
            val posterInk = ArtStyleSpec.posterInkFor(model.subjectColor)
            val cdSize = ArtStyleSpec.countdownSizeDp(style, compact)
            val cdColor = ArtStyleSpec.countdownColor(model, hasPhoto = hasPhoto, posterInk = posterInk)
            views.setViewVisibility(R.id.art_countdown, View.VISIBLE)
            views.setTextViewTextSize(R.id.art_countdown, TypedValue.COMPLEX_UNIT_DIP, cdSize)
            views.setTextColor(R.id.art_countdown, cdColor)
            val remaining = (countdownTarget - nowMillis).coerceAtLeast(0L)
            val base = SystemClock.elapsedRealtime() + remaining
            val format = if (style == ArtStyle.POSTER && !compact) "%s" else "${model.countdownLabel} %s"
            views.setChronometer(R.id.art_countdown, base, format, true)
        }

        val focusDay = planDayForDate(model.focusDate ?: now.toLocalDate())
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(
                context = context,
                day = focusDay,
                requestCode = 20100 + (appWidgetId and 0x1FFF)
            )
        )
        return views
    }

    private fun planDayForDate(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Montag"
        DayOfWeek.TUESDAY -> "Dienstag"
        DayOfWeek.WEDNESDAY -> "Mittwoch"
        DayOfWeek.THURSDAY -> "Donnerstag"
        DayOfWeek.FRIDAY -> "Freitag"
        DayOfWeek.SATURDAY -> "Samstag"
        DayOfWeek.SUNDAY -> "Montag"
    }

    private const val DEFAULT_WIDTH_DP = 260f
    private const val DEFAULT_HEIGHT_DP = 170f
    private const val COMPACT_HEIGHT_THRESHOLD_DP = 160f
}
