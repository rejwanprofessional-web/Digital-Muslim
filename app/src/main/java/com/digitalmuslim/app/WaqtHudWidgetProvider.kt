package com.digitalmuslim.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Waqt HUD — independent, adaptive Android home screen prayer widget.
 *
 * Supports:
 *  - Three responsive layouts (Large, Medium, Compact) driven by actual launcher bounds.
 *  - Dynamic 1:1 circular Canvas prayer ring with 24 calibration ticks, halo, dot, and 5-min red emergency mode.
 *  - Shared Digital Muslim prayer calculation, location, Hijri offset, language, and Open-Meteo weather.
 *  - Zero unsupported RemoteViews actions on Android 14/15 (no LayoutParamAction / setTextViewTextSize).
 */
class WaqtHudWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        Log.d(TAG, "onReceive action=$action")
        if (action in HANDLED_ACTIONS) {
            val forceWeather = (action == ACTION_REFRESH)
            val pendingResult = goAsync()
            Thread {
                try {
                    refreshAllWidgets(context.applicationContext, forceWeatherRefresh = forceWeather)
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling broadcast action=$action", e)
                } finally {
                    pendingResult.finish()
                }
            }.start()
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        Log.d(TAG, "onUpdate ids=${appWidgetIds.joinToString()}")
        val pendingResult = goAsync()
        Thread {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds, forceWeatherRefresh = false)
            } catch (e: Exception) {
                Log.e(TAG, "Error during onUpdate", e)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        Log.d(TAG, "onAppWidgetOptionsChanged id=$appWidgetId")
        val pendingResult = goAsync()
        Thread {
            try {
                updateWidgets(
                    context.applicationContext,
                    appWidgetManager,
                    intArrayOf(appWidgetId),
                    forceWeatherRefresh = false,
                    allowNetwork = false
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error handling resize for widgetId=$appWidgetId", e)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Log.d(TAG, "Waqt HUD enabled — scheduling updates")
        scheduleNextTick(context, System.currentTimeMillis(), null)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Log.d(TAG, "Waqt HUD disabled — cancelling alarms")
        cancelScheduledTick(context)
    }

    companion object {
        private const val TAG = "WaqtHUD"
        private const val CACHE_PREFS = "waqt_hud_cache"
        private const val ALARM_REQUEST_CODE = 88421
        private const val WEATHER_TTL_MS = 20L * 60L * 1000L // 20 minutes
        private const val TICK_INTERVAL_MS = 60_000L

        const val ACTION_TICK = "com.digitalmuslim.app.ACTION_WAQT_HUD_TICK"
        const val ACTION_REFRESH = "com.digitalmuslim.app.ACTION_WAQT_HUD_REFRESH"

        private val HANDLED_ACTIONS = setOf(
            ACTION_TICK,
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED
        )

        /**
         * Requests an immediate refresh of all Waqt HUD instances (e.g., on location or language change).
         */
        fun requestRefresh(context: Context) {
            val intent = Intent(context, WaqtHudWidgetProvider::class.java).setAction(ACTION_REFRESH)
            context.sendBroadcast(intent)
        }

        private fun refreshAllWidgets(context: Context, forceWeatherRefresh: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WaqtHudWidgetProvider::class.java))
            if (ids.isEmpty()) {
                cancelScheduledTick(context)
                return
            }
            updateWidgets(context, manager, ids, forceWeatherRefresh)
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            forceWeatherRefresh: Boolean,
            allowNetwork: Boolean = true
        ) {
            if (appWidgetIds.isEmpty()) return

            val nowMs = System.currentTimeMillis()
            val locPrefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
            val appPrefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

            val lat = locPrefs.getString("lat", "22.19")?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: 22.19
            val lon = locPrefs.getString("lon", "88.42")?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: 88.42
            val method = locPrefs.getString("method", "MWL") ?: "MWL"
            val hanafi = locPrefs.getBoolean("hanafi", true)
            val highLatRule = locPrefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
            val hijriOffset = HijriDateHelper.getOffsetDays(context)
            val bangla = (appPrefs.getString("language", "en") ?: "en") == "bn"

            val offsets = mapOf(
                "fajr" to locPrefs.getInt("offset_fajr", 0),
                "dhuhr" to locPrefs.getInt("offset_dhuhr", 0),
                "asr" to locPrefs.getInt("offset_asr", 0),
                "maghrib" to locPrefs.getInt("offset_maghrib", 0),
                "isha" to locPrefs.getInt("offset_isha", 0)
            )

            val state = WaqtHudPrayerCalculator.compute(
                nowMs = nowMs,
                latitude = lat,
                longitude = lon,
                method = method,
                hanafi = hanafi,
                highLatitudeRule = highLatRule,
                offsetsMinutes = offsets,
                bangla = bangla
            )

            val locationName = resolveLocationName(context, lat, lon, bangla, forceWeatherRefresh, allowNetwork)
            val weather = resolveWeather(context, lat, lon, forceWeatherRefresh, allowNetwork)

            val gregLocale = if (bangla) Locale("bn", "IN") else Locale.ENGLISH
            val gregorianText = WaqtHudPrayerCalculator.localizeDigits(
                SimpleDateFormat("MMMM d, yyyy", gregLocale).format(Date(nowMs)),
                bangla
            )
            val hijriText = WaqtHudPrayerCalculator.localizeDigits(
                HijriDateHelper.formatToday(hijriOffset, bangla),
                bangla
            )

            val openAppIntent = PendingIntent.getActivity(
                context,
                ALARM_REQUEST_CODE + 1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("open_screen", "Prayer Times")
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (id in appWidgetIds) {
                try {
                    val options = manager.getAppWidgetOptions(id)
                    val (widthDp, heightDp) = extractBoundsDp(context, options)
                    val mode = WaqtHudPrayerCalculator.resolveSizeMode(widthDp, heightDp)
                    val ringDp = WaqtHudPrayerCalculator.ringDiameterDp(mode, widthDp, heightDp)
                    val ringPx = WaqtHudRenderer.dpToPx(context, ringDp)

                    Log.d(TAG, "Rendering id=$id bounds=${widthDp}x${heightDp}dp mode=$mode ring=${ringDp}dp")

                    val views = buildRemoteViews(
                        context = context,
                        mode = mode,
                        ringPx = ringPx,
                        state = state,
                        gregorianText = gregorianText,
                        hijriText = hijriText,
                        locationName = locationName,
                        weather = weather,
                        bangla = bangla,
                        clickIntent = openAppIntent
                    )
                    manager.updateAppWidget(id, views)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed updating widget id=$id, applying safe fallback", e)
                    runCatching {
                        val fallback = RemoteViews(context.packageName, R.layout.waqt_hud_widget_medium)
                        fallback.setImageViewResource(R.id.waqt_hud_ring, R.drawable.waqt_hud_ring_placeholder)
                        fallback.setOnClickPendingIntent(R.id.waqt_hud_root, openAppIntent)
                        manager.updateAppWidget(id, fallback)
                    }
                }
            }

            scheduleNextTick(context, nowMs, state)
        }

        private fun extractBoundsDp(context: Context, options: Bundle?): Pair<Int, Int> {
            if (options == null) return 320 to 200
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH)
            val isLandscape = context.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
            // In Android AppWidgetManager: portrait uses (MIN_WIDTH, MAX_HEIGHT); landscape uses (MAX_WIDTH, MIN_HEIGHT).
            val width = maxOf(140, if (isLandscape) maxW else minW)
            val height = maxOf(80, if (isLandscape) minH else maxH)
            return width to height
        }

        private fun buildRemoteViews(
            context: Context,
            mode: WaqtHudSizeMode,
            ringPx: Int,
            state: WaqtHudIntervalState?,
            gregorianText: String,
            hijriText: String,
            locationName: String,
            weather: CachedWeather,
            bangla: Boolean,
            clickIntent: PendingIntent
        ): RemoteViews {
            val layoutRes = when (mode) {
                WaqtHudSizeMode.LARGE -> R.layout.waqt_hud_widget_large
                WaqtHudSizeMode.MEDIUM -> R.layout.waqt_hud_widget_medium
                WaqtHudSizeMode.COMPACT -> R.layout.waqt_hud_widget_compact
            }
            val views = RemoteViews(context.packageName, layoutRes)
            views.setOnClickPendingIntent(R.id.waqt_hud_root, clickIntent)

            // Circular Ring Bitmap (primary visual identity in ALL modes)
            if (state != null) {
                val ringBmp = WaqtHudRenderer.renderRing(
                    diameterPx = ringPx,
                    prayerNameEnglish = state.activeEnglishName,
                    remainingText = state.remainingText,
                    progress = state.progress,
                    isEmergency = state.isEmergency
                )
                views.setImageViewBitmap(R.id.waqt_hud_ring, ringBmp)
            } else {
                views.setImageViewResource(R.id.waqt_hud_ring, R.drawable.waqt_hud_ring_placeholder)
            }

            if (mode == WaqtHudSizeMode.COMPACT) {
                return views
            }

            // Shared Medium + Large fields: Location & Temperature
            val displayLocation = locationName.ifBlank {
                if (bangla) "অবস্থান নির্ধারিত হয়নি" else "Set location"
            }
            bindLocalizedText(
                context = context,
                views = views,
                textViewId = R.id.waqt_hud_location,
                bnImageViewId = R.id.waqt_hud_location_bn,
                text = displayLocation,
                bangla = bangla,
                textSizeSp = if (mode == WaqtHudSizeMode.LARGE) 12f else 11f,
                color = 0xFFC2DCE0.toInt()
            )

            val tempText = if (weather.tempC != null) {
                WaqtHudPrayerCalculator.localizeDigits("${weather.tempC.roundToInt()}°C", bangla)
            } else {
                "--°C"
            }
            views.setTextViewText(R.id.waqt_hud_temp, tempText)

            if (mode == WaqtHudSizeMode.LARGE) {
                // Gregorian Date
                bindLocalizedText(
                    context = context,
                    views = views,
                    textViewId = R.id.waqt_hud_date_gregorian,
                    bnImageViewId = R.id.waqt_hud_date_gregorian_bn,
                    text = gregorianText,
                    bangla = bangla,
                    textSizeSp = 13f,
                    color = 0xFFC2DCE0.toInt()
                )
                // Hijri Date
                bindLocalizedText(
                    context = context,
                    views = views,
                    textViewId = R.id.waqt_hud_date_hijri,
                    bnImageViewId = R.id.waqt_hud_date_hijri_bn,
                    text = hijriText,
                    bangla = bangla,
                    textSizeSp = 13f,
                    color = 0xFF26EEDF.toInt()
                )
                // Humidity
                val humidityText = if (weather.humidityPct != null) {
                    val value = WaqtHudPrayerCalculator.localizeDigits("${weather.humidityPct}%", bangla)
                    if (bangla) "আর্দ্রতা $value" else "Humidity $value"
                } else {
                    if (bangla) "আর্দ্রতা --%" else "Humidity --%"
                }
                views.setTextViewText(R.id.waqt_hud_humidity, humidityText)
            }

            // 5-Prayer Timetable binding
            if (state != null) {
                bindTimetable(views, state, isLarge = (mode == WaqtHudSizeMode.LARGE))
            }

            return views
        }

        private fun bindLocalizedText(
            context: Context,
            views: RemoteViews,
            textViewId: Int,
            bnImageViewId: Int,
            text: String,
            bangla: Boolean,
            textSizeSp: Float,
            color: Int
        ) {
            if (bangla) {
                val scaledPx = textSizeSp * context.resources.displayMetrics.scaledDensity
                val bmp = WaqtHudRenderer.renderBengaliTextLine(context, text, scaledPx, color)
                if (bmp != null) {
                    views.setImageViewBitmap(bnImageViewId, bmp)
                    views.setViewVisibility(bnImageViewId, View.VISIBLE)
                    views.setViewVisibility(textViewId, View.GONE)
                    return
                }
            }
            views.setTextViewText(textViewId, text)
            views.setViewVisibility(textViewId, View.VISIBLE)
            views.setViewVisibility(bnImageViewId, View.GONE)
        }

        private fun bindTimetable(
            views: RemoteViews,
            state: WaqtHudIntervalState,
            isLarge: Boolean
        ) {
            val slotIds = mapOf(
                "fajr" to R.id.waqt_hud_slot_fajr,
                "dhuhr" to R.id.waqt_hud_slot_dhuhr,
                "asr" to R.id.waqt_hud_slot_asr,
                "maghrib" to R.id.waqt_hud_slot_maghrib,
                "isha" to R.id.waqt_hud_slot_isha
            )
            val nameIds = mapOf(
                "fajr" to R.id.waqt_hud_name_fajr,
                "dhuhr" to R.id.waqt_hud_name_dhuhr,
                "asr" to R.id.waqt_hud_name_asr,
                "maghrib" to R.id.waqt_hud_name_maghrib,
                "isha" to R.id.waqt_hud_name_isha
            )
            val startIds = mapOf(
                "fajr" to R.id.waqt_hud_start_fajr,
                "dhuhr" to R.id.waqt_hud_start_dhuhr,
                "asr" to R.id.waqt_hud_start_asr,
                "maghrib" to R.id.waqt_hud_start_maghrib,
                "isha" to R.id.waqt_hud_start_isha
            )
            val nextIds = mapOf(
                "fajr" to R.id.waqt_hud_next_fajr,
                "dhuhr" to R.id.waqt_hud_next_dhuhr,
                "asr" to R.id.waqt_hud_next_asr,
                "maghrib" to R.id.waqt_hud_next_maghrib,
                "isha" to R.id.waqt_hud_next_isha
            )
            val connIds = mapOf(
                "fajr" to R.id.waqt_hud_conn_fajr,
                "dhuhr" to R.id.waqt_hud_conn_dhuhr,
                "asr" to R.id.waqt_hud_conn_asr,
                "maghrib" to R.id.waqt_hud_conn_maghrib,
                "isha" to R.id.waqt_hud_conn_isha
            )

            val cyan = 0xFF26EEDF.toInt()
            val red = 0xFFFF3B4E.toInt()
            val white = 0xFFF2FAFA.toInt()
            val muted = 0xFF8BAAB0.toInt()

            for (slot in state.slots) {
                val containerId = slotIds[slot.id] ?: continue
                val nameId = nameIds[slot.id] ?: continue
                val startId = startIds[slot.id] ?: continue

                val activeAccent = if (state.isEmergency) red else cyan
                val bgRes = when {
                    slot.isActive && state.isEmergency -> R.drawable.waqt_hud_slot_active_red
                    slot.isActive -> R.drawable.waqt_hud_slot_active_cyan
                    else -> R.drawable.waqt_hud_slot_idle
                }
                views.setInt(containerId, "setBackgroundResource", bgRes)
                views.setTextViewText(nameId, slot.displayName)
                views.setTextColor(nameId, if (slot.isActive) activeAccent else white)
                views.setTextViewText(startId, slot.startTimeText)
                views.setTextColor(startId, if (slot.isActive) white else 0xFFD4E6E8.toInt())

                if (isLarge) {
                    val nextId = nextIds[slot.id] ?: continue
                    val connId = connIds[slot.id] ?: continue
                    views.setTextViewText(nextId, slot.nextTimeText)
                    views.setTextColor(nextId, if (slot.isActive) activeAccent else muted)
                    val connRes = when {
                        slot.isActive && state.isEmergency -> R.drawable.waqt_hud_connector_red
                        slot.isActive -> R.drawable.waqt_hud_connector_cyan
                        else -> R.drawable.waqt_hud_connector_dim
                    }
                    views.setImageViewResource(connId, connRes)
                }
            }
        }

        private data class CachedWeather(val tempC: Double?, val humidityPct: Int?)

        private fun resolveLocationName(
            context: Context,
            lat: Double,
            lon: Double,
            bangla: Boolean,
            forceRefresh: Boolean,
            allowNetwork: Boolean = true
        ): String {
            val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            val key = String.format(Locale.US, "%.2f,%.2f|%s", lat, lon, if (bangla) "bn" else "en")
            val cachedKey = prefs.getString("loc_key", "") ?: ""
            val cachedName = prefs.getString("loc_name", "") ?: ""

            if ((!allowNetwork && cachedKey == key) || (!forceRefresh && cachedKey == key && cachedName.isNotBlank())) {
                return cachedName
            }
            if (!allowNetwork) {
                return if (cachedKey == key) cachedName else ""
            }

            val resolved = runCatching {
                runBlocking {
                    LocationNameCache.resolve(context, lat, lon, bangla)
                }
            }.onFailure {
                Log.w(TAG, "Geocoder resolution failed for $key", it)
            }.getOrDefault("")

            return if (resolved.isNotBlank()) {
                prefs.edit()
                    .putString("loc_key", key)
                    .putString("loc_name", resolved)
                    .apply()
                resolved
            } else if (cachedKey == key) {
                cachedName
            } else {
                ""
            }
        }

        private fun resolveWeather(
            context: Context,
            lat: Double,
            lon: Double,
            forceRefresh: Boolean,
            allowNetwork: Boolean = true
        ): CachedWeather {
            val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            val coordKey = String.format(Locale.US, "%.2f,%.2f", lat, lon)
            val cachedKey = prefs.getString("weather_key", "") ?: ""
            val cachedAt = prefs.getLong("weather_at", 0L)
            val hasCachedForCoords = (cachedKey == coordKey) && prefs.contains("weather_temp")
            val now = System.currentTimeMillis()

            if (!allowNetwork) {
                return if (hasCachedForCoords) {
                    CachedWeather(
                        tempC = prefs.getFloat("weather_temp", Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                        humidityPct = prefs.getInt("weather_humidity", -1).takeIf { it >= 0 }
                    )
                } else {
                    CachedWeather(null, null)
                }
            }

            if (!forceRefresh && hasCachedForCoords && (now - cachedAt) in 0L..WEATHER_TTL_MS) {
                return CachedWeather(
                    tempC = prefs.getFloat("weather_temp", Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                    humidityPct = prefs.getInt("weather_humidity", -1).takeIf { it >= 0 }
                )
            }

            // Fetch live Open-Meteo data (same source as app's WeatherScreen)
            val fetched = runCatching {
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m&timezone=auto")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                }
                try {
                    val body = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val current = body.getJSONObject("current")
                    val temp = current.getDouble("temperature_2m")
                    val hum = current.getInt("relative_humidity_2m")
                    CachedWeather(temp, hum)
                } finally {
                    conn.disconnect()
                }
            }.onFailure {
                Log.w(TAG, "Weather fetch skipped/offline for $coordKey: ${it.message}")
            }.getOrNull()

            if (fetched?.tempC != null && fetched.humidityPct != null) {
                prefs.edit()
                    .putString("weather_key", coordKey)
                    .putLong("weather_at", now)
                    .putFloat("weather_temp", fetched.tempC.toFloat())
                    .putInt("weather_humidity", fetched.humidityPct)
                    .apply()
                return fetched
            }

            // Offline fallback only for matching coordinates (avoid stale data from old location)
            return if (hasCachedForCoords) {
                CachedWeather(
                    tempC = prefs.getFloat("weather_temp", Float.NaN).takeIf { it.isFinite() }?.toDouble(),
                    humidityPct = prefs.getInt("weather_humidity", -1).takeIf { it >= 0 }
                )
            } else {
                CachedWeather(null, null)
            }
        }

        private fun scheduleNextTick(
            context: Context,
            nowMs: Long,
            state: WaqtHudIntervalState?
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WaqtHudWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = tickPendingIntent(context)

            // Align to next minute boundary, and also ensure we wake at emergency start & prayer boundary
            val nextMinuteMs = ((nowMs / TICK_INTERVAL_MS) + 1L) * TICK_INTERVAL_MS + 150L
            var targetMs = nextMinuteMs

            if (state != null) {
                val emergencyStartMs = state.intervalEndMs - WaqtHudPrayerCalculator.EMERGENCY_THRESHOLD_MS
                if (emergencyStartMs in (nowMs + 1000L)..(nextMinuteMs - 1000L)) {
                    targetMs = emergencyStartMs + 150L
                }
                if (state.intervalEndMs in (nowMs + 1000L)..(targetMs - 1000L)) {
                    targetMs = state.intervalEndMs + 150L
                }
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, targetMs, pending)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, targetMs, pending)
                } else {
                    alarmManager.setExact(AlarmManager.RTC, targetMs, pending)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm denied, falling back to inexact RTC alarm", e)
                alarmManager.set(AlarmManager.RTC, targetMs, pending)
            }
        }

        private fun cancelScheduledTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(tickPendingIntent(context))
        }

        private fun tickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WaqtHudWidgetProvider::class.java).setAction(ACTION_TICK)
            return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
