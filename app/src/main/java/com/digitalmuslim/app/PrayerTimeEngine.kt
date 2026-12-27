package com.digitalmuslim.app

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Supported prayer calculation conventions.
 *
 * Defaults to [KARACHI] (18° Fajr / 18° Isha), the standard convention used
 * across West Bengal, India, Bangladesh, and South Asia.
 */
internal enum class PrayerCalculationMethod(
    val id: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val labelEn: String,
    val labelBn: String
) {
    KARACHI(
        id = "KARACHI",
        fajrAngle = 18.0,
        ishaAngle = 18.0,
        labelEn = "India / Karachi (18° / 18°)",
        labelBn = "ভারত / করাচি (১৮° / ১৮°)"
    ),
    MWL(
        id = "MWL",
        fajrAngle = 18.0,
        ishaAngle = 17.0,
        labelEn = "Muslim World League (18° / 17°)",
        labelBn = "মুসলিম ওয়ার্ল্ড লীগ (১৮° / ১৭°)"
    ),
    EGYPT(
        id = "EGYPT",
        fajrAngle = 19.5,
        ishaAngle = 17.5,
        labelEn = "Egyptian (19.5° / 17.5°)",
        labelBn = "মিশরীয় (১৯.৫° / ১৭.৫°)"
    ),
    ISNA(
        id = "ISNA",
        fajrAngle = 15.0,
        ishaAngle = 15.0,
        labelEn = "ISNA (15° / 15°)",
        labelBn = "ISNA (১৫° / ১৫°)"
    ),
    CUSTOM(
        id = "CUSTOM",
        fajrAngle = 18.0,
        ishaAngle = 18.0,
        labelEn = "Custom Angles",
        labelBn = "কাস্টম কোণ"
    );

    companion object {
        fun fromId(id: String?): PrayerCalculationMethod =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KARACHI
    }
}

/**
 * Centralized prayer calculation settings shared by the main app, timetable,
 * dashboard, notifications, and home screen widget.
 */
internal data class PrayerCalculationSettings(
    val latitude: Double = DEFAULT_LATITUDE,
    val longitude: Double = DEFAULT_LONGITUDE,
    val methodId: String = PrayerCalculationMethod.KARACHI.id,
    val fajrAngle: Double = 18.0,
    val ishaAngle: Double = 18.0,
    val hanafi: Boolean = true,
    val highLatitudeRule: String = "ANGLE_BASED",
    val dhuhrSafetyMinutes: Int = 2,
    val zawalMarginBeforeMinutes: Int = 5,
    val zawalMarginAfterMinutes: Int = 2,
    val offsetsMinutes: Map<String, Int> = emptyMap()
) {
    val method: PrayerCalculationMethod
        get() = PrayerCalculationMethod.fromId(methodId)

    val asrFactor: Double
        get() = if (hanafi) 2.0 else 1.0

    val resolvedFajrAngle: Double
        get() = if (method == PrayerCalculationMethod.CUSTOM) fajrAngle.coerceIn(10.0, 25.0) else method.fajrAngle

    val resolvedIshaAngle: Double
        get() = if (method == PrayerCalculationMethod.CUSTOM) ishaAngle.coerceIn(10.0, 25.0) else method.ishaAngle

    fun offsetFor(prayerKey: String): Int =
        if (prayerKey == "sunrise") 0 else (offsetsMinutes[prayerKey] ?: 0).coerceIn(-60, 60)

    fun signature(): String {
        val offsetsSig = OBLIGATORY_KEYS.joinToString(",") { "${offsetFor(it)}" }
        return String.format(
            Locale.US,
            "%.4f,%.4f|%s|%.2f,%.2f|%b|%s|%d|%d,%d|%s",
            latitude, longitude, method.id, resolvedFajrAngle, resolvedIshaAngle,
            hanafi, highLatitudeRule, dhuhrSafetyMinutes.coerceIn(0, 15),
            zawalMarginBeforeMinutes.coerceIn(1, 20), zawalMarginAfterMinutes.coerceIn(0, 15),
            offsetsSig
        )
    }

    companion object {
        const val PREFS_NAME = "prayer_location"
        const val DEFAULT_LATITUDE = 22.19
        const val DEFAULT_LONGITUDE = 88.42
        val OBLIGATORY_KEYS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    }
}

