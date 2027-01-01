package com.digitalmuslim.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

/**
 * Shared coordinator and offline-first AppWidgetProvider base for the 6 Alien-Tech HUD widgets.
 *
 * Uses the exact same PrayerTimeEngine, HijriDateHelper, and shared `waqt_hud_cache` prefs
 * (location name + Open-Meteo weather) as [WaqtHudWidgetProvider], with zero duplicate network
 * requests and zero unsupported RemoteViews actions.
 */
internal object AlienHudWidgets {
    const val ACTION_TICK_PREFIX = "com.digitalmuslim.app.ACTION_ALIEN_HUD_TICK_"
    const val ACTION_REFRESH = "com.digitalmuslim.app.ACTION_ALIEN_HUD_REFRESH"
    private const val CACHE_PREFS = "waqt_hud_cache"
    private const val TICK_INTERVAL_MS = 60_000L
    private const val TAG = "AlienHUD"

    val PROVIDER_CLASSES: List<Pair<AlienHudDesign, Class<out AlienHudBaseWidgetProvider>>> = listOf(
        AlienHudDesign.ASTROLABE_01 to AlienHudAstrolabeWidgetProvider::class.java,
        AlienHudDesign.TELEMETRY_02 to AlienHudTelemetryWidgetProvider::class.java,
        AlienHudDesign.RAIL_03 to AlienHudRailWidgetProvider::class.java,
        AlienHudDesign.QUANTUM_04 to AlienHudQuantumWidgetProvider::class.java,
        AlienHudDesign.OBSERVATORY_05 to AlienHudObservatoryWidgetProvider::class.java,
        AlienHudDesign.VISOR_06 to AlienHudVisorWidgetProvider::class.java
    )

    fun tickAction(design: AlienHudDesign): String = "$ACTION_TICK_PREFIX${design.number}"

