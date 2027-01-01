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
 * Full computed state for the active prayer/prohibited interval and 5-prayer timetable.
 */
internal data class WaqtHudIntervalState(
    val activeId: String,
    val activeEnglishName: String,      // Always uppercase English for ring: FAJR, ZAWAL, ISHRAQ, DUHA, DHUHR, ASR, MAGHRIB, ISHA
    val activeDisplayName: String,      // Localized name
    val progress: Float,                // 0f..1f elapsed progress within active interval
    val remainingMs: Long,              // Exact ms until next boundary
    val remainingText: String,          // e.g. "02h 35m", "45m", "08m" (never percentage)
    val isEmergency: Boolean,           // True during any of the 3 prohibited periods OR final 5 minutes
    val isZawal: Boolean = false,       // True during any of the 3 Hanafi prohibited periods (Awqat al-Karahah)
    val prohibitedType: ProhibitedPeriodType? = null,
    val intervalStartMs: Long,
    val intervalEndMs: Long,
    val slots: List<WaqtHudPrayerSlot>, // Always 5 items: Fajr, Dhuhr, Asr, Maghrib, Isha
    val statusLabel: String = "",       // Explicit status text, e.g. "ISHRAQ STARTS IN", "ISHRAQ TIME", "DHUHR STARTS IN", "DHUHR TIME"
    val ringSubLabel: String = ""       // Concise dial caption, e.g. "ISHRAQ IN", "DHUHR IN", "TIME LEFT"
)

