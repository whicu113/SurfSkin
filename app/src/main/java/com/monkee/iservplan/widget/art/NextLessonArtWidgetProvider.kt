package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.monkee.iservplan.widget.WidgetUpdateManager
import com.monkee.iservplan.widget.WidgetUpdateScheduler

/**
 * Independent provider for "Nächste Stunde Art". Kept separate from the five classic providers
 * so their appearance and lifecycle stay untouched.
 */
class NextLessonArtWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        NextLessonArtRenderer.updateAll(context.applicationContext, appWidgetManager, appWidgetIds)
        WidgetUpdateScheduler.scheduleNext(context.applicationContext)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        NextLessonArtRenderer.update(context.applicationContext, appWidgetManager, appWidgetId)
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
