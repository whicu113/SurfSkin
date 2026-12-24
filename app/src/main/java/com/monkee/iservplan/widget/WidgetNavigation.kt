package com.monkee.iservplan.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.monkee.iservplan.MainActivity
import com.monkee.iservplan.data.communication.CommunicationDestinations

/**
 * Deep links from launcher widgets into existing SurfSkin destinations.
 * PendingIntents are explicit and work even when SurfSkin is not running.
 */
object WidgetDestinations {
    const val PLAN = "widget_plan"
    const val ALARM_SETTINGS = "widget_alarm_settings"

    const val EXTRA_PLAN_DAY = "widget_plan_day"
    const val EXTRA_WIDGET_ID = "widget_id"

    const val ACTION_REFRESH = "com.monkee.iservplan.widget.REFRESH"
}

object WidgetNavigation {

    fun planPendingIntent(
        context: Context,
        day: String? = null,
        requestCode: Int = 6100
    ): PendingIntent {
        val dayKey = day?.trim().orEmpty().ifBlank { "today" }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.monkee.iservplan.action.OPEN_PLAN"
            data = Uri.parse("surfskin://widget/plan/${Uri.encode(dayKey)}")
            putExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION, WidgetDestinations.PLAN)
            if (day?.isNotBlank() == true) {
                putExtra(WidgetDestinations.EXTRA_PLAN_DAY, day.trim())
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun dayPendingIntent(context: Context, day: String): PendingIntent {
        val key = day.trim().ifBlank { "today" }
        return planPendingIntent(
            context = context,
            day = key,
            requestCode = 6100 + (key.lowercase().hashCode() and 0x0FFF)
        )
    }

    fun alarmSettingsPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.monkee.iservplan.action.OPEN_ALARM_SETTINGS"
            data = Uri.parse("surfskin://widget/alarm-settings")
            putExtra(CommunicationDestinations.EXTRA_OPEN_DESTINATION, WidgetDestinations.ALARM_SETTINGS)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            6201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun refreshPendingIntent(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetUpdateReceiver::class.java).apply {
            action = WidgetDestinations.ACTION_REFRESH
            data = Uri.parse("surfskin://widget/refresh/$widgetId")
            putExtra(WidgetDestinations.EXTRA_WIDGET_ID, widgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            6400,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
