package com.digitalmuslim.app

import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

/**
 * Adaptive layout mode derived from actual launcher widget bounds (in dp).
 */
internal enum class WaqtHudSizeMode {
    COMPACT,
    MEDIUM,
    LARGE
}

/**
 * A single prayer slot for the Waqt HUD timetable.
 */
internal data class WaqtHudPrayerSlot(
    val id: String,              // "fajr", "dhuhr", "asr", "maghrib", "isha"
    val englishName: String,     // "Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"
    val displayName: String,     // Localized name for timetable (EN or BN)
    val startTimeText: String,   // e.g. "04:52"
    val nextTimeText: String,    // True end time: Fajr->Sunrise, Dhuhr->Asr, Asr->Maghrib, Maghrib->Isha, Isha->next Fajr
    val startEpochMs: Long,
    val endEpochMs: Long,
    val isActive: Boolean
)

/**
 * Full computed state for the active prayer/forbidden interval and 5-prayer timetable.
 */
internal data class WaqtHudIntervalState(
    val activeId: String,
    val activeEnglishName: String,      // Always uppercase English for ring: e.g. "FAJR", "DUHA", "ZAWAL WAQT", "DHUHR"
    val activeDisplayName: String,      // Localized name
    val progress: Float,                // 0f..1f elapsed progress within active interval
    val remainingMs: Long,              // Exact ms until next boundary
    val remainingText: String,          // e.g. "02h 35m", "45m", "08m" (never percentage)
    val isEmergency: Boolean,           // True during Zawal Waqt OR final 5 minutes before boundary
    val isZawal: Boolean = false,       // True specifically during forbidden Zawal Waqt before Dhuhr
    val intervalStartMs: Long,
    val intervalEndMs: Long,
    val slots: List<WaqtHudPrayerSlot>  // Always 5 items: Fajr, Dhuhr, Asr, Maghrib, Isha
)

/**
 * Presentation adapter converting [PrayerTimeEngine]'s authoritative [LivePrayerState]
 * into Waqt HUD widget slots and adaptive sizing parameters.
 *
 * Enforces accurate fiqh boundaries:
 *  - Fajr slot ends at Sunrise (not Dhuhr).
 *  - Duha (Ishraq/Chasht) runs from Sunrise until Zawal Waqt.
 *  - Zawal Waqt (forbidden zenith window: 5 min before solar noon until Dhuhr start)
 *    forces the ring RED and displays "ZAWAL WAQT".
 *  - Dhuhr/Asr/Maghrib/Isha end at the next obligatory prayer.
 */
internal object WaqtHudPrayerCalculator {
    const val EMERGENCY_THRESHOLD_MS: Long = PrayerTimeEngine.EMERGENCY_THRESHOLD_MS
    const val ZAWAL_PRE_NOON_MS: Long = 5L * 60L * 1000L
    const val SUNRISE_PROHIBITED_MS: Long = 15L * 60L * 1000L

    /**
     * Classifies widget bounds (dp) into COMPACT, MEDIUM, or LARGE mode.
     */
    fun resolveSizeMode(widthDp: Int, heightDp: Int): WaqtHudSizeMode {
        return when {
            widthDp >= 260 && heightDp >= 150 -> WaqtHudSizeMode.LARGE
            widthDp >= 210 && heightDp >= 85 -> WaqtHudSizeMode.MEDIUM
            else -> WaqtHudSizeMode.COMPACT
        }
    }

    /**
     * Returns recommended circular ring diameter (dp) for each size mode.
     */
    fun ringDiameterDp(mode: WaqtHudSizeMode, widthDp: Int, heightDp: Int): Int {
        return when (mode) {
            WaqtHudSizeMode.LARGE -> minOf(128, maxOf(104, heightDp - 76), maxOf(104, widthDp / 2 - 20))
            WaqtHudSizeMode.MEDIUM -> minOf(92, maxOf(72, heightDp - 40), maxOf(72, widthDp / 2 - 24))
            WaqtHudSizeMode.COMPACT -> minOf(80, maxOf(64, heightDp - 14), maxOf(64, widthDp / 2 - 12))
        }
    }

