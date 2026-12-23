package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.monkee.iservplan.R
import com.monkee.iservplan.widget.WidgetNavigation
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.time.LocalDateTime
import java.time.ZoneId

/** Renders "Nächste Pause Art". The native Chronometer sits bottom-left and shows "%s" digits. */
object NextBreakArtRenderer {
    private const val LOG_TAG = "NextBreakArtRenderer"
    private const val DEFAULT_WIDTH_DP = 220f
    private const val DEFAULT_HEIGHT_DP = 130f
    const val REQUEST_CODE_BASE = 21200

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
        val info = WidgetScheduleEngine.nextBreak(
            lessons = snapshot.lessons,
            now = now,
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val model = BreakArtModelFactory.build(info, snapshot, nowMillis)
        val viewport = artViewport(options, DEFAULT_WIDTH_DP, DEFAULT_HEIGHT_DP)
        val photo = config.loadPhotoBitmap()
        val hasPhoto = photo != null
        val bitmap: Bitmap = try {
            ArtBitmapSurface.render(
                viewport.widthDp, viewport.heightDp, context.resources.displayMetrics.density
            ) { canvas, w, h ->
                NextBreakArtPainter(context, w, h, viewport.tier).paint(canvas, model, photo = photo)
            }
        } finally {
            if (photo != null && !photo.isRecycled) photo.recycle()
        }
        val views = RemoteViews(context.packageName, R.layout.widget_break_art)
        views.setImageViewBitmap(R.id.art_image, bitmap)
        val description = artDescription(BreakArtModelFactory.description(model), hasPhoto)
        views.setContentDescription(R.id.art_image, description)

        val target = model.countdownTargetEpochMillis
        if (target == null) {
            views.setViewVisibility(R.id.art_countdown, View.GONE)
        } else {
            views.setViewVisibility(R.id.art_countdown, View.VISIBLE)
            val cdSize = BreakArtStyle.countdownSizeDp(viewport.widthDp, viewport.tier)
            views.setTextViewTextSize(R.id.art_countdown, TypedValue.COMPLEX_UNIT_DIP, cdSize)
            views.setTextColor(R.id.art_countdown, BreakArtStyle.COUNTDOWN)
            val remaining = (target - nowMillis).coerceAtLeast(0L)
            val base = SystemClock.elapsedRealtime() + remaining
            views.setChronometer(R.id.art_countdown, base, "%s", true)
        }

        val focusDay = planDayForArtDate(info.focusDate ?: now.toLocalDate())
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetNavigation.planPendingIntent(
                context = context,
                day = focusDay,
                requestCode = requestCode(appWidgetId)
            )
        )
        return views
    }
}
