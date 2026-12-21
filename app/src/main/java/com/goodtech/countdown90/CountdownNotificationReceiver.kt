package com.goodtech.countdown90

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import java.util.concurrent.TimeUnit

class CountdownNotificationReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_ALERT = "com.goodtech.countdown90.COUNTDOWN_ALERT"
        private const val CHANNEL_ID = "countdown_milestones"

        fun scheduleAll(context: Context) {
            val prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean("notifications_enabled", false)) return
            val array = try { JSONArray(prefs.getString(MainActivity.KEY_ITEMS, "[]")) } catch (_: Exception) { JSONArray() }
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                schedule(context, obj.optString("id"), obj.optString("name", "عدادك"), obj.optLong("start"), obj.optLong("end"))
            }
        }

        fun schedule(context: Context, id: String, name: String, start: Long, end: Long) {
            val now = System.currentTimeMillis()
            val midpoint = start + (end - start) / 2L
            val alerts = listOf(
                Triple(1, end - TimeUnit.DAYS.toMillis(7), "بقيت 7 أيام على نهاية «$name»"),
                Triple(2, end - TimeUnit.DAYS.toMillis(1), "بقي يوم واحد على نهاية «$name»"),
                Triple(3, midpoint, "وصلت إلى منتصف مدة «$name»"),
                Triple(4, end, "انتهى العد التنازلي «$name»")
            )
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alerts.forEach { (kind, at, message) ->
                val requestCode = (id.hashCode() * 31 + kind) and 0x7fffffff
                val intent = Intent(context, CountdownNotificationReceiver::class.java).apply {
                    action = ACTION_ALERT
                    data = android.net.Uri.parse("countdown://$id/$kind")
                    putExtra("countdown_id", id)
                    putExtra("countdown_name", name)
                    putExtra("alert_message", message)
                    putExtra("alert_kind", kind)
                }
                val pending = PendingIntent.getBroadcast(context, requestCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                if (at > now) alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                else alarm.cancel(pending)
            }
        }

        private fun showNotification(context: Context, intent: Intent) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, "تنبيهات العدادات", NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "تنبيهات مراحل العد التنازلي" })
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
            val open = PendingIntent.getActivity(context, 701, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val title = intent.getStringExtra("countdown_name") ?: "عدادك"
            val message = intent.getStringExtra("alert_message") ?: "لديك تنبيه جديد"
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                android.app.Notification.Builder(context, CHANNEL_ID) else android.app.Notification.Builder(context)
            val notification = builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title).setContentText(message).setStyle(android.app.Notification.BigTextStyle().bigText(message))
                .setContentIntent(open).setAutoCancel(true).build()
            manager.notify(intent.getIntExtra("alert_kind", 1) + title.hashCode(), notification)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> scheduleAll(context)
            ACTION_ALERT -> {
                val prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                if (!prefs.getBoolean("notifications_enabled", false)) return
                val id = intent.getStringExtra("countdown_id") ?: return
                val array = try { JSONArray(prefs.getString(MainActivity.KEY_ITEMS, "[]")) } catch (_: Exception) { JSONArray() }
                var exists = false
                for (i in 0 until array.length()) if (array.optJSONObject(i)?.optString("id") == id) exists = true
                if (exists) showNotification(context, intent)
            }
        }
    }
}
