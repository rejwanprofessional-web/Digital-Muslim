package com.digitalmuslim.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

private const val WIDGET_TICK = "com.digitalmuslim.app.WIDGET_TICK"

class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
        scheduleTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WIDGET_TICK) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DigitalMuslimWidgetProvider::class.java))
            ids.forEach { render(context, manager, it) }
            if (ids.isNotEmpty()) scheduleTick(context)
        }
    }

    override fun onEnabled(context: Context) {
        scheduleTick(context)
    }

    override fun onDisabled(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(tickPendingIntent(context))
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        val prefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = (prefs.getString("lat", "22.19") ?: "22.19").toDoubleOrNull() ?: 22.19
        val lon = (prefs.getString("lon", "88.42") ?: "88.42").toDoubleOrNull() ?: 88.42
        val method = prefs.getString("method", "MWL") ?: "MWL"
        val hanafi = prefs.getBoolean("hanafi", true)
        val rule = prefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val angles = when (method) {
            "ISNA" -> 15.0 to 15.0
            "EGYPT" -> 19.5 to 17.5
            "KARACHI" -> 18.0 to 18.0
            else -> 18.0 to 17.0
        }
        val now = System.currentTimeMillis()
        val events = mutableListOf<Pair<String, Long>>()
        val parser = SimpleDateFormat("hh:mm a", Locale.US)
        for (offset in -1..2) {
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
            val dayDate = day.time
            val times = calculatePrayerTimes(dayDate, lat, lon, angles.first, angles.second, if (hanafi) 2.0 else 1.0, rule)
            for ((name, raw) in times) {
                if (name == "Sunrise" || raw == "N/A") continue
                val key = when {
                    name == "Fajr" -> "fajr"
                    name == "Dhuhr" -> "dhuhr"
                    name.startsWith("Asr") -> "asr"
                    name == "Maghrib" -> "maghrib"
                    name == "Isha" -> "isha"
                    else -> continue
                }
                val adjusted = adjustPrayerTime(raw, prefs.getInt("offset_$key", 0))
                val parsed = parser.parse(adjusted) ?: continue
                val at = Calendar.getInstance().apply {
                    time = dayDate
                    set(Calendar.HOUR_OF_DAY, parsed.hours)
                    set(Calendar.MINUTE, parsed.minutes)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                events.add((if (name.startsWith("Asr")) "Asr" else name) to at)
            }
        }
        val sorted = events.distinctBy { it.second }.sortedBy { it.second }
        val previous = sorted.lastOrNull { it.second <= now }
        val next = sorted.firstOrNull { it.second > now }
        val bangla = context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("language", "bn") == "bn"
        if (previous == null || next == null) {
            views.setTextViewText(R.id.widget_next_prayer, if (bangla) "নামাজের সময় গণনা হচ্ছে" else "PRAYER DATA UNAVAILABLE")
            views.setTextViewText(R.id.widget_countdown, "--:--:--")
            views.setProgressBar(R.id.widget_progress, 1000, 0, false)
            manager.updateAppWidget(id, views)
            return
        }
        val total = max(1L, next.second - previous.second)
        val elapsed = (now - previous.second).coerceIn(0L, total)
        val progress = ((elapsed.toDouble() / total.toDouble()) * 1000.0).toInt().coerceIn(0, 1000)
        val remaining = max(0L, next.second - now)
        val hours = remaining / 3_600_000L
        val minutes = (remaining / 60_000L) % 60L
        val seconds = (remaining / 1_000L) % 60L
        val countdown = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        val emergency = remaining <= 5 * 60_000L
        val prayerName = when (next.first) {
            "Fajr" -> if (bangla) "ফজর" else "FAJR"
            "Dhuhr" -> if (bangla) "যোহর" else "DHUHR"
            "Asr" -> if (bangla) "আসর" else "ASR"
            "Maghrib" -> if (bangla) "মাগরিব" else "MAGHRIB"
            else -> if (bangla) "ইশা" else "ISHA"
        }
        val timeLabel = SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date(next.second))
        views.setTextViewText(R.id.widget_next_prayer, if (bangla) "পরবর্তী ওয়াক্ত  $prayerName" else "NEXT PRAYER  $prayerName")
        views.setTextViewText(R.id.widget_countdown, countdown)
        views.setTextViewText(R.id.widget_next_time, timeLabel)
        views.setTextViewText(R.id.widget_progress_label, if (emergency) {
            if (bangla) "জরুরি • ওয়াক্ত শুরু হতে ৫ মিনিটের কম" else "ALERT • UNDER 5 MINUTES"
        } else {
            if (bangla) "পরবর্তী ওয়াক্ত পর্যন্ত অগ্রগতি" else "INTERVAL PROGRESS"
        })
        views.setProgressBar(R.id.widget_progress, 1000, progress, false)
        val tint = if (emergency) Color.rgb(255, 55, 74) else Color.rgb(48, 235, 206)
        views.setInt(R.id.widget_progress, "setProgressTintList", android.content.res.ColorStateList.valueOf(tint))
        views.setTextColor(R.id.widget_countdown, tint)
        views.setTextColor(R.id.widget_progress_label, tint)
        val openIntent = Intent(context, MainActivity::class.java).putExtra("open_screen", "Prayer Times")
        val openPending = PendingIntent.getActivity(context, 7126, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
        manager.updateAppWidget(id, views)
    }

    private fun tickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DigitalMuslimWidgetProvider::class.java).setAction(WIDGET_TICK)
        return PendingIntent.getBroadcast(context, 7127, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun scheduleTick(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + 60_000L, tickPendingIntent(context))
    }
}