/**
 * Centralized Zawal (forbidden solar transit) data model shared by the main app
 * and the home screen widget.
 *
 * Clearly distinguishes the true astronomical [solarTransitMs] from the
 * configurable precautionary display window ([precautionaryStartMs]..[precautionaryEndMs]).
 * Never assumes 12:00 PM; recalculated daily from actual coordinates and timezone.
 */
internal data class ZawalWindow(
    val dateKey: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
    val solarTransitMs: Long,
    val solarTransitText: String,
    val precautionaryStartMs: Long,
    val precautionaryStartText: String,
    val precautionaryEndMs: Long,
    val precautionaryEndText: String,
    val marginBeforeMinutes: Int,
    val marginAfterMinutes: Int
) {
    fun isActive(nowMs: Long): Boolean = nowMs in precautionaryStartMs until precautionaryEndMs

    fun remainingUntilStartMs(nowMs: Long): Long =
        (precautionaryStartMs - nowMs).coerceAtLeast(0L)

    fun remainingUntilEndMs(nowMs: Long): Long =
        (precautionaryEndMs - nowMs).coerceAtLeast(0L)
}

/**
 * A single calculated prayer/reference entry with exact epoch timestamp and formatted displays.
 */
internal data class PrayerScheduleEntry(
    val key: String,             // "fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha"
    val rawName: String,         // "Fajr", "Sunrise", "Dhuhr", "Asr (Hanafi)" / "Asr (Standard)", "Maghrib", "Isha"
    val labelEn: String,         // "Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"
    val labelBn: String,         // Bengali label
    val displayTime12h: String,  // e.g. "04:52 AM"
    val displayTimeShort: String,// e.g. "04:52"
    val timestampMs: Long?,      // Exact epoch millis in target TimeZone
    val isObligatory: Boolean    // false for Sunrise
)

internal enum class ProhibitedPeriodType {
    SUNRISE,
    SOLAR_NOON,
    SUNSET
}

internal data class ProhibitedPeriod(
    val type: ProhibitedPeriodType,
    val startMs: Long,
    val startText: String,
    val endMs: Long,
    val endText: String,
    val labelEn: String,
    val labelBn: String
) {
    fun isActive(nowMs: Long): Boolean = nowMs in startMs until endMs

    fun remainingUntilStartMs(nowMs: Long): Long = (startMs - nowMs).coerceAtLeast(0L)

    fun remainingUntilEndMs(nowMs: Long): Long = (endMs - nowMs).coerceAtLeast(0L)
}

/**
 * All three Hanafi prohibited prayer periods (Awqat al-Karahah), calculated
 * astronomically each day from the user's coordinates and timezone.
 *
 * - [sunrise]: Astronomical sunrise (-0.833° asc) until Hanafi spear-height altitude (+4.5° asc).
 * - [solarNoon]: Precautionary window around astronomical solar transit (meridian passage).
 * - [sunset]: Sun descending past Hanafi spear-height altitude (+4.5° desc) until sunset (-0.833° desc / Maghrib).
 */
internal data class AwqatAlKarahah(
    val sunrise: ProhibitedPeriod,
    val solarNoon: ProhibitedPeriod,
    val sunset: ProhibitedPeriod,
    val ishraqStartMs: Long,
    val duhaStartMs: Long
) {
    fun allPeriods(): List<ProhibitedPeriod> = listOf(sunrise, solarNoon, sunset)

    fun activePeriod(nowMs: Long): ProhibitedPeriod? =
        allPeriods().firstOrNull { it.isActive(nowMs) }
}

/**
 * Complete daily prayer schedule (5 obligatory prayers + Sunrise reference + all 3 Hanafi prohibited periods).
 */
internal data class DailyPrayerSchedule(
    val dateKey: String,         // "YYYY-MM-DD"
    val timeZoneId: String,
    val settingsSignature: String,
    val entries: List<PrayerScheduleEntry>,
    val settings: PrayerCalculationSettings,
    val zawal: ZawalWindow,
    val karahah: AwqatAlKarahah
) {
    val obligatoryEntries: List<PrayerScheduleEntry>
        get() = entries.filter { it.isObligatory && it.timestampMs != null }

    fun entryByKey(key: String): PrayerScheduleEntry? = entries.firstOrNull { it.key == key }
}

/**
 * Authoritative live prayer state combining yesterday/today/tomorrow schedules
 * so overnight Isha -> next-day Fajr transitions are always exact.
 */
