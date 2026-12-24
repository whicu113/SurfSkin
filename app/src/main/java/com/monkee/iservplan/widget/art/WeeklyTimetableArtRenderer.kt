package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.RemoteViews
import com.monkee.iservplan.R
import com.monkee.iservplan.widget.WidgetNavigation
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.time.LocalDateTime
import java.time.ZoneId

/** Renders "Wochenplan Art". Days come unchanged from [WidgetScheduleEngine.weeklyTimetable]. */
object WeeklyTimetableArtRenderer {
    private const val LOG_TAG = "WeeklyTimetableArtRenderer"
    private const val DEFAULT_WIDTH_DP = 250f
    private const val DEFAULT_HEIGHT_DP = 180f
    const val REQUEST_CODE_BASE = 21300

    internal fun requestCode(appWidgetId: Int): Int = REQUEST_CODE_BASE + (appWidgetId and 0x1FFF)

    fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ArtVariantRenderCore.updateAll(context, appWidgetManager, appWidgetIds, LOG_TAG) { ctx, snap, id, opts, now, zone, millis ->
            buildViews(ctx, snap, id, opts, now, zone, millis)
        }
    }

    fun update(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        ArtVariantRenderCore.update(context, appWidgetManager, appWidgetId, LOG_TAG) { ctx, snap, id, opts, now, zone, millis ->
            buildViews(ctx, snap, id, opts, now, zone, millis)
        }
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
        val today = now.toLocalDate()
        val data = WidgetScheduleEngine.weeklyTimetable(
            lessons = snapshot.lessons,
            now = today,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val model = WeekArtModelFactory.build(data, snapshot, today, nowMillis)
        val viewport = artViewport(options, DEFAULT_WIDTH_DP, DEFAULT_HEIGHT_DP)
        val photo = config.loadPhotoBitmap()
        val hasPhoto = photo != null
        val bitmap: Bitmap = try {
            ArtBitmapSurface.render(
                viewport.widthDp, viewport.heightDp, context.resources.displayMetrics.density
            ) { canvas, w, h ->
                WeeklyTimetableArtPainter(context, w, h, viewport.tier).paint(canvas, model, photo)
            }
        } finally {
            if (photo != null && !photo.isRecycled) photo.recycle()
        }
        val views = RemoteViews(context.packageName, R.layout.widget_week_art)
        views.setImageViewBitmap(R.id.art_image, bitmap)
        val description = artDescription(WeekArtModelFactory.description(model), hasPhoto)
        views.setContentDescription(R.id.art_image, description)
        val day = planDayForArtDate(today)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(
                context = context,
                day = day,
                requestCode = requestCode(appWidgetId)
            )
        )
        return views
    }
}
