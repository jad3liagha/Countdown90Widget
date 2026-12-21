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
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class CountdownWidgetProvider : AppWidgetProvider() {
    companion object {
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
        when (intent.action) {
            ACTION_UPDATE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> refresh(context)
        }
    }

    private fun createViews(context: Context): RemoteViews {
        val prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val selected = prefs.getString(MainActivity.KEY_SELECTED, "") ?: ""
        val array = try { JSONArray(prefs.getString(MainActivity.KEY_ITEMS, "[]")) } catch (_: Exception) { JSONArray() }
        var name = "عداد تنازلي"
        var start = System.currentTimeMillis()
        var end = start
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (obj.optString("id") == selected) {
                name = obj.optString("name", name)
                start = obj.optLong("start", start)
                end = obj.optLong("end", end)
                break
            }
        }
        val remaining = (end - System.currentTimeMillis()).coerceAtLeast(0L)
        val days = TimeUnit.MILLISECONDS.toDays(remaining)
        val hours = TimeUnit.MILLISECONDS.toHours(remaining) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(remaining) % 60
        val total = (end - start).coerceAtLeast(1L)
        val elapsed = (System.currentTimeMillis() - start).coerceIn(0L, total)
        val percent = (elapsed.toDouble() / total * 100).toInt()

        val views = RemoteViews(context.packageName, R.layout.countdown_widget)
        views.setTextViewText(R.id.countdown_title, if (remaining > 0) name else "$name • اكتمل")
        views.setTextViewText(R.id.days_value, days.toString())
        views.setTextViewText(R.id.hours_value, hours.toString().padStart(2, '0'))
        views.setTextViewText(R.id.minutes_value, minutes.toString().padStart(2, '0'))
        views.setTextViewText(R.id.seconds_value, seconds.toString().padStart(2, '0'))
        val openIntent = PendingIntent.getActivity(context, 91,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.countdown_title, openIntent)
        views.setOnClickPendingIntent(R.id.widget_root, openIntent)
        views.setTextViewText(R.id.widget_progress, "الإنجاز  $percent%")
        val endFormat = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault())
        views.setTextViewText(R.id.widget_end_date, "النهاية: " + endFormat.format(Date(end)))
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
