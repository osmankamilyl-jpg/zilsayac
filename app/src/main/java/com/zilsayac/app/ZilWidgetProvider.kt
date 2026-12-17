package com.zilsayac.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import java.util.Calendar

class ZilWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextMinuteUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, ZilWidgetProvider::class.java))
        for (id in ids) {
            updateWidget(context, manager, id)
        }
        scheduleNextMinuteUpdate(context)
    }

    companion object {
        const val ACTION_UPDATE = "com.zilsayac.app.ACTION_UPDATE_WIDGET"

        fun updateAllWidgets(context: Context) {
            val intent = Intent(context, ZilWidgetProvider::class.java).apply {
                action = ACTION_UPDATE
            }
            context.sendBroadcast(intent)
        }

        fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val status = ScheduleStorage.evaluateNow(context)
            val views = RemoteViews(context.packageName, R.layout.widget_zil)

            val (bgRes, textColor, subColor) = when (status.state) {
                BellState.CLASS -> Triple(R.drawable.widget_bg_red, Color.WHITE, Color.parseColor("#FEE2E2"))
                BellState.RECESS -> Triple(R.drawable.widget_bg_green, Color.WHITE, Color.parseColor("#DCFCE7"))
                BellState.TEACHER -> Triple(R.drawable.widget_bg_yellow, Color.parseColor("#0F172A"), Color.parseColor("#334155"))
                BellState.OUTSIDE -> Triple(R.drawable.widget_bg_gray, Color.WHITE, Color.parseColor("#CBD5E1"))
            }

            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
            views.setTextViewText(R.id.tv_widget_title, status.title)
            views.setTextViewText(R.id.tv_widget_subtitle, status.subtitle)
            views.setTextViewText(
                R.id.tv_widget_countdown,
                if (status.minutesLeft > 0) "${status.minutesLeft}" else "--"
            )
            views.setTextColor(R.id.tv_widget_title, textColor)
            views.setTextColor(R.id.tv_widget_subtitle, subColor)
            views.setTextColor(R.id.tv_widget_countdown, textColor)
            views.setTextColor(R.id.tv_widget_unit, subColor)

            val openIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun scheduleNextMinuteUpdate(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ZilWidgetProvider::class.java).apply {
                action = ACTION_UPDATE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 1001, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val cal = Calendar.getInstance().apply {
                add(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 1)
                set(Calendar.MILLISECOND, 0)
            }

            try {
                alarmManager.set(AlarmManager.RTC, cal.timeInMillis, pendingIntent)
            } catch (_: Exception) {
            }
        }
    }
}
