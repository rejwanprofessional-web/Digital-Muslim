package com.digitalmuslim.app

import android.content.Context
import android.location.Geocoder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// Semantic design tokens derived from each of the 5 existing DmPalette themes
// ─────────────────────────────────────────────────────────────────────────────

internal val DmPalette.isDark: Boolean
    get() = id == "dark" || id == "amoled"

internal val DmPalette.onPrimaryColor: Color
    get() = if (isDark) Color(0xFF0E1B16) else Color(0xFFFFFFFF)

internal val DmPalette.primarySoft: Color
    get() = primary.copy(alpha = if (isDark) 0.16f else 0.09f)

internal val DmPalette.accentSoft: Color
    get() = accent.copy(alpha = if (isDark) 0.18f else 0.14f)

internal val DmPalette.surfaceSubtle: Color
    get() = if (isDark) surface.copy(alpha = 0.72f) else onSurface.copy(alpha = 0.035f)

internal val DmPalette.borderColor: Color
    get() = onSurface.copy(alpha = if (isDark) 0.11f else 0.08f)

internal val DmPalette.borderStrong: Color
    get() = primary.copy(alpha = if (isDark) 0.30f else 0.22f)

internal val DmPalette.textPrimary: Color
    get() = onSurface

internal val DmPalette.textSecondary: Color
    get() = onSurface.copy(alpha = if (isDark) 0.74f else 0.68f)

internal val DmPalette.textMuted: Color
    get() = onSurface.copy(alpha = if (isDark) 0.56f else 0.52f)

internal val DmPalette.heroContainer: Color
    get() = when (id) {
        "dark" -> Color(0xFF1E352B)
        "amoled" -> Color(0xFF14221C)
        else -> primary
    }

internal val DmPalette.onHero: Color
    get() = when (id) {
        "dark" -> Color(0xFFF0F5F2)
        "amoled" -> Color(0xFFF2F6F3)
        else -> Color(0xFFFFFFFF)
    }

internal val DmPalette.onHeroMuted: Color
    get() = onHero.copy(alpha = 0.76f)

internal val DmPalette.statusWarning: Color
    get() = if (isDark) Color(0xFFE8BA6A) else Color(0xFF9C6615)

internal val DmPalette.statusSuccess: Color
    get() = if (isDark) Color(0xFF81C9A3) else Color(0xFF1E6E4E)

internal object DmSpacing {
    val ScreenHorizontal = 16.dp
    val ScreenVertical = 14.dp
    val SectionGap = 16.dp
    val ItemGap = 10.dp
    val CardPadding = 16.dp
    val CardRadius = 20.dp
    val InnerRadius = 14.dp
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared reusable UI primitives
// ─────────────────────────────────────────────────────────────────────────────

@Composable
internal fun DmCard(
    modifier: Modifier = Modifier,
    containerColor: Color = DmColors.surface,
    borderColor: Color = DmColors.borderColor,
    borderWidth: Dp = 1.dp,
    radius: Dp = DmSpacing.CardRadius,
    elevation: Dp = if (DmColors.isDark) 0.dp else 1.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val clickModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Card(
        modifier = clickModifier,
        shape = RoundedCornerShape(radius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(borderWidth, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation)
    ) {
        Column(content = content)
    }
}

@Composable
internal fun DmIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = DmColors.primarySoft,
    tint: Color = DmColors.primary,
    radius: Dp = 12.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
internal fun DmStatusPill(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = DmColors.primarySoft,
    contentColor: Color = DmColors.primary,
    dotColor: Color? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DmSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = DmColors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = DmColors.textMuted,
                    fontSize = 12.sp
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = DmColors.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun DmScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = DmColors.primary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = DmColors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        if (trailing != null) trailing()
    }
}

/**
 * Restrained Islamic 8-point star geometric ornament drawn lightly as a subtle
 * background accent without heavy GPU cost or visual clutter.
 */
@Composable
internal fun DmGeometricOrnament(
    modifier: Modifier = Modifier,
    color: Color = DmColors.accent.copy(alpha = 0.14f)
) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension * 0.44f
        val center = Offset(size.width * 0.86f, size.height * 0.24f)
        fun drawStar(r: Float, rotationDeg: Float, strokeWidth: Float) {
            val path = Path()
            val points = 8
            for (i in 0 until points) {
                val angle = (i * (360f / points) + rotationDeg) * (PI / 180.0)
                val x = center.x + (cos(angle) * r).toFloat()
                val y = center.y + (sin(angle) * r).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color = color, style = Stroke(width = strokeWidth))
        }
        drawStar(radius, 0f, 1.4.dp.toPx())
        drawStar(radius, 22.5f, 1.4.dp.toPx())
        drawCircle(color = color, radius = radius * 0.56f, center = center, style = Stroke(width = 1.dp.toPx()))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared domain helpers (preserving existing calculation formulas)
// ─────────────────────────────────────────────────────────────────────────────

internal data class PrayerDayEntry(
    val key: String,
    val rawName: String,
    val labelEn: String,
    val labelBn: String,
    val displayTime: String,
    val timestampMs: Long?
)

internal data class PrayerDaySchedule(
    val entries: List<PrayerDayEntry>,
    val currentKey: String?,
    val nextEntry: PrayerDayEntry?,
    val sunriseMs: Long?,
    val sunsetMs: Long?,
    val method: String,
    val hanafi: Boolean
)

internal object PrayerScheduleHelper {
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)

