package com.artem.liquidschedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll

object ScheduleAlarmScheduler {

    fun scheduleNextBell(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ScheduleWidgetReceiver::class.java).apply {
                action = "com.artem.liquidschedule.widget.ACTION_TICK"
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAtMillis = System.currentTimeMillis() + 60_000L
            alarmManager.set(AlarmManager.RTC, triggerAtMillis, pendingIntent)
        } catch (_: Exception) {
        }
    }

    suspend fun refreshWidgets(context: Context) {
        try {
            ScheduleGlanceWidget().updateAll(context)
        } catch (_: Exception) {
        }
    }
}