    /**
     * Formats remaining time strictly as hours & minutes or minutes only (no percentage).
     * Examples: "02h 35m", "01h 12m", "45m", "08m".
     */
    fun formatRemaining(remainingMs: Long): String {
        val safeMs = remainingMs.coerceAtLeast(0L)
        if (safeMs == 0L) return "00m"
        val totalMinutes = ceil(safeMs / 60_000.0).toLong().coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02dh %02dm", hours, minutes)
        } else {
            String.format(Locale.US, "%02dm", minutes)
        }
    }

    /**
     * Converts ASCII digits to Bengali digits when [bangla] is true.
     */
    fun localizeDigits(text: String, bangla: Boolean): String {
        if (!bangla) return text
        val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        val out = StringBuilder(text.length)
        for (ch in text) {
            if (ch in '0'..'9') out.append(bnDigits[ch - '0']) else out.append(ch)
        }
        return out.toString()
    }

    /**
     * Builds the widget state directly from the single centralized [PrayerTimeEngine],
     * adding exact Sunrise end time for Fajr and forbidden Zawal Waqt detection.
     */
    fun fromLiveState(
        state: LivePrayerState,
        bangla: Boolean,
        nowMs: Long = state.intervalEndMs - state.remainingMs
    ): WaqtHudIntervalState? {
        val today = state.todaySchedule
        val fajr = today.entryByKey("fajr") ?: return null
        val sunrise = today.entryByKey("sunrise")
        val dhuhr = today.entryByKey("dhuhr") ?: return null
        val asr = today.entryByKey("asr") ?: return null
        val maghrib = today.entryByKey("maghrib") ?: return null
        val isha = today.entryByKey("isha") ?: return null

        val fajrMs = fajr.timestampMs ?: return null
        val dhuhrMs = dhuhr.timestampMs ?: return null
        val asrMs = asr.timestampMs ?: return null
        val maghribMs = maghrib.timestampMs ?: return null
        val ishaMs = isha.timestampMs ?: return null
        val sunriseMs = sunrise?.timestampMs?.takeIf { it in (fajrMs + 1L) until dhuhrMs } ?: dhuhrMs
        val tomorrowFajr = state.tomorrowFajrEntry
        val tomorrowFajrMs = tomorrowFajr?.timestampMs ?: (fajrMs + 86_400_000L)

        // Forbidden windows:
        //  1. Post-Sunrise (Tuloo): 15 min after sunrise (before Ishraq/Duha begins)
        //  2. Zawal Waqt (Istiwa): 5 min before solar noon until Dhuhr start
        val dhuhrSafetyMs = today.settings.dhuhrSafetyMinutes.coerceIn(0, 15) * 60_000L
        val solarNoonMs = dhuhrMs - dhuhrSafetyMs
        val zawalStartMs = (solarNoonMs - ZAWAL_PRE_NOON_MS).coerceAtLeast(sunriseMs)
        val ishaqStartMs = (sunriseMs + SUNRISE_PROHIBITED_MS).coerceAtMost(zawalStartMs)

        val isInFajr = nowMs in fajrMs until sunriseMs
        val isInSunriseForbidden = nowMs in sunriseMs until ishaqStartMs
        val isInDuha = nowMs in ishaqStartMs until zawalStartMs
        val isInZawal = nowMs in zawalStartMs until dhuhrMs

        val activeSlotId = when {
            isInZawal -> "dhuhr"
            isInSunriseForbidden || isInDuha -> ""
            else -> state.currentKey
        }

        fun buildSlot(
            entry: PrayerScheduleEntry,
            startMs: Long,
            endMs: Long,
            endShort: String
        ): WaqtHudPrayerSlot = WaqtHudPrayerSlot(
            id = entry.key,
            englishName = entry.labelEn,
            displayName = if (bangla) entry.labelBn else entry.labelEn,
            startTimeText = localizeDigits(entry.displayTimeShort, bangla),
            nextTimeText = localizeDigits(endShort, bangla),
            startEpochMs = startMs,
            endEpochMs = endMs,
            isActive = (activeSlotId == entry.key)
        )

        // Each waqt displays its TRUE start and TRUE end time (Fajr ends at Sunrise!)
        val fajrEndShort = sunrise?.displayTimeShort ?: dhuhr.displayTimeShort
        val slots = listOf(
            buildSlot(fajr, fajrMs, sunriseMs, fajrEndShort),
            buildSlot(dhuhr, dhuhrMs, asrMs, asr.displayTimeShort),
            buildSlot(asr, asrMs, maghribMs, maghrib.displayTimeShort),
            buildSlot(maghrib, maghribMs, ishaMs, isha.displayTimeShort),
            buildSlot(isha, ishaMs, tomorrowFajrMs, tomorrowFajr?.displayTimeShort ?: fajr.displayTimeShort)
        )

        // Compute ring label, progress, countdown, and red-alert status
        val ringId: String
        val ringEnglishName: String
        val ringDisplayName: String
        val ringStartMs: Long
        val ringEndMs: Long
        val forceRed: Boolean

        when {
            isInZawal -> {
                ringId = "zawal"
                ringEnglishName = "ZAWAL WAQT"
                ringDisplayName = if (bangla) "জাওয়াল ওয়াক্ত" else "Zawal Waqt"
                ringStartMs = zawalStartMs
                ringEndMs = dhuhrMs
                forceRed = true
            }
            isInSunriseForbidden -> {
                ringId = "sunrise_makruh"
                ringEnglishName = "SUNRISE"
                ringDisplayName = if (bangla) "সূর্যোদয়ের নিষিদ্ধ সময়" else "Sunrise (Forbidden)"
                ringStartMs = sunriseMs
                ringEndMs = ishaqStartMs
                forceRed = true
            }
            isInFajr -> {
                ringId = "fajr"
                ringEnglishName = "FAJR"
                ringDisplayName = if (bangla) fajr.labelBn else fajr.labelEn
                ringStartMs = fajrMs
                ringEndMs = sunriseMs
                forceRed = false
            }
            isInDuha -> {
                ringId = "duha"
                ringEnglishName = "DUHA"
                ringDisplayName = if (bangla) "চাশত / ইশরাক" else "Duha"
                ringStartMs = ishaqStartMs
                ringEndMs = zawalStartMs
                forceRed = false
            }
            else -> {
                val activeEntry = today.entryByKey(state.currentKey) ?: fajr
                ringId = activeEntry.key
                ringEnglishName = activeEntry.labelEn.uppercase(Locale.US)
                ringDisplayName = if (bangla) activeEntry.labelBn else activeEntry.labelEn
                ringStartMs = state.intervalStartMs
                ringEndMs = state.intervalEndMs
                forceRed = false
            }
        }

        val durationMs = (ringEndMs - ringStartMs).coerceAtLeast(1L)
        val elapsedMs = (nowMs - ringStartMs).coerceIn(0L, durationMs)
        val remainingMs = (ringEndMs - nowMs).coerceAtLeast(0L)
        val progress = (elapsedMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
        val isEmergency = forceRed || (remainingMs in 1L..EMERGENCY_THRESHOLD_MS)

        return WaqtHudIntervalState(
            activeId = ringId,
            activeEnglishName = ringEnglishName,
            activeDisplayName = ringDisplayName,
            progress = progress,
            remainingMs = remainingMs,
            remainingText = formatRemaining(remainingMs),
            isEmergency = isEmergency,
            isZawal = isInZawal,
            intervalStartMs = ringStartMs,
            intervalEndMs = ringEndMs,
            slots = slots
        )
    }

    /**
     * Convenience wrapper delegating to [PrayerTimeEngine.computeLiveState].
     */
    fun compute(
        nowMs: Long,
        latitude: Double,
        longitude: Double,
        method: String = PrayerCalculationMethod.KARACHI.id,
        hanafi: Boolean = true,
        highLatitudeRule: String = "ANGLE_BASED",
        offsetsMinutes: Map<String, Int> = emptyMap(),
        bangla: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WaqtHudIntervalState? {
        val settings = PrayerCalculationSettings(
            latitude = latitude,
            longitude = longitude,
            methodId = method,
            hanafi = hanafi,
            highLatitudeRule = highLatitudeRule,
            offsetsMinutes = offsetsMinutes
        )
        val live = PrayerTimeEngine.computeLiveState(nowMs, settings, timeZone) ?: return null
        return fromLiveState(live, bangla, nowMs)
    }
}
