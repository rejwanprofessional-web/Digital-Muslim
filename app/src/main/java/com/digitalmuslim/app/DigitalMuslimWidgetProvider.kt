package com.digitalmuslim.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.util.Log
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

private const val TAG = "DigitalMuslimWidget"
private const val WIDGET_TICK = "com.digitalmuslim.app.WIDGET_TICK"
private const val DEFAULT_LAT = 22.19
private const val DEFAULT_LON = 88.42
private const val EMERGENCY_WINDOW_MS = 5 * 60_000L

internal data class WidgetPrayerSummary(
    val currentName: String,
    val nextName: String,
    val nextStartMs: Long,
    val progressPercent: Int,
    val activeSegments: Int,
    val remainingMs: Long,
    val countdown: String,
    val isEmergency: Boolean
)

internal object WidgetRenderHelper {
    fun sanitizeCoordinate(raw: String?, fallback: Double, min: Double, max: Double): Double {
        val parsed = raw?.trim()?.toDoubleOrNull() ?: return fallback
        return if (parsed.isFinite() && parsed in min..max) parsed else fallback
    }

    fun formatTemperature(raw: String?): String {
        val cleaned = raw?.trim().orEmpty()
        return if (cleaned.isNotEmpty() && cleaned.toDoubleOrNull()?.isFinite() == true) {
            "$cleaned°"
        } else {
            "--°"
        }
    }

