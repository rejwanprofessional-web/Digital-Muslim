package com.digitalmuslim.app

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.*

private const val DEFAULT_LAT = 22.19
private const val DEFAULT_LON = 88.42

/**
 * Single in-memory source of truth for the app's selected coordinates.
 * Values are persisted in the existing prayer_location preferences so older
 * saved settings and encrypted backups remain compatible.
 */
internal data class DmLocation(val latitude: Double, val longitude: Double)

internal object DmLocationManager {
    var current by mutableStateOf(DmLocation(DEFAULT_LAT, DEFAULT_LON))
        private set

    fun initialize(context: Context) {
        val prefs = context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE)
        val latitude = prefs.getString("lat", DEFAULT_LAT.toString())?.toDoubleOrNull()
            ?.takeIf { it in -90.0..90.0 } ?: DEFAULT_LAT
        val longitude = prefs.getString("lon", DEFAULT_LON.toString())?.toDoubleOrNull()
            ?.takeIf { it in -180.0..180.0 } ?: DEFAULT_LON
        current = DmLocation(latitude, longitude)
    }

    fun update(context: Context, latitude: Double, longitude: Double) {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
        context.getSharedPreferences("prayer_location", Context.MODE_PRIVATE).edit()
            .putString("lat", latitude.toString())
            .putString("lon", longitude.toString())
            .apply()
        current = DmLocation(latitude, longitude)
        PrayerTimeEngine.invalidateCache()
        PrayerNotificationScheduler.scheduleNext(context)
        WaqtHudWidgetProvider.requestRefresh(context)
    }
}

@Composable
private fun SharedLocationControls() {
    val context = LocalContext.current
    val bn = LocalDmLanguage.current == "bn"
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf(emptyList<Pair<String, DmLocation>>()) }

    fun applyGpsLocation() {
        try {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = manager.getProviders(true)
            val last = providers.mapNotNull { provider ->
                try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
            }.maxByOrNull { it.time }
            if (last != null) {
                DmLocationManager.update(context, last.latitude, last.longitude)
                message = if (bn) "বর্তমান অবস্থান আপডেট হয়েছে।" else "Current location updated."
                return
            }
            message = if (bn) "আপনার অবস্থান খোঁজা হচ্ছে…" else "Getting your location…"
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    DmLocationManager.update(context, location.latitude, location.longitude)
                    message = if (bn) "বর্তমান অবস্থান আপডেট হয়েছে।" else "Current location updated."
                    try { manager.removeUpdates(this) } catch (_: SecurityException) { }
                }
                @Deprecated("Deprecated by Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            val provider = providers.firstOrNull { it == LocationManager.GPS_PROVIDER }
                ?: providers.firstOrNull() ?: throw IllegalStateException("Location is turned off")
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        } catch (e: Exception) {
            message = if (bn) "অবস্থান পাওয়া যায়নি। Location চালু করুন অথবা নিজে জায়গার নাম লিখে খুঁজুন।" else "Could not get location. Turn on Location or search manually."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) applyGpsLocation()
        else message = if (bn) "লোকেশন অনুমতি দেওয়া হয়নি। নিজে জায়গার নাম লিখে খুঁজুন।" else "Location permission denied. Use manual search instead."
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (fine || coarse) applyGpsLocation()
                else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) {
                Icon(Icons.Default.MyLocation, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(tx("Current location", "বর্তমান লোকেশন"))
            }
            OutlinedButton(onClick = { searchOpen = true; message = ""; matches = emptyList() }) {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(tx("Search place", "জায়গা খুঁজুন"))
            }
        }
        if (message.isNotBlank()) Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    }

    if (searchOpen) {
        AlertDialog(
            onDismissRequest = { searchOpen = false },
            title = { Text(tx("Choose a location", "অবস্থান নির্বাচন করুন")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(tx("City, town or area", "শহর, থানা বা এলাকার নাম")) },
                        singleLine = true
                    )
                    Button(onClick = {
                        if (query.isBlank()) return@Button
                        searching = true
                        matches = emptyList()
                        message = ""
                        Thread {
                            val found = try {
                                val geocoder = Geocoder(context, if (bn) Locale("bn", "IN") else Locale.ENGLISH)
                                @Suppress("DEPRECATION")
                                geocoder.getFromLocationName(query.trim(), 6)?.mapNotNull { address ->
                                    val lat = address.latitude
                                    val lon = address.longitude
                                    val name = listOfNotNull(address.locality, address.subAdminArea, address.adminArea, address.countryName)
                                        .distinct().joinToString(", ").ifBlank { address.getAddressLine(0) ?: query.trim() }
                                    name to DmLocation(lat, lon)
                                } ?: emptyList()
                            } catch (_: Exception) { emptyList() }
                            Handler(Looper.getMainLooper()).post {
                                matches = found
                                searching = false
                                if (found.isEmpty()) message = if (bn) "কোনও ফল পাওয়া যায়নি। বানান ঠিক করে বা কাছের শহরের নাম দিয়ে চেষ্টা করুন।" else "No results. Check spelling or try a nearby city."
                            }
                        }.start()
                    }, enabled = !searching && query.isNotBlank()) {
                        Text(if (searching) tx("Searching…", "খোঁজা হচ্ছে…") else tx("Search", "খুঁজুন"))
                    }
                    matches.forEach { (name, location) ->
                        TextButton(onClick = {
                            DmLocationManager.update(context, location.latitude, location.longitude)
                            searchOpen = false
                            message = if (bn) "অবস্থান নির্বাচন: $name" else "Location selected: $name"
                        }) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(name)
                                Text("%.4f, %.4f".format(Locale.US, location.latitude, location.longitude), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (message.isNotBlank()) Text(message, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { searchOpen = false }) { Text(tx("Close", "বন্ধ করুন")) } }
        )
    }
}