internal data class LivePrayerState(
    val todaySchedule: DailyPrayerSchedule,
    val yesterdayIshaMs: Long?,
    val tomorrowFajrEntry: PrayerScheduleEntry?,
    val currentKey: String,
    val nextEntry: PrayerScheduleEntry,
    val intervalStartMs: Long,
    val intervalEndMs: Long,
    val progress: Float,
    val remainingMs: Long,
    val isEmergency: Boolean
)

/**
 * SINGLE SOURCE OF TRUTH for all Digital Muslim prayer time calculations.
 *
 * Used identically by:
 *  - PrayerTimesScreen
 *  - DashboardScreen / WorshipDashboardScreen / ToolsHubScreen (via PrayerScheduleHelper)
 *  - PrayerNotificationScheduler
 *  - Waqt HUD Home Screen Widget
 *
 * Completely offline, deterministic, timezone-aware, and DST-safe.
 */
internal object PrayerTimeEngine {
    const val EMERGENCY_THRESHOLD_MS: Long = 5L * 60L * 1000L
    const val HANAFI_SPEAR_ALTITUDE_DEG: Double = 4.5

    private val EN_LABELS = mapOf(
        "fajr" to "Fajr",
        "sunrise" to "Sunrise",
        "dhuhr" to "Dhuhr",
        "asr" to "Asr",
        "maghrib" to "Maghrib",
        "isha" to "Isha"
    )

    private val BN_LABELS = mapOf(
        "fajr" to "ফজর",
        "sunrise" to "সূর্যোদয়",
        "dhuhr" to "যোহর",
        "asr" to "আসর",
        "maghrib" to "মাগরিব",
        "isha" to "ইশা"
    )

    // Small thread-safe in-memory cache keyed by "YYYY-MM-DD|tzId|settingsSignature"
    private val cacheLock = Any()
    private val dayCache = LinkedHashMap<String, DailyPrayerSchedule>(12, 0.75f, true)
    private const val MAX_CACHE_ENTRIES = 16

    /**
     * Clears the cached daily schedules (call on settings, location, date, or timezone change).
     */
    fun invalidateCache() {
        synchronized(cacheLock) {
            dayCache.clear()
        }
    }

