package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.RemoteViews
import com.monkee.iservplan.R
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.widget.WidgetDemoMode
import com.monkee.iservplan.widget.WidgetNavigation
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.time.LocalDateTime
import java.time.ZoneId

/** Renders "Schulwecker Art". Alarm state comes unchanged from [WidgetScheduleEngine.alarmInfo]. */
object SchoolAlarmArtRenderer {
    private const val LOG_TAG = "SchoolAlarmArtRenderer"
    private const val DEFAULT_WIDTH_DP = 180f
    private const val DEFAULT_HEIGHT_DP = 130f
    private const val ONE_BY_ONE_MAX_WIDTH_DP = 100f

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
        val alarm = WidgetDemoMode.alarmInputs(context) { PrefsManager(context) }
        val info = WidgetScheduleEngine.alarmInfo(
            lessons = snapshot.lessons,
            now = now,
            alarmEnabled = alarm.alarmEnabled,
            leadMinutes = alarm.leadMinutes,
            exactAlarmAllowed = alarm.exactAlarmAllowed,
            alarmArmedInSystem = alarm.alarmArmedInSystem,
            fullScreenAllowed = alarm.fullScreenAllowed,
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val style = config.style
        val model = AlarmArtModelFactory.build(
            info = info,
            snapshot = snapshot,
            nowMillis = nowMillis,
            style = style,
            now = now,
            zoneId = zoneId,
            leadMinutes = alarm.leadMinutes,
            alarmEnabled = alarm.alarmEnabled,
            exactAlarmAllowed = alarm.exactAlarmAllowed,
            alarmArmedInSystem = alarm.alarmArmedInSystem
        )
        val viewport = artViewport(options, DEFAULT_WIDTH_DP, DEFAULT_HEIGHT_DP)
        val iconOnly = viewport.widthDp < ONE_BY_ONE_MAX_WIDTH_DP
        // Poster deliberately stays a flat signal field without a photo, in every size.
        val photo = if (style == ArtStyle.POSTER) null else config.loadPhotoBitmap()
        val hasPhoto = photo != null
        val bitmap: Bitmap = try {
            ArtBitmapSurface.render(
                viewport.widthDp, viewport.heightDp, context.resources.displayMetrics.density
            ) { canvas, w, h ->
                SchoolAlarmArtPainter(context, w, h, viewport.tier).paint(canvas, model, photo)
            }
        } finally {
            if (photo != null && !photo.isRecycled) photo.recycle()
        }
        val views = RemoteViews(context.packageName, R.layout.widget_alarm_art)
        views.setImageViewBitmap(R.id.art_image, bitmap)
        val description = if (iconOnly) {
            AlarmArtModelFactory.iconDescription(model)
        } else {
            artDescription(AlarmArtModelFactory.description(model), hasPhoto)
        }
        views.setContentDescription(R.id.art_image, description)
        views.setOnClickPendingIntent(R.id.widget_root, WidgetNavigation.alarmSettingsPendingIntent(context))
        return views
    }
}