    fun loadSchedule(context: Context, nowMs: Long = System.currentTimeMillis()): PrayerDaySchedule {
        val prefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val location = DmLocationManager.current
        val method = prefs.getString("method", "MWL") ?: "MWL"
        val hanafi = prefs.getBoolean("hanafi", true)
        val rule = prefs.getString("high_latitude_rule", "ANGLE_BASED") ?: "ANGLE_BASED"
        val angles = when (method) {
            "ISNA" -> 15.0 to 15.0
            "EGYPT" -> 19.5 to 17.5
            "KARACHI" -> 18.0 to 18.0
            else -> 18.0 to 17.0
        }
        val dayCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val rawTimes = calculatePrayerTimes(
            date = dayCal.time,
            latitude = location.latitude,
            longitude = location.longitude,
            fajrAngle = angles.first,
            ishaAngle = angles.second,
            asrFactor = if (hanafi) 2.0 else 1.0,
            highLatitudeRule = rule
        )

        fun toMillisOnDay(baseCal: Calendar, formatted: String): Long? {
            if (formatted == "N/A") return null
            val parsed = runCatching { synchronized(timeFormat) { timeFormat.parse(formatted) } }.getOrNull() ?: return null
            val parsedCal = Calendar.getInstance().apply { time = parsed }
            return (baseCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, parsedCal.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, parsedCal.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val entries = rawTimes.map { (name, raw) ->
            val key = when {
                name == "Fajr" -> "fajr"
                name == "Sunrise" -> "sunrise"
                name == "Dhuhr" -> "dhuhr"
                name.startsWith("Asr") -> "asr"
                name == "Maghrib" -> "maghrib"
                name == "Isha" -> "isha"
                else -> name.lowercase(Locale.US)
            }
            val offset = if (key == "sunrise") 0 else prefs.getInt("offset_$key", 0)
            val adjusted = adjustPrayerTime(raw, offset)
            val labelEn = when {
                name.startsWith("Asr") -> "Asr"
                else -> name
            }
            val labelBn = when (key) {
                "fajr" -> "ফজর"
                "sunrise" -> "সূর্যোদয়"
                "dhuhr" -> "যোহর"
                "asr" -> "আসর"
                "maghrib" -> "মাগরিব"
                "isha" -> "ইশা"
                else -> name
            }
            PrayerDayEntry(
                key = key,
                rawName = name,
                labelEn = labelEn,
                labelBn = labelBn,
                displayTime = adjusted,
                timestampMs = toMillisOnDay(dayCal, adjusted)
            )
        }

        val obligatory = entries.filter { it.key != "sunrise" && it.timestampMs != null }
        val current = obligatory.lastOrNull { (it.timestampMs ?: Long.MAX_VALUE) <= nowMs }
        var next = obligatory.firstOrNull { (it.timestampMs ?: Long.MIN_VALUE) > nowMs }

        if (next == null) {
            // After Isha: next obligatory prayer is tomorrow's Fajr
            val tomorrowCal = (dayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrowRaw = calculatePrayerTimes(
                date = tomorrowCal.time,
                latitude = location.latitude,
                longitude = location.longitude,
                fajrAngle = angles.first,
                ishaAngle = angles.second,
                asrFactor = if (hanafi) 2.0 else 1.0,
                highLatitudeRule = rule
            )
            val fajrRaw = tomorrowRaw.firstOrNull { it.first == "Fajr" }?.second ?: "N/A"
            val fajrAdjusted = adjustPrayerTime(fajrRaw, prefs.getInt("offset_fajr", 0))
            next = PrayerDayEntry(
                key = "fajr",
                rawName = "Fajr",
                labelEn = "Fajr",
                labelBn = "ফজর",
                displayTime = fajrAdjusted,
                timestampMs = toMillisOnDay(tomorrowCal, fajrAdjusted)
            )
        }

        return PrayerDaySchedule(
            entries = entries,
            currentKey = current?.key ?: "isha",
            nextEntry = next,
            sunriseMs = entries.firstOrNull { it.key == "sunrise" }?.timestampMs,
            sunsetMs = entries.firstOrNull { it.key == "maghrib" }?.timestampMs,
            method = method,
            hanafi = hanafi
        )
    }

    fun formatCountdown(remainingMs: Long): String {
        val safe = remainingMs.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe / 60_000L) % 60L
        val seconds = (safe / 1_000L) % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%dh %02dm", hours, minutes)
        } else {
            String.format(Locale.US, "%02dm %02ds", minutes, seconds)
        }
    }
}

internal object HijriDateHelper {
    val monthsEn = listOf(
        "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani",
        "Jumada al-Ula", "Jumada al-Akhirah", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
    )
    val monthsBn = listOf(
        "মুহাররম", "সফর", "রবিউল আউয়াল", "রবিউস সানি",
        "জমাদিউল আউয়াল", "জমাদিউস সানি", "রজব", "শাবান",
        "রমজান", "শাওয়াল", "জিলকদ", "জিলহজ"
    )

