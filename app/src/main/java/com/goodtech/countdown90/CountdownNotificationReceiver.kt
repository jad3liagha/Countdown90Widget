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
        const val CHANNEL_ID = "countdown_milestones"
        private const val KEY_SCHEDULED_IDS = "scheduled_notification_ids"
        private val ALERT_KINDS = intArrayOf(1, 2, 3, 4)

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val existing = manager.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    manager.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "تنبيهات العدادات",
                            NotificationManager.IMPORTANCE_DEFAULT
                        ).apply {
                            description = "تنبيهات مراحل العد التنازلي"
                        }
                    )
                }
            }
        }

        fun canPostNotifications(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) return false

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = manager.getNotificationChannel(CHANNEL_ID)
                if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            return true
        }

        fun scheduleAll(context: Context) {
            val prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
            val array = try {
                JSONArray(prefs.getString(MainActivity.KEY_ITEMS, "[]"))
            } catch (_: Exception) {
                JSONArray()
            }

            val items = mutableListOf<Triple<String, Long, Pair<String, Long>>>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name", "عدادك")
                val start = obj.optLong("start")
                val end = obj.optLong("end")
                if (id.isNotBlank() && end > start) {
                    items.add(Triple(id, start, name to end))
                }
            }

            val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet())?.toSet() ?: emptySet()
            val currentIds = items.map { it.first }.toSet()
            // Remove all previously registered alarms first. This also cleans deleted and edited counters.
            (previousIds + currentIds).forEach { id ->
                ALERT_KINDS.forEach { kind -> cancelAlarm(context, id, kind) }
            }

            ensureChannel(context)
            val enabled = prefs.getBoolean("notifications_enabled", false)
            if (!enabled || !canPostNotifications(context)) {
                prefs.edit().remove(KEY_SCHEDULED_IDS).commit()
                return
            }

            val now = System.currentTimeMillis()
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val scheduledIds = linkedSetOf<String>()

            items.forEach { item ->
                val id = item.first
                val start = item.second
                val name = item.third.first
                val end = item.third.second
                val midpoint = start + (end - start) / 2L
                val milestones = listOf(
                    Triple(1, end - TimeUnit.DAYS.toMillis(7), "بقيت 7 أيام على نهاية «$name»"),
                    Triple(2, end - TimeUnit.DAYS.toMillis(1), "بقي يوم واحد على نهاية «$name»"),
                    Triple(3, midpoint, "وصلت إلى منتصف مدة «$name»"),
                    Triple(4, end, "انتهى العد التنازلي «$name»")
                )

                milestones.forEach { (kind, at, message) ->
                    if (at > now) {
                        val pending = alertPendingIntent(context, id, name, kind, message)
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                    }
                }
                scheduledIds.add(id)
            }

            prefs.edit().putStringSet(KEY_SCHEDULED_IDS, scheduledIds).commit()
        }

        private fun requestCode(id: String, kind: Int): Int =
            (id.hashCode() * 31 + kind) and 0x7fffffff

        private fun alertIntent(context: Context, id: String, kind: Int): Intent =
            Intent(context, CountdownNotificationReceiver::class.java).apply {
                action = ACTION_ALERT
                data = android.net.Uri.parse("countdown://$id/$kind")
            }

        private fun alertPendingIntent(
            context: Context, id: String, name: String, kind: Int, message: String
        ): PendingIntent {
            val intent = alertIntent(context, id, kind).apply {
                putExtra("countdown_id", id)
                putExtra("countdown_name", name)
                putExtra("alert_message", message)
                putExtra("alert_kind", kind)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode(id, kind),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun cancelAlarm(context: Context, id: String, kind: Int) {
            val pending = PendingIntent.getBroadcast(
                context,
                requestCode(id, kind),
                alertIntent(context, id, kind),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(pending)
            pending.cancel()
        }

        private fun targetAt(kind: Int, start: Long, end: Long): Long {
            return when (kind) {
                1 -> end - TimeUnit.DAYS.toMillis(7)
                2 -> end - TimeUnit.DAYS.toMillis(1)
                3 -> start + (end - start) / 2L
                else -> end
            }
        }

        private fun showNotification(context: Context, intent: Intent) {
            ensureChannel(context)
            if (!canPostNotifications(context)) return

            val title = intent.getStringExtra("countdown_name") ?: "عدادك"
            val message = intent.getStringExtra("alert_message") ?: "لديك تنبيه جديد"
            val id = intent.getStringExtra("countdown_id") ?: return
            val kind = intent.getIntExtra("alert_kind", 1)
            val openIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context, 701, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                android.app.Notification.Builder(context, CHANNEL_ID)
            } else {
                android.app.Notification.Builder(context)
                    .setPriority(android.app.Notification.PRIORITY_DEFAULT)
            }

            val notification = builder
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(android.app.Notification.BigTextStyle().bigText(message))
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .build()

            try {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(id.hashCode() xor kind, notification)
            } catch (_: SecurityException) {
                // Permission may be revoked between the permission check and notify().
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> scheduleAll(context)

            ACTION_ALERT -> {
                val prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                if (!prefs.getBoolean("notifications_enabled", false) || !canPostNotifications(context)) return

                val id = intent.getStringExtra("countdown_id") ?: return
                val kind = intent.getIntExtra("alert_kind", 0)
                val array = try {
                    JSONArray(prefs.getString(MainActivity.KEY_ITEMS, "[]"))
                } catch (_: Exception) {
                    JSONArray()
                }
                var matchedStart = 0L
                var matchedEnd = 0L
                var found = false
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    if (obj.optString("id") == id) {
                        matchedStart = obj.optLong("start")
                        matchedEnd = obj.optLong("end")
                        found = matchedEnd > matchedStart
                        break
                    }
                }
                if (!found || kind !in ALERT_KINDS) return

                // Ignore stale alarms left over from an older version of the counter.
                if (System.currentTimeMillis() < targetAt(kind, matchedStart, matchedEnd)) return
                showNotification(context, intent)
            }
        }
    }
}