    /**
     * Returns true only when valid persisted coordinates exist (never falls back to defaults).
     */
    fun hasLocation(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PrayerCalculationSettings.PREFS_NAME, Context.MODE_PRIVATE)
        val lat = prefs.getString("lat", null)?.toDoubleOrNull()
        val lon = prefs.getString("lon", null)?.toDoubleOrNull()
        return isValidCoordinatePair(lat, lon)
    }

    /**
     * Returns persisted prayer calculation settings or null when no location has been set yet.
     */
    fun loadSettingsOrNull(context: Context): PrayerCalculationSettings? =
        if (hasLocation(context)) loadSettings(context) else null

    /**
     * Reads shared prayer calculation settings from SharedPreferences("prayer_location").
     */
    fun loadSettings(context: Context): PrayerCalculationSettings {
        val prefs = context.getSharedPreferences(PrayerCalculationSettings.PREFS_NAME, Context.MODE_PRIVATE)
        val lat = prefs.getString("lat", null)
            ?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: PrayerCalculationSettings.DEFAULT_LATITUDE
        val lon = prefs.getString("lon", null)
            ?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: PrayerCalculationSettings.DEFAULT_LONGITUDE
        val method = PrayerCalculationMethod.fromId(prefs.getString("method", PrayerCalculationMethod.KARACHI.id))
        val customFajr = prefs.getFloat("custom_fajr_angle", method.fajrAngle.toFloat()).toDouble().coerceIn(10.0, 25.0)
        val customIsha = prefs.getFloat("custom_isha_angle", method.ishaAngle.toFloat()).toDouble().coerceIn(10.0, 25.0)
        val hanafi = prefs.getBoolean("hanafi", true)
        val highLatRule = prefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val dhuhrSafety = prefs.getInt("dhuhr_safety_minutes", 2).coerceIn(0, 15)
        val zawalBefore = prefs.getInt("zawal_margin_before", 5).coerceIn(1, 20)
        val zawalAfter = prefs.getInt("zawal_margin_after", dhuhrSafety).coerceIn(0, 15)
        val offsets = PrayerCalculationSettings.OBLIGATORY_KEYS.associateWith { key ->
            prefs.getInt("offset_$key", 0).coerceIn(-60, 60)
        }
        return PrayerCalculationSettings(
            latitude = lat,
            longitude = lon,
            methodId = method.id,
            fajrAngle = if (method == PrayerCalculationMethod.CUSTOM) customFajr else method.fajrAngle,
            ishaAngle = if (method == PrayerCalculationMethod.CUSTOM) customIsha else method.ishaAngle,
            hanafi = hanafi,
            highLatitudeRule = highLatRule,
            dhuhrSafetyMinutes = dhuhrSafety,
            zawalMarginBeforeMinutes = zawalBefore,
            zawalMarginAfterMinutes = zawalAfter,
            offsetsMinutes = offsets
        )
    }

    /**
     * Validates and persists settings centrally, invalidates caches, updates
     * DmLocationManager, reschedules prayer notifications, and refreshes Waqt HUD.
     */
    fun saveSettings(context: Context, settings: PrayerCalculationSettings) {
        val safeLat = settings.latitude.coerceIn(-90.0, 90.0)
        val safeLon = settings.longitude.coerceIn(-180.0, 180.0)
        val safeMethod = PrayerCalculationMethod.fromId(settings.methodId)
        val safeFajr = settings.fajrAngle.coerceIn(10.0, 25.0)
        val safeIsha = settings.ishaAngle.coerceIn(10.0, 25.0)
        val safeSafety = settings.dhuhrSafetyMinutes.coerceIn(0, 15)
        val safeZawalBefore = settings.zawalMarginBeforeMinutes.coerceIn(1, 20)
        val safeZawalAfter = settings.zawalMarginAfterMinutes.coerceIn(0, 15)

        val editor = context.getSharedPreferences(PrayerCalculationSettings.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("method", safeMethod.id)
            .putFloat("custom_fajr_angle", safeFajr.toFloat())
            .putFloat("custom_isha_angle", safeIsha.toFloat())
            .putBoolean("hanafi", settings.hanafi)
            .putString("high_latitude_rule", settings.highLatitudeRule)
            .putInt("dhuhr_safety_minutes", safeSafety)
            .putInt("zawal_margin_before", safeZawalBefore)
            .putInt("zawal_margin_after", safeZawalAfter)
        PrayerCalculationSettings.OBLIGATORY_KEYS.forEach { key ->
            editor.putInt("offset_$key", settings.offsetFor(key))
        }
        editor.apply()

        DmLocationManager.update(
            context = context,
            latitude = safeLat,
            longitude = safeLon,
            mode = "manual",
            label = DmLocationManager.savedLabel,
            triggerSideEffects = false
        )
        invalidateCache()
        PrayerNotificationScheduler.scheduleNext(context)
        WaqtHudWidgetProvider.requestRefresh(context)
    }

    /**
     * Convenience entry point using persisted app settings and device timezone.
     * Returns null if no valid location has been set yet.
     */
    fun getLiveState(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): LivePrayerState? {
        val settings = loadSettingsOrNull(context) ?: return null
        return computeLiveState(nowMs, settings, timeZone)
    }

    /**
     * Returns the single authoritative [DailyPrayerSchedule] for [dayCal], cached by date + tz + settings.
     */
    fun computeDaySchedule(
        dayCal: Calendar,
        settings: PrayerCalculationSettings,
        timeZone: TimeZone = dayCal.timeZone ?: TimeZone.getDefault()
    ): DailyPrayerSchedule {
        val dateKey = String.format(
            Locale.US, "%04d-%02d-%02d",
            dayCal.get(Calendar.YEAR),
            dayCal.get(Calendar.MONTH) + 1,
            dayCal.get(Calendar.DAY_OF_MONTH)
        )
        val sig = settings.signature()
        val cacheKey = "$dateKey|${timeZone.id}|$sig"

        synchronized(cacheLock) {
            dayCache[cacheKey]?.let { return it }
        }

        val rawPairs = calculateRawPairs(
            date = dayCal.time,
            latitude = settings.latitude,
            longitude = settings.longitude,
            fajrAngle = settings.resolvedFajrAngle,
            ishaAngle = settings.resolvedIshaAngle,
            asrFactor = settings.asrFactor,
            highLatitudeRule = settings.highLatitudeRule,
            dhuhrSafetyMinutes = settings.dhuhrSafetyMinutes,
            timeZone = timeZone
        )

        val parser12h = SimpleDateFormat("hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val shortFmt = SimpleDateFormat("hh:mm", Locale.US).apply { this.timeZone = timeZone }

        val entries = rawPairs.map { (rawName, rawValue) ->
            val key = keyFromRawName(rawName)
            val isObligatory = (key != "sunrise")
            val adjusted12h = if (isObligatory) adjustFormattedTime(rawValue, settings.offsetFor(key)) else rawValue

            val epochMs: Long? = if (adjusted12h == "N/A") {
                null
            } else {
                val parsed = runCatching { parser12h.parse(adjusted12h) }.getOrNull()
                if (parsed == null) null else {
                    val pCal = Calendar.getInstance(timeZone).apply { time = parsed }
                    Calendar.getInstance(timeZone).apply {
                        set(Calendar.YEAR, dayCal.get(Calendar.YEAR))
                        set(Calendar.MONTH, dayCal.get(Calendar.MONTH))
                        set(Calendar.DAY_OF_MONTH, dayCal.get(Calendar.DAY_OF_MONTH))
                        set(Calendar.HOUR_OF_DAY, pCal.get(Calendar.HOUR_OF_DAY))
                        set(Calendar.MINUTE, pCal.get(Calendar.MINUTE))
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                }
            }

            val shortDisplay = if (epochMs != null) shortFmt.format(Date(epochMs)) else adjusted12h.substringBefore(" ")

            PrayerScheduleEntry(
                key = key,
                rawName = rawName,
                labelEn = EN_LABELS[key] ?: rawName,
                labelBn = BN_LABELS[key] ?: rawName,
                displayTime12h = adjusted12h,
                displayTimeShort = shortDisplay,
                timestampMs = epochMs,
                isObligatory = isObligatory
            )
        }

        // Compute true astronomical solar transit (local solar noon) for this date & coordinates.
        // Never assumed to be 12:00 PM; strictly separated from the precautionary Zawal window.
        val transitHours = calculateSolarTransitHours(dayCal.time, settings.longitude, timeZone)
        val transitMinutes = ((transitHours * 60.0).roundToInt() % 1440 + 1440) % 1440
        val solarTransitMs = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, dayCal.get(Calendar.YEAR))
            set(Calendar.MONTH, dayCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, dayCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, transitMinutes / 60)
            set(Calendar.MINUTE, transitMinutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val marginBefore = settings.zawalMarginBeforeMinutes.coerceIn(1, 20)
        val marginAfter = settings.zawalMarginAfterMinutes.coerceIn(0, 15)
        val zawalStartMs = solarTransitMs - marginBefore * 60_000L
        val zawalEndMs = solarTransitMs + marginAfter * 60_000L
        val zawalFmt = SimpleDateFormat("hh:mm a", Locale.US).apply { this.timeZone = timeZone }

        val zawalWindow = ZawalWindow(
            dateKey = dateKey,
            latitude = settings.latitude,
            longitude = settings.longitude,
            timeZoneId = timeZone.id,
            solarTransitMs = solarTransitMs,
            solarTransitText = zawalFmt.format(Date(solarTransitMs)),
            precautionaryStartMs = zawalStartMs,
            precautionaryStartText = zawalFmt.format(Date(zawalStartMs)),
            precautionaryEndMs = zawalEndMs,
            precautionaryEndText = zawalFmt.format(Date(zawalEndMs)),
            marginBeforeMinutes = marginBefore,
            marginAfterMinutes = marginAfter
        )

        // Astronomical solar altitude timestamps for Hanafi spear-height (+4.5°):
        //  - Sunrise prohibition: sunrise (-0.833° asc) -> spear height (+4.5° asc)
        //  - Sunset prohibition:  spear height (+4.5° desc) -> sunset (-0.833° desc / Maghrib)
        val sunriseEntryMs = entries.firstOrNull { it.key == "sunrise" }?.timestampMs
            ?: (solarTransitMs - 6 * 3_600_000L)
        val maghribEntryMs = entries.firstOrNull { it.key == "maghrib" }?.timestampMs
            ?: (solarTransitMs + 6 * 3_600_000L)
        val asrEntryMs = entries.firstOrNull { it.key == "asr" }?.timestampMs
            ?: (solarTransitMs + 3 * 3_600_000L)

        fun fractionalHoursToEpoch(hours: Double): Long {
            val mins = ((hours * 60.0).roundToInt() % 1440 + 1440) % 1440
            return Calendar.getInstance(timeZone).apply {
                set(Calendar.YEAR, dayCal.get(Calendar.YEAR))
                set(Calendar.MONTH, dayCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, dayCal.get(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, mins / 60)
                set(Calendar.MINUTE, mins % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val spearHourOffset = calculateHourAngleForAltitude(
            date = dayCal.time,
            latitude = settings.latitude,
            altitudeDeg = HANAFI_SPEAR_ALTITUDE_DEG,
            timeZone = timeZone
        )
        val ishraqStartMs = if (spearHourOffset.isFinite()) {
            fractionalHoursToEpoch(transitHours - spearHourOffset).coerceIn(sunriseEntryMs + 60_000L, zawalStartMs)
        } else {
            (sunriseEntryMs + (zawalStartMs - sunriseEntryMs) / 16L).coerceAtMost(zawalStartMs)
        }
        val sunsetZawalStartMs = if (spearHourOffset.isFinite()) {
            fractionalHoursToEpoch(transitHours + spearHourOffset).coerceIn(asrEntryMs, maghribEntryMs - 60_000L)
        } else {
            (maghribEntryMs - (maghribEntryMs - asrEntryMs) / 8L).coerceAtLeast(asrEntryMs)
        }
        val duhaStartMs = ishraqStartMs + ((zawalStartMs - ishraqStartMs).coerceAtLeast(0L) / 3L)

        val karahah = AwqatAlKarahah(
            sunrise = ProhibitedPeriod(
                type = ProhibitedPeriodType.SUNRISE,
                startMs = sunriseEntryMs,
                startText = zawalFmt.format(Date(sunriseEntryMs)),
                endMs = ishraqStartMs,
                endText = zawalFmt.format(Date(ishraqStartMs)),
                labelEn = "Sunrise (Tuloo)",
                labelBn = "সূর্যোদয় (তুলূ)"
            ),
            solarNoon = ProhibitedPeriod(
                type = ProhibitedPeriodType.SOLAR_NOON,
                startMs = zawalStartMs,
                startText = zawalFmt.format(Date(zawalStartMs)),
                endMs = zawalEndMs,
                endText = zawalFmt.format(Date(zawalEndMs)),
                labelEn = "Solar Noon (Zawal)",
                labelBn = "মধ্যাহ্ন (জাওয়াল)"
            ),
            sunset = ProhibitedPeriod(
                type = ProhibitedPeriodType.SUNSET,
                startMs = sunsetZawalStartMs,
                startText = zawalFmt.format(Date(sunsetZawalStartMs)),
                endMs = maghribEntryMs,
                endText = zawalFmt.format(Date(maghribEntryMs)),
                labelEn = "Sunset (Ghurub)",
                labelBn = "সূর্যাস্ত (গুরুব)"
            ),
            ishraqStartMs = ishraqStartMs,
            duhaStartMs = duhaStartMs
        )

        val schedule = DailyPrayerSchedule(
            dateKey = dateKey,
            timeZoneId = timeZone.id,
            settingsSignature = sig,
            entries = entries,
            settings = settings,
            zawal = zawalWindow,
            karahah = karahah
        )

        synchronized(cacheLock) {
            dayCache[cacheKey] = schedule
            if (dayCache.size > MAX_CACHE_ENTRIES) {
                val oldestKey = dayCache.entries.firstOrNull()?.key
                if (oldestKey != null) dayCache.remove(oldestKey)
            }
        }
        return schedule
    }

    /**
     * Computes the full live prayer state across yesterday -> today -> tomorrow boundaries.
     */
    fun computeLiveState(
        nowMs: Long,
        settings: PrayerCalculationSettings,
        timeZone: TimeZone = TimeZone.getDefault()
    ): LivePrayerState? {
        val todayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterdayCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val tomorrowCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

        val yesterday = computeDaySchedule(yesterdayCal, settings, timeZone)
        val today = computeDaySchedule(todayCal, settings, timeZone)
        val tomorrow = computeDaySchedule(tomorrowCal, settings, timeZone)

        val fajr = today.entryByKey("fajr") ?: return null
        val dhuhr = today.entryByKey("dhuhr") ?: return null
        val asr = today.entryByKey("asr") ?: return null
        val maghrib = today.entryByKey("maghrib") ?: return null
        val isha = today.entryByKey("isha") ?: return null

        val fajrMs = fajr.timestampMs ?: return null
        val dhuhrMs = dhuhr.timestampMs ?: return null
        val asrMs = asr.timestampMs ?: return null
        val maghribMs = maghrib.timestampMs ?: return null
        val ishaMs = isha.timestampMs ?: return null

        val tomorrowFajr = tomorrow.entryByKey("fajr")
        val tomorrowFajrMs = tomorrowFajr?.timestampMs ?: (fajrMs + 86_400_000L)
        val yesterdayIshaMs = yesterday.entryByKey("isha")?.timestampMs ?: (ishaMs - 86_400_000L)

        val (currentKey, nextEntry, intervalStart, intervalEnd) = when {
            nowMs < fajrMs -> Quad("isha", fajr, yesterdayIshaMs, fajrMs)
            nowMs < dhuhrMs -> Quad("fajr", dhuhr, fajrMs, dhuhrMs)
            nowMs < asrMs -> Quad("dhuhr", asr, dhuhrMs, asrMs)
            nowMs < maghribMs -> Quad("asr", maghrib, asrMs, maghribMs)
            nowMs < ishaMs -> Quad("maghrib", isha, maghribMs, ishaMs)
            else -> Quad("isha", tomorrowFajr ?: fajr.copy(timestampMs = tomorrowFajrMs), ishaMs, tomorrowFajrMs)
        }

        val durationMs = (intervalEnd - intervalStart).coerceAtLeast(1L)
        val elapsedMs = (nowMs - intervalStart).coerceIn(0L, durationMs)
        val remainingMs = (intervalEnd - nowMs).coerceAtLeast(0L)
        val progress = (elapsedMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
        val isEmergency = remainingMs in 1L..EMERGENCY_THRESHOLD_MS

        return LivePrayerState(
            todaySchedule = today,
            yesterdayIshaMs = yesterdayIshaMs,
            tomorrowFajrEntry = tomorrowFajr,
            currentKey = currentKey,
            nextEntry = nextEntry,
            intervalStartMs = intervalStart,
            intervalEndMs = intervalEnd,
            progress = progress,
            remainingMs = remainingMs,
            isEmergency = isEmergency
        )
    }

    /**
     * Computes local astronomical solar transit (solar noon) in fractional hours
     * using the equation of time, longitude, and timezone (including DST offset).
     */
    fun calculateSolarTransitHours(
        date: Date,
        longitude: Double,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Double {
        val cal = Calendar.getInstance(timeZone).apply { time = date }
        val day = cal.get(Calendar.DAY_OF_YEAR)
        val gamma = 2.0 * PI / 365.0 * (day - 1)
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) -
                0.040849 * sin(2 * gamma)
            )
        val tz = (cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)) / 3_600_000.0
        return 12.0 + tz - longitude / 15.0 - eqTime / 60.0
    }

    /**
     * Computes solar hour angle offset (in fractional hours from solar transit)
     * when the sun reaches [altitudeDeg] for the given [date], [latitude], and [timeZone].
     */
    fun calculateHourAngleForAltitude(
        date: Date,
        latitude: Double,
        altitudeDeg: Double,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Double {
        val cal = Calendar.getInstance(timeZone).apply { time = date }
        val day = cal.get(Calendar.DAY_OF_YEAR)
        val gamma = 2.0 * PI / 365.0 * (day - 1)
        val decl =
            0.006918 -
                0.399912 * cos(gamma) +
                0.070257 * sin(gamma) -
                0.006758 * cos(2 * gamma) +
                0.000907 * sin(2 * gamma) -
                0.002697 * cos(3 * gamma) +
                0.00148 * sin(3 * gamma)
        val lat = Math.toRadians(latitude.coerceIn(-89.9, 89.9))
        val a = Math.toRadians(altitudeDeg)
        val denominator = cos(lat) * cos(decl)
        if (abs(denominator) < 1e-9) return Double.NaN
        val c = (sin(a) - sin(lat) * sin(decl)) / denominator
        if (c !in -1.0..1.0) return Double.NaN
        return Math.toDegrees(acos(c)) / 15.0
    }

    /**
     * Core offline astronomical prayer-time calculator (single implementation).
     */
    fun calculateRawPairs(
        date: Date,
        latitude: Double,
        longitude: Double,
        fajrAngle: Double = 18.0,
        ishaAngle: Double = 18.0,
        asrFactor: Double = 2.0,
        highLatitudeRule: String = "ANGLE_BASED",
        dhuhrSafetyMinutes: Int = 2,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<String, String>> {
        val cal = Calendar.getInstance(timeZone).apply { time = date }
        val day = cal.get(Calendar.DAY_OF_YEAR)
        val gamma = 2.0 * PI / 365.0 * (day - 1)
        val decl =
            0.006918 -
                0.399912 * cos(gamma) +
                0.070257 * sin(gamma) -
                0.006758 * cos(2 * gamma) +
                0.000907 * sin(2 * gamma) -
                0.002697 * cos(3 * gamma) +
                0.00148 * sin(3 * gamma)
        val lat = Math.toRadians(latitude.coerceIn(-89.9, 89.9))
        val noon = calculateSolarTransitHours(date, longitude, timeZone)

        fun hourAngle(altitude: Double): Double {
            val a = Math.toRadians(altitude)
            val denominator = cos(lat) * cos(decl)
            if (abs(denominator) < 1e-9) return Double.NaN
            val c = (sin(a) - sin(lat) * sin(decl)) / denominator
            if (c !in -1.0..1.0) return Double.NaN
            return Math.toDegrees(acos(c)) / 15.0
        }

        fun formatClock(hours: Double): String {
            if (!hours.isFinite()) return "N/A"
            val mins = ((hours * 60.0).roundToInt() % 1440 + 1440) % 1440
            val h = mins / 60
            val m = mins % 60
            val ampm = if (h < 12) "AM" else "PM"
            val h12 = if (h % 12 == 0) 12 else h % 12
            return String.format(Locale.US, "%02d:%02d %s", h12, m, ampm)
        }

        val sunriseAngle = hourAngle(-0.833)
        val sunrise = noon - sunriseAngle
        val sunset = noon + sunriseAngle
        val nightLength = if (sunrise.isFinite() && sunset.isFinite()) 24.0 - (sunset - sunrise) else Double.NaN

        fun nightPortion(angle: Double): Double = when (highLatitudeRule) {
            "MIDDLE_OF_NIGHT" -> 0.5
            "ONE_SEVENTH" -> 1.0 / 7.0
            else -> angle / 60.0
        }

        val fajrAngleTime = hourAngle(-fajrAngle)
        val ishaAngleTime = hourAngle(-ishaAngle)
        val fajr = when {
            fajrAngleTime.isFinite() -> noon - fajrAngleTime
            nightLength.isFinite() -> sunrise - nightLength * nightPortion(fajrAngle)
            else -> Double.NaN
        }
        val isha = when {
            ishaAngleTime.isFinite() -> noon + ishaAngleTime
            nightLength.isFinite() -> sunset + nightLength * nightPortion(ishaAngle)
            else -> Double.NaN
        }
        val shadowAltitude = Math.toDegrees(atan(1.0 / (asrFactor + tan(abs(lat - decl)))))
        val asr = noon + hourAngle(shadowAltitude)
        val dhuhr = noon + dhuhrSafetyMinutes.coerceIn(0, 15) / 60.0

        return listOf(
            "Fajr" to formatClock(fajr),
            "Sunrise" to formatClock(sunrise),
            "Dhuhr" to formatClock(dhuhr),
            (if (asrFactor >= 2.0) "Asr (Hanafi)" else "Asr (Standard)") to formatClock(asr),
            "Maghrib" to formatClock(sunset),
            "Isha" to formatClock(isha)
        )
    }

    /**
     * Adjusts a formatted "hh:mm AM/PM" time string by [offsetMinutes], wrapping cleanly across midnight.
     */
    fun adjustFormattedTime(value: String, offsetMinutes: Int): String {
        if (value == "N/A" || offsetMinutes == 0) return value
        val format = SimpleDateFormat("hh:mm a", Locale.US)
        val parsed = runCatching { format.parse(value) }.getOrNull() ?: return value
        return format.format(Date(parsed.time + offsetMinutes * 60_000L))
    }

    private fun keyFromRawName(rawName: String): String = when {
        rawName == "Fajr" -> "fajr"
        rawName == "Sunrise" -> "sunrise"
        rawName == "Dhuhr" -> "dhuhr"
        rawName.startsWith("Asr") -> "asr"
        rawName == "Maghrib" -> "maghrib"
        rawName == "Isha" -> "isha"
        else -> rawName.lowercase(Locale.US)
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