    fun getOffsetDays(context: Context): Int =
        context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
            .getInt("hijri_offset_days", 0).coerceIn(-2, 2)

    fun setOffsetDays(context: Context, days: Int) {
        context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
            .edit().putInt("hijri_offset_days", days.coerceIn(-2, 2)).apply()
    }

    fun todayTriple(offsetDays: Int): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance().apply {
            if (offsetDays != 0) add(Calendar.DAY_OF_MONTH, offsetDays)
        }
        return civilHijri(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatToday(offsetDays: Int, bangla: Boolean): String {
        val (year, month, day) = todayTriple(offsetDays)
        val monthName = if (bangla) monthsBn[(month - 1).coerceIn(0, 11)] else monthsEn[(month - 1).coerceIn(0, 11)]
        return if (bangla) "$day $monthName $year হি." else "$day $monthName $year AH"
    }
}

internal object LocationNameCache {
    @Volatile private var lastKey: String = ""
    @Volatile private var lastName: String = ""

    suspend fun resolve(context: Context, lat: Double, lon: Double): String {
        val key = String.format(Locale.US, "%.2f,%.2f", lat, lon)
        if (key == lastKey && lastName.isNotBlank()) return lastName
        return withContext(Dispatchers.IO) {
            val resolved = runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                @Suppress("DEPRECATION")
                val address = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                listOfNotNull(
                    address?.locality,
                    address?.subAdminArea,
                    address?.adminArea
                ).distinct().take(2).joinToString(", ")
            }.getOrDefault("")
            if (resolved.isNotBlank()) {
                lastKey = key
                lastName = resolved
            }
            resolved
        }
    }
}
