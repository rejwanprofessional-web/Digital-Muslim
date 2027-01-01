package com.digitalmuslim.app

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The 6 Alien-Tech frosted-glass HUD Home Screen widget designs added alongside
 * the existing Waqt HUD widget (7 total widgets in the Android launcher picker).
 */
internal enum class AlienHudDesign(
    val number: String,
    val titleEn: String,
    val titleBn: String,
    val titleUr: String,
    val alarmRequestCode: Int
) {
    ASTROLABE_01("01", "Astrolabe Core", "অ্যাস্ট্রোল্যাব কোর", "ایسٹرولیب کور", 88501),
    TELEMETRY_02("02", "Telemetry Bridge", "টেলিমেট্রি ব্রিজ", "ٹیلی میٹری برج", 88502),
    RAIL_03("03", "Phase-Lock Rail", "ফেজ-লক রেল", "فیز لاک ریل", 88503),
    QUANTUM_04("04", "Quantum Ring Array", "কোয়ান্টাম রিং অ্যারে", "کوانٹم رنگ ایرے", 88504),
    OBSERVATORY_05("05", "Exo-Solar Observatory", "এক্সো-সোলার অবজারভেটরি", "ایکسو سولر آبزرویٹری", 88505),
    VISOR_06("06", "Keyhole Visor", "কি-হোল ভাইজর", "کی ہول وائزر", 88506)
}

/**
 * Complete live rendering snapshot for an Alien-Tech HUD widget.
 * Uses only real PrayerTimeEngine schedules, HijriDateHelper, and cached Open-Meteo weather.
 */
internal data class AlienHudRenderModel(
    val design: AlienHudDesign,
    val widthPx: Int,
    val heightPx: Int,
    val widthDp: Int,
    val heightDp: Int,
    val nowMs: Long,
    val lang: String,
    val clockText: String,
    val clockNoAmPm: String,
    val gregShort: String,
    val gregFull: String,
    val hijriShort: String,
    val hijriFull: String,
    val hijriMonthName: String,
    val hijriYear: Int,
    val hijriDay: Int,
    val hijriDaysInMonth: Int,
    val hijriStartWeekday: Int, // 0=Sun..6=Sat for calendar grid alignment
    val locationName: String,
    val hasLocation: Boolean,
    val tempC: Double?,
    val humidityPct: Int?,
    val latDeg: Double?,
    val lonDeg: Double?,
    val sunriseMs: Long?,
    val sunsetMs: Long?,
    val ishraqMs: Long?,
    val duhaMs: Long?,
    val zawalStartMs: Long?,
    val transitMs: Long?,
    val sunriseText: String,
    val sunsetText: String,
    val ishraqText: String,
    val duhaText: String,
    val zawalText: String,
    val transitText: String,
    val daylightMin: Int,
    val solarAltDeg: Double?,
    val qiblaText: String,
    val state: WaqtHudIntervalState?,
    val nextObligatoryKey: String,
    val nextObligatoryLabel: String,
    val nextObligatoryRemText: String
)

/**
 * Pure-Kotlin astronomical & layout helpers for the 6 Alien-Tech HUD widgets.
 * Zero Android dependencies so every equation and boundary check is JVM unit-testable.
 */
internal object AlienHudTelemetry {
    const val DEFAULT_MAX_PIXELS = 195_000
    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262

    /**
     * Computes approximate solar altitude in degrees at [nowMs] using NOAA/Spencer series.
     */
    fun solarAltitudeDeg(latDeg: Double, lonDeg: Double, nowMs: Long): Double {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val utcHours = cal.get(Calendar.HOUR_OF_DAY) +
            cal.get(Calendar.MINUTE) / 60.0 +
            cal.get(Calendar.SECOND) / 3600.0
        val g = (2.0 * PI / 365.0) * (dayOfYear - 1 + (utcHours - 12.0) / 24.0)
        val eqTimeMin = 229.18 * (
            0.000075 +
                0.001868 * cos(g) -
                0.032077 * sin(g) -
                0.014615 * cos(2.0 * g) -
                0.040849 * sin(2.0 * g)
            )
        val decl =
            0.006918 -
                0.399912 * cos(g) +
                0.070257 * sin(g) -
                0.006758 * cos(2.0 * g) +
                0.000907 * sin(2.0 * g) -
                0.002697 * cos(3.0 * g) +
                0.001480 * sin(3.0 * g)
        val solarNoonUtcH = 12.0 - lonDeg / 15.0 - eqTimeMin / 60.0
        val hourAngleRad = (utcHours - solarNoonUtcH) * 15.0 * PI / 180.0
        val latRad = latDeg * PI / 180.0
        val sinAlt = (sin(latRad) * sin(decl) + cos(latRad) * cos(decl) * cos(hourAngleRad))
            .coerceIn(-1.0, 1.0)
        return asin(sinAlt) * 180.0 / PI
    }