/**
 * Presentation adapter converting [PrayerTimeEngine]'s authoritative [LivePrayerState]
 * and [AwqatAlKarahah] into Waqt HUD widget slots and adaptive sizing parameters.
 *
 * Performs NO independent prayer or prohibited-period calculation.
 * Never hardcodes prohibited-period durations.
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
     * Builds the widget state directly from the single centralized [PrayerTimeEngine],
     * using astronomically computed [AwqatAlKarahah] for all three Hanafi prohibited periods:
     *   1. Sunrise (Tuloo): sunrise (-0.833° asc) -> spear height (+4.5° asc)
     *   2. Solar Noon (Actual Zawal): precautionary window around astronomical solar transit
     *   3. Sunset (Ghurub): spear height (+4.5° desc) -> sunset (-0.833° desc / Maghrib)
     *
     * Outside all three periods, transitions cleanly between FAJR, ISHRAQ, DUHA, DHUHR, ASR, MAGHRIB, ISHA.
     */
    private fun prayerLabel(key: String, labelEn: String, labelBn: String, language: String): String =
        when (language) {
            "bn" -> labelBn
            "ur" -> when (key) {
                "fajr" -> "فجر"
                "sunrise" -> "طلوع"
                "dhuhr" -> "ظہر"
                "asr" -> "عصر"
                "maghrib" -> "مغرب"
                "isha" -> "عشاء"
                else -> labelEn
            }
            else -> labelEn
        }

    private fun prohibitedLabel(period: ProhibitedPeriod, language: String): String =
        when (language) {
            "bn" -> "জাওয়াল (${period.labelBn})"
            "ur" -> {
                val sub = when (period.type) {
                    ProhibitedPeriodType.SUNRISE -> "طلوع"
                    ProhibitedPeriodType.SOLAR_NOON -> "نصف النہار"
                    ProhibitedPeriodType.SUNSET -> "غروب"
                }
                "زوال ($sub)"
            }
            else -> "Zawal (${period.labelEn})"
        }

    fun fromLiveState(
        state: LivePrayerState,
        bangla: Boolean,
        nowMs: Long = state.intervalEndMs - state.remainingMs
    ): WaqtHudIntervalState? = fromLiveState(state, if (bangla) "bn" else "en", nowMs)

    fun fromLiveState(
        state: LivePrayerState,
        language: String,
        nowMs: Long = state.intervalEndMs - state.remainingMs
    ): WaqtHudIntervalState? {
        val bangla = language == "bn"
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

        val karahah = today.karahah
        val activeProhibited = karahah.activePeriod(nowMs)

        val isInFajr = nowMs in fajrMs until karahah.sunrise.startMs
        val isInIshraq = activeProhibited == null &&
            nowMs < karahah.solarNoon.startMs &&
            nowMs < dhuhrMs &&
            nowMs in karahah.ishraqStartMs until karahah.duhaStartMs
        val isInDuha = activeProhibited == null &&
            nowMs < dhuhrMs &&
            nowMs in karahah.duhaStartMs until karahah.solarNoon.startMs
        val isInAsrBeforeSunsetZawal = activeProhibited == null && nowMs in asrMs until karahah.sunset.startMs

        val activeSlotId = when {
            activeProhibited?.type == ProhibitedPeriodType.SOLAR_NOON -> "dhuhr"
            activeProhibited?.type == ProhibitedPeriodType.SUNSET -> "asr"
            activeProhibited?.type == ProhibitedPeriodType.SUNRISE -> ""
            isInIshraq || isInDuha -> ""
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
            displayName = prayerLabel(entry.key, entry.labelEn, entry.labelBn, language),
            startTimeText = localizeDigits(entry.displayTimeShort, bangla),
            nextTimeText = localizeDigits(endShort, bangla),
            startEpochMs = startMs,
            endEpochMs = endMs,
            isActive = (activeSlotId == entry.key)
        )

        val fajrEndShort = sunrise?.displayTimeShort ?: dhuhr.displayTimeShort
        val slots = listOf(
            buildSlot(fajr, fajrMs, sunriseMs, fajrEndShort),
            buildSlot(dhuhr, dhuhrMs, asrMs, asr.displayTimeShort),
            buildSlot(asr, asrMs, maghribMs, maghrib.displayTimeShort),
            buildSlot(maghrib, maghribMs, ishaMs, isha.displayTimeShort),
            buildSlot(isha, ishaMs, tomorrowFajrMs, tomorrowFajr?.displayTimeShort ?: fajr.displayTimeShort)
        )

        val ringId: String
        val ringEnglishName: String
        val ringDisplayName: String
        val ringStartMs: Long
        val ringEndMs: Long
        val forceRed: Boolean
        val statusLabel: String
        val ringSubLabel: String

        when {
            activeProhibited != null -> {
                ringId = "zawal_${activeProhibited.type.name.lowercase(Locale.US)}"
                ringEnglishName = "ZAWAL"
                ringDisplayName = prohibitedLabel(activeProhibited, language)
                ringStartMs = activeProhibited.startMs
                ringEndMs = activeProhibited.endMs
                forceRed = true
                when (activeProhibited.type) {
                    ProhibitedPeriodType.SUNRISE -> {
                        statusLabel = "ISHRAQ STARTS IN"
                        ringSubLabel = "ISHRAQ IN"
                    }
                    ProhibitedPeriodType.SOLAR_NOON -> {
                        statusLabel = "DHUHR STARTS IN"
                        ringSubLabel = "DHUHR IN"
                    }
                    ProhibitedPeriodType.SUNSET -> {
                        statusLabel = "MAGHRIB STARTS IN"
                        ringSubLabel = "MAGHRIB IN"
                    }
                }
            }
            isInFajr -> {
                ringId = "fajr"
                ringEnglishName = "FAJR"
                ringDisplayName = prayerLabel(fajr.key, fajr.labelEn, fajr.labelBn, language)
                ringStartMs = fajrMs
                ringEndMs = karahah.sunrise.startMs
                forceRed = false
                statusLabel = "FAJR TIME"
                ringSubLabel = "TIME LEFT"
            }
            isInIshraq -> {
                ringId = "ishraq"
                ringEnglishName = "ISHRAQ"
                ringDisplayName = when (language) {
                    "bn" -> "ইশরাক"
                    "ur" -> "اشراق"
                    else -> "Ishraq"
                }
                ringStartMs = karahah.ishraqStartMs
                ringEndMs = karahah.duhaStartMs
                forceRed = false
                statusLabel = "ISHRAQ TIME"
                ringSubLabel = "TIME LEFT"
            }
            isInDuha -> {
                ringId = "duha"
                ringEnglishName = "DUHA"
                ringDisplayName = when (language) {
                    "bn" -> "চাশত (দুহা)"
                    "ur" -> "چاشت (ضحیٰ)"
                    else -> "Duha"
                }
                ringStartMs = karahah.duhaStartMs
                ringEndMs = karahah.solarNoon.startMs
                forceRed = false
                statusLabel = "DUHA TIME"
                ringSubLabel = "TIME LEFT"
            }
            isInAsrBeforeSunsetZawal -> {
                ringId = "asr"
                ringEnglishName = "ASR"
                ringDisplayName = prayerLabel(asr.key, asr.labelEn, asr.labelBn, language)
                ringStartMs = asrMs
                ringEndMs = karahah.sunset.startMs
                forceRed = false
                statusLabel = "ASR TIME"
                ringSubLabel = "TIME LEFT"
            }
            else -> {
                val activeEntry = today.entryByKey(state.currentKey) ?: fajr
                ringId = activeEntry.key
                ringEnglishName = activeEntry.labelEn.uppercase(Locale.US)
                ringDisplayName = prayerLabel(activeEntry.key, activeEntry.labelEn, activeEntry.labelBn, language)
                ringStartMs = state.intervalStartMs
                ringEndMs = state.intervalEndMs
                forceRed = false
                statusLabel = "$ringEnglishName TIME"
                ringSubLabel = "TIME LEFT"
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
            isZawal = (activeProhibited != null),
            prohibitedType = activeProhibited?.type,
            intervalStartMs = ringStartMs,
            intervalEndMs = ringEndMs,
            slots = slots,
            statusLabel = statusLabel,
            ringSubLabel = ringSubLabel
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
