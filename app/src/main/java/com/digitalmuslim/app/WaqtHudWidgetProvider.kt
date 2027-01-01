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
            if (action == ACTION_REFRESH ||
                action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == Intent.ACTION_DATE_CHANGED
            ) {
                PrayerTimeEngine.invalidateCache()
            }
            val forceWeather = (action == ACTION_REFRESH)
            val appCtx = context.applicationContext
            // Immediately render cached/offline RemoteViews and re-arm the alarm BEFORE
            // any network call so slow Geocoder/HTTP or goAsync() timeouts can never freeze the ring.
            runCatching {
                refreshAllWidgets(appCtx, forceWeatherRefresh = false, allowNetwork = false)
            }.onFailure {
                Log.e(TAG, "Immediate offline refresh failed for action=$action", it)
            }
            if (forceWeather || shouldRefreshNetworkMetadata(appCtx)) {
                val pendingResult = goAsync()
                Thread {
                    try {
                        refreshAllWidgets(appCtx, forceWeatherRefresh = forceWeather, allowNetwork = true)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error handling async broadcast action=$action", e)
                    } finally {
                        pendingResult.finish()
                    }
                }.start()
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        Log.d(TAG, "onUpdate ids=${appWidgetIds.joinToString()}")
        // Immediately push cached/offline RemoteViews synchronously so third-party
        // launchers (e.g. Lynx Launcher) never drop the widget while waiting on network.
        runCatching {
            updateWidgets(
                context.applicationContext,
                appWidgetManager,
                appWidgetIds,
                forceWeatherRefresh = false,
                allowNetwork = false
            )
        }.onFailure { Log.e(TAG, "Immediate cached onUpdate failed", it) }

        val pendingResult = goAsync()
        Thread {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds, forceWeatherRefresh = false, allowNetwork = true)
            } catch (e: Exception) {
                Log.e(TAG, "Error during async onUpdate", e)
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
        runCatching {
            updateWidgets(
                context = context.applicationContext,
                manager = appWidgetManager,
                appWidgetIds = intArrayOf(appWidgetId),
                forceWeatherRefresh = false,
                allowNetwork = false,
                optionsOverride = mapOf(appWidgetId to newOptions)
            )
        }.onFailure { Log.e(TAG, "Error handling resize for widgetId=$appWidgetId", it) }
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
        private const val WEATHER_RETRY_COOLDOWN_MS = 5L * 60L * 1000L // 5 minutes after failed fetch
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
            Intent.ACTION_DATE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )

        /**
         * Requests an immediate refresh of all Waqt HUD instances (e.g., on location or language change).
         */
        fun requestRefresh(context: Context) {
            val intent = Intent(context, WaqtHudWidgetProvider::class.java).setAction(ACTION_REFRESH)
            context.sendBroadcast(intent)
            AlienHudWidgets.requestRefreshAll(context)
        }

        internal fun shouldRefreshNetworkMetadata(context: Context): Boolean {
            val settings = PrayerTimeEngine.loadSettingsOrNull(context) ?: return false
            val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            val appPrefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
            val lang = appPrefs.getString("language", "en") ?: "en"
            val locKey = String.format(Locale.US, "%.2f,%.2f|%s", settings.latitude, settings.longitude, lang)
            val coordKey = String.format(Locale.US, "%.2f,%.2f", settings.latitude, settings.longitude)
            val locMissing = prefs.getString("loc_key", "") != locKey || prefs.getString("loc_name", "").isNullOrBlank()
            val now = System.currentTimeMillis()
            val lastAttempt = prefs.getLong("weather_attempt_at", 0L)
            val lastSuccess = prefs.getLong("weather_at", 0L)
            val weatherStale = prefs.getString("weather_key", "") != coordKey ||
                (now - lastSuccess) !in 0L..WEATHER_TTL_MS
            val retryAllowed = (now - lastAttempt) !in 0L..WEATHER_RETRY_COOLDOWN_MS
            return (locMissing || weatherStale) && retryAllowed
        }

        internal fun ensureSharedMetadataCached(context: Context): Boolean {
            val settings = PrayerTimeEngine.loadSettingsOrNull(context) ?: return false
            val appPrefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
            val lang = appPrefs.getString("language", "en") ?: "en"
            val beforeLoc = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).getString("loc_name", "")
            val beforeTemp = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).getFloat("weather_temp", Float.NaN)
            val resolvedLoc = resolveLocationName(context, settings.latitude, settings.longitude, lang, false, allowNetwork = true)
            val resolvedWeather = resolveWeather(context, settings.latitude, settings.longitude, false, allowNetwork = true)
            val afterTemp = resolvedWeather.tempC?.toFloat() ?: Float.NaN
            return (resolvedLoc.isNotBlank() && resolvedLoc != beforeLoc) ||
                (afterTemp.isFinite() && afterTemp != beforeTemp)
        }

        private fun refreshAllWidgets(
            context: Context,
            forceWeatherRefresh: Boolean,
            allowNetwork: Boolean = true
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WaqtHudWidgetProvider::class.java))
            if (ids.isEmpty()) {
                cancelScheduledTick(context)
                return
            }
            updateWidgets(context, manager, ids, forceWeatherRefresh, allowNetwork = allowNetwork)
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            forceWeatherRefresh: Boolean,
            allowNetwork: Boolean = true,
            optionsOverride: Map<Int, Bundle> = emptyMap()
        ) {
            if (appWidgetIds.isEmpty()) return

            val nowMs = System.currentTimeMillis()
            val settings = PrayerTimeEngine.loadSettingsOrNull(context)
            val appPrefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
            val locPrefs = context.getSharedPreferences(PrayerCalculationSettings.PREFS_NAME, Context.MODE_PRIVATE)
            val lang = appPrefs.getString("language", "en") ?: "en"
            val bangla = lang == "bn"
            val hijriOffset = HijriDateHelper.getOffsetDays(context)

            if (forceWeatherRefresh) {
                PrayerTimeEngine.invalidateCache()
            }

            val state: WaqtHudIntervalState?
            val locationName: String
            val weather: CachedWeather

            if (settings == null) {
                state = null
                locationName = ""
                weather = CachedWeather(null, null)
            } else {
                val lat = settings.latitude
                val lon = settings.longitude
                val savedLabel = locPrefs.getString("location_label", "").orEmpty().trim()
                val liveState = PrayerTimeEngine.computeLiveState(nowMs, settings)
                state = liveState?.let { WaqtHudPrayerCalculator.fromLiveState(it, lang, nowMs) }
                locationName = resolveLocationName(context, lat, lon, lang, forceWeatherRefresh, allowNetwork)
                    .ifBlank { savedLabel }
                weather = resolveWeather(context, lat, lon, forceWeatherRefresh, allowNetwork)
            }

            val gregLocale = when (lang) {
                "bn" -> Locale("bn", "IN")
                "ur" -> Locale("ur", "PK")
                else -> Locale.ENGLISH
            }
            val gregorianText = WaqtHudPrayerCalculator.localizeDigits(
                SimpleDateFormat("MMMM d, yyyy", gregLocale).format(Date(nowMs)),
                bangla
            )
            val hijriText = WaqtHudPrayerCalculator.localizeDigits(
                HijriDateHelper.formatToday(hijriOffset, lang),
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

            try {
                for (id in appWidgetIds) {
                    try {
                        val options = optionsOverride[id] ?: manager.getAppWidgetOptions(id)
                        val (widthDp, heightDp) = extractBoundsDp(context, options)
                        val mode = WaqtHudPrayerCalculator.resolveSizeMode(widthDp, heightDp)
                        val ringDp = WaqtHudPrayerCalculator.ringDiameterDp(mode, widthDp, heightDp)
                        val ringPx = WaqtHudRenderer.dpToPx(context, ringDp).coerceIn(120, 360)

                        Log.d(TAG, "Rendering id=$id bounds=${widthDp}x${heightDp}dp mode=$mode ring=${ringDp}dp (${ringPx}px) hasLoc=${settings != null}")

                        val views = buildRemoteViews(
                            context = context,
                            mode = mode,
                            ringPx = ringPx,
                            state = state,
                            gregorianText = gregorianText,
                            hijriText = hijriText,
                            locationName = locationName,
                            weather = weather,
                            lang = lang,
                            hasLocation = settings != null,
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
            } finally {
                if (state != null) {
                    scheduleNextTick(context, nowMs, state)
                } else {
                    cancelScheduledTick(context)
                }
            }
        }

        private fun extractBoundsDp(context: Context, options: Bundle?): Pair<Int, Int> {
            if (options == null) return 320 to 200
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).takeIf { it > 0 } ?: 250
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW).takeIf { it > 0 } ?: minW
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).takeIf { it > 0 } ?: 110
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH).takeIf { it > 0 } ?: minH
            val isLandscape = context.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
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
            lang: String,
            hasLocation: Boolean,
            clickIntent: PendingIntent
        ): RemoteViews {
            val bangla = lang == "bn"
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
                    isEmergency = state.isEmergency,
                    showZawalWarningSegment = (state.activeId == "duha")
                )
                views.setImageViewBitmap(R.id.waqt_hud_ring, ringBmp)
            } else {
                views.setImageViewResource(R.id.waqt_hud_ring, R.drawable.waqt_hud_ring_placeholder)
            }

            if (mode == WaqtHudSizeMode.COMPACT) {
                return views
            }

            // Shared Medium + Large fields: Location & Temperature
            val displayLocation = when {
                !hasLocation -> when (lang) {
                    "bn" -> "অবস্থান নির্ধারিত হয়নি"
                    "ur" -> "مقام منتخب کریں"
                    else -> "Location not set"
                }
                locationName.isNotBlank() -> locationName
                else -> when (lang) {
                    "bn" -> "নির্বাচিত অবস্থান"
                    "ur" -> "منتخب مقام"
                    else -> "Selected location"
                }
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

            val tempText = if (hasLocation && weather.tempC != null) {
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
                val humidityText = if (hasLocation && weather.humidityPct != null) {
                    val value = WaqtHudPrayerCalculator.localizeDigits("${weather.humidityPct}%", bangla)
                    when (lang) {
                        "bn" -> "আর্দ্রতা $value"
                        "ur" -> "نمی $value"
                        else -> "Humidity $value"
                    }
                } else {
                    when (lang) {
                        "bn" -> "আর্দ্রতা --%"
                        "ur" -> "نمی --%"
                        else -> "Humidity --%"
                    }
                }
                views.setTextViewText(R.id.waqt_hud_humidity, humidityText)
            }

            // 5-Prayer Timetable binding (never show placeholder times if location is unset)
            if (state != null) {
                bindTimetable(views, state, isLarge = (mode == WaqtHudSizeMode.LARGE))
            } else {
                clearTimetable(views, lang, isLarge = (mode == WaqtHudSizeMode.LARGE))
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

        private fun clearTimetable(views: RemoteViews, lang: String, isLarge: Boolean) {
            val entries = listOf(
                Triple(R.id.waqt_hud_name_fajr, R.id.waqt_hud_start_fajr, R.id.waqt_hud_next_fajr) to
                    when (lang) { "bn" -> "ফজর"; "ur" -> "فجر"; else -> "Fajr" },
                Triple(R.id.waqt_hud_name_dhuhr, R.id.waqt_hud_start_dhuhr, R.id.waqt_hud_next_dhuhr) to
                    when (lang) { "bn" -> "যোহর"; "ur" -> "ظہر"; else -> "Dhuhr" },
                Triple(R.id.waqt_hud_name_asr, R.id.waqt_hud_start_asr, R.id.waqt_hud_next_asr) to
                    when (lang) { "bn" -> "আসর"; "ur" -> "عصر"; else -> "Asr" },
                Triple(R.id.waqt_hud_name_maghrib, R.id.waqt_hud_start_maghrib, R.id.waqt_hud_next_maghrib) to
                    when (lang) { "bn" -> "মাগরিব"; "ur" -> "مغرب"; else -> "Maghrib" },
                Triple(R.id.waqt_hud_name_isha, R.id.waqt_hud_start_isha, R.id.waqt_hud_next_isha) to
                    when (lang) { "bn" -> "ইশা"; "ur" -> "عشاء"; else -> "Isha" }
            )
            entries.forEach { (ids, label) ->
                views.setTextViewText(ids.first, label)
                views.setTextColor(ids.first, 0xFF8BAAB0.toInt())
                views.setTextViewText(ids.second, "--:--")
                views.setTextColor(ids.second, 0xFF8BAAB0.toInt())
                if (isLarge) {
                    views.setTextViewText(ids.third, "--:--")
                    views.setTextColor(ids.third, 0xFF6B8A90.toInt())
                }
            }
        }

        private data class CachedWeather(val tempC: Double?, val humidityPct: Int?)

        private fun resolveLocationName(
            context: Context,
            lat: Double,
            lon: Double,
            lang: String,
            forceRefresh: Boolean,
            allowNetwork: Boolean = true
        ): String {
            val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            val key = String.format(Locale.US, "%.2f,%.2f|%s", lat, lon, lang)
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
                    LocationNameCache.resolve(context, lat, lon, lang)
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

            // Record attempt time first so offline failures back off for WEATHER_RETRY_COOLDOWN_MS
            prefs.edit().putLong("weather_attempt_at", now).apply()

            // Fetch live Open-Meteo data (same source as app's WeatherScreen)
            val fetched = runCatching {
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m&timezone=auto")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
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
