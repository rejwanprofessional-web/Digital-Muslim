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
    val nextTimeText: String,    // e.g. "11:37"
    val startEpochMs: Long,
    val endEpochMs: Long,
    val isActive: Boolean
)

/**
 * Full computed state for the active prayer interval and 5-prayer timetable.
 */
internal data class WaqtHudIntervalState(
    val activeId: String,
    val activeEnglishName: String,      // Always uppercase English for ring: e.g. "DHUHR"
    val activeDisplayName: String,      // Localized name
    val progress: Float,                // 0f..1f elapsed progress within active interval
    val remainingMs: Long,              // Exact ms until next prayer boundary
    val remainingText: String,          // e.g. "02h 35m", "45m", "08m" (never percentage)
    val isEmergency: Boolean,           // True during final 5 minutes before next prayer
    val intervalStartMs: Long,
    val intervalEndMs: Long,
    val slots: List<WaqtHudPrayerSlot>  // Always 5 items: Fajr, Dhuhr, Asr, Maghrib, Isha
)

/**
 * Presentation adapter converting [PrayerTimeEngine]'s authoritative [LivePrayerState]
 * into Waqt HUD widget slots and adaptive sizing parameters.
 *
 * Performs NO independent prayer calculation.
 */
internal object WaqtHudPrayerCalculator {
    const val EMERGENCY_THRESHOLD_MS: Long = PrayerTimeEngine.EMERGENCY_THRESHOLD_MS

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
     * Builds the widget state directly from the single centralized [PrayerTimeEngine].
     */
    fun fromLiveState(state: LivePrayerState, bangla: Boolean): WaqtHudIntervalState? {
        val today = state.todaySchedule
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
        val tomorrowFajr = state.tomorrowFajrEntry
        val tomorrowFajrMs = tomorrowFajr?.timestampMs ?: (fajrMs + 86_400_000L)

        fun buildSlot(
            entry: PrayerScheduleEntry,
            startMs: Long,
            endMs: Long,
            nextShort: String
        ): WaqtHudPrayerSlot = WaqtHudPrayerSlot(
            id = entry.key,
            englishName = entry.labelEn,
            displayName = if (bangla) entry.labelBn else entry.labelEn,
            startTimeText = localizeDigits(entry.displayTimeShort, bangla),
            nextTimeText = localizeDigits(nextShort, bangla),
            startEpochMs = startMs,
            endEpochMs = endMs,
            isActive = (state.currentKey == entry.key)
        )

        val slots = listOf(
            buildSlot(fajr, fajrMs, dhuhrMs, dhuhr.displayTimeShort),
            buildSlot(dhuhr, dhuhrMs, asrMs, asr.displayTimeShort),
            buildSlot(asr, asrMs, maghribMs, maghrib.displayTimeShort),
            buildSlot(maghrib, maghribMs, ishaMs, isha.displayTimeShort),
            buildSlot(isha, ishaMs, tomorrowFajrMs, tomorrowFajr?.displayTimeShort ?: fajr.displayTimeShort)
        )

        val activeEntry = today.entryByKey(state.currentKey) ?: fajr
        return WaqtHudIntervalState(
            activeId = activeEntry.key,
            activeEnglishName = activeEntry.labelEn.uppercase(Locale.US),
            activeDisplayName = if (bangla) activeEntry.labelBn else activeEntry.labelEn,
            progress = state.progress,
            remainingMs = state.remainingMs,
            remainingText = formatRemaining(state.remainingMs),
            isEmergency = state.isEmergency,
            intervalStartMs = state.intervalStartMs,
            intervalEndMs = state.intervalEndMs,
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
        return fromLiveState(live, bangla)
    }
}
