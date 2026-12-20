package com.goodtech.countdown90

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import java.util.concurrent.TimeUnit

class CountdownWidgetProvider : AppWidgetProvider() {
    companion object {
        // 19 March 2027, 09:00 (UTC+03:00)
        private const val END_TIME = 1805436000000L
        private const val ACTION_UPDATE = "com.goodtech.countdown90.UPDATE"

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CountdownWidgetProvider::class.java))
            if (ids.isNotEmpty()) CountdownWidgetProvider().onUpdate(context, manager, ids)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, createViews(context)) }
        scheduleNext(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_UPDATE) refresh(context)
    }

    private fun createViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.countdown_widget)
        val remaining = (END_TIME - System.currentTimeMillis()).coerceAtLeast(0L)
        val days = TimeUnit.MILLISECONDS.toDays(remaining)
        val hours = TimeUnit.MILLISECONDS.toHours(remaining) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(remaining) % 60
        views.setTextViewText(R.id.days_value, days.toString())
        views.setTextViewText(R.id.hours_value, hours.toString().padStart(2, '0'))
        views.setTextViewText(R.id.minutes_value, minutes.toString().padStart(2, '0'))
        views.setTextViewText(R.id.seconds_value, seconds.toString().padStart(2, '0'))
        views.setTextViewText(R.id.countdown_title,
            if (remaining > 0) context.getString(R.string.countdown_title)
            else context.getString(R.string.finished_title))
        return views
    }

    private fun scheduleNext(context: Context) {
        val intent = Intent(context, CountdownWidgetProvider::class.java).apply { action = ACTION_UPDATE }
        val pending = PendingIntent.getBroadcast(context, 90, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + 60_000L, pending)
    }
}