package com.digitalmuslim.app

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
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
 * Prayer calculation adapter for Waqt HUD.
 *
 * Delegates all astronomical computation to the main app's existing
 * [calculatePrayerTimes] and [adjustPrayerTime] functions so widget timings
 * always match the main Digital Muslim application.
 */
internal object WaqtHudPrayerCalculator {
    const val EMERGENCY_THRESHOLD_MS: Long = 5L * 60L * 1000L

    private val ORDER = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")

    private val EN_NAMES = mapOf(
        "fajr" to "Fajr",
        "dhuhr" to "Dhuhr",
        "asr" to "Asr",
        "maghrib" to "Maghrib",
        "isha" to "Isha"
    )

    private val BN_NAMES = mapOf(
        "fajr" to "ফজর",
        "dhuhr" to "যোহর",
        "asr" to "আসর",
        "maghrib" to "মাগরিব",
        "isha" to "ইশা"
    )

    /**
     * Classifies widget bounds (dp) into COMPACT, MEDIUM, or LARGE mode.
     */
    fun resolveSizeMode(widthDp: Int, heightDp: Int): WaqtHudSizeMode {
        return when {
            widthDp >= 280 && heightDp >= 185 -> WaqtHudSizeMode.LARGE
            widthDp >= 210 && heightDp >= 120 -> WaqtHudSizeMode.MEDIUM
            else -> WaqtHudSizeMode.COMPACT
        }
    }