    /**
     * Returns great-circle Qibla bearing in degrees clockwise from North,
     * or null when already at Makkah (within 0.1° of the Kaaba).
     */
    fun qiblaBearingDeg(latDeg: Double, lonDeg: Double): Double? {
        if (abs(latDeg - KAABA_LAT) < 0.1 && abs(lonDeg - KAABA_LON) < 0.1) return null
        val kLat = KAABA_LAT * PI / 180.0
        val kLon = KAABA_LON * PI / 180.0
        val lat = latDeg * PI / 180.0
        val dLon = kLon - lonDeg * PI / 180.0
        val y = sin(dLon)
        val x = cos(lat) * tan(kLat) - sin(lat) * cos(dLon)
        return ((atan2(y, x) * 180.0 / PI) + 360.0) % 360.0
    }

    fun formatQibla(latDeg: Double, lonDeg: Double, lang: String): String {
        val deg = qiblaBearingDeg(latDeg, lonDeg) ?: return when (lang) {
            "bn" -> "কাবা"
            "ur" -> "کعبہ"
            else -> "KAABA"
        }
        return "${deg.roundToInt()}°"
    }

    /**
     * Computes safe ARGB_8888 bitmap dimensions that keep the aspect ratio of the launcher
     * widget bounds while staying comfortably below Android's 1 MB Binder transaction limit.
     */
    fun clampBitmapSize(
        widthDp: Int,
        heightDp: Int,
        density: Float,
        maxPixels: Int = DEFAULT_MAX_PIXELS
    ): Pair<Int, Int> {
        val safeWdp = max(120, widthDp)
        val safeHdp = max(64, heightDp)
        val d = density.coerceIn(1.0f, 3.0f)
        var w = max(240, (safeWdp * d).roundToInt())
        var h = max(120, (safeHdp * d).roundToInt())
        val pixels = w.toLong() * h.toLong()
        if (pixels > maxPixels.toLong()) {
            val scale = sqrt(maxPixels.toDouble() / pixels.toDouble())
            w = max(200, (w * scale).roundToInt())
            h = max(100, (h * scale).roundToInt())
        }
        return w to h
    }

    /**
     * Returns the next upcoming OBLIGATORY prayer (strictly one of Fajr, Dhuhr, Asr, Maghrib, Isha)
     * and the exact remaining milliseconds until its start. Never returns Ishraq/Duha/Sunrise.
     */
    fun nextObligatoryPrayer(state: WaqtHudIntervalState, nowMs: Long): Pair<WaqtHudPrayerSlot, Long>? {
        if (state.slots.isEmpty()) return null
        val upcomingToday = state.slots
            .filter { it.startEpochMs > nowMs }
            .minByOrNull { it.startEpochMs }
        if (upcomingToday != null) {
            return upcomingToday to (upcomingToday.startEpochMs - nowMs).coerceAtLeast(0L)
        }
        val fajr = state.slots.firstOrNull { it.id == "fajr" } ?: return null
        val tomorrowFajrMs = state.slots.firstOrNull { it.id == "isha" }?.endEpochMs
            ?: (fajr.startEpochMs + 86_400_000L)
        return fajr to (tomorrowFajrMs - nowMs).coerceAtLeast(0L)
    }

    /**
     * Pure temporal window state for #04 Quantum Ring Array.
     * NEVER implies that a prayer has actually been performed.
     */
    fun slotTemporalState(slot: WaqtHudPrayerSlot, nowMs: Long, nextId: String): String {
        return when {
            nowMs in slot.startEpochMs until slot.endEpochMs -> "NOW"
            slot.id == nextId -> "NEXT"
            nowMs >= slot.endEpochMs -> "PAST"
            else -> "LATER"
        }
    }

    /**
     * Elapsed progress 0f..1f within a prayer slot (for temporal indicator rings).
     */
    fun slotProgress(slot: WaqtHudPrayerSlot, nowMs: Long): Float {
        if (nowMs <= slot.startEpochMs) return 0f
        if (nowMs >= slot.endEpochMs) return 1f
        val dur = max(1L, slot.endEpochMs - slot.startEpochMs)
        return ((nowMs - slot.startEpochMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    }

    fun sizeTier(widthDp: Int, heightDp: Int): String = when {
        widthDp >= 250 && heightDp >= 220 -> "large"
        widthDp < 220 && heightDp >= 120 -> "small"
        widthDp >= 340 && heightDp < 220 -> "wide"
        else -> "medium"
    }

    /**
     * Day-of-week offset (0=Sun..6=Sat) of the 1st day of the current Hijri month.
     */
    fun hijriMonthStartWeekday(nowMs: Long, hijriDay: Int): Int {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_MONTH, -(hijriDay - 1))
        }
        return (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    }
}
