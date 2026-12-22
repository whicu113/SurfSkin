package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import com.monkee.iservplan.R
import com.monkee.iservplan.alarm.SchoolAlarmScheduler
import com.monkee.iservplan.data.PrefsManager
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

    fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ArtVariantRenderCore.updateAll(context, appWidgetManager, appWidgetIds, LOG_TAG) { ctx, snap, prefs, id, opts, now, zone, millis ->
            buildViews(ctx, snap, id, opts, now, zone, millis, prefs)
        }
    }

    fun update(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        ArtVariantRenderCore.update(context, appWidgetManager, appWidgetId, LOG_TAG) { ctx, snap, prefs, id, opts, now, zone, millis ->
            buildViews(ctx, snap, id, opts, now, zone, millis, prefs)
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
        prefs: PrefsManager = PrefsManager(context)
    ): RemoteViews {
        val info = WidgetScheduleEngine.alarmInfo(
            lessons = snapshot.lessons,
            now = now,
            alarmEnabled = prefs.alarmEnabled,
            leadMinutes = prefs.alarmLeadMinutes,
            exactAlarmAllowed = SchoolAlarmScheduler.canScheduleExactAlarms(context),
            alarmArmedInSystem = SchoolAlarmScheduler.isAlarmArmedInSystem(context),
            fullScreenAllowed = SchoolAlarmScheduler.canUseFullScreenIntent(context),
            zoneId = zoneId,
            wednesdayAbConfig = snapshot.wednesdayAbConfig,
            holidays = snapshot.holidays,
            hasCourses = snapshot.hasCourses,
            hasCache = snapshot.hasCache
        )
        val model = AlarmArtModelFactory.build(info, snapshot, nowMillis)
        val viewport = artViewport(options, DEFAULT_WIDTH_DP, DEFAULT_HEIGHT_DP)
        val bitmap = ArtBitmapSurface.render(
            viewport.widthDp, viewport.heightDp, context.resources.displayMetrics.density
        ) { canvas, w, h ->
            SchoolAlarmArtPainter(context, w, h, viewport.tier).paint(canvas, model)
        }
        val views = RemoteViews(context.packageName, R.layout.widget_alarm_art)
        views.setImageViewBitmap(R.id.art_image, bitmap)
        views.setContentDescription(R.id.art_image, AlarmArtModelFactory.description(model))
        views.setOnClickPendingIntent(R.id.widget_root, WidgetNavigation.alarmSettingsPendingIntent(context))
        return views
    }
}