    /**
     * Returns recommended circular ring diameter (dp) for each size mode.
     */
    fun ringDiameterDp(mode: WaqtHudSizeMode, widthDp: Int, heightDp: Int): Int {
        return when (mode) {
            WaqtHudSizeMode.LARGE -> minOf(158, maxOf(128, heightDp - 96), maxOf(128, widthDp / 2 - 16))
            WaqtHudSizeMode.MEDIUM -> minOf(114, maxOf(92, heightDp - 58), maxOf(92, widthDp / 2 - 20))
            WaqtHudSizeMode.COMPACT -> minOf(94, maxOf(68, heightDp - 16), maxOf(68, widthDp / 2 - 12))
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
     * Computes angle pair for a calculation method, matching PrayerNotifications / FeatureScreens.
     */
    fun methodAngles(method: String): Pair<Double, Double> = when (method) {
        "ISNA" -> 15.0 to 15.0
        "EGYPT" -> 19.5 to 17.5
        "KARACHI" -> 18.0 to 18.0
        else -> 18.0 to 17.0
    }

    /**
     * Computes the full Waqt HUD state for [nowMs] using the app's existing prayer engine.
     */
    fun compute(
        nowMs: Long,
        latitude: Double,
        longitude: Double,
        method: String = "MWL",
        hanafi: Boolean = true,
        highLatitudeRule: String = "ANGLE_BASED",
        offsetsMinutes: Map<String, Int> = emptyMap(),
        bangla: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WaqtHudIntervalState? {
        val (fajrAngle, ishaAngle) = methodAngles(method)
        val asrFactor = if (hanafi) 2.0 else 1.0

        val todayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterdayCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val tomorrowCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

        val yesterdayMap = dayPrayerEpochMap(
            yesterdayCal, latitude, longitude, fajrAngle, ishaAngle, asrFactor, highLatitudeRule, offsetsMinutes, timeZone
        )
        val todayMap = dayPrayerEpochMap(
            todayCal, latitude, longitude, fajrAngle, ishaAngle, asrFactor, highLatitudeRule, offsetsMinutes, timeZone
        )
        val tomorrowMap = dayPrayerEpochMap(
            tomorrowCal, latitude, longitude, fajrAngle, ishaAngle, asrFactor, highLatitudeRule, offsetsMinutes, timeZone
        )

        val todayFajr = todayMap["fajr"] ?: return null
        val todayDhuhr = todayMap["dhuhr"] ?: return null
        val todayAsr = todayMap["asr"] ?: return null
        val todayMaghrib = todayMap["maghrib"] ?: return null
        val todayIsha = todayMap["isha"] ?: return null
        val tomorrowFajr = tomorrowMap["fajr"] ?: (todayFajr + 86_400_000L)
        val yesterdayIsha = yesterdayMap["isha"] ?: (todayIsha - 86_400_000L)

        // Determine active interval handling overnight Isha -> next-day Fajr cleanly
        val (activeId, intervalStart, intervalEnd) = when {
            nowMs < todayFajr -> Triple("isha", yesterdayIsha, todayFajr)
            nowMs < todayDhuhr -> Triple("fajr", todayFajr, todayDhuhr)
            nowMs < todayAsr -> Triple("dhuhr", todayDhuhr, todayAsr)
            nowMs < todayMaghrib -> Triple("asr", todayAsr, todayMaghrib)
            nowMs < todayIsha -> Triple("maghrib", todayMaghrib, todayIsha)
            else -> Triple("isha", todayIsha, tomorrowFajr)
        }

        val durationMs = (intervalEnd - intervalStart).coerceAtLeast(1L)
        val elapsedMs = (nowMs - intervalStart).coerceIn(0L, durationMs)
        val remainingMs = (intervalEnd - nowMs).coerceAtLeast(0L)
        val progress = (elapsedMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
        val isEmergency = remainingMs in 1L..EMERGENCY_THRESHOLD_MS

        val timeFormatter = SimpleDateFormat("hh:mm", Locale.US).apply { this.timeZone = timeZone }

        val slots = listOf(
            buildSlot("fajr", todayFajr, todayDhuhr, activeId == "fajr", timeFormatter, bangla),
            buildSlot("dhuhr", todayDhuhr, todayAsr, activeId == "dhuhr", timeFormatter, bangla),
            buildSlot("asr", todayAsr, todayMaghrib, activeId == "asr", timeFormatter, bangla),
            buildSlot("maghrib", todayMaghrib, todayIsha, activeId == "maghrib", timeFormatter, bangla),
            buildSlot("isha", todayIsha, tomorrowFajr, activeId == "isha", timeFormatter, bangla)
        )

        val enName = EN_NAMES[activeId] ?: activeId
        val dispName = if (bangla) (BN_NAMES[activeId] ?: enName) else enName

        return WaqtHudIntervalState(
            activeId = activeId,
            activeEnglishName = enName.uppercase(Locale.US),
            activeDisplayName = dispName,
            progress = progress,
            remainingMs = remainingMs,
            remainingText = formatRemaining(remainingMs),
            isEmergency = isEmergency,
            intervalStartMs = intervalStart,
            intervalEndMs = intervalEnd,
            slots = slots
        )
    }

    private fun buildSlot(
        id: String,
        startMs: Long,
        endMs: Long,
        isActive: Boolean,
        formatter: SimpleDateFormat,
        bangla: Boolean
    ): WaqtHudPrayerSlot {
        val enName = EN_NAMES[id] ?: id
        val display = if (bangla) (BN_NAMES[id] ?: enName) else enName
        return WaqtHudPrayerSlot(
            id = id,
            englishName = enName,
            displayName = display,
            startTimeText = localizeDigits(formatter.format(Date(startMs)), bangla),
            nextTimeText = localizeDigits(formatter.format(Date(endMs)), bangla),
            startEpochMs = startMs,
            endEpochMs = endMs,
            isActive = isActive
        )
    }

    private fun dayPrayerEpochMap(
        dayCal: Calendar,
        latitude: Double,
        longitude: Double,
        fajrAngle: Double,
        ishaAngle: Double,
        asrFactor: Double,
        highLatitudeRule: String,
        offsetsMinutes: Map<String, Int>,
        timeZone: TimeZone
    ): Map<String, Long> {
        val rawList = calculatePrayerTimes(
            date = dayCal.time,
            latitude = latitude,
            longitude = longitude,
            fajrAngle = fajrAngle,
            ishaAngle = ishaAngle,
            asrFactor = asrFactor,
            highLatitudeRule = highLatitudeRule
        )
        val parser = SimpleDateFormat("hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val result = LinkedHashMap<String, Long>(5)
        for ((rawName, rawTime) in rawList) {
            if (rawTime == "N/A") continue
            val key = when {
                rawName == "Fajr" -> "fajr"
                rawName == "Dhuhr" -> "dhuhr"
                rawName.startsWith("Asr") -> "asr"
                rawName == "Maghrib" -> "maghrib"
                rawName == "Isha" -> "isha"
                else -> continue
            }
            if (key !in ORDER) continue
            val adjusted = adjustPrayerTime(rawTime, offsetsMinutes[key] ?: 0)
            val parsed = parser.parse(adjusted) ?: continue
            val pCal = Calendar.getInstance(timeZone).apply { time = parsed }
            val epoch = Calendar.getInstance(timeZone).apply {
                set(Calendar.YEAR, dayCal.get(Calendar.YEAR))
                set(Calendar.MONTH, dayCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, dayCal.get(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, pCal.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, pCal.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            result[key] = epoch
        }
        return result
    }
}