    /**
     * Broadcasts a refresh request to all 6 Alien-Tech HUD widget providers that currently
     * have placed instances on the Home Screen. Called from [WaqtHudWidgetProvider.requestRefresh].
     */
    fun requestRefreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for ((_, cls) in PROVIDER_CLASSES) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, cls).setAction(ACTION_REFRESH)
                runCatching { context.sendBroadcast(intent) }
            }
        }
    }

    internal fun updateDesignWidgets(
        context: Context,
        manager: AppWidgetManager,
        design: AlienHudDesign,
        providerClass: Class<out AlienHudBaseWidgetProvider>,
        appWidgetIds: IntArray,
        optionsOverride: Map<Int, Bundle> = emptyMap()
    ) {
        if (appWidgetIds.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val settings = PrayerTimeEngine.loadSettingsOrNull(context)
        val appPrefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val locPrefs = context.getSharedPreferences(PrayerCalculationSettings.PREFS_NAME, Context.MODE_PRIVATE)
        val cachePrefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val lang = appPrefs.getString("language", "en") ?: "en"
        val bn = lang == "bn"
        val hijriOffset = HijriDateHelper.getOffsetDays(context)

        val liveState = settings?.let { PrayerTimeEngine.computeLiveState(nowMs, it) }
        val hudState = liveState?.let { WaqtHudPrayerCalculator.fromLiveState(it, lang, nowMs) }
        val today = liveState?.todaySchedule

        val savedLabel = locPrefs.getString("location_label", "").orEmpty().trim()
        val locKey = if (settings != null) {
            String.format(Locale.US, "%.2f,%.2f|%s", settings.latitude, settings.longitude, lang)
        } else ""
        val coordKey = if (settings != null) {
            String.format(Locale.US, "%.2f,%.2f", settings.latitude, settings.longitude)
        } else ""

        val cachedLoc = if (locKey.isNotEmpty() && cachePrefs.getString("loc_key", "") == locKey) {
            cachePrefs.getString("loc_name", "").orEmpty().trim()
        } else ""
        val locationName = cachedLoc.ifBlank { savedLabel }.ifBlank {
            if (settings != null) {
                when (lang) {
                    "bn" -> "নির্বাচিত অবস্থান"
                    "ur" -> "منتخب مقام"
                    else -> "Selected location"
                }
            } else ""
        }

        val hasWeather = coordKey.isNotEmpty() &&
            cachePrefs.getString("weather_key", "") == coordKey &&
            cachePrefs.contains("weather_temp")
        val tempC = if (hasWeather) {
            cachePrefs.getFloat("weather_temp", Float.NaN).takeIf { it.isFinite() }?.toDouble()
        } else null
        val humidityPct = if (hasWeather) {
            cachePrefs.getInt("weather_humidity", -1).takeIf { it >= 0 }
        } else null

        val gregLocale = when (lang) {
            "bn" -> Locale("bn", "IN")
            "ur" -> Locale("ur", "PK")
            else -> Locale.ENGLISH
        }
        val tz = TimeZone.getDefault()
        val fmt12 = SimpleDateFormat("hh:mm a", Locale.US).apply { timeZone = tz }
        val fmtNoAp = SimpleDateFormat("hh:mm", Locale.US).apply { timeZone = tz }
        val fmtTimeShort = SimpleDateFormat("h:mm", Locale.US).apply { timeZone = tz }
        val fmtGregFull = SimpleDateFormat("MMMM d, yyyy", gregLocale).apply { timeZone = tz }
        val fmtGregShort = SimpleDateFormat("MMM d", gregLocale).apply { timeZone = tz }

        val (hijriYear, hijriMonth, hijriDay) = HijriDateHelper.todayTriple(hijriOffset)
        val hmIdx = (hijriMonth - 1).coerceIn(0, 11)
        val hijriMonthName = when (lang) {
            "bn" -> HijriDateHelper.monthsBn[hmIdx]
            "ur" -> HijriDateHelper.monthsUr[hmIdx]
            else -> HijriDateHelper.monthsEn[hmIdx]
        }
        val hijriFull = WaqtHudPrayerCalculator.localizeDigits(HijriDateHelper.formatToday(hijriOffset, lang), bn)
        val hijriShort = WaqtHudPrayerCalculator.localizeDigits("$hijriDay $hijriMonthName", bn)
        val hijriDaysInMonth = if (hijriMonth % 2 == 1) 30 else 29
        val hijriStartWeekday = AlienHudTelemetry.hijriMonthStartWeekday(nowMs, hijriDay)

        val sunriseMs = today?.entryByKey("sunrise")?.timestampMs
        val sunsetMs = today?.entryByKey("maghrib")?.timestampMs
        val ishraqMs = today?.karahah?.ishraqStartMs
        val duhaMs = today?.karahah?.duhaStartMs
        val zawalStartMs = today?.karahah?.solarNoon?.startMs
        val transitMs = today?.karahah?.solarNoon?.let { (it.startMs + it.endMs) / 2L }

        fun fmtOpt(ms: Long?): String = if (ms != null) {
            WaqtHudPrayerCalculator.localizeDigits(fmtTimeShort.format(Date(ms)), bn)
        } else "--:--"

        val daylightMin = if (sunriseMs != null && sunsetMs != null && sunsetMs > sunriseMs) {
            ((sunsetMs - sunriseMs) / 60_000L).toInt()
        } else 0

        val solarAltDeg = settings?.let { AlienHudTelemetry.solarAltitudeDeg(it.latitude, it.longitude, nowMs) }
        val qiblaText = settings?.let { AlienHudTelemetry.formatQibla(it.latitude, it.longitude, lang) } ?: "--"

        val nextPair = hudState?.let { AlienHudTelemetry.nextObligatoryPrayer(it, nowMs) }
        val nextKey = nextPair?.first?.id.orEmpty()
        val nextLabel = nextPair?.first?.displayName ?: when (lang) {
            "bn" -> "পরবর্তী"
            "ur" -> "اگلی"
            else -> "Next"
        }
        val nextRemText = nextPair?.second?.let { WaqtHudPrayerCalculator.formatRemaining(it) } ?: "--m"

        val openAppIntent = PendingIntent.getActivity(
            context,
            design.alarmRequestCode + 100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_screen", "Prayer Times")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val density = context.resources.displayMetrics.density

        try {
            for (id in appWidgetIds) {
                try {
                    val options = optionsOverride[id] ?: manager.getAppWidgetOptions(id)
                    val (wDp, hDp) = extractBoundsDp(context, options)
                    val (wPx, hPx) = AlienHudTelemetry.clampBitmapSize(wDp, hDp, density)
                    val model = AlienHudRenderModel(
                        design = design,
                        widthPx = wPx,
                        heightPx = hPx,
                        widthDp = wDp,
                        heightDp = hDp,
                        nowMs = nowMs,
                        lang = lang,
                        clockText = fmt12.format(Date(nowMs)),
                        clockNoAmPm = fmtNoAp.format(Date(nowMs)),
                        gregShort = WaqtHudPrayerCalculator.localizeDigits(fmtGregShort.format(Date(nowMs)), bn),
                        gregFull = WaqtHudPrayerCalculator.localizeDigits(fmtGregFull.format(Date(nowMs)), bn),
                        hijriShort = hijriShort,
                        hijriFull = hijriFull,
                        hijriMonthName = hijriMonthName,
                        hijriYear = hijriYear,
                        hijriDay = hijriDay,
                        hijriDaysInMonth = hijriDaysInMonth,
                        hijriStartWeekday = hijriStartWeekday,
                        locationName = locationName,
                        hasLocation = settings != null,
                        tempC = tempC,
                        humidityPct = humidityPct,
                        latDeg = settings?.latitude,
                        lonDeg = settings?.longitude,
                        sunriseMs = sunriseMs,
                        sunsetMs = sunsetMs,
                        ishraqMs = ishraqMs,
                        duhaMs = duhaMs,
                        zawalStartMs = zawalStartMs,
                        transitMs = transitMs,
                        sunriseText = fmtOpt(sunriseMs),
                        sunsetText = fmtOpt(sunsetMs),
                        ishraqText = fmtOpt(ishraqMs),
                        duhaText = fmtOpt(duhaMs),
                        zawalText = fmtOpt(zawalStartMs),
                        transitText = fmtOpt(transitMs),
                        daylightMin = daylightMin,
                        solarAltDeg = solarAltDeg,
                        qiblaText = qiblaText,
                        state = hudState,
                        nextObligatoryKey = nextKey,
                        nextObligatoryLabel = nextLabel,
                        nextObligatoryRemText = nextRemText
                    )
                    val bmp = AlienHudRenderer.render(context, model)
                    val views = RemoteViews(context.packageName, R.layout.alien_hud_widget)
                    attachHudBitmap(views, bmp, design, id)
                    views.setViewVisibility(R.id.alien_hud_canvas, View.VISIBLE)
                    views.setViewVisibility(R.id.alien_hud_fallback_box, View.GONE)
                    views.setOnClickPendingIntent(R.id.alien_hud_root, openAppIntent)
                    manager.updateAppWidget(id, views)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed rendering HUD #${design.number} id=$id", e)
                    runCatching {
                        val fallback = RemoteViews(context.packageName, R.layout.alien_hud_widget)
                        fallback.setViewVisibility(R.id.alien_hud_canvas, View.GONE)
                        fallback.setViewVisibility(R.id.alien_hud_fallback_box, View.VISIBLE)
                        fallback.setTextViewText(R.id.alien_hud_fallback_label, "HUD #${design.number} · ${design.titleEn}")
                        fallback.setOnClickPendingIntent(R.id.alien_hud_root, openAppIntent)
                        manager.updateAppWidget(id, fallback)
                    }
                }
            }
        } finally {
            if (hudState != null) {
                scheduleNextTick(context, design, providerClass, nowMs, hudState)
            } else {
                cancelScheduledTick(context, design, providerClass)
            }
        }
    }

    /**
     * Compresses the transparent frosted-glass Bitmap to PNG (~20-45 KB) and sends it via
     * [Icon.createWithData] so third-party launchers (e.g. Lynx Launcher) never drop oversized
     * 700+ KB raw ARGB_8888 RemoteViews Binder transactions.
     */
    private fun attachHudBitmap(views: RemoteViews, bmp: Bitmap, design: AlienHudDesign, widgetId: Int) {
        val pngBytes = runCatching {
            ByteArrayOutputStream().use { out ->
                if (bmp.compress(Bitmap.CompressFormat.PNG, 92, out)) out.toByteArray() else null
            }
        }.getOrNull()

        if (pngBytes != null && pngBytes.isNotEmpty() && pngBytes.size <= 180_000) {
            Log.d(TAG, "HUD #${design.number} id=$widgetId ${bmp.width}x${bmp.height} PNG=${pngBytes.size / 1024}KB")
            views.setImageViewIcon(R.id.alien_hud_canvas, Icon.createWithData(pngBytes, 0, pngBytes.size))
            return
        }

        // Safe raw Bitmap fallback strictly capped under ~250 KB (matching WaqtHudRenderer's working ring cap)
        val maxFallbackPx = 62_500
        val rawPixels = bmp.width.toLong() * bmp.height.toLong()
        val safeBmp = if (rawPixels > maxFallbackPx) {
            val scale = kotlin.math.sqrt(maxFallbackPx.toDouble() / rawPixels.toDouble())
            Bitmap.createScaledBitmap(
                bmp,
                max(160, (bmp.width * scale).toInt()),
                max(80, (bmp.height * scale).toInt()),
                true
            )
        } else {
            bmp
        }
        Log.d(TAG, "HUD #${design.number} id=$widgetId fallback raw ${safeBmp.width}x${safeBmp.height}")
        views.setImageViewBitmap(R.id.alien_hud_canvas, safeBmp)
    }

    private fun extractBoundsDp(context: Context, options: Bundle?): Pair<Int, Int> {
        if (options == null) return 320 to 160
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).takeIf { it > 0 } ?: 250
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW).takeIf { it > 0 } ?: minW
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).takeIf { it > 0 } ?: 110
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH).takeIf { it > 0 } ?: minH
        val isLand = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return max(120, if (isLand) maxW else minW) to max(64, if (isLand) minH else maxH)
    }

    internal fun scheduleNextTick(
        context: Context,
        design: AlienHudDesign,
        providerClass: Class<out AlienHudBaseWidgetProvider>,
        nowMs: Long,
        state: WaqtHudIntervalState?
    ) {
        val manager = AppWidgetManager.getInstance(context)
        if (manager.getAppWidgetIds(ComponentName(context, providerClass)).isEmpty()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = tickPendingIntent(context, design, providerClass)
        val nextMinuteMs = ((nowMs / TICK_INTERVAL_MS) + 1L) * TICK_INTERVAL_MS + 200L
        var targetMs = nextMinuteMs

        if (state != null) {
            val emergencyMs = state.intervalEndMs - WaqtHudPrayerCalculator.EMERGENCY_THRESHOLD_MS
            if (emergencyMs in (nowMs + 1000L)..(nextMinuteMs - 1000L)) {
                targetMs = emergencyMs + 200L
            }
            if (state.intervalEndMs in (nowMs + 1000L)..(targetMs - 1000L)) {
                targetMs = state.intervalEndMs + 200L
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
            Log.w(TAG, "Exact alarm denied for HUD #${design.number}, using inexact", e)
            alarmManager.set(AlarmManager.RTC, targetMs, pending)
        }
    }

    internal fun cancelScheduledTick(
        context: Context,
        design: AlienHudDesign,
        providerClass: Class<out AlienHudBaseWidgetProvider>
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(tickPendingIntent(context, design, providerClass))
    }

    private fun tickPendingIntent(
        context: Context,
        design: AlienHudDesign,
        providerClass: Class<out AlienHudBaseWidgetProvider>
    ): PendingIntent {
        val intent = Intent(context, providerClass).setAction(tickAction(design))
        return PendingIntent.getBroadcast(
            context,
            design.alarmRequestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

abstract class AlienHudBaseWidgetProvider(
    internal val design: AlienHudDesign
) : AppWidgetProvider() {

    private val handledActions by lazy {
        setOf(
            AlienHudWidgets.tickAction(design),
            AlienHudWidgets.ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in handledActions) return
        if (action == AlienHudWidgets.ACTION_REFRESH ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED
        ) {
            PrayerTimeEngine.invalidateCache()
        }
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx)
        val ids = manager.getAppWidgetIds(ComponentName(appCtx, this::class.java))
        if (ids.isEmpty()) {
            AlienHudWidgets.cancelScheduledTick(appCtx, design, this::class.java)
            return
        }
        runCatching {
            AlienHudWidgets.updateDesignWidgets(appCtx, manager, design, this::class.java, ids)
        }
        if (WaqtHudWidgetProvider.shouldRefreshNetworkMetadata(appCtx)) {
            val pending = goAsync()
            Thread {
                try {
                    if (WaqtHudWidgetProvider.ensureSharedMetadataCached(appCtx)) {
                        AlienHudWidgets.updateDesignWidgets(appCtx, manager, design, this::class.java, ids)
                    }
                } finally {
                    pending.finish()
                }
            }.start()
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appCtx = context.applicationContext
        runCatching {
            AlienHudWidgets.updateDesignWidgets(
                appCtx,
                appWidgetManager,
                design,
                this::class.java,
                appWidgetIds
            )
        }
        if (WaqtHudWidgetProvider.shouldRefreshNetworkMetadata(appCtx)) {
            val pending = goAsync()
            Thread {
                try {
                    if (WaqtHudWidgetProvider.ensureSharedMetadataCached(appCtx)) {
                        AlienHudWidgets.updateDesignWidgets(
                            appCtx,
                            appWidgetManager,
                            design,
                            this::class.java,
                            appWidgetIds
                        )
                    }
                } finally {
                    pending.finish()
                }
            }.start()
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        runCatching {
            AlienHudWidgets.updateDesignWidgets(
                context.applicationContext,
                appWidgetManager,
                design,
                this::class.java,
                intArrayOf(appWidgetId),
                optionsOverride = mapOf(appWidgetId to newOptions)
            )
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        AlienHudWidgets.scheduleNextTick(context, design, this::class.java, System.currentTimeMillis(), null)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        AlienHudWidgets.cancelScheduledTick(context, design, this::class.java)
    }
}

class AlienHudAstrolabeWidgetProvider : AlienHudBaseWidgetProvider(AlienHudDesign.ASTROLABE_01)
class AlienHudTelemetryWidgetProvider : AlienHudBaseWidgetProvider(AlienHudDesign.TELEMETRY_02)
class AlienHudRailWidgetProvider : AlienHudBaseWidgetProvider(AlienHudDesign.RAIL_03)
class AlienHudQuantumWidgetProvider : AlienHudBaseWidgetProvider(AlienHudDesign.QUANTUM_04)
class AlienHudObservatoryWidgetProvider : AlienHudBaseWidgetProvider(AlienHudDesign.OBSERVATORY_05)
class AlienHudVisorWidgetProvider : AlienHudBaseWidgetProvider(AlienHudDesign.VISOR_06)
