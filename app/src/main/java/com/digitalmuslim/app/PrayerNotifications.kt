package com.digitalmuslim.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val PRAYER_ALARM_ACTION = "com.digitalmuslim.app.PRAYER_ALARM"
private const val CHANNEL_SOUND = "prayer_alerts_sound"
private const val CHANNEL_SILENT = "prayer_alerts_silent"

object PrayerNotificationScheduler {
    fun cancel(context: Context) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).setAction(PRAYER_ALARM_ACTION)
        val pending = PendingIntent.getBroadcast(context, 7123, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
    }

    fun scheduleNext(context: Context) {
        val prefs = context.getSharedPreferences("prayer_notifications", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", false)) return
        val location = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = (location.getString("lat", "22.19") ?: "22.19").toDoubleOrNull() ?: 22.19
        val lon = (location.getString("lon", "88.42") ?: "88.42").toDoubleOrNull() ?: 88.42
        val method = location.getString("method", "MWL") ?: "MWL"
        val hanafi = location.getBoolean("hanafi", true)
        val highLatitudeRule = location.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val angles = when (method) {
            "ISNA" -> 15.0 to 15.0
            "EGYPT" -> 19.5 to 17.5
            "KARACHI" -> 18.0 to 18.0
            else -> 18.0 to 17.0
        }
        val now = System.currentTimeMillis()
        val prayers = setOf("Fajr", "Dhuhr", "Asr (Hanafi)", "Asr (Standard)", "Maghrib", "Isha")
        var next: Pair<String, Long>? = null
        for (offset in 0..1) {
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
            val values = calculatePrayerTimes(day.time, lat, lon, angles.first, angles.second, if (hanafi) 2.0 else 1.0, highLatitudeRule)
            for ((name, rawValue) in values) {
                if (name !in prayers || rawValue == "N/A") continue
                val key = when { name == "Fajr" -> "fajr"; name == "Dhuhr" -> "dhuhr"; name.startsWith("Asr") -> "asr"; name == "Maghrib" -> "maghrib"; name == "Isha" -> "isha"; else -> "" }
                val value = adjustPrayerTime(rawValue, location.getInt("offset_$key", 0))
                val parsed = SimpleDateFormat("hh:mm a", Locale.US).parse(value) ?: continue
                val at = Calendar.getInstance().apply {
                    time = day.time
                    set(Calendar.HOUR_OF_DAY, parsed.hours)
                    set(Calendar.MINUTE, parsed.minutes)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (at > now && (next == null || at < next!!.second)) next = (if (name.startsWith("Asr")) "Asr" else name) to at
            }
            if (next != null) break
        }
        val selected = next ?: return
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
            .setAction(PRAYER_ALARM_ACTION)
            .putExtra("prayer_name", selected.first)
            .putExtra("prayer_time", selected.second)
        val pending = PendingIntent.getBroadcast(context, 7123, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarm.canScheduleExactAlarms()) {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, selected.second, pending)
            } else {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, selected.second, pending)
            }
        } catch (_: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, selected.second, pending)
        }
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PRAYER_ALARM_ACTION) return
        val prefs = context.getSharedPreferences("prayer_notifications", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", false)) return
        val prayer = intent.getStringExtra("prayer_name") ?: "Prayer"
        val bangla = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("language", "bn") == "bn"
        val sound = prefs.getBoolean("sound", true)
        val adhanUri = prefs.getString("adhan_uri", null)
        val playAdhan = prefs.getBoolean("adhan_enabled", false) && !adhanUri.isNullOrBlank()
        if (playAdhan) {
            val serviceIntent = Intent(context, AdhanPlaybackService::class.java).putExtra("audio_uri", adhanUri)
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent) else context.startService(serviceIntent)
            } catch (_: Exception) { }
        }
        val channelId = if (sound && !playAdhan) CHANNEL_SOUND else CHANNEL_SILENT
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel(context, manager, channelId, sound)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId) else Notification.Builder(context)
        val title = if (bangla) "নামাজের সময় হয়েছে" else "Prayer time"
        val body = if (bangla) "$prayer-এর সময় হয়েছে।" else "It is time for $prayer."
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_HIGH)
            .build()
        manager.notify(7124, notification)
        PrayerNotificationScheduler.scheduleNext(context)
    }

    private fun createChannel(context: Context, manager: NotificationManager, id: String, sound: Boolean) {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(id, if (sound) "Prayer alerts with alarm sound" else "Prayer alerts", NotificationManager.IMPORTANCE_HIGH)
            if (sound) {
                channel.setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                )
            } else channel.setSound(null, null)
            manager.createNotificationChannel(channel)
        }
    }
}

class PrayerBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
            PrayerNotificationScheduler.scheduleNext(context)
        }
    }
}
