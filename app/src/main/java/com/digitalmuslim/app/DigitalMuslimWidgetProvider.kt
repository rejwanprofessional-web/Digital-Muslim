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
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Geocoder
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.util.TypedValue
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val TAG = "DigitalMuslimWidget"
private const val WIDGET_TICK = "com.digitalmuslim.app.WIDGET_TICK"
internal const val WIDGET_EMERGENCY_WINDOW_MS = 10 * 60_000L

internal data class WidgetPrayerEvent(
    val name: String,
    val startMs: Long
)

internal data class WidgetPrayerSlot(
    val name: String,
    val startMs: Long,
    val endMs: Long,
    val isActive: Boolean
)

internal data class WidgetIntervalState(
    val current: WidgetPrayerEvent,
    val next: WidgetPrayerEvent,
    val progressFraction: Float,
    val progressPercent: Int,
    val remainingMs: Long,
    val isEmergency: Boolean
)

internal object WidgetPrayerIntervalHelper {
    private val orderedPrayers = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    fun computeIntervalState(
        events: List<WidgetPrayerEvent>,
        nowMs: Long,
        emergencyWindowMs: Long = WIDGET_EMERGENCY_WINDOW_MS
    ): WidgetIntervalState? {
        if (events.isEmpty()) return null
        val sorted = events.distinctBy { it.startMs }.sortedBy { it.startMs }
        val current = sorted.lastOrNull { it.startMs <= nowMs } ?: return null
        val next = sorted.firstOrNull { it.startMs > nowMs } ?: return null
        val total = max(1L, next.startMs - current.startMs)
        val elapsed = (nowMs - current.startMs).coerceIn(0L, total)
        val fraction = (elapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val percent = (fraction * 100f).toInt().coerceIn(0, 100)
        val remaining = max(0L, next.startMs - nowMs)
        val emergency = remaining in 1L..emergencyWindowMs
        return WidgetIntervalState(
            current = current,
            next = next,
            progressFraction = fraction,
            progressPercent = percent,
            remainingMs = remaining,
            isEmergency = emergency
        )
    }

    /**
     * Builds the 5 daily prayer intervals (Fajr, Dhuhr, Asr, Maghrib, Isha),
     * pairing each prayer's start time with the following prayer's start time
     * (including overnight Isha -> next day's Fajr).
     */
    fun buildDailySlots(
        todayEvents: List<WidgetPrayerEvent>,
        tomorrowFajr: WidgetPrayerEvent?,
        activeIntervalName: String?
    ): List<WidgetPrayerSlot> {
        val byName = todayEvents.associateBy { it.name }
        return orderedPrayers.mapIndexedNotNull { index, name ->
            val start = byName[name]?.startMs ?: return@mapIndexedNotNull null
            val end = if (index < orderedPrayers.lastIndex) {
                byName[orderedPrayers[index + 1]]?.startMs ?: return@mapIndexedNotNull null
            } else {
                tomorrowFajr?.startMs ?: return@mapIndexedNotNull null
            }
            WidgetPrayerSlot(
                name = name,
                startMs = start,
                endMs = end,
                isActive = activeIntervalName == name
            )
        }
    }

    fun localizedPrayerName(name: String, bangla: Boolean): String = when (name) {
        "Fajr" -> if (bangla) "ফজর" else "Fajr"
        "Dhuhr" -> if (bangla) "যোহর" else "Dhuhr"
        "Asr" -> if (bangla) "আসর" else "Asr"
        "Maghrib" -> if (bangla) "মাগরিব" else "Maghrib"
        "Isha" -> if (bangla) "ইশা" else "Isha"
        else -> name
    }

    fun arabicPrayerName(name: String): String = when (name) {
        "Fajr" -> "الفجر"
        "Dhuhr" -> "الظهر"
        "Asr" -> "العصر"
        "Maghrib" -> "المغرب"
        "Isha" -> "العشاء"
        else -> "الوقت"
    }

    fun formatRemainingCompact(remainingMs: Long, bangla: Boolean): String {
        val totalMinutes = ((remainingMs.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (bangla) {
            if (hours > 0) "${hours}ঘ ${minutes.toString().padStart(2, '0')}মি বাকি"
            else "${minutes}মি বাকি"
        } else {
            if (hours > 0) "${hours}h ${minutes.toString().padStart(2, '0')}m left"
            else "${minutes}m left"
        }
    }

    /**
     * Computes a proportional scale factor relative to the reference 4x2
     * widget size (300dp x 180dp) so text and ring expand/shrink gracefully
     * without overlapping or leaving empty gaps.
     */
    fun computeWidgetScale(widthDp: Int, heightDp: Int): Float {
        if (widthDp <= 0 || heightDp <= 0) return 1f
        val widthRatio = widthDp / 300f
        val heightRatio = heightDp / 180f
        return minOf(widthRatio, heightRatio).coerceIn(0.76f, 1.48f)
    }

    /**
     * Computes the circular prayer tracking ring size in dp from the actual
     * rendered widget width and height.
     */
    fun computeRingSizeDp(widthDp: Int, heightDp: Int): Float {
        if (widthDp <= 0 || heightDp <= 0) return 132f
        val byHeight = heightDp * 0.56f
        val byWidth = widthDp * 0.36f
        return minOf(byHeight, byWidth).coerceIn(88f, 198f)
    }

    /**
     * Keeps the ARGB_8888 progress-ring bitmap safely under Android's 1 MB
     * Binder transaction limit across all resize dimensions (max 320x320 ~ 400 KB).
     */
    fun computeRingBitmapSizePx(ringSizeDp: Float): Int {
        if (!ringSizeDp.isFinite() || ringSizeDp <= 0f) return 288
        return (ringSizeDp * 2.2f).toInt().coerceIn(220, 320)
    }
}

class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        var nextBoundary: Long? = null
        ids.forEach { id ->
            val boundary = renderSafely(context, manager, id, null)
            if (boundary != null && (nextBoundary == null || boundary < nextBoundary!!)) {
                nextBoundary = boundary
            }
        }
        scheduleTick(context, nextBoundary)
        refreshWeatherAndPlaceIfNeeded(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        renderSafely(context, manager, appWidgetId, newOptions)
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
                var nextBoundary: Long? = null
                ids.forEach { id ->
                    val boundary = renderSafely(context, manager, id, null)
                    if (boundary != null && (nextBoundary == null || boundary < nextBoundary!!)) {
                        nextBoundary = boundary
                    }
                }
                if (ids.isNotEmpty()) {
                    scheduleTick(context, nextBoundary)
                    refreshWeatherAndPlaceIfNeeded(context)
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
            ids.forEach { renderSafely(context, manager, it, null) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed initial render in onEnabled", e)
        }
        scheduleTick(context, null)
        refreshWeatherAndPlaceIfNeeded(context)
    }

    override fun onDisabled(context: Context) {
        try {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarm.cancel(tickPendingIntent(context))
        } catch (e: Exception) {
            Log.w(TAG, "Failed cancelling widget tick alarm", e)
        }
    }

    private fun renderSafely(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        optionsOverride: Bundle?
    ): Long? {
        return try {
            render(context, manager, id, optionsOverride)
        } catch (e: Exception) {
            Log.e(TAG, "Widget render failed for id=$id; applying safe fallback", e)
            try {
                val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
                attachClickIntent(context, views)
                manager.updateAppWidget(id, views)
            } catch (fallbackError: Exception) {
                Log.e(TAG, "Fallback updateAppWidget failed for id=$id", fallbackError)
            }
            null
        }
    }

    private fun render(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        optionsOverride: Bundle? = null
    ): Long? {
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        val options = optionsOverride ?: runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
        val widthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            ?.takeIf { it > 0 }
            ?: options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            ?: 300
        val heightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            ?.takeIf { it > 0 }
            ?: options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            ?: 180
        val scale = WidgetPrayerIntervalHelper.computeWidgetScale(widthDp, heightDp)
        val slotScale = (scale * 0.96f).coerceIn(0.76f, 1.38f)
        val ringSizeDp = WidgetPrayerIntervalHelper.computeRingSizeDp(widthDp, heightDp)

        // Apply dynamic responsive text sizes to upper info panel safely
        runCatching {
            views.setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_SP, (36f * scale).coerceIn(25f, 52f))
            views.setTextViewTextSize(R.id.widget_gregorian_date, TypedValue.COMPLEX_UNIT_SP, (13f * scale).coerceIn(9.5f, 19f))
            views.setTextViewTextSize(R.id.widget_hijri_date, TypedValue.COMPLEX_UNIT_SP, (13.5f * scale).coerceIn(10f, 19.5f))
            views.setTextViewTextSize(R.id.widget_location, TypedValue.COMPLEX_UNIT_SP, (11.5f * scale).coerceIn(9f, 17f))
            views.setTextViewTextSize(R.id.widget_temperature, TypedValue.COMPLEX_UNIT_SP, (12f * scale).coerceIn(9.5f, 17.5f))
            views.setTextViewTextSize(R.id.widget_humidity, TypedValue.COMPLEX_UNIT_SP, (12f * scale).coerceIn(9.5f, 17.5f))
        }

        // Dynamically resize the circular ring container on Android 12+ (API 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                views.setViewLayoutWidth(R.id.widget_ring, ringSizeDp, TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutHeight(R.id.widget_ring, ringSizeDp, TypedValue.COMPLEX_UNIT_DIP)
            }
        }

        val locPrefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = (locPrefs.getString("lat", "22.19") ?: "22.19").toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: 22.19
        val lon = (locPrefs.getString("lon", "88.42") ?: "88.42").toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: 88.42
        val method = locPrefs.getString("method", "MWL") ?: "MWL"
        val hanafi = locPrefs.getBoolean("hanafi", true)
        val rule = locPrefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val angles = when (method) {
            "ISNA" -> 15.0 to 15.0
            "EGYPT" -> 19.5 to 17.5
            "KARACHI" -> 18.0 to 18.0
            else -> 18.0 to 17.0
        }

        // Strict app language sync (app default is English "en")
        val bangla = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
            .getString("language", "en") == "bn"

        val now = System.currentTimeMillis()
        val parser = SimpleDateFormat("hh:mm a", Locale.US)

        fun loadDayEvents(dayOffset: Int): List<WidgetPrayerEvent> {
            val day = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val times = runCatching {
                calculatePrayerTimes(
                    date = day.time,
                    latitude = lat,
                    longitude = lon,
                    fajrAngle = angles.first,
                    ishaAngle = angles.second,
                    asrFactor = if (hanafi) 2.0 else 1.0,
                    highLatitudeRule = rule
                )
            }.getOrDefault(emptyList())
            val result = mutableListOf<WidgetPrayerEvent>()
            for ((rawName, rawTime) in times) {
                if (rawName == "Sunrise" || rawTime == "N/A") continue
                val key = when {
                    rawName == "Fajr" -> "fajr"
                    rawName == "Dhuhr" -> "dhuhr"
                    rawName.startsWith("Asr") -> "asr"
                    rawName == "Maghrib" -> "maghrib"
                    rawName == "Isha" -> "isha"
                    else -> continue
                }
                val parsed = runCatching {
                    val adjusted = adjustPrayerTime(rawTime, locPrefs.getInt("offset_$key", 0))
                    synchronized(parser) { parser.parse(adjusted) }
                }.getOrNull() ?: continue
                val parsedCal = Calendar.getInstance().apply { time = parsed }
                val at = (day.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, parsedCal.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, parsedCal.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val canonicalName = if (rawName.startsWith("Asr")) "Asr" else rawName
                result.add(WidgetPrayerEvent(canonicalName, at))
            }
            return result
        }

        val yesterdayEvents = loadDayEvents(-1)
        val todayEvents = loadDayEvents(0)
        val tomorrowEvents = loadDayEvents(1)
        val allEvents = yesterdayEvents + todayEvents + tomorrowEvents

        val interval = WidgetPrayerIntervalHelper.computeIntervalState(allEvents, now)

        // Gregorian & Hijri dates
        val gregorianLocale = if (bangla) Locale("bn", "IN") else Locale.ENGLISH
        val gregorianFormat = SimpleDateFormat("MMMM d, yyyy", gregorianLocale)
        views.setTextViewText(R.id.widget_gregorian_date, gregorianFormat.format(Date(now)))
        runCatching {
            val hijriOffset = HijriDateHelper.getOffsetDays(context)
            views.setTextViewText(R.id.widget_hijri_date, HijriDateHelper.formatToday(hijriOffset, bangla))
        }

        // Cached Location & Weather (no fake values when unavailable)
        val weatherPrefs = context.getSharedPreferences("widget_weather", Context.MODE_PRIVATE)
        val curLocKey = String.format(Locale.US, "%.2f,%.2f", lat, lon)
        val cachedLocKey = weatherPrefs.getString("loc_key", "").orEmpty()
        val cachedLang = weatherPrefs.getString("lang", "").orEmpty()
        val curLang = if (bangla) "bn" else "en"
        val cachedPlace = if (cachedLocKey == curLocKey && (cachedLang == curLang || cachedLang.isBlank())) {
            weatherPrefs.getString("place_name", null).orEmpty()
        } else ""
        val fallbackCoords = String.format(Locale.US, "%.2f°, %.2f°", lat, lon)
        views.setTextViewText(R.id.widget_location, cachedPlace.ifBlank { fallbackCoords })

        val temperature = if (cachedLocKey == curLocKey || cachedLocKey.isBlank()) {
            weatherPrefs.getString("temperature", null)
        } else null
        val humidity = if (cachedLocKey == curLocKey || cachedLocKey.isBlank()) {
            weatherPrefs.getString("humidity", null)
        } else null

        views.setTextViewText(
            R.id.widget_temperature,
            temperature?.let { "$it°C" } ?: "--°C"
        )
        views.setTextViewText(
            R.id.widget_humidity,
            if (bangla) "আর্দ্রতা ${humidity ?: "--"}%" else "Humidity ${humidity ?: "--"}%"
        )

        // Binder-safe circular progress ring bitmap (Arabic + EN/BN waqt + remaining time, no %)
        runCatching {
            val ringBitmap = if (interval != null) {
                val arabicLabel = WidgetPrayerIntervalHelper.arabicPrayerName(interval.current.name)
                val activeLabel = WidgetPrayerIntervalHelper.localizedPrayerName(interval.current.name, bangla)
                    .uppercase(Locale.getDefault())
                val remainingLabel = WidgetPrayerIntervalHelper.formatRemainingCompact(interval.remainingMs, bangla)
                renderProgressRingBitmap(
                    progressFraction = interval.progressFraction,
                    arabicLabel = arabicLabel,
                    prayerLabel = activeLabel,
                    remainingLabel = remainingLabel,
                    isEmergency = interval.isEmergency,
                    ringSizeDp = ringSizeDp
                )
            } else {
                renderProgressRingBitmap(
                    progressFraction = 0f,
                    arabicLabel = "الوقت",
                    prayerLabel = if (bangla) "ওয়াক্ত" else "WAQT",
                    remainingLabel = "--",
                    isEmergency = false,
                    ringSizeDp = ringSizeDp
                )
            }
            views.setImageViewBitmap(R.id.widget_ring, ringBitmap)
        }

        // Compact 5-prayer start/end timetable (with overnight Isha -> next Fajr)
        val use24Hour = DateFormat.is24HourFormat(context)
        val slotTimeFormat = SimpleDateFormat(if (use24Hour) "HH:mm" else "hh:mm", Locale.US)
        val tomorrowFajr = tomorrowEvents.firstOrNull { it.name == "Fajr" }
        val slots = WidgetPrayerIntervalHelper.buildDailySlots(
            todayEvents = todayEvents,
            tomorrowFajr = tomorrowFajr,
            activeIntervalName = interval?.current?.name
        )

        val cyan = Color.rgb(41, 230, 208)
        val red = Color.rgb(255, 64, 84)
        val dimName = Color.rgb(158, 199, 206)
        val brightStart = Color.rgb(231, 249, 247)
        val dimEnd = Color.rgb(140, 180, 188)

        for (i in 0 until 5) {
            runCatching {
                views.setTextViewTextSize(SLOT_NAME_IDS[i], TypedValue.COMPLEX_UNIT_SP, (11f * slotScale).coerceIn(9f, 16f))
                views.setTextViewTextSize(SLOT_START_IDS[i], TypedValue.COMPLEX_UNIT_SP, (10.5f * slotScale).coerceIn(8.5f, 15f))
                views.setTextViewTextSize(SLOT_END_IDS[i], TypedValue.COMPLEX_UNIT_SP, (10f * slotScale).coerceIn(8f, 14.5f))
            }
            val slot = slots.getOrNull(i)
            if (slot == null) {
                views.setTextViewText(SLOT_NAME_IDS[i], "--")
                views.setTextViewText(SLOT_START_IDS[i], "--:--")
                views.setTextViewText(SLOT_END_IDS[i], "--:--")
                views.setInt(SLOT_CONTAINER_IDS[i], "setBackgroundResource", R.drawable.widget_slot_idle)
                views.setImageViewResource(SLOT_LINE_IDS[i], R.drawable.widget_dot_line_dim)
                continue
            }
            val isActive = slot.isActive
            val isEmergencySlot = isActive && (interval?.isEmergency == true)
            views.setTextViewText(
                SLOT_NAME_IDS[i],
                WidgetPrayerIntervalHelper.localizedPrayerName(slot.name, bangla)
            )
            views.setTextViewText(SLOT_START_IDS[i], slotTimeFormat.format(Date(slot.startMs)))
            views.setTextViewText(SLOT_END_IDS[i], slotTimeFormat.format(Date(slot.endMs)))

            val bgRes = when {
                isEmergencySlot -> R.drawable.widget_slot_active_emergency
                isActive -> R.drawable.widget_slot_active
                else -> R.drawable.widget_slot_idle
            }
            val lineRes = when {
                isEmergencySlot -> R.drawable.widget_dot_line_red
                isActive -> R.drawable.widget_dot_line_cyan
                else -> R.drawable.widget_dot_line_dim
            }
            views.setInt(SLOT_CONTAINER_IDS[i], "setBackgroundResource", bgRes)
            views.setImageViewResource(SLOT_LINE_IDS[i], lineRes)
            views.setTextColor(SLOT_NAME_IDS[i], if (isEmergencySlot) red else if (isActive) cyan else dimName)
            views.setTextColor(SLOT_START_IDS[i], if (isActive) Color.WHITE else brightStart)
            views.setTextColor(SLOT_END_IDS[i], if (isEmergencySlot) red else if (isActive) cyan else dimEnd)
        }

        attachClickIntent(context, views)
        manager.updateAppWidget(id, views)
        return interval?.next?.startMs
    }

    private fun attachClickIntent(context: Context, views: RemoteViews) {
        val openIntent = Intent(context, MainActivity::class.java).putExtra("open_screen", "Prayer Times")
        val openPending = PendingIntent.getActivity(
            context,
            7126,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
    }

    private fun renderProgressRingBitmap(
        progressFraction: Float,
        arabicLabel: String,
        prayerLabel: String,
        remainingLabel: String,
        isEmergency: Boolean,
        ringSizeDp: Float = 132f
    ): Bitmap {
        val size = WidgetPrayerIntervalHelper.computeRingBitmapSizePx(ringSizeDp)
        val s = size / 360f
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = size / 2f
        val cy = size / 2f
        val radius = size * 0.405f
        val strokeW = size * 0.068f

        val mainColor = if (isEmergency) Color.rgb(255, 64, 84) else Color.rgb(41, 230, 208)
        val glowColor = if (isEmergency) Color.argb(72, 255, 64, 84) else Color.argb(62, 41, 230, 208)

        // Subtle dark translucent instrument dial core
        val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(195, 6, 17, 31)
        }
        canvas.drawCircle(cx, cy, radius - strokeW * 0.40f, dialPaint)

        // Outer hairline HUD tick ring (24 restrained instrument notches)
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * s
            color = Color.argb(76, 130, 210, 220)
        }
        val outerR = radius + strokeW * 0.84f
        val innerTickR = outerR - 8f * s
        for (i in 0 until 24) {
            val angle = (i * 15.0 - 90.0) * PI / 180.0
            val len = if (i % 6 == 0) 11f * s else 6f * s
            val sx = cx + (cos(angle) * (outerR - len)).toFloat()
            val sy = cy + (sin(angle) * (outerR - len)).toFloat()
            val ex = cx + (cos(angle) * outerR).toFloat()
            val ey = cy + (sin(angle) * outerR).toFloat()
            tickPaint.color = if (i % 6 == 0) Color.argb(130, Color.red(mainColor), Color.green(mainColor), Color.blue(mainColor))
            else Color.argb(62, 120, 195, 205)
            canvas.drawLine(sx, sy, ex, ey, tickPaint)
        }
        val innerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * s
            color = Color.argb(52, 120, 210, 220)
        }
        canvas.drawCircle(cx, cy, innerTickR - 18f * s, innerHaloPaint)

