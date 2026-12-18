package com.zilsayac.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews

class ZilWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val status = ScheduleStorage.evaluateNow(context)
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId, status)
        }
        scheduleExactTransitionAlarm(context, status.nextTransitionEpochMillis)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, ZilWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val status = ScheduleStorage.evaluateNow(context)
        for (id in ids) {
            updateWidget(context, manager, id, status)
        }
        scheduleExactTransitionAlarm(context, status.nextTransitionEpochMillis)
    }

    companion object {
        const val ACTION_UPDATE = "com.zilsayac.app.ACTION_UPDATE_WIDGET"

        fun updateAllWidgets(context: Context) {
            val intent = Intent(context, ZilWidgetProvider::class.java).apply {
                action = ACTION_UPDATE
            }
            context.sendBroadcast(intent)
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            status: CurrentStatus
        ) {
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
            views.setTextColor(R.id.tv_widget_title, textColor)
            views.setTextColor(R.id.tv_widget_subtitle, subColor)
            views.setTextColor(R.id.ch_widget_countdown, textColor)
            views.setTextColor(R.id.tv_widget_static, textColor)
            views.setTextColor(R.id.tv_widget_unit, subColor)

            if (status.remainingMillis > 0L) {
                views.setViewVisibility(R.id.ch_widget_countdown, View.VISIBLE)
                views.setViewVisibility(R.id.tv_widget_static, View.GONE)
                views.setViewVisibility(R.id.tv_widget_unit, View.VISIBLE)

                // Canlı saniyeli geri sayım (Chronometer sistemi kendisi akıtır, pil harcamaz)
                val baseTime = SystemClock.elapsedRealtime() + status.remainingMillis
                views.setChronometer(R.id.ch_widget_countdown, baseTime, null, true)
                views.setChronometerCountDown(R.id.ch_widget_countdown, true)
                views.setTextViewText(R.id.tv_widget_unit, "dk:sn")
            } else {
                views.setViewVisibility(R.id.ch_widget_countdown, View.GONE)
                views.setViewVisibility(R.id.tv_widget_static, View.VISIBLE)
                views.setViewVisibility(R.id.tv_widget_unit, View.GONE)
                views.setTextViewText(R.id.tv_widget_static, "--:--")
            }

            val openIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun scheduleExactTransitionAlarm(context: Context, triggerAtEpochMillis: Long) {
            if (triggerAtEpochMillis <= System.currentTimeMillis()) return

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ZilWidgetProvider::class.java).apply {
                action = ACTION_UPDATE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 2001, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // 1 saniye tampon ekleyerek tam zil anında yeni aşamaya geçmesini garantile
            val targetMs = triggerAtEpochMillis + 500L

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMs, pendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMs, pendingIntent)
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMs, pendingIntent)
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMs, pendingIntent)
            } catch (_: Exception) {
            }
        }
    }
}