    fun computeSummary(events: List<Pair<String, Long>>, nowMs: Long): WidgetPrayerSummary? {
        if (events.isEmpty()) return null
        val sorted = events.distinctBy { it.second }.sortedBy { it.second }
        val previous = sorted.lastOrNull { it.second <= nowMs } ?: return null
        val next = sorted.firstOrNull { it.second > nowMs } ?: return null
        val total = max(1L, next.second - previous.second)
        val elapsed = (nowMs - previous.second).coerceIn(0L, total)
        val progress = ((elapsed.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val activeSegments = ((progress / 100.0) * 12.0).toInt().coerceIn(0, 12)
        val remaining = max(0L, next.second - nowMs)
        val hours = remaining / 3_600_000L
        val minutes = (remaining / 60_000L) % 60L
        val seconds = (remaining / 1_000L) % 60L
        val countdown = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        val emergency = remaining <= EMERGENCY_WINDOW_MS
        return WidgetPrayerSummary(
            currentName = previous.first,
            nextName = next.first,
            nextStartMs = next.second,
            progressPercent = progress,
            activeSegments = activeSegments,
            remainingMs = remaining,
            countdown = countdown,
            isEmergency = emergency
        )
    }

    fun prayerLabel(name: String, bangla: Boolean): String = when (name) {
        "Fajr" -> if (bangla) "ফজর" else "FAJR"
        "Dhuhr" -> if (bangla) "যোহর" else "DHUHR"
        "Asr" -> if (bangla) "আসর" else "ASR"
        "Maghrib" -> if (bangla) "মাগরিব" else "MAGHRIB"
        else -> if (bangla) "ইশা" else "ISHA"
    }

    fun parseEventsSafely(
        nowMs: Long,
        lat: Double,
        lon: Double,
        fajrAngle: Double,
        ishaAngle: Double,
        asrFactor: Double,
        highLatitudeRule: String,
        offsetForKey: (String) -> Int
    ): List<Pair<String, Long>> {
        val events = mutableListOf<Pair<String, Long>>()
        val parser = SimpleDateFormat("hh:mm a", Locale.US)
        for (offset in -1..2) {
            val day = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dayDate = day.time
            val times = try {
                calculatePrayerTimes(
                    dayDate,
                    lat,
                    lon,
                    fajrAngle,
                    ishaAngle,
                    asrFactor,
                    highLatitudeRule
                )
            } catch (_: Exception) {
                continue
            }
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
                val parsed = try {
                    val adjusted = adjustPrayerTime(raw, offsetForKey(key))
                    synchronized(parser) { parser.parse(adjusted) }
                } catch (_: Exception) {
                    null
                } ?: continue
                val parsedCal = Calendar.getInstance().apply { time = parsed }
                val at = (day.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, parsedCal.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, parsedCal.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                events.add((if (name.startsWith("Asr")) "Asr" else name) to at)
            }
        }
        return events
    }
}

class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { renderSafely(context, manager, it) }
        scheduleTick(context)
        refreshWeatherIfNeeded(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action in HANDLED_ACTIONS) {
            try {
                if (action == ACTION_LOCATION_CHANGED) {
                    context.getSharedPreferences("widget_weather", Context.MODE_PRIVATE)
                        .edit()
                        .putLong("updated_at", 0L)
                        .apply()
                }
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, DigitalMuslimWidgetProvider::class.java)
                )
                ids.forEach { renderSafely(context, manager, it) }
                if (ids.isNotEmpty()) {
                    scheduleTick(context)
                    refreshWeatherIfNeeded(context)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed handling widget broadcast: $action", e)
            }
        }
    }

    override fun onEnabled(context: Context) {
        try {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, DigitalMuslimWidgetProvider::class.java)
            )
            ids.forEach { renderSafely(context, manager, it) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed initial render in onEnabled", e)
        }
        scheduleTick(context)
        refreshWeatherIfNeeded(context)
    }

    override fun onDisabled(context: Context) {
        try {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarm.cancel(tickPendingIntent(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed cancelling widget tick alarm", e)
        }
    }

    private fun renderSafely(context: Context, manager: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        val bangla = try {
            context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                .getString("language", "bn") == "bn"
        } catch (_: Exception) {
            false
        }
        try {
            attachClickIntent(context, views)
            render(context, views, bangla)
        } catch (e: Exception) {
            Log.e(TAG, "Widget render failed for id=$id; applying safe fallback", e)
            applyFallbackViews(views, bangla, "--°")
            try {
                attachClickIntent(context, views)
            } catch (_: Exception) {
                // Keep visual fallback even if click intent cannot be constructed.
            }
        }
        try {
            manager.updateAppWidget(id, views)
        } catch (e: Exception) {
            Log.e(TAG, "manager.updateAppWidget failed for id=$id", e)
        }
    }

    private fun render(context: Context, views: RemoteViews, bangla: Boolean) {
        val prefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = WidgetRenderHelper.sanitizeCoordinate(
            prefs.getString("lat", DEFAULT_LAT.toString()),
            DEFAULT_LAT,
            -90.0,
            90.0
        )
        val lon = WidgetRenderHelper.sanitizeCoordinate(
            prefs.getString("lon", DEFAULT_LON.toString()),
            DEFAULT_LON,
            -180.0,
            180.0
        )
        val method = prefs.getString("method", "MWL") ?: "MWL"
        val hanafi = prefs.getBoolean("hanafi", true)
        val rule = prefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val angles = when (method) {
            "ISNA" -> 15.0 to 15.0
            "EGYPT" -> 19.5 to 17.5
            "KARACHI" -> 18.0 to 18.0
            else -> 18.0 to 17.0
        }

        val weatherTemp = try {
            val weatherPrefs = context.getSharedPreferences("widget_weather", Context.MODE_PRIVATE)
            WidgetRenderHelper.formatTemperature(weatherPrefs.getString("temperature", null))
        } catch (_: Exception) {
            "--°"
        }
        views.setTextViewText(R.id.widget_temperature, weatherTemp)

        val now = System.currentTimeMillis()
        val events = WidgetRenderHelper.parseEventsSafely(
            nowMs = now,
            lat = lat,
            lon = lon,
            fajrAngle = angles.first,
            ishaAngle = angles.second,
            asrFactor = if (hanafi) 2.0 else 1.0,
            highLatitudeRule = rule,
            offsetForKey = { key -> prefs.getInt("offset_$key", 0) }
        )
        val summary = WidgetRenderHelper.computeSummary(events, now)
        if (summary == null) {
            applyFallbackViews(views, bangla, weatherTemp)
            return
        }

        val nextLabel = WidgetRenderHelper.prayerLabel(summary.nextName, bangla)
        val currentLabel = WidgetRenderHelper.prayerLabel(summary.currentName, bangla)
        val timeLabel = SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date(summary.nextStartMs))

        views.setTextViewText(
            R.id.widget_next_prayer,
            if (bangla) "পরবর্তী ওয়াক্ত  $nextLabel" else "NEXT  $nextLabel"
        )
        views.setTextViewText(
            R.id.widget_current_prayer,
            if (bangla) "বর্তমান: $currentLabel" else "NOW: $currentLabel"
        )
        views.setTextViewText(R.id.widget_countdown, summary.countdown)
        views.setTextViewText(R.id.widget_next_time, timeLabel)
        views.setTextViewText(R.id.widget_percent, "${summary.progressPercent}%")
        views.setTextViewText(
            R.id.widget_progress_label,
            if (summary.isEmergency) {
                if (bangla) "জরুরি সতর্কতা • ৫ মিনিটের কম" else "⚠ EMERGENCY • UNDER 5 MIN"
            } else {
                if (bangla) "পরবর্তী ওয়াক্ত পর্যন্ত অগ্রগতি" else "INTERVAL PROGRESS"
            }
        )

        val activeDrawable = if (summary.isEmergency) {
            R.drawable.widget_segment_red
        } else {
            R.drawable.widget_segment_active
        }
        SEGMENT_IDS.forEachIndexed { index, viewId ->
            views.setImageViewResource(
                viewId,
                if (index < summary.activeSegments) activeDrawable else R.drawable.widget_segment_idle
            )
        }
        val tint = if (summary.isEmergency) {
            Color.rgb(255, 55, 74)
        } else {
            Color.rgb(48, 235, 206)
        }
        views.setTextColor(R.id.widget_countdown, tint)
        views.setTextColor(R.id.widget_progress_label, tint)
    }

    private fun applyFallbackViews(views: RemoteViews, bangla: Boolean, temperature: String) {
        views.setTextViewText(R.id.widget_temperature, temperature)
        views.setTextViewText(R.id.widget_next_time, "--:--")
        views.setTextViewText(
            R.id.widget_next_prayer,
            if (bangla) "নামাজের সময় গণনা হচ্ছে" else "PRAYER DATA UNAVAILABLE"
        )
        views.setTextViewText(
            R.id.widget_current_prayer,
            if (bangla) "বর্তমান ওয়াক্ত: --" else "NOW: --"
        )
        views.setTextViewText(R.id.widget_countdown, "--:--:--")
        views.setTextViewText(R.id.widget_percent, "--%")
        views.setTextViewText(
            R.id.widget_progress_label,
            if (bangla) "পরবর্তী ওয়াক্ত পর্যন্ত অগ্রগতি" else "INTERVAL PROGRESS"
        )
        val defaultTint = Color.rgb(48, 235, 206)
        views.setTextColor(R.id.widget_countdown, defaultTint)
        views.setTextColor(R.id.widget_progress_label, Color.rgb(117, 244, 226))
        SEGMENT_IDS.forEach { viewId ->
            views.setImageViewResource(viewId, R.drawable.widget_segment_idle)
        }
    }

    private fun attachClickIntent(context: Context, views: RemoteViews) {
        val openIntent = Intent(context, MainActivity::class.java)
            .putExtra("open_screen", "Prayer Times")
        val openPending = PendingIntent.getActivity(
            context,
            7126,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
    }

    private fun refreshWeatherIfNeeded(context: Context) {
        val appContext = context.applicationContext ?: context
        val prefs = try {
            appContext.getSharedPreferences("widget_weather", Context.MODE_PRIVATE)
        } catch (_: Exception) {
            return
        }
        val last = prefs.getLong("updated_at", 0L)
        val location = appContext.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = WidgetRenderHelper.sanitizeCoordinate(
            location.getString("lat", DEFAULT_LAT.toString()),
            DEFAULT_LAT,
            -90.0,
            90.0
        )
        val lon = WidgetRenderHelper.sanitizeCoordinate(
            location.getString("lon", DEFAULT_LON.toString()),
            DEFAULT_LON,
            -180.0,
            180.0
        )
        val locKey = String.format(Locale.US, "%.2f,%.2f", lat, lon)
        val lastLocKey = prefs.getString("loc_key", "").orEmpty()
        if (lastLocKey == locKey && System.currentTimeMillis() - last < 30 * 60_000L) return

        synchronized(weatherLock) {
            if (weatherLoading) return
            weatherLoading = true
        }
        Thread {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m&timezone=auto")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 7000
                    requestMethod = "GET"
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val temperature = JSONObject(body).getJSONObject("current").getDouble("temperature_2m")
                if (temperature.isFinite()) {
                    prefs.edit()
                        .putString("temperature", String.format(Locale.US, "%.0f", temperature))
                        .putString("loc_key", locKey)
                        .putLong("updated_at", System.currentTimeMillis())
                        .apply()
                }
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, DigitalMuslimWidgetProvider::class.java)
                )
                ids.forEach { renderSafely(appContext, manager, it) }
            } catch (_: Exception) {
                // Keep the last cached reading; the widget remains usable offline.
            } finally {
                try {
                    connection?.disconnect()
                } catch (_: Exception) {
                    // Ignore disconnect errors.
                }
                synchronized(weatherLock) { weatherLoading = false }
            }
        }.start()
    }

    private fun tickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DigitalMuslimWidgetProvider::class.java).setAction(WIDGET_TICK)
        return PendingIntent.getBroadcast(
            context,
            7127,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleTick(context: Context) {
        try {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarm.setAndAllowWhileIdle(
                AlarmManager.RTC,
                System.currentTimeMillis() + 60_000L,
                tickPendingIntent(context)
            )
        } catch (e: Exception) {
            // Do not prevent widget rendering if background alarms are restricted.
            Log.w(TAG, "Unable to schedule widget tick alarm", e)
        }
    }

    companion object {
        const val ACTION_LOCATION_CHANGED = "com.digitalmuslim.app.ACTION_LOCATION_CHANGED"
        private val weatherLock = Any()
        @Volatile private var weatherLoading = false

        private val SEGMENT_IDS = intArrayOf(
            R.id.widget_seg_1, R.id.widget_seg_2, R.id.widget_seg_3, R.id.widget_seg_4,
            R.id.widget_seg_5, R.id.widget_seg_6, R.id.widget_seg_7, R.id.widget_seg_8,
            R.id.widget_seg_9, R.id.widget_seg_10, R.id.widget_seg_11, R.id.widget_seg_12
        )

        private val HANDLED_ACTIONS = setOf(
            WIDGET_TICK,
            ACTION_LOCATION_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED
        )
    }
}