        // Background track ring
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(100, 36, 68, 86)
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        val sweep = (progressFraction.coerceIn(0f, 1f)) * 360f
        if (sweep > 0.5f) {
            // Subtle outer glow
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW + 13f * s
                strokeCap = Paint.Cap.ROUND
                color = glowColor
            }
            canvas.drawArc(rect, -90f, sweep, false, glowPaint)

            // Crisp active progress arc
            val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                color = mainColor
            }
            canvas.drawArc(rect, -90f, sweep, false, progressPaint)

            // Tiny luminous node dot at leading edge
            val tipAngle = (-90.0 + sweep) * PI / 180.0
            val tipX = cx + (cos(tipAngle) * radius).toFloat()
            val tipY = cy + (sin(tipAngle) * radius).toFloat()
            val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            canvas.drawCircle(tipX, tipY, strokeW * 0.28f, tipPaint)
        }

        // Centered typography: Arabic Waqt + EN/BN Waqt + Remaining time (NO percentage)
        val arabicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mainColor
            textSize = 46f * s
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(arabicLabel, cx, cy - 26f * s, arabicPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (if (prayerLabel.length >= 6) 36f else 42f) * s
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(prayerLabel, cx, cy + 24f * s, namePaint)

        val remPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isEmergency) mainColor else Color.rgb(184, 224, 232)
            textSize = 27f * s
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(remainingLabel, cx, cy + 64f * s, remPaint)

        return bitmap
    }

    private fun refreshWeatherAndPlaceIfNeeded(context: Context) {
        val appContext = context.applicationContext ?: context
        val weatherPrefs = try {
            appContext.getSharedPreferences("widget_weather", Context.MODE_PRIVATE)
        } catch (_: Exception) {
            return
        }
        val locPrefs = appContext.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val lat = (locPrefs.getString("lat", "22.19") ?: "22.19").toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: 22.19
        val lon = (locPrefs.getString("lon", "88.42") ?: "88.42").toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: 88.42
        val bangla = appContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
            .getString("language", "en") == "bn"
        val curLang = if (bangla) "bn" else "en"
        val locKey = String.format(Locale.US, "%.2f,%.2f", lat, lon)
        val lastUpdated = weatherPrefs.getLong("updated_at", 0L)
        val lastKey = weatherPrefs.getString("loc_key", "").orEmpty()
        val lastLang = weatherPrefs.getString("lang", "").orEmpty()
        val hasHumidity = !weatherPrefs.getString("humidity", null).isNullOrBlank()
        val hasPlace = !weatherPrefs.getString("place_name", null).isNullOrBlank()

        if (lastKey == locKey && lastLang == curLang && hasHumidity && hasPlace &&
            System.currentTimeMillis() - lastUpdated < 30 * 60_000L
        ) return

        synchronized(weatherLock) {
            if (weatherLoading) return
            weatherLoading = true
        }
        Thread {
            try {
                val editor = weatherPrefs.edit()
                    .putString("loc_key", locKey)
                    .putString("lang", curLang)
                // Reverse-geocode selected location name in the selected app language
                if (lastKey != locKey || lastLang != curLang || !hasPlace) {
                    val resolvedName = runCatching {
                        val geocoder = Geocoder(appContext, if (bangla) Locale("bn", "IN") else Locale.ENGLISH)
                        @Suppress("DEPRECATION")
                        val address = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                        listOfNotNull(
                            address?.locality,
                            address?.subAdminArea,
                            address?.adminArea
                        ).distinct().take(2).joinToString(", ")
                    }.getOrDefault("")
                    if (resolvedName.isNotBlank()) {
                        editor.putString("place_name", resolvedName)
                    }
                }
                // Fetch current temperature + relative humidity from Open-Meteo
                runCatching {
                    val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m&timezone=auto")
                    val connection = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 7000
                        readTimeout = 7000
                        requestMethod = "GET"
                    }
                    try {
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        val current = JSONObject(body).getJSONObject("current")
                        val temp = current.getDouble("temperature_2m")
                        val humidity = current.optInt("relative_humidity_2m", -1)
                        if (temp.isFinite()) {
                            editor.putString("temperature", String.format(Locale.US, "%.0f", temp))
                        }
                        if (humidity in 0..100) {
                            editor.putString("humidity", humidity.toString())
                        }
                        editor.putLong("updated_at", System.currentTimeMillis())
                    } finally {
                        connection.disconnect()
                    }
                }
                editor.apply()

                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, DigitalMuslimWidgetProvider::class.java)
                )
                ids.forEach { renderSafely(appContext, manager, it, null) }
            } catch (_: Exception) {
                // Keep cached reading intact for offline operation.
            } finally {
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

    private fun scheduleTick(context: Context, nextBoundaryMs: Long?) {
        try {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val now = System.currentTimeMillis()
            val regularTick = now + 60_000L
            val target = if (nextBoundaryMs != null && nextBoundaryMs > now) {
                minOf(regularTick, nextBoundaryMs + 1_000L)
            } else regularTick
            alarm.setAndAllowWhileIdle(AlarmManager.RTC, target, tickPendingIntent(context))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to schedule widget tick alarm", e)
        }
    }

    companion object {
        const val ACTION_LOCATION_CHANGED = "com.digitalmuslim.app.ACTION_LOCATION_CHANGED"
        private val weatherLock = Any()
        @Volatile private var weatherLoading = false

        private val SLOT_CONTAINER_IDS = intArrayOf(
            R.id.widget_slot_0, R.id.widget_slot_1, R.id.widget_slot_2, R.id.widget_slot_3, R.id.widget_slot_4
        )
        private val SLOT_NAME_IDS = intArrayOf(
            R.id.widget_p0_name, R.id.widget_p1_name, R.id.widget_p2_name, R.id.widget_p3_name, R.id.widget_p4_name
        )
        private val SLOT_START_IDS = intArrayOf(
            R.id.widget_p0_start, R.id.widget_p1_start, R.id.widget_p2_start, R.id.widget_p3_start, R.id.widget_p4_start
        )
        private val SLOT_END_IDS = intArrayOf(
            R.id.widget_p0_end, R.id.widget_p1_end, R.id.widget_p2_end, R.id.widget_p3_end, R.id.widget_p4_end
        )
        private val SLOT_LINE_IDS = intArrayOf(
            R.id.widget_p0_line, R.id.widget_p1_line, R.id.widget_p2_line, R.id.widget_p3_line, R.id.widget_p4_line
        )

        private val HANDLED_ACTIONS = setOf(
            WIDGET_TICK,
            ACTION_LOCATION_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
