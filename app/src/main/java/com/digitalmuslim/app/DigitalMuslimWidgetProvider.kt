package com.digitalmuslim.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, DigitalMuslimWidgetProvider::class.java))
                if (ids.isNotEmpty()) updateWidgets(context, manager, ids)
                scheduleTicker(context)
            }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateWidgets(context, manager, ids)
        scheduleTicker(context)
    }

    override fun onEnabled(context: Context) {
        scheduleTicker(context)
    }

    override fun onDisabled(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(tickPendingIntent(context))
    }

    private fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val data = getPrayerProgress(context, System.currentTimeMillis())
        val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val bengali = prefs.getString("language", "bn") == "bn"
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        val emergency = data.remainingMs <= EMERGENCY_MS
        val accent = if (emergency) 0xFFFF3B50.toInt() else 0xFF48F1E8.toInt()
        views.setImageViewBitmap(R.id.widget_ring_image, drawHudGauge(data.progress, emergency))
        views.setTextViewText(R.id.widget_progress_text, "${(data.progress * 100).toInt()}%")
        views.setTextColor(R.id.widget_progress_text, accent)
        views.setTextViewText(R.id.widget_status, if (emergency) {
            if (bengali) "জরুরি • ৫ মিনিটের কম" else "EMERGENCY • UNDER 5 MIN"
        } else {
            if (bengali) "লাইভ ওয়াক্ত কাউন্টডাউন" else "LIVE PRAYER INTERVAL"
        })
        views.setTextColor(R.id.widget_status, accent)
        views.setTextViewText(R.id.widget_next_label, if (bengali) "পরবর্তী ওয়াক্ত" else "NEXT PRAYER")
        views.setTextViewText(R.id.widget_next_prayer, prayerName(data.nextName, bengali))
        views.setTextViewText(R.id.widget_countdown, formatRemaining(data.remainingMs))
        views.setTextColor(R.id.widget_countdown, accent)
        views.setTextViewText(R.id.widget_interval, "${formatClock(data.startMs)}  ›  ${formatClock(data.endMs)}")
        views.setTextViewText(R.id.widget_footer, if (bengali) "সময় অতিক্রান্ত" else "ELAPSED TIME")
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    private fun getPrayerProgress(context: Context, now: Long): PrayerProgress {
        val prefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = (prefs.getString("lat", "22.19") ?: "22.19").toDoubleOrNull() ?: 22.19
        val lon = (prefs.getString("lon", "88.42") ?: "88.42").toDoubleOrNull() ?: 88.42
        val method = prefs.getString("method", "MWL") ?: "MWL"
        val hanafi = prefs.getBoolean("hanafi", true)
        val highRule = prefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val angles = when (method) {
            "ISNA" -> 15.0 to 15.0
            "EGYPT" -> 19.5 to 17.5
            "KARACHI" -> 18.0 to 18.0
            else -> 18.0 to 17.0
        }
        val events = mutableListOf<PrayerEvent>()
        for (offset in -1..2) {
            val day = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val values = calculatePrayerTimes(
                day.time, lat, lon, angles.first, angles.second,
                if (hanafi) 2.0 else 1.0, highRule
            )
            values.forEach { (name, raw) ->
                val key = when {
                    name == "Fajr" -> "fajr"
                    name == "Dhuhr" -> "dhuhr"
                    name.startsWith("Asr") -> "asr"
                    name == "Maghrib" -> "maghrib"
                    name == "Isha" -> "isha"
                    else -> null
                } ?: return@forEach
                val adjusted = adjustPrayerTime(raw, prefs.getInt("offset_$key", 0))
                val parsed = try { SimpleDateFormat("hh:mm a", Locale.US).parse(adjusted) } catch (_: Exception) { null }
                    ?: return@forEach
                val parsedCal = Calendar.getInstance().apply { time = parsed }
                val instant = Calendar.getInstance().apply {
                    timeInMillis = day.timeInMillis
                    set(Calendar.HOUR_OF_DAY, parsedCal.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, parsedCal.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                events.add(PrayerEvent(if (name.startsWith("Asr")) "Asr" else name, instant))
            }
        }
        val ordered = events.distinctBy { it.timeMs }.sortedBy { it.timeMs }
        val previous = ordered.lastOrNull { it.timeMs <= now }
        val next = ordered.firstOrNull { it.timeMs > now }
        if (previous != null && next != null && next.timeMs > previous.timeMs) {
            val total = next.timeMs - previous.timeMs
            val elapsed = (now - previous.timeMs).coerceIn(0L, total)
            return PrayerProgress(next.name, previous.timeMs, next.timeMs, next.timeMs - now, elapsed.toFloat() / total.toFloat())
        }
        val fallbackEnd = now + 60_000L
        return PrayerProgress("Fajr", now, fallbackEnd, 60_000L, 0f)
    }

    private fun drawHudGauge(progress: Float, emergency: Boolean): Bitmap {
        val size = 360
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = size / 2f
        val cy = size / 2f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 15f
            strokeCap = Paint.Cap.ROUND
            color = 0x553D7180
        }
        val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 15f
            strokeCap = Paint.Cap.ROUND
            color = if (emergency) 0xFFFF354D.toInt() else 0xFF42F4E5.toInt()
            setShadowLayer(12f, 0f, 0f, color)
        }
        val rect = RectF(48f, 48f, 312f, 312f)
        canvas.drawArc(rect, 135f, 270f, false, track)
        if (progress > 0f) canvas.drawArc(rect, 135f, 270f * progress.coerceIn(0f, 1f), false, active)
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.SQUARE
        }
        for (i in 0 until 49) {
            val angle = Math.toRadians(135.0 + i * (270.0 / 48.0))
            val inner = if (i % 4 == 0) 20f else 25f
            val outer = 36f
            tick.strokeWidth = if (i % 4 == 0) 4f else 2f
            tick.color = if (i / 48f <= progress) {
                if (emergency) 0xFFFF5265.toInt() else 0xFF72FFF1.toInt()
            } else 0x665A8995
            canvas.drawLine(
                cx + cos(angle).toFloat() * (132f - inner),
                cy + sin(angle).toFloat() * (132f - inner),
                cx + cos(angle).toFloat() * (132f - outer),
                cy + sin(angle).toFloat() * (132f - outer),
                tick
            )
        }
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = if (emergency) 0x99FF354D.toInt() else 0x9942F4E5.toInt()
        }
        canvas.drawCircle(cx, cy, 88f, core)
        return bitmap
    }

    private fun scheduleTicker(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setInexactRepeating(
            AlarmManager.RTC,
            System.currentTimeMillis() + 60_000L,
            60_000L,
            tickPendingIntent(context)
        )
    }

    private fun tickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DigitalMuslimWidgetProvider::class.java).setAction(ACTION_TICK)
        return PendingIntent.getBroadcast(
            context, 9317, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun prayerName(name: String, bengali: Boolean): String {
        if (!bengali) return name
        return when (name) {
            "Fajr" -> "ফজর"
            "Dhuhr" -> "যোহর"
            "Asr" -> "আসর"
            "Maghrib" -> "মাগরিব"
            "Isha" -> "ইশা"
            else -> name
        }
    }

    private fun formatRemaining(ms: Long): String {
        val seconds = ms.coerceAtLeast(0L) / 1000L
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, secs)
    }

    private fun formatClock(ms: Long): String = SimpleDateFormat("hh:mm a", Locale.US).format(Date(ms))

    private data class PrayerEvent(val name: String, val timeMs: Long)
    private data class PrayerProgress(
        val nextName: String, val startMs: Long, val endMs: Long,
        val remainingMs: Long, val progress: Float
    )

    companion object {
        private const val ACTION_TICK = "com.digitalmuslim.app.WIDGET_TICK"
        private const val EMERGENCY_MS = 5 * 60_000L
    }
}
