package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import com.monkee.iservplan.widget.WidgetDataRepository
import com.monkee.iservplan.widget.WidgetDemoMode
import com.monkee.iservplan.widget.WidgetSnapshot
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/** Loads the optional per-instance photo for an Art variant; null when none is configured. */
internal fun ArtWidgetConfig.loadPhotoBitmap(): Bitmap? =
    imagePath?.takeIf { File(it).isFile }?.let { ArtPhotoStore.loadPreviewFromFile(it, maxDimension = 1024) }

/** Appends the photo note to a widget description only when a photo is really painted. */
internal fun artDescription(base: String, hasPhoto: Boolean): String =
    base + if (hasPhoto) ", mit eigenem Foto" else ""

internal typealias ArtVariantBuilder = (
    Context, WidgetSnapshot, Int, Bundle, LocalDateTime, ZoneId, Long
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
        val clock = WidgetDemoMode.clock(appContext)
        val now = clock.now
        val zone = clock.zoneId
        val nowMillis = clock.nowMillis
        val snapshot = WidgetDataRepository.load(appContext, nowMillis = nowMillis)
        for (id in appWidgetIds) {
            runCatching {
                val options = appWidgetManager.getAppWidgetOptions(id)
                val views = build(appContext, snapshot, id, options, now, zone, nowMillis)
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
        val clock = WidgetDemoMode.clock(appContext)
        val now = clock.now
        val zone = clock.zoneId
        val nowMillis = clock.nowMillis
        runCatching {
            val snapshot = WidgetDataRepository.load(appContext, nowMillis = nowMillis)
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val views = build(appContext, snapshot, appWidgetId, options, now, zone, nowMillis)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }.onFailure { Log.w(logTag, "update failed id=$appWidgetId", it) }
    }
}