private fun parsePrayerMinutesOfDay(value: String): Int? {
    if (value == "N/A") return null
    val format = SimpleDateFormat("hh:mm a", Locale.US)
    val parsed = runCatching { format.parse(value) }.getOrNull() ?: return null
    val c = Calendar.getInstance().apply { time = parsed }
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

private fun formatMinutesClock(minutesOfDay: Int): String {
    val norm = ((minutesOfDay % 1440) + 1440) % 1440
    val h = norm / 60
    val m = norm % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return String.format(Locale.US, "%d:%02d", h12, m)
}

private data class ActivePrayerWindow(
    val currentName: String,
    val nextName: String,
    val startLabel: String,
    val endLabel: String,
    val progress: Float,
    val remainingMinutes: Int
)

private fun computeActivePrayerWindow(adjustedTimes: List<Pair<String, String>>): ActivePrayerWindow? {
    val nowCal = Calendar.getInstance()
    val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
    val entries = adjustedTimes.mapNotNull { (name, value) ->
        parsePrayerMinutesOfDay(value)?.let { Triple(name, value, it) }
    }.filterNot { it.first == "Sunrise" }
    if (entries.size < 2) return null

    var currentIdx = entries.lastIndex
    var nextIdx = 0
    for (i in entries.indices) {
        if (nowMin >= entries[i].third) {
            currentIdx = i
            nextIdx = (i + 1) % entries.size
        }
    }
    val cur = entries[currentIdx]
    val nxt = entries[nextIdx]
    val startM = cur.third
    var endM = nxt.third
    var curNow = nowMin
    if (endM <= startM) endM += 1440
    if (curNow < startM) curNow += 1440
    val span = (endM - startM).coerceAtLeast(1)
    val elapsed = (curNow - startM).coerceIn(0, span)
    val remaining = (endM - curNow).coerceAtLeast(0)
    return ActivePrayerWindow(
        currentName = cur.first,
        nextName = nxt.first,
        startLabel = formatMinutesClock(cur.third),
        endLabel = formatMinutesClock(nxt.third),
        progress = elapsed.toFloat() / span.toFloat(),
        remainingMinutes = remaining
    )
}

@Composable
private fun PrayerSolarArcCard(
    adjustedTimes: List<Pair<String, String>>,
    activeWindow: ActivePrayerWindow?,
    bn: Boolean
) {
    val palette = DmColors
    val nowCal = Calendar.getInstance()
    val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
    val sunriseMin = adjustedTimes.firstOrNull { it.first == "Sunrise" }?.second?.let(::parsePrayerMinutesOfDay)
    val sunsetMin = adjustedTimes.firstOrNull { it.first == "Maghrib" }?.second?.let(::parsePrayerMinutesOfDay)

    val isDaytime = if (sunriseMin != null && sunsetMin != null) {
        nowMin in sunriseMin until sunsetMin
    } else true

    val arcProgress = if (sunriseMin != null && sunsetMin != null) {
        if (isDaytime) {
            ((nowMin - sunriseMin).toFloat() / (sunsetMin - sunriseMin).coerceAtLeast(1)).coerceIn(0f, 1f)
        } else {
            val nightStart = sunsetMin
            val nightEnd = sunriseMin + 1440
            val cur = if (nowMin < sunsetMin) nowMin + 1440 else nowMin
            ((cur - nightStart).toFloat() / (nightEnd - nightStart).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    } else 0.5f

    val leftTime = if (isDaytime) sunriseMin?.let(::formatMinutesClock) ?: "—" else sunsetMin?.let(::formatMinutesClock) ?: "—"
    val rightTime = if (isDaytime) sunsetMin?.let(::formatMinutesClock) ?: "—" else sunriseMin?.let(::formatMinutesClock) ?: "—"
    val peakTime = if (sunriseMin != null && sunsetMin != null) {
        if (isDaytime) {
            formatMinutesClock((sunriseMin + sunsetMin) / 2)
        } else {
            val nightLen = ((sunriseMin + 1440) - sunsetMin).coerceAtLeast(1)
            formatMinutesClock(sunsetMin + nightLen / 2)
        }
    } else "—"

    val cardBg = if (palette.isDark) palette.surface else Color(0xFF0F254A)
    val cardBorder = if (palette.isDark) palette.divider else palette.accent.copy(alpha = 0.45f)
    val pillBg = Color(0xFF1A3562).copy(alpha = 0.85f)
    val onCard = Color(0xFFF5F7FA)
    val onCardMuted = Color(0xFFA8B4C7)
    val arcTrackColor = if (isDaytime) Color(0xFFF0BE68).copy(alpha = 0.42f) else palette.accent.copy(alpha = 0.36f)
    val arcActiveColor = if (isDaytime) Color(0xFFF7C96E) else Color(0xFFE2E8F4)
    val fillTopColor = if (isDaytime) Color(0xFFEBA849).copy(alpha = 0.32f) else Color(0xFF5D8AD8).copy(alpha = 0.30f)

    fun bnName(name: String): String = if (!bn) name else when (name) {
        "Fajr" -> "ফজর"
        "Sunrise" -> "সূর্যোদয়"
        "Dhuhr" -> "যোহর"
        "Asr (Hanafi)" -> "আসর (হানাফি)"
        "Asr (Standard)" -> "আসর (সাধারণ)"
        "Maghrib" -> "মাগরিব"
        "Isha" -> "ইশা"
        else -> name
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = if (isDaytime) {
                            listOf(Color(0xFF123063), Color(0xFF0C1E3F))
                        } else {
                            listOf(Color(0xFF0E1D38), Color(0xFF0A1426))
                        }
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val startX = 16.dp.toPx()
                    val endX = w - 16.dp.toPx()
                    val baseY = h - 18.dp.toPx()
                    val ctrlX = w / 2f
                    val ctrlY = 12.dp.toPx()

                    // Subtle mosque silhouette watermark
                    val silhouetteColor = Color.White.copy(alpha = 0.055f)
                    val domePath = Path().apply {
                        moveTo(0f, baseY)
                        lineTo(w * 0.14f, baseY)
                        lineTo(w * 0.14f, baseY - 22.dp.toPx())
                        quadraticTo(w * 0.19f, baseY - 40.dp.toPx(), w * 0.24f, baseY - 22.dp.toPx())
                        lineTo(w * 0.24f, baseY - 12.dp.toPx())
                        lineTo(w * 0.34f, baseY - 12.dp.toPx())
                        lineTo(w * 0.34f, baseY - 30.dp.toPx())
                        quadraticTo(w * 0.50f, baseY - 76.dp.toPx(), w * 0.66f, baseY - 30.dp.toPx())
                        lineTo(w * 0.66f, baseY - 12.dp.toPx())
                        lineTo(w * 0.76f, baseY - 12.dp.toPx())
                        lineTo(w * 0.76f, baseY - 22.dp.toPx())
                        quadraticTo(w * 0.81f, baseY - 40.dp.toPx(), w * 0.86f, baseY - 22.dp.toPx())
                        lineTo(w * 0.86f, baseY)
                        lineTo(w, baseY)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(domePath, silhouetteColor)

                    fun arcPoint(t: Float): Offset {
                        val u = 1f - t
                        val x = u * u * startX + 2f * u * t * ctrlX + t * t * endX
                        val y = u * u * baseY + 2f * u * t * ctrlY + t * t * baseY
                        return Offset(x, y)
                    }

                    // Dashed full trajectory arc
                    val fullArcPath = Path().apply {
                        moveTo(startX, baseY)
                        quadraticTo(ctrlX, ctrlY, endX, baseY)
                    }
                    drawPath(
                        path = fullArcPath,
                        color = arcTrackColor,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                        )
                    )

                    // Gradient area under traveled arc
                    val steps = 36
                    val activeSteps = (steps * arcProgress).toInt().coerceAtLeast(1)
                    val curPos = arcPoint(arcProgress)
                    val fillPath = Path().apply {
                        moveTo(startX, baseY)
                        for (i in 1..activeSteps) {
                            val pt = arcPoint(arcProgress * (i.toFloat() / activeSteps))
                            lineTo(pt.x, pt.y)
                        }
                        lineTo(curPos.x, baseY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(fillTopColor, Color.Transparent),
                            startY = ctrlY,
                            endY = baseY
                        )
                    )

                    // Traveled solid glowing curve segment
                    val activePath = Path().apply {
                        moveTo(startX, baseY)
                        for (i in 1..activeSteps) {
                            val pt = arcPoint(arcProgress * (i.toFloat() / activeSteps))
                            lineTo(pt.x, pt.y)
                        }
                    }
                    drawPath(
                        path = activePath,
                        color = arcActiveColor,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Subtle horizon line
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(startX - 4.dp.toPx(), baseY),
                        end = Offset(endX + 4.dp.toPx(), baseY),
                        strokeWidth = 1.dp.toPx()
                    )

                    // Anchor dots on left & right horizon
                    drawCircle(color = arcActiveColor.copy(alpha = 0.7f), radius = 3.dp.toPx(), center = Offset(startX, baseY))
                    drawCircle(color = arcTrackColor, radius = 3.dp.toPx(), center = Offset(endX, baseY))

                    // 3D Celestial orb (Sun during daytime / Crescent Moon during nighttime)
                    val orbRadius = 11.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                (if (isDaytime) Color(0xFFFFD56B) else Color(0xFFC0D4F7)).copy(alpha = 0.45f),
                                Color.Transparent
                            ),
                            center = curPos,
                            radius = orbRadius * 2.5f
                        ),
                        radius = orbRadius * 2.5f,
                        center = curPos
                    )
                    if (isDaytime) {
                        // 3D sunlit sphere
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFFF8DC), Color(0xFFFFCE54), Color(0xFFE08D1E)),
                                center = Offset(curPos.x - 3.dp.toPx(), curPos.y - 3.dp.toPx()),
                                radius = orbRadius * 1.3f
                            ),
                            radius = orbRadius,
                            center = curPos
                        )
                    } else {
                        // 3D silver crescent moon
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, Color(0xFFD6DEEE), Color(0xFF9EB0CC)),
                                center = Offset(curPos.x - 3.dp.toPx(), curPos.y - 3.dp.toPx()),
                                radius = orbRadius * 1.3f
                            ),
                            radius = orbRadius,
                            center = curPos
                        )
                        drawCircle(
                            color = Color(0xFF0E1D38),
                            radius = orbRadius * 0.80f,
                            center = Offset(curPos.x + 5.dp.toPx(), curPos.y - 4.dp.toPx())
                        )
                    }

                    // Center midday/midnight divider tick
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(w / 2f, baseY - 40.dp.toPx()),
                        end = Offset(w / 2f, baseY - 12.dp.toPx()),
                        strokeWidth = 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Peak center pill (Midday / Midnight)
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = pillBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (isDaytime) Icons.Default.WbSunny else Icons.Default.NightlightRound,
                            contentDescription = null,
                            tint = if (isDaytime) Color(0xFFFFD56B) else palette.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(peakTime, color = onCard, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Left pill (Sunrise or Sunset)
                Surface(
                    modifier = Modifier.align(Alignment.BottomStart),
                    shape = RoundedCornerShape(9.dp),
                    color = pillBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (isDaytime) Icons.Default.WbTwilight else Icons.Default.Nightlight,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(leftTime, color = onCard, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Right pill (Sunset or Sunrise)
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    shape = RoundedCornerShape(9.dp),
                    color = pillBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (isDaytime) Icons.Default.Nightlight else Icons.Default.WbTwilight,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(rightTime, color = onCard, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Center arc labels
                Row(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (isDaytime) tx("Sunrise", "সূর্যোদয়") else tx("Sunset", "সূর্যাস্ত"),
                        color = onCard.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (isDaytime) tx("Sunset", "সূর্যাস্ত") else tx("Sunrise", "সূর্যোদয়"),
                        color = onCard.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (activeWindow != null) {
                val hrs = activeWindow.remainingMinutes / 60
                val mins = activeWindow.remainingMinutes % 60
                val remainingText = if (bn) {
                    if (hrs > 0) "$hrs ঘণ্টা $mins মিনিট বাকি" else "$mins মিনিট বাকি"
                } else {
                    if (hrs > 0) "$hrs h $mins min left" else "$mins min left"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        bnName(activeWindow.currentName),
                        color = onCard,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${activeWindow.startLabel} - ${activeWindow.endLabel}",
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                // Sleek rounded progress bar (Royal Blue -> light silver-blue)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    val filledW = (size.width * activeWindow.progress).coerceIn(8.dp.toPx(), size.width)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color(0xFF315FA8), Color(0xFF7EB6FF), Color(0xFFE0ECFF))
                        ),
                        size = Size(filledW, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(Color(0xFF7EB6FF), CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tx("Running", "চলমান"),
                        color = Color(0xFF9AC8FF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        remainingText,
                        color = onCard,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun PrayerTimesScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bn = LocalDmLanguage.current == "bn"
    val initialSettings = remember { PrayerTimeEngine.loadSettings(context) }
    var latText by remember { mutableStateOf(DmLocationManager.current.latitude.toString()) }
    var lonText by remember { mutableStateOf(DmLocationManager.current.longitude.toString()) }
    val sharedLocation = DmLocationManager.current
    LaunchedEffect(sharedLocation) {
        latText = sharedLocation.latitude.toString()
        lonText = sharedLocation.longitude.toString()
    }
    var method by remember { mutableStateOf(initialSettings.methodId) }
    var customFajrText by remember { mutableStateOf(initialSettings.fajrAngle.toString()) }
    var customIshaText by remember { mutableStateOf(initialSettings.ishaAngle.toString()) }
    var hanafi by remember { mutableStateOf(initialSettings.hanafi) }
    var highLatitudeRule by remember { mutableStateOf(initialSettings.highLatitudeRule) }
    var dhuhrSafetyText by remember { mutableStateOf(initialSettings.dhuhrSafetyMinutes.toString()) }
    var zawalBeforeText by remember { mutableStateOf(initialSettings.zawalMarginBeforeMinutes.toString()) }
    var zawalAfterText by remember { mutableStateOf(initialSettings.zawalMarginAfterMinutes.toString()) }
    var highLatitudeExpanded by remember { mutableStateOf(false) }
    val offsetKeys = PrayerCalculationSettings.OBLIGATORY_KEYS
    var offsets by remember { mutableStateOf(offsetKeys.associateWith { initialSettings.offsetFor(it).toString() }) }
    var methodExpanded by remember { mutableStateOf(false) }

    val lat = latText.toDoubleOrNull()?.takeIf { it in -89.9..89.9 } ?: sharedLocation.latitude
    val lon = lonText.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: sharedLocation.longitude
    val selectedMethod = PrayerCalculationMethod.fromId(method)
    val customFajr = customFajrText.toDoubleOrNull()?.coerceIn(10.0, 25.0) ?: selectedMethod.fajrAngle
    val customIsha = customIshaText.toDoubleOrNull()?.coerceIn(10.0, 25.0) ?: selectedMethod.ishaAngle
    val dhuhrSafety = dhuhrSafetyText.toIntOrNull()?.coerceIn(0, 15) ?: 2
    val zawalBefore = zawalBeforeText.toIntOrNull()?.coerceIn(1, 20) ?: 5
    val zawalAfter = zawalAfterText.toIntOrNull()?.coerceIn(0, 15) ?: 2
    val parsedOffsets = offsetKeys.associateWith { offsets[it]?.toIntOrNull()?.coerceIn(-60, 60) ?: 0 }

    val activeSettings = remember(lat, lon, method, customFajr, customIsha, hanafi, highLatitudeRule, dhuhrSafety, zawalBefore, zawalAfter, parsedOffsets) {
        PrayerCalculationSettings(
            latitude = lat,
            longitude = lon,
            methodId = selectedMethod.id,
            fajrAngle = customFajr,
            ishaAngle = customIsha,
            hanafi = hanafi,
            highLatitudeRule = highLatitudeRule,
            dhuhrSafetyMinutes = dhuhrSafety,
            zawalMarginBeforeMinutes = zawalBefore,
            zawalMarginAfterMinutes = zawalAfter,
            offsetsMinutes = parsedOffsets
        )
    }

    val liveState = remember(activeSettings) {
        PrayerTimeEngine.computeLiveState(System.currentTimeMillis(), activeSettings)
    }
    val adjustedTimes = liveState?.todaySchedule?.entries?.map { it.rawName to it.displayTime12h }
        ?: emptyList()
    val activeWindow = remember(adjustedTimes) { computeActivePrayerWindow(adjustedTimes) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DmScreenHeader(
            title = tx("Prayer Times", "নামাজের সময়"),
            subtitle = tx("Offline astronomical calculation. Select a calculation convention and Asr rule below.", "অফলাইন জ্যোতির্বৈজ্ঞানিক হিসাব। নিচে গণনা-পদ্ধতি ও আসরের নিয়ম নির্বাচন করুন।")
        )
        PrayerSolarArcCard(adjustedTimes = adjustedTimes, activeWindow = activeWindow, bn = bn)
        SharedLocationControls()
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                adjustedTimes.forEach { (name, value) ->
                    val isCurrent = activeWindow?.currentName == name
                    val isNext = activeWindow?.nextName == name
                    val rowBg = when {
                        isCurrent -> DmColors.primaryContainer
                        isNext -> DmColors.surfaceVariant
                        else -> Color.Transparent
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(rowBg)
                            .border(
                                width = if (isCurrent) 1.dp else 0.dp,
                                color = if (isCurrent) DmColors.primary.copy(alpha = 0.25f) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isCurrent) {
                                Box(Modifier.size(8.dp).background(DmColors.primary, CircleShape))
                            }
                            Text(
                                if (!bn) name else when (name) { "Fajr" -> "ফজর"; "Sunrise" -> "সূর্যোদয়"; "Dhuhr" -> "যোহর"; "Asr (Hanafi)" -> "আসর (হানাফি)"; "Asr (Standard)" -> "আসর (সাধারণ)"; "Maghrib" -> "মাগরিব"; "Isha" -> "ইশা"; else -> name },
                                fontWeight = if (isCurrent || isNext) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isCurrent) DmColors.primary else DmColors.onSurface
                            )
                            if (isNext) {
                                Text(tx("Next", "পরবর্তী"), fontSize = 10.sp, color = DmColors.secondaryText)
                            }
                        }
                        Text(value, fontWeight = FontWeight.Bold, color = DmColors.primary)
                    }
                }
            }
        }
        val zawal = liveState?.todaySchedule?.zawal
        val karahah = liveState?.todaySchedule?.karahah
        if (zawal != null && karahah != null) {
            val nowMs = System.currentTimeMillis()
            val activePeriod = karahah.activePeriod(nowMs)
            val isAnyActive = activePeriod != null
            val warningRed = Color(0xFFD64545)
            val statusText = when {
                activePeriod != null -> tx(
                    "ACTIVE · Ends in ${WaqtHudPrayerCalculator.formatRemaining(activePeriod.remainingUntilEndMs(nowMs))}",
                    "চলছে · শেষ হতে বাকি ${WaqtHudPrayerCalculator.formatRemaining(activePeriod.remainingUntilEndMs(nowMs))}"
                )
                nowMs < karahah.sunrise.startMs -> tx(
                    "Sunrise Zawal in ${WaqtHudPrayerCalculator.formatRemaining(karahah.sunrise.remainingUntilStartMs(nowMs))}",
                    "সূর্যোদয় জাওয়াল বাকি ${WaqtHudPrayerCalculator.formatRemaining(karahah.sunrise.remainingUntilStartMs(nowMs))}"
                )
                nowMs < karahah.solarNoon.startMs -> tx(
                    "Noon Zawal in ${WaqtHudPrayerCalculator.formatRemaining(karahah.solarNoon.remainingUntilStartMs(nowMs))}",
                    "মধ্যাহ্ন জাওয়াল বাকি ${WaqtHudPrayerCalculator.formatRemaining(karahah.solarNoon.remainingUntilStartMs(nowMs))}"
                )
                nowMs < karahah.sunset.startMs -> tx(
                    "Sunset Zawal in ${WaqtHudPrayerCalculator.formatRemaining(karahah.sunset.remainingUntilStartMs(nowMs))}",
                    "সূর্যাস্ত জাওয়াল বাকি ${WaqtHudPrayerCalculator.formatRemaining(karahah.sunset.remainingUntilStartMs(nowMs))}"
                )
                else -> tx("All passed today", "আজকের সব নিষিদ্ধ সময় শেষ")
            }
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(warningRed.copy(alpha = if (isAnyActive) 0.14f else 0.06f))
                        .border(
                            width = 1.dp,
                            color = warningRed.copy(alpha = if (isAnyActive) 0.55f else 0.25f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "ZAWAL · PROHIBITED PRAYER TIME",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = warningRed
                        )
                        Text(
                            statusText,
                            fontSize = 11.sp,
                            fontWeight = if (isAnyActive) FontWeight.Bold else FontWeight.Medium,
                            color = warningRed
                        )
                    }
                    karahah.allPeriods().forEach { period ->
                        val active = period.isActive(nowMs)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) warningRed.copy(alpha = 0.16f) else Color.Transparent)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (bn) period.labelBn else period.labelEn,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) warningRed else DmColors.onSurface
                            )
                            Text(
                                "${period.startText} – ${period.endText}",
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (active) warningRed else DmColors.primary
                            )
                        }
                    }
                    Text(
                        tx(
                            "Solar transit: ${zawal.solarTransitText} • Sunrise/Sunset use astronomical Hanafi spear-height (+4.5°). Solar noon uses your precautionary window (-${zawal.marginBeforeMinutes}m / +${zawal.marginAfterMinutes}m). Current day's Asr fard remains permissible during sunset.",
                            "সৌর মধ্যাহ্ন: ${zawal.solarTransitText} • সূর্যোদয় ও সূর্যাস্ত হানাফি +৪.৫° সৌর উচ্চতায় গণনা করা হয়। মধ্যাহ্ন জাওয়াল আপনার নির্ধারিত সতর্কতামূলক সময় (-${zawal.marginBeforeMinutes} মি / +${zawal.marginAfterMinutes} মি)।"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Text(tx("Calculation method", "গণনা-পদ্ধতি"), fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { methodExpanded = true }) {
                Text(if (bn) selectedMethod.labelBn else selectedMethod.labelEn)
            }
            DropdownMenu(expanded = methodExpanded, onDismissRequest = { methodExpanded = false }) {
                PrayerCalculationMethod.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(if (bn) option.labelBn else option.labelEn) },
                        onClick = {
                            method = option.id
                            if (option != PrayerCalculationMethod.CUSTOM) {
                                customFajrText = option.fajrAngle.toString()
                                customIshaText = option.ishaAngle.toString()
                            }
                            methodExpanded = false
                        }
                    )
                }
            }
        }
        if (selectedMethod == PrayerCalculationMethod.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = customFajrText,
                    onValueChange = { customFajrText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text(tx("Fajr angle (°)", "ফজর কোণ (°)")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customIshaText,
                    onValueChange = { customIshaText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text(tx("Isha angle (°)", "ইশা কোণ (°)")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(tx("Asr calculation", "আসরের হিসাব"), fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = hanafi, onClick = { hanafi = true })
            Text(tx("Hanafi", "হানাফি"))
            Spacer(Modifier.width(16.dp))
            RadioButton(selected = !hanafi, onClick = { hanafi = false })
            Text(tx("Shafi / Standard", "শাফেয়ি / সাধারণ"))
        }
        Text(tx("High-latitude rule", "উচ্চ অক্ষাংশের নিয়ম"), fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { highLatitudeExpanded = true }) {
                Text(when (highLatitudeRule) {
                    "MIDDLE_OF_NIGHT" -> tx("Middle of night", "অর্ধরাত্রি")
                    "ONE_SEVENTH" -> tx("One-seventh", "এক-সপ্তমাংশ")
                    else -> tx("Angle-based", "কোণের ভিত্তিতে")
                })
            }
            DropdownMenu(expanded = highLatitudeExpanded, onDismissRequest = { highLatitudeExpanded = false }) {
                listOf("ANGLE_BASED", "MIDDLE_OF_NIGHT", "ONE_SEVENTH").forEach { option ->
                    DropdownMenuItem(
                        text = { Text(when (option) {
                            "MIDDLE_OF_NIGHT" -> tx("Middle of night", "অর্ধরাত্রি")
                            "ONE_SEVENTH" -> tx("One-seventh", "এক-সপ্তমাংশ")
                            else -> tx("Angle-based", "কোণের ভিত্তিতে")
                        }) },
                        onClick = { highLatitudeRule = option; highLatitudeExpanded = false }
                    )
                }
            }
        }
        Text(tx("Dhuhr safety offset", "যোহর নিরাপত্তা মিনিট"), fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = dhuhrSafetyText,
            onValueChange = { dhuhrSafetyText = it.filter { ch -> ch.isDigit() } },
            label = { Text(tx("Minutes after solar noon (0–15)", "সৌর মধ্যাহ্নের পর মিনিট (০–১৫)")) },
            singleLine = true
        )
        Text(tx("Zawal precautionary window", "জাওয়াল সতর্কতামূলক সময়সীমা"), fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = zawalBeforeText,
                onValueChange = { zawalBeforeText = it.filter { ch -> ch.isDigit() } },
                label = { Text(tx("Before transit (min)", "মধ্যাহ্নের আগে (মি)")) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = zawalAfterText,
                onValueChange = { zawalAfterText = it.filter { ch -> ch.isDigit() } },
                label = { Text(tx("After transit (min)", "মধ্যাহ্নের পরে (মি)")) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Text(tx("Manual minute adjustments", "মিনিট অনুযায়ী সময় সংশোধন"), fontWeight = FontWeight.Bold)
        Text(tx("Use positive or negative minutes to match your trusted local timetable.", "স্থানীয় নির্ভরযোগ্য সময়সূচির সঙ্গে মেলাতে ধনাত্মক বা ঋণাত্মক মিনিট লিখুন।"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        offsetKeys.forEach { key ->
            OutlinedTextField(
                value = offsets[key] ?: "0",
                onValueChange = { value -> offsets = offsets.toMutableMap().apply { put(key, value.filterIndexed { i, ch -> ch.isDigit() || (i == 0 && ch == '-') }) } },
                label = { Text(when (key) {
                    "fajr" -> tx("Fajr (minutes)", "ফজর (মিনিট)")
                    "dhuhr" -> tx("Dhuhr (minutes)", "যোহর (মিনিট)")
                    "asr" -> tx("Asr (minutes)", "আসর (মিনিট)")
                    "maghrib" -> tx("Maghrib (minutes)", "মাগরিব (মিনিট)")
                    else -> tx("Isha (minutes)", "ইশা (মিনিট)")
                }) },
                singleLine = true
            )
        }
        Text(tx("Location coordinates", "অবস্থানের স্থানাঙ্ক"), fontWeight = FontWeight.Bold)
        OutlinedTextField(latText, { latText = it }, label = { Text(tx("Latitude", "অক্ষাংশ")) }, singleLine = true)
        OutlinedTextField(lonText, { lonText = it }, label = { Text(tx("Longitude", "দ্রাঘিমাংশ")) }, singleLine = true)
        Button(onClick = {
            PrayerTimeEngine.saveSettings(context, activeSettings)
        }) { Text(tx("Save settings", "সেটিংস সংরক্ষণ করুন")) }
        Text(tx("Default preset: India / Karachi (18° / 18°, Hanafi Asr) for West Bengal & South Asia. These are calculated estimates—verify against a trusted local mosque timetable and use manual adjustments if needed.", "ডিফল্ট পদ্ধতি: পশ্চিমবঙ্গ ও দক্ষিণ এশিয়ার জন্য ভারত / করাচি (১৮° / ১৮°, হানাফি আসর)। এগুলি গণনাভিত্তিক আনুমানিক সময়—প্রয়োজনে স্থানীয় মসজিদের সময়সূচির সঙ্গে মিলিয়ে ম্যানুয়াল সংশোধন ব্যবহার করুন।"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

internal fun adjustPrayerTime(value: String, offsetMinutes: Int): String =
    PrayerTimeEngine.adjustFormattedTime(value, offsetMinutes)

internal fun calculatePrayerTimes(
    date: Date,
    latitude: Double,
    longitude: Double,
    fajrAngle: Double = 18.0,
    ishaAngle: Double = 18.0,
    asrFactor: Double = 2.0,
    highLatitudeRule: String = "ANGLE_BASED",
    dhuhrSafetyMinutes: Int = 2
): List<Pair<String, String>> = PrayerTimeEngine.calculateRawPairs(
    date = date,
    latitude = latitude,
    longitude = longitude,
    fajrAngle = fajrAngle,
    ishaAngle = ishaAngle,
    asrFactor = asrFactor,
    highLatitudeRule = highLatitudeRule,
    dhuhrSafetyMinutes = dhuhrSafetyMinutes
)

@Composable
fun QiblaScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bn = LocalDmLanguage.current == "bn"
    val location = DmLocationManager.current
    var placeName by remember { mutableStateOf("") }
    LaunchedEffect(location.latitude, location.longitude, bn) {
        placeName = LocationNameCache.resolve(context, location.latitude, location.longitude, bn)
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val hasLocationPermission = remember(context, resumeTick) {
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val gpsEnabled = remember(context, resumeTick) {
        runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DmScreenHeader(
            title = tx("Qibla Compass", "কিবলা কম্পাস"),
            subtitle = tx("Kaaba direction calculated from your saved location", "সংরক্ষিত অবস্থান থেকে কাবার দিকনির্দেশ")
        )
        QiblaCompassHeroCard(
            latitude = location.latitude,
            longitude = location.longitude,
            placeName = placeName,
            hasLocationPermission = hasLocationPermission,
            gpsEnabled = gpsEnabled,
            bn = bn,
            compact = true
        )
        SharedLocationControls()
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    tx("Coordinates", "স্থানাঙ্ক"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DmColors.textPrimary
                )
                Text(
                    "%.5f°, %.5f°".format(Locale.US, location.latitude, location.longitude),
                    fontSize = 12.sp,
                    color = DmColors.textMuted
                )
                Text(
                    tx(
                        "Keep your phone flat and away from magnets, cases with metal clasps, or electronics for accurate readings.",
                        "সঠিক দিক পেতে ফোন সমতল রাখুন এবং চুম্বক, ধাতব কেস বা ইলেকট্রনিক বস্তু থেকে দূরে রাখুন।"
                    ),
                    fontSize = 11.5.sp,
                    color = DmColors.textSecondary,
                    lineHeight = 16.sp
                )
            }
        }
    }
}


@Composable
fun WeatherScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val location = DmLocationManager.current
    val lat = location.latitude
    val lon = location.longitude
    val bn = LocalDmLanguage.current == "bn"
    var placeName by remember { mutableStateOf("") }
    var temperature by remember { mutableStateOf<Double?>(null) }
    var feelsLike by remember { mutableStateOf<Double?>(null) }
    var humidity by remember { mutableStateOf<Int?>(null) }
    var wind by remember { mutableStateOf<Double?>(null) }
    var precipitation by remember { mutableStateOf<Double?>(null) }
    var weatherCode by remember { mutableStateOf(0) }
    var hourly by remember { mutableStateOf(listOf<Triple<String, Double, Int>>()) }
    var daily by remember { mutableStateOf(listOf<List<String>>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var stamp by remember { mutableStateOf("") }

    LaunchedEffect(lat, lon, bn) {
        placeName = ""
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val geocoder = Geocoder(context, if (bn) Locale("bn", "IN") else Locale.ENGLISH)
                @Suppress("DEPRECATION")
                val address = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                val name = listOfNotNull(address?.locality, address?.subAdminArea, address?.adminArea, address?.countryName).distinct().joinToString(", ")
                if (name.isNotBlank()) placeName = name
            } catch (_: Exception) { }
        }
    }
    fun load() {
        loading = true
        error = false
        Thread {
            try {
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m&hourly=temperature_2m,precipitation_probability,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=7&timezone=auto")
                val connection = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 12000; readTimeout = 12000 }
                val body = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()
                val current = body.getJSONObject("current")
                val h = body.getJSONObject("hourly")
                val ht = h.getJSONArray("time"); val hv = h.getJSONArray("temperature_2m"); val hc = h.getJSONArray("weather_code")
                val now = current.optString("time")
                var first = 0
                for (i in 0 until ht.length()) if (ht.optString(i) >= now) { first = i; break }
                val hours = (first until minOf(first + 24, ht.length())).map { i -> Triple(ht.getString(i).substringAfter("T"), hv.getDouble(i), hc.getInt(i)) }
                val d = body.getJSONObject("daily")
                val dates = d.getJSONArray("time"); val max = d.getJSONArray("temperature_2m_max"); val min = d.getJSONArray("temperature_2m_min")
                val codes = d.getJSONArray("weather_code"); val rain = d.getJSONArray("precipitation_probability_max")
                val days = (0 until dates.length()).map { i -> listOf(dates.getString(i), "%.0f".format(Locale.US,max.getDouble(i)), "%.0f".format(Locale.US,min.getDouble(i)), codes.getInt(i).toString(), rain.getInt(i).toString()) }
                Handler(Looper.getMainLooper()).post {
                    temperature = current.getDouble("temperature_2m"); feelsLike = current.getDouble("apparent_temperature")
                    humidity = current.getInt("relative_humidity_2m"); wind = current.getDouble("wind_speed_10m")
                    precipitation = current.getDouble("precipitation"); weatherCode = current.getInt("weather_code")
                    hourly = hours; daily = days; stamp = now; loading = false
                }
            } catch (_: Exception) { Handler(Looper.getMainLooper()).post { error = true; loading = false } }
        }.start()
    }
    LaunchedEffect(lat, lon) { load() }
    fun condition(code: Int) = when (code) {
        0 -> if (bn) "পরিষ্কার আকাশ" else "Clear sky"
        1, 2 -> if (bn) "আংশিক মেঘলা" else "Partly cloudy"
        3 -> if (bn) "মেঘলা" else "Overcast"
        45, 48 -> if (bn) "কুয়াশা" else "Fog"
        in 51..67, in 80..82 -> if (bn) "বৃষ্টি" else "Rain"
        in 71..77 -> if (bn) "তুষারপাত" else "Snow"
        in 95..99 -> if (bn) "বজ্রঝড়" else "Thunderstorm"
        else -> if (bn) "আবহাওয়ার অবস্থা" else "Conditions"
    }
    fun weatherIcon(code: Int): androidx.compose.ui.graphics.vector.ImageVector = when {
        code in 95..99 -> Icons.Default.Thunderstorm
        code in 51..82 -> Icons.Default.Cloud
        code in 1..3 || code in 45..48 -> Icons.Default.CloudQueue
        else -> Icons.Default.WbSunny
    }
    val infinite = androidx.compose.animation.core.rememberInfiniteTransition(label = "weather-icon")
    val iconScale by infinite.animateFloat(0.96f, 1.04f, animationSpec = androidx.compose.animation.core.infiniteRepeatable(
        animation = androidx.compose.animation.core.tween(1800), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
    ), label = "weather-icon-scale")

    @Composable
    fun MetricCard(cardModifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String) {
        Card(modifier = cardModifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text(tx("Weather", "আবহাওয়া"), fontSize = 26.sp, fontWeight = FontWeight.Bold); Text(tx("Live conditions", "বর্তমান আবহাওয়া"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
            IconButton(onClick = { load() }, enabled = !loading) { if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Refresh, contentDescription = tx("Refresh", "রিফ্রেশ")) }
        }
        SharedLocationControls()
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, DmColors.accent.copy(alpha = if (DmColors.isDark) 0.25f else 0.40f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = DmColors.primary)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = if (DmColors.isDark) {
                                listOf(Color(0xFF1D3A6D), Color(0xFF122548))
                            } else {
                                listOf(Color(0xFF0B2D6B), Color(0xFF164394))
                            }
                        )
                    )
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.LocationOn, null, tint = DmColors.accent)
                    Text(placeName.ifBlank { tx("Selected location", "নির্বাচিত অবস্থান") }, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                Icon(weatherIcon(weatherCode), null, tint = Color.White, modifier = Modifier.size(68.dp).scale(iconScale))
                if (temperature != null) {
                    Text("%.1f°".format(Locale.US, temperature!!), fontSize = 58.sp, fontWeight = FontWeight.Light, color = Color.White)
                    Text(condition(weatherCode), fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Color.White)
                    Text(tx("Feels like", "অনুভূত তাপমাত্রা") + " " + "%.1f°C".format(Locale.US, feelsLike ?: 0.0), color = Color.White.copy(alpha = 0.82f))
                } else {
                    if (loading) CircularProgressIndicator(color = Color.White)
                    Text(if (error) tx("Weather unavailable. Check internet and retry.", "আবহাওয়ার তথ্য পাওয়া যায়নি। ইন্টারনেট পরীক্ষা করে আবার চেষ্টা করুন।") else tx("Loading weather…", "আবহাওয়ার তথ্য আসছে…"), color = Color.White)
                }
            }
        }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(tx("Location coordinates", "অবস্থানের স্থানাঙ্ক"), fontWeight = FontWeight.SemiBold)
                Text("Latitude: %.5f".format(Locale.US, lat), fontSize = 14.sp)
                Text("Longitude: %.5f".format(Locale.US, lon), fontSize = 14.sp)
            }
        }
        Text(tx("Today's details", "আজকের আবহাওয়ার তথ্য"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(Modifier.weight(1f), Icons.Default.WaterDrop, tx("Humidity", "আর্দ্রতা"), humidity?.let { "$it%" } ?: "—")
            MetricCard(Modifier.weight(1f), Icons.Default.Air, tx("Wind", "বাতাসের গতি"), wind?.let { "%.1f km/h".format(Locale.US, it) } ?: "—")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(Modifier.weight(1f), Icons.Default.Thermostat, tx("Feels like", "অনুভূত তাপমাত্রা"), feelsLike?.let { "%.1f°C".format(Locale.US, it) } ?: "—")
            MetricCard(Modifier.weight(1f), Icons.Default.Opacity, tx("Precipitation", "বৃষ্টিপাত"), precipitation?.let { "%.1f mm".format(Locale.US, it) } ?: "—")
        }
        Text(tx("Hourly forecast", "ঘণ্টাভিত্তিক পূর্বাভাস"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            hourly.forEach { (time, temp, code) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.width(92.dp).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(time, fontWeight = FontWeight.Medium)
                        Icon(weatherIcon(code), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                        Text("%.0f°".format(Locale.US, temp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text(condition(code), fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
        Text(tx("7-day forecast", "আগামী ৭ দিনের পূর্বাভাস"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        daily.forEach { day ->
            val date = try { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day[0]) } catch (_: Exception) { null }
            val dayName = date?.let { SimpleDateFormat("EEE, dd MMM", if (bn) Locale("bn","IN") else Locale.getDefault()).format(it) } ?: day[0]
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(dayName, modifier = Modifier.weight(1.2f), fontSize = 13.sp)
                Icon(weatherIcon(day[3].toInt()), null, tint = MaterialTheme.colorScheme.primary)
                Text(day[2] + "° / " + day[1] + "°", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("☂ " + day[4] + "%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
        }
        if (stamp.isNotBlank()) Text(tx("Updated", "সর্বশেষ আপডেট") + ": $stamp", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun HijriCalendarScreen(modifier: Modifier = Modifier) {
    EnhancedHijriCalendarScreen(modifier)
}

@Composable
private fun LegacyHijriCalendarUnused(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bn = LocalDmLanguage.current == "bn"
    var offsetDays by remember { mutableIntStateOf(HijriDateHelper.getOffsetDays(context)) }
    val now = remember { Calendar.getInstance() }
    val formattedHijri = remember(offsetDays, bn) { HijriDateHelper.formatToday(offsetDays, bn) }
    val gregorian = remember(bn) {
        SimpleDateFormat("EEEE, dd MMMM yyyy", if (bn) Locale("bn", "IN") else Locale.getDefault()).format(now.time)
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DmScreenHeader(
            title = tx("Islamic Calendar", "ইসলামি ক্যালেন্ডার"),
            subtitle = tx("Estimated tabular Hijri date with local adjustment", "আনুমানিক হিজরি তারিখ ও স্থানীয় সমন্বয়")
        )
        DmCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = DmColors.accent.copy(alpha = 0.36f)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tx("Estimated Hijri date", "আনুমানিক হিজরি তারিখ"),
                        fontSize = 12.sp,
                        color = DmColors.textMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                    DmStatusPill(
                        text = tx("Estimated", "আনুমানিক"),
                        containerColor = DmColors.accentSoft,
                        contentColor = DmColors.statusWarning
                    )
                }
                Text(
                    formattedHijri,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = DmColors.primary
                )
                HorizontalDivider(color = DmColors.borderColor)
                Text(gregorian, fontSize = 13.sp, color = DmColors.textSecondary)
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    tx("Local moon-sighting adjustment", "স্থানীয় চাঁদ দেখা অনুযায়ী সমন্বয়"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DmColors.textPrimary
                )
                Text(
                    tx(
                        "Adjust by ±1 or ±2 days if your local moon sighting differs from the tabular calculation.",
                        "আপনার এলাকার চাঁদ দেখার সঙ্গে গাণিতিক তারিখের পার্থক্য থাকলে ±১ বা ±২ দিন সমন্বয় করুন।"
                    ),
                    fontSize = 12.sp,
                    color = DmColors.textSecondary,
                    lineHeight = 17.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (-2..2).forEach { delta ->
                        val selected = offsetDays == delta
                        FilterChip(
                            selected = selected,
                            onClick = {
                                offsetDays = delta
                                HijriDateHelper.setOffsetDays(context, delta)
                            },
                            label = {
                                Text(
                                    if (delta > 0) "+$delta" else "$delta",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Text(
            tx(
                "This date uses the tabular Islamic civil calendar. It may differ from local moon sighting and the official calendar followed in your area. Confirm religious dates with your local authority.",
                "এই তারিখ গাণিতিক ইসলামি নাগরিক ক্যালেন্ডার অনুযায়ী। স্থানীয় চাঁদ দেখা বা এলাকার সরকারি ক্যালেন্ডারের সঙ্গে পার্থক্য হতে পারে। ধর্মীয় তারিখ স্থানীয় কর্তৃপক্ষের সঙ্গে নিশ্চিত করুন।"
            ),
            fontSize = 12.sp,
            color = DmColors.textMuted,
            lineHeight = 18.sp
        )
    }
}
internal fun civilHijri(year: Int, month: Int, day: Int): Triple<Int,Int,Int> {
    val jd = (367*year - (7*(year + (month+9)/12))/4 + (275*month)/9 + day + 1721014)
    val l = jd - 1948440 + 10632
    val n = (l - 1) / 10631
    var ll = l - 10631*n + 354
    val j = ((10985 - ll) / 5316) * ((50*ll)/17719) + (ll/5670) * ((43*ll)/15238)
    ll = ll - ((30-j)/15) * ((17719*j)/50) - (j/16) * ((15238*j)/43) + 29
    val m = (24*ll)/709
    val d = ll - (709*m)/24
    val y = 30*n + j - 30
    return Triple(y, m.coerceIn(1,12), d.coerceIn(1,30))
}


@Composable
fun PrayerNotificationsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("prayer_notifications", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var adhanUri by remember { mutableStateOf(prefs.getString("adhan_uri", null)) }
    var adhanEnabled by remember { mutableStateOf(prefs.getBoolean("adhan_enabled", false)) }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            adhanUri = uri.toString()
            prefs.edit().putString("adhan_uri", adhanUri).apply()
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        enabled = granted
        prefs.edit().putBoolean("enabled", granted).apply()
        if (granted) PrayerNotificationScheduler.scheduleNext(context) else PrayerNotificationScheduler.cancel(context)
    }
    fun setEnabled(value: Boolean) {
        if (!value) {
            enabled = false
            prefs.edit().putBoolean("enabled", false).apply()
            PrayerNotificationScheduler.cancel(context)
        } else if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enabled = true
            prefs.edit().putBoolean("enabled", true).apply()
            PrayerNotificationScheduler.scheduleNext(context)
        }
    }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DmScreenHeader(
            title = tx("Prayer Notifications", "নামাজের নোটিফিকেশন"),
            subtitle = tx("Daily alerts use the calculation method and location saved in Prayer Times.", "Prayer Times-এ সংরক্ষিত গণনা-পদ্ধতি ও অবস্থান অনুযায়ী প্রতিদিনের নোটিফিকেশন নির্ধারণ হবে।")
        )
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tx("Prayer alerts", "নামাজের নোটিফিকেশন"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                    Text(tx("Fajr, Dhuhr, Asr, Maghrib and Isha.", "ফজর, যোহর, আসর, মাগরিব ও ইশার সময়ে জানাবে।"), fontSize = 12.sp, color = DmColors.textMuted)
                }
                Switch(checked = enabled, onCheckedChange = { setEnabled(it) })
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tx("Play Adhan audio", "আযানের অডিও চালান"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                        Text(if (adhanUri.isNullOrBlank()) tx("Choose an audio file from your device.", "আপনার ডিভাইস থেকে একটি অডিও ফাইল নির্বাচন করুন।") else tx("Adhan audio file selected.", "আযানের অডিও ফাইল নির্বাচন করা হয়েছে।"), fontSize = 12.sp, color = DmColors.textMuted)
                    }
                    Switch(checked = adhanEnabled, enabled = !adhanUri.isNullOrBlank(), onCheckedChange = {
                        adhanEnabled = it
                        prefs.edit().putBoolean("adhan_enabled", it).apply()
                    })
                }
                OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tx("Choose Adhan audio", "আযানের অডিও নির্বাচন করুন"))
                }
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tx("Device alarm tone", "ফোনের অ্যালার্ম টোন"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                    Text(tx("Use your phone's default alarm sound.", "ফোনের ডিফল্ট অ্যালার্মের শব্দ ব্যবহার হবে।"), fontSize = 12.sp, color = DmColors.textMuted)
                }
                Switch(checked = sound, onCheckedChange = {
                    sound = it
                    prefs.edit().putBoolean("sound", it).apply()
                    if (enabled) PrayerNotificationScheduler.scheduleNext(context)
                })
            }
        }
        Text(tx("Select your own Adhan audio file to play at prayer time. If no file is selected, the phone alarm tone is used. Android battery restrictions may affect delivery. Open the app after changing location or calculation settings to refresh the next alert.",
            "নামাজের সময়ে চালানোর জন্য নিজের আযানের অডিও ফাইল নির্বাচন করুন। ফাইল নির্বাচন না করলে ফোনের অ্যালার্ম টোন ব্যবহার হবে। Android-এর ব্যাটারি সীমাবদ্ধতায় নোটিফিকেশন প্রভাবিত হতে পারে। অবস্থান বা হিসাবের সেটিংস বদলালে পরবর্তী নোটিফিকেশন আপডেট করতে অ্যাপ খুলুন।"),
            fontSize = 12.sp, color = DmColors.textMuted, lineHeight = 18.sp)
    }
}

private const val BACKUP_ITERATIONS = 180000

private fun deriveBackupKey(password: String, salt: ByteArray, iterations: Int = BACKUP_ITERATIONS): ByteArray {
    val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
    return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded }
    finally { spec.clearPassword() }
}

private fun encryptBackup(plain: ByteArray, password: String): JSONObject {
    val random = SecureRandom()
    val salt = ByteArray(16).also(random::nextBytes)
    val nonce = ByteArray(12).also(random::nextBytes)
    val key = deriveBackupKey(password, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
    val encrypted = cipher.doFinal(plain)
    return JSONObject()
        .put("app", "Digital Muslim")
        .put("backup_version", 2)
        .put("encrypted", true)
        .put("kdf", "PBKDF2WithHmacSHA1")
        .put("iterations", BACKUP_ITERATIONS)
        .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
        .put("nonce", Base64.encodeToString(nonce, Base64.NO_WRAP))
        .put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
}

private fun decryptBackup(envelope: JSONObject, password: String): JSONObject {
    require(envelope.optString("app") == "Digital Muslim") { "Not a Digital Muslim backup" }
    require(envelope.optInt("backup_version") == 2 && envelope.optBoolean("encrypted")) { "Unsupported or unencrypted backup file" }
    require(envelope.optString("kdf") == "PBKDF2WithHmacSHA1") { "Unsupported backup encryption" }
    val iterations = envelope.optInt("iterations")
    require(iterations in 100000..500000) { "Invalid backup encryption parameters" }
    val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
    val nonce = Base64.decode(envelope.getString("nonce"), Base64.NO_WRAP)
    val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
    require(salt.size == 16 && nonce.size == 12 && ciphertext.size >= 16) { "Damaged backup file" }
    val key = deriveBackupKey(password, salt, iterations)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
    return JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
}

@Composable
fun BackupScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isBangla = LocalDmLanguage.current == "bn"
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<JSONObject?>(null) }
    val dataStores = listOf("appearance", "prayer_tracker", "tasbih", "prayer_location", "prayer_notifications")

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            require(password.length >= 10) { "Use a password with at least 10 characters" }
            val root = JSONObject()
            dataStores.forEach { name ->
                val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val obj = JSONObject()
                prefs.all.forEach { (key, value) ->
                    if (name != "prayer_notifications" || key !in setOf("adhan_uri", "adhan_enabled")) obj.put(key, value)
                }
                root.put(name, obj)
            }
            root.put("app", "Digital Muslim")
            root.put("data_version", 1)
            root.put("created_at", System.currentTimeMillis())
            val envelope = encryptBackup(root.toString().toByteArray(Charsets.UTF_8), password)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(envelope.toString(2)) }
                ?: error("Cannot write selected file")
            message = if (isBangla) "এনক্রিপ্টেড ব্যাকআপ তৈরি হয়েছে। পাসওয়ার্ড নিরাপদে রাখুন; এটি পুনরুদ্ধার করা যাবে না।" else "Encrypted backup exported. Keep the password safe; it cannot be recovered."
        } catch (e: Exception) {
            message = if (isBangla) "ব্যাকআপ তৈরি ব্যর্থ: ${e.localizedMessage ?: "অজানা সমস্যা"}" else "Backup failed: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            require(password.isNotBlank()) { "Enter the backup password first" }
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Cannot read selected file")
            val root = decryptBackup(JSONObject(raw), password)
            require(root.optString("app") == "Digital Muslim") { "Backup content is invalid" }
            require(root.optInt("data_version") == 1) { "Unsupported backup data version" }
            require(dataStores.any { root.has(it) }) { "No supported app data found" }
            pendingRestore = root
            message = if (isBangla) "পাসওয়ার্ড সঠিক এবং ব্যাকআপ অক্ষত। পুনরুদ্ধারের আগে নিশ্চিত করুন।" else "Password accepted and backup integrity verified. Confirm before restoring."
        } catch (e: Exception) {
            message = if (e is javax.crypto.AEADBadTagException) {
                if (isBangla) "ভুল পাসওয়ার্ড অথবা ক্ষতিগ্রস্ত ব্যাকআপ ফাইল।" else "Wrong password or damaged backup file."
            } else {
                if (isBangla) "ব্যাকআপ যাচাই ব্যর্থ: ${e.localizedMessage ?: "অজানা সমস্যা"}" else "Restore validation failed: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DmScreenHeader(
            title = tx("Encrypted Backup & Restore", "এনক্রিপ্টেড ব্যাকআপ ও পুনরুদ্ধার"),
            subtitle = if (message.isBlank()) tx("Set a strong password. The backup is encrypted before export.", "শক্তিশালী পাসওয়ার্ড দিন। Export করার আগে ব্যাকআপ এনক্রিপ্ট করা হবে।") else message
        )
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text(tx("Backup password", "ব্যাকআপ পাসওয়ার্ড")) },
                    supportingText = { Text(tx("Minimum 10 characters. The app does not save your password.", "কমপক্ষে ১০ অক্ষর। অ্যাপ আপনার পাসওয়ার্ড সংরক্ষণ করে না।")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { create.launch("digital-muslim-encrypted-backup.json") }, enabled = password.length >= 10, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileDownload, null); Spacer(Modifier.width(8.dp)); Text(tx("Create encrypted backup", "এনক্রিপ্টেড ব্যাকআপ তৈরি করুন"))
                }
                OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/json")) }, enabled = password.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Restore, null); Spacer(Modifier.width(8.dp)); Text(tx("Restore encrypted backup", "এনক্রিপ্টেড ব্যাকআপ ফিরিয়ে আনুন"))
                }
            }
        }
        Text(
            tx(
                "Uses PBKDF2 key derivation and AES-256-GCM authenticated encryption. If you forget the password, the backup cannot be opened. Restore replaces appearance, prayer tracker, Tasbih and saved location settings and prayer notification preferences. Only supported personal settings are included.",
                "PBKDF2 key derivation এবং AES-256-GCM এনক্রিপশন ব্যবহার করা হয়। পাসওয়ার্ড ভুলে গেলে ব্যাকআপ খোলা যাবে না। Restore করলে থিম, নামাজের হিসাব, তাসবিহ ও সংরক্ষিত অবস্থানের সেটিংস প্রতিস্থাপিত হবে। রমজান ট্র্যাকার এবং কুরআন/হাদীস/দোয়ার মডিউল অন্তর্ভুক্ত নয়।"
            ), color = DmColors.textMuted, fontSize = 12.sp, lineHeight = 18.sp
        )
    }

    if (pendingRestore != null) {
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(tx("Restore this backup?", "এই ব্যাকআপ ফিরিয়ে আনবেন?")) },
            text = { Text(tx("Current supported local data will be replaced. Export a fresh backup of the current device first if you may need to roll back.", "বর্তমান সমর্থিত স্থানীয় তথ্য প্রতিস্থাপিত হবে। প্রয়োজনে আগের অবস্থায় ফিরতে চাইলে আগে বর্তমান ডিভাইসের ব্যাকআপ তৈরি করুন।")) },
            confirmButton = {
                TextButton(onClick = {
                    val root = pendingRestore
                    if (root != null) {
                        dataStores.forEach { name ->
                            val obj = root.optJSONObject(name) ?: return@forEach
                            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                            obj.keys().forEach { key ->
                                when (val value = obj.get(key)) {
                                    is Boolean -> editor.putBoolean(key, value)
                                    is Int -> editor.putInt(key, value)
                                    is Long -> editor.putLong(key, value)
                                    is Double -> editor.putFloat(key, value.toFloat())
                                    is String -> editor.putString(key, value)
                                }
                            }
                            editor.commit()
                        }
                        PrayerNotificationScheduler.scheduleNext(context)
                        message = if (isBangla) "এনক্রিপ্টেড ব্যাকআপ পুনরুদ্ধার হয়েছে। তথ্য আপডেট দেখতে স্ক্রিনগুলো আবার খুলুন। এই ডিভাইসে আযানের অডিও পুনরায় নির্বাচন করতে হবে।" else "Encrypted backup restored. Reopen screens to refresh their values. Adhan audio must be selected again on this device."
                    }
                    pendingRestore = null
                }) { Text(tx("Restore data", "তথ্য ফিরিয়ে আনুন")) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(tx("Cancel", "বাতিল")) } }
        )
    }
}


