package com.monkee.iservplan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * Shared AppWidgetProvider lifecycle. Each subclass appears as an independent entry in the
 * Android launcher widget picker thanks to its own receiver and appwidget-provider metadata.
 */
abstract class BaseWidgetProvider : AppWidgetProvider() {

    protected abstract val widgetKind: WidgetKind

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.updateAll(context.applicationContext, appWidgetManager, appWidgetIds, widgetKind)
        WidgetUpdateScheduler.scheduleNext(context.applicationContext)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetRenderer.update(context.applicationContext, appWidgetManager, appWidgetId, widgetKind)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateManager.refreshAll(context.applicationContext)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        // refreshAll re-schedules if another widget kind still exists, otherwise it cancels.
        WidgetUpdateManager.refreshAll(context.applicationContext)
    }
}

class NextLessonWidgetProvider : BaseWidgetProvider() {
    override val widgetKind: WidgetKind = WidgetKind.NEXT_LESSON
}

class TodayTimetableWidgetProvider : BaseWidgetProvider() {
    override val widgetKind: WidgetKind = WidgetKind.TODAY_TIMETABLE
}

class NextBreakWidgetProvider : BaseWidgetProvider() {
    override val widgetKind: WidgetKind = WidgetKind.NEXT_BREAK
}

class SchoolAlarmWidgetProvider : BaseWidgetProvider() {
    override val widgetKind: WidgetKind = WidgetKind.SCHOOL_ALARM
}

class WeeklyTimetableWidgetProvider : BaseWidgetProvider() {
    override val widgetKind: WidgetKind = WidgetKind.WEEKLY_TIMETABLE
}
