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
        val live = PrayerTimeEngine.getLiveState(context) ?: return
        val nextAt = live.nextEntry.timestampMs ?: return
        val nextName = live.nextEntry.labelEn
        val selected = nextName to nextAt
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
        val lang = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("language", "en") ?: "en"
        val localizedPrayer = prayerNameForNotification(prayer, lang)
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
        createChannel(context, manager, channelId, sound, lang)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId) else Notification.Builder(context)
        val title = when (lang) {
            "bn" -> "নামাজের সময় হয়েছে"
            "ur" -> "نماز کا وقت ہو گیا ہے"
            else -> "Prayer time"
        }
        val body = when (lang) {
            "bn" -> "$localizedPrayer-এর সময় হয়েছে।"
            "ur" -> "$localizedPrayer کا وقت ہو گیا ہے۔"
            else -> "It is time for $localizedPrayer."
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_HIGH)
            .build()
        manager.notify(7124, notification)
        PrayerNotificationScheduler.scheduleNext(context)
    }

    private fun prayerNameForNotification(rawName: String, lang: String): String {
        val key = rawName.lowercase(Locale.US)
        return when (lang) {
            "bn" -> when {
                key.startsWith("fajr") -> "ফজর"
                key.startsWith("sunrise") -> "সূর্যোদয়"
                key.startsWith("dhuhr") -> "যোহর"
                key.startsWith("asr") -> "আসর"
                key.startsWith("maghrib") -> "মাগরিব"
                key.startsWith("isha") -> "ইশা"
                else -> rawName
            }
            "ur" -> when {
                key.startsWith("fajr") -> "فجر"
                key.startsWith("sunrise") -> "طلوعِ آفتاب"
                key.startsWith("dhuhr") -> "ظہر"
                key.startsWith("asr") -> "عصر"
                key.startsWith("maghrib") -> "مغرب"
                key.startsWith("isha") -> "عشاء"
                else -> rawName
            }
            else -> rawName
        }
    }

    private fun createChannel(context: Context, manager: NotificationManager, id: String, sound: Boolean, lang: String) {
        if (Build.VERSION.SDK_INT >= 26) {
            val channelName = when (lang) {
                "bn" -> if (sound) "অ্যালার্ম শব্দসহ নামাজের অ্যালার্ট" else "নামাজের অ্যালার্ট"
                "ur" -> if (sound) "الارم آواز کے ساتھ نماز کے اعلانات" else "نماز کے اعلانات"
                else -> if (sound) "Prayer alerts with alarm sound" else "Prayer alerts"
            }
            val channel = NotificationChannel(id, channelName, NotificationManager.IMPORTANCE_HIGH)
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
