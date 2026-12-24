package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.monkee.iservplan.widget.WidgetUpdateManager
import com.monkee.iservplan.widget.WidgetUpdateScheduler

/**
 * Shared lifecycle for the four additional Art widgets. Each subclass has its own receiver
 * and provider metadata, so it appears as an independent entry in the launcher picker.
 * Each instance can store an optional photo via its configure activity; removing an
 * instance deletes that per-widget configuration and photo file.
 */
abstract class BaseArtVariantWidgetProvider : AppWidgetProvider() {
    protected abstract fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray)
    protected abstract fun updateOne(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        updateAll(appContext, appWidgetManager, appWidgetIds)
        WidgetUpdateScheduler.scheduleNext(appContext)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val appContext = context.applicationContext
        updateOne(appContext, appWidgetManager, appWidgetId)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateManager.refreshAll(context.applicationContext)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdateManager.refreshAll(context.applicationContext)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val appContext = context.applicationContext
        for (id in appWidgetIds) {
            ArtConfigStore.remove(appContext, id)
        }
    }
}

class TodayTimetableArtWidgetProvider : BaseArtVariantWidgetProvider() {
    override fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        TodayTimetableArtRenderer.updateAll(context, appWidgetManager, appWidgetIds)

    override fun updateOne(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) =
        TodayTimetableArtRenderer.update(context, appWidgetManager, appWidgetId)
}

class NextBreakArtWidgetProvider : BaseArtVariantWidgetProvider() {
    override fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        NextBreakArtRenderer.updateAll(context, appWidgetManager, appWidgetIds)

    override fun updateOne(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) =
        NextBreakArtRenderer.update(context, appWidgetManager, appWidgetId)
}

class SchoolAlarmArtWidgetProvider : BaseArtVariantWidgetProvider() {
    override fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        SchoolAlarmArtRenderer.updateAll(context, appWidgetManager, appWidgetIds)

    override fun updateOne(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) =
        SchoolAlarmArtRenderer.update(context, appWidgetManager, appWidgetId)
}

class WeeklyTimetableArtWidgetProvider : BaseArtVariantWidgetProvider() {
    override fun updateAll(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        WeeklyTimetableArtRenderer.updateAll(context, appWidgetManager, appWidgetIds)

    override fun updateOne(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) =
        WeeklyTimetableArtRenderer.update(context, appWidgetManager, appWidgetId)
}
