package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.widget.WidgetDataRepository
import com.monkee.iservplan.widget.WidgetSnapshot
import java.time.LocalDateTime
import java.time.ZoneId

internal typealias ArtVariantBuilder = (
    Context, WidgetSnapshot, PrefsManager, Int, Bundle, LocalDateTime, ZoneId, Long
) -> RemoteViews

/** Shared snapshot/update loop for the four Art variants; data logic stays in the engine. */
internal object ArtVariantRenderCore {
    fun updateAll(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        logTag: String,
        build: ArtVariantBuilder
    ) {
        val appContext = context.applicationContext
        if (appWidgetIds.isEmpty()) return
        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val snapshot = WidgetDataRepository.load(appContext, nowMillis = nowMillis)
        val prefs = PrefsManager(appContext)
        for (id in appWidgetIds) {
            runCatching {
                val options = appWidgetManager.getAppWidgetOptions(id)
                val views = build(appContext, snapshot, prefs, id, options, now, zone, nowMillis)
                appWidgetManager.updateAppWidget(id, views)
            }.onFailure { Log.w(logTag, "updateAll failed id=$id", it) }
        }
    }

    fun update(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        logTag: String,
        build: ArtVariantBuilder
    ) {
        val appContext = context.applicationContext
        val now = LocalDateTime.now()
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        runCatching {
            val snapshot = WidgetDataRepository.load(appContext, nowMillis = nowMillis)
            val prefs = PrefsManager(appContext)
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val views = build(appContext, snapshot, prefs, appWidgetId, options, now, zone, nowMillis)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }.onFailure { Log.w(logTag, "update failed id=$appWidgetId", it) }
    }
}
