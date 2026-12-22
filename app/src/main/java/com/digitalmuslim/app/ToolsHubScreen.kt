package com.digitalmuslim.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.Locale
import kotlin.math.*

internal data class CompassSensorState(
    val azimuthDeg: Float = Float.NaN,
    val sensorAvailable: Boolean = false,
    val sensorSource: String = "none",
    val accuracy: Int = SensorManager.SENSOR_STATUS_NO_CONTACT
)

@Composable
internal fun rememberQiblaSensorState(context: Context): CompassSensorState {
    val lifecycleOwner = LocalLifecycleOwner.current
    var state by remember { mutableStateOf(CompassSensorState()) }

    DisposableEffect(context, lifecycleOwner) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationVector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val useRotation = rotationVector != null
        val useAccelMag = !useRotation && accelerometer != null && magnetometer != null
        val available = useRotation || useAccelMag

        if (!available) {
            state = CompassSensorState(sensorAvailable = false, sensorSource = "none")
            return@DisposableEffect onDispose { }
        }

        val sourceName = if (useRotation) "Rotation Vector" else "Accelerometer + Magnetometer"
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasGeomagnetic = false
        var smoothedAzimuth = Float.NaN
        var lastEmitNs = 0L
        var lastAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM

        fun smoothAngle(prev: Float, next: Float, alpha: Float = 0.18f): Float {
            if (prev.isNaN()) return next
            var diff = (next - prev + 540f) % 360f - 180f
            return (prev + alpha * diff + 360f) % 360f
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Throttle UI updates (~15-20 fps) for smooth performance on mid-range devices
                val nowNs = event.timestamp
                if (nowNs - lastEmitNs < 50_000_000L && !smoothedAzimuth.isNaN()) return

                val rawAzimuth: Float? = when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        val matrix = FloatArray(9)
                        val orientation = FloatArray(3)
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        SensorManager.getOrientation(matrix, orientation)
                        ((Math.toDegrees(orientation[0].toDouble()).toFloat()) + 360f) % 360f
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        for (i in 0..2) gravity[i] = 0.8f * gravity[i] + 0.2f * event.values[i]
                        hasGravity = true
                        if (hasGeomagnetic) {
                            val r = FloatArray(9)
                            val inc = FloatArray(9)
                            if (SensorManager.getRotationMatrix(r, inc, gravity, geomagnetic)) {
                                val orientation = FloatArray(3)
                                SensorManager.getOrientation(r, orientation)
                                ((Math.toDegrees(orientation[0].toDouble()).toFloat()) + 360f) % 360f
                            } else null
                        } else null
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        for (i in 0..2) geomagnetic[i] = 0.8f * geomagnetic[i] + 0.2f * event.values[i]
                        hasGeomagnetic = true
                        if (hasGravity) {
                            val r = FloatArray(9)
                            val inc = FloatArray(9)
                            if (SensorManager.getRotationMatrix(r, inc, gravity, geomagnetic)) {
                                val orientation = FloatArray(3)
                                SensorManager.getOrientation(r, orientation)
                                ((Math.toDegrees(orientation[0].toDouble()).toFloat()) + 360f) % 360f
                            } else null
                        } else null
                    }
                    else -> null
                }

                if (rawAzimuth != null && rawAzimuth.isFinite()) {
                    smoothedAzimuth = smoothAngle(smoothedAzimuth, rawAzimuth)
                    lastEmitNs = nowNs
                    state = CompassSensorState(
                        azimuthDeg = smoothedAzimuth,
                        sensorAvailable = true,
                        sensorSource = sourceName,
                        accuracy = lastAccuracy
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                lastAccuracy = accuracy
                state = state.copy(accuracy = accuracy, sensorAvailable = true, sensorSource = sourceName)
            }
        }

        fun register() {
            if (useRotation) {
                manager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_UI)
            } else {
                manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
                manager.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_UI)
            }
        }

        fun unregister() {
            manager.unregisterListener(listener)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return state
}

internal fun cardinalDirection(deg: Float, bangla: Boolean = false): String {
    val normalized = ((deg % 360f) + 360f) % 360f
    val index = ((normalized + 22.5f) / 45f).toInt() % 8
    return if (bangla) {
        listOf("উত্তর", "উত্তর-পূর্ব", "পূর্ব", "দক্ষিণ-পূর্ব", "দক্ষিণ", "দক্ষিণ-পশ্চিম", "পশ্চিম", "উত্তর-পশ্চিম")[index]
    } else {
        listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[index]
    }
}

internal fun calculateQiblaBearing(lat: Double, lon: Double): Float {
    val kaabaLat = Math.toRadians(21.4225)
    val kaabaLon = Math.toRadians(39.8262)
    val phi = Math.toRadians(lat)
    val delta = kaabaLon - Math.toRadians(lon)
    return ((Math.toDegrees(atan2(sin(delta), cos(phi) * tan(kaabaLat) - sin(phi) * cos(delta))) + 360.0) % 360.0).toFloat()
}

@Composable
internal fun ToolsHubScreen(
    modifier: Modifier = Modifier,
    onModule: (String) -> Unit
) {
    val context = LocalContext.current
    val bn = LocalDmLanguage.current == "bn"
    val location = DmLocationManager.current
    var placeName by remember { mutableStateOf("") }

    LaunchedEffect(location.latitude, location.longitude) {
        placeName = LocationNameCache.resolve(context, location.latitude, location.longitude)
    }

    val hasLocationPermission = remember(context) {
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val gpsEnabled = remember(context) {
        runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DmSpacing.ScreenHorizontal,
            end = DmSpacing.ScreenHorizontal,
            top = DmSpacing.ScreenVertical,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "tools_header") {
            DmScreenHeader(
                title = tx("Tools", "টুলস"),
                subtitle = tx("Qibla direction, Islamic utilities, and settings", "কিবলার দিকনির্দেশ, ইসলামি টুলস ও সেটিংস")
            )
        }

        // ── A. Live Circular Qibla Compass Hero ──────────────────────────────
        item(key = "qibla_hero") {
            QiblaCompassHeroCard(
                latitude = location.latitude,
                longitude = location.longitude,
                placeName = placeName,
                hasLocationPermission = hasLocationPermission,
                gpsEnabled = gpsEnabled,
                bn = bn,
                onOpenFullQibla = { onModule("Qibla") },
                onUpdateLocation = { onModule("Prayer Times") }
            )
        }

        // ── B. Categorized Tools ─────────────────────────────────────────────
        item(key = "cat_calendar") {
            DmSectionHeader(title = tx("Islamic Calendar", "ইসলামি ক্যালেন্ডার"))
        }
        item(key = "tool_hijri") {
            ToolRowCard(
                icon = Icons.Outlined.CalendarMonth,
                title = tx("Hijri Calendar", "হিজরি ক্যালেন্ডার"),
                subtitle = HijriDateHelper.formatToday(HijriDateHelper.getOffsetDays(context), bn),
                onClick = { onModule("Hijri Calendar") }
            )
        }

        item(key = "cat_worship") {
            DmSectionHeader(title = tx("Worship", "ইবাদত"))
        }
        item(key = "tool_tracker_shortcut") {
            ToolRowCard(
                icon = Icons.Outlined.FactCheck,
                title = tx("Prayer Tracker", "নামাজের হিসাব"),
                subtitle = tx("Shortcut to your daily salah log", "দৈনিক নামাজের হিসাবে সরাসরি যান"),
                onClick = { onModule("Prayer Tracker") }
            )
        }

        item(key = "cat_finance") {
            DmSectionHeader(title = tx("Islamic Finance", "ইসলামি অর্থনীতি"))
        }
        item(key = "tool_zakat") {
            ToolRowCard(
                icon = Icons.Outlined.Calculate,
                title = tx("Zakat Calculator", "যাকাত হিসাব"),
                subtitle = tx("Calculate 2.5% Zakat with manual Nisab", "নিসাব অনুযায়ী ২.৫% যাকাতের হিসাব"),
                onClick = { onModule("Zakat") }
            )
        }

        item(key = "cat_utilities") {
            DmSectionHeader(title = tx("Other Utilities", "অন্যান্য সুবিধা"))
        }
        item(key = "tool_weather") {
            ToolRowCard(
                icon = Icons.Outlined.Cloud,
                title = tx("Weather", "আবহাওয়া"),
                subtitle = tx("Live local forecast via Open-Meteo", "স্থানীয় আবহাওয়া ও ৭ দিনের পূর্বাভাস"),
                onClick = { onModule("Weather") }
            )
        }

        // ── C. Bottom Settings Section ───────────────────────────────────────
        item(key = "cat_settings") {
            DmSectionHeader(
                title = tx("Settings & Data", "সেটিংস ও ব্যাকআপ"),
                subtitle = tx("Alerts and encrypted backup", "নোটিফিকেশন ও এনক্রিপ্টেড ব্যাকআপ")
            )
        }
        item(key = "tool_settings_group") {
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ToolInnerRow(
                        icon = Icons.Outlined.NotificationsActive,
                        title = tx("Prayer Alerts", "নামাজের নোটিফিকেশন"),
                        subtitle = tx("Daily reminders & Adhan audio", "দৈনিক রিমাইন্ডার ও আযান অডিও"),
                        onClick = { onModule("Prayer Alerts") }
                    )
                    HorizontalDivider(color = DmColors.borderColor, modifier = Modifier.padding(horizontal = 16.dp))
                    ToolInnerRow(
                        icon = Icons.Outlined.Backup,
                        title = tx("Backup & Restore", "ব্যাকআপ ও পুনরুদ্ধার"),
                        subtitle = tx("PBKDF2 + AES-256-GCM encrypted backup", "এনক্রিপ্টেড ব্যাকআপ সংরক্ষণ ও ফিরিয়ে আনা"),
                        onClick = { onModule("Backup") }
                    )
                }
            }
        }
    }
}

@Composable
internal fun QiblaCompassHeroCard(
    latitude: Double,
    longitude: Double,
    placeName: String,
    hasLocationPermission: Boolean,
    gpsEnabled: Boolean,
    bn: Boolean,
    compact: Boolean = false,
    onOpenFullQibla: (() -> Unit)? = null,
    onUpdateLocation: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val sensorState = rememberQiblaSensorState(context)
    val bearing = remember(latitude, longitude) { calculateQiblaBearing(latitude, longitude) }
    val cardinal = remember(bearing, bn) { cardinalDirection(bearing, bn) }

    val hasHeading = sensorState.sensorAvailable && !sensorState.azimuthDeg.isNaN()
    val relativeAngle = if (hasHeading) ((bearing - sensorState.azimuthDeg + 360f) % 360f) else bearing
    val signedOffset = if (relativeAngle > 180f) relativeAngle - 360f else relativeAngle
    val isAligned = hasHeading && abs(signedOffset) <= 8f
    val needsCalibration = sensorState.sensorAvailable &&
        (sensorState.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            sensorState.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW)

    val dialRotation by animateFloatAsState(
        targetValue = if (hasHeading) -sensorState.azimuthDeg else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "compass_dial_rotation"
    )
    val needleRotation by animateFloatAsState(
        targetValue = if (hasHeading) relativeAngle else bearing,
        animationSpec = tween(durationMillis = 120),
        label = "qibla_needle_rotation"
    )

    val ringColor = if (isAligned) DmColors.statusSuccess else DmColors.primary
    val accentColor = DmColors.accent
    val tickColor = DmColors.onSurface.copy(alpha = 0.25f)
    val surfaceBg = DmColors.surfaceSubtle
    val dialSize = if (compact) 230.dp else 210.dp

    DmCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (isAligned) DmColors.statusSuccess.copy(alpha = 0.45f) else DmColors.borderStrong
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DmSpacing.CardPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Outlined.Explore,
                        contentDescription = null,
                        tint = DmColors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tx("Qibla Compass", "কিবলা কম্পাস"),
                        color = DmColors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                DmStatusPill(
                    text = when {
                        !sensorState.sensorAvailable -> tx("No sensor", "সেন্সর নেই")
                        isAligned -> tx("Aligned", "সঠিক দিক")
                        needsCalibration -> tx("Calibrate", "ক্যালিব্রেট")
                        hasHeading -> tx("Live", "লাইভ")
                        else -> tx("Waiting", "অপেক্ষায়")
                    },
                    containerColor = when {
                        isAligned -> DmColors.statusSuccess.copy(alpha = 0.16f)
                        needsCalibration -> DmColors.statusWarning.copy(alpha = 0.16f)
                        else -> DmColors.primarySoft
                    },
                    contentColor = when {
                        isAligned -> DmColors.statusSuccess
                        needsCalibration -> DmColors.statusWarning
                        else -> DmColors.primary
                    },
                    dotColor = when {
                        isAligned -> DmColors.statusSuccess
                        needsCalibration -> DmColors.statusWarning
                        hasHeading -> DmColors.primary
                        else -> null
                    }
                )
            }

            // Large Circular Compass Canvas
            Box(
                modifier = Modifier.size(dialSize),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension / 2f - 6.dp.toPx()

                    // Soft dial fill
                    drawCircle(color = surfaceBg, radius = outerRadius, center = center)
                    // Outer ring
                    drawCircle(
                        color = ringColor.copy(alpha = if (isAligned) 0.85f else 0.35f),
                        radius = outerRadius,
                        center = center,
                        style = Stroke(width = if (isAligned) 3.dp.toPx() else 2.dp.toPx())
                    )
                    // Inner guide ring
                    drawCircle(
                        color = tickColor.copy(alpha = 0.25f),
                        radius = outerRadius * 0.72f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Rotating compass rose ticks (rotates with real device heading)
                    rotate(degrees = dialRotation, pivot = center) {
                        for (deg in 0 until 360 step 10) {
                            val isCardinal = deg % 90 == 0
                            val isMajor = deg % 30 == 0
                            val tickLen = when {
                                isCardinal -> 12.dp.toPx()
                                isMajor -> 7.dp.toPx()
                                else -> 4.dp.toPx()
                            }
                            val rad = Math.toRadians(deg - 90.0)
                            val sx = center.x + (cos(rad) * (outerRadius - tickLen)).toFloat()
                            val sy = center.y + (sin(rad) * (outerRadius - tickLen)).toFloat()
                            val ex = center.x + (cos(rad) * (outerRadius - 2.dp.toPx())).toFloat()
                            val ey = center.y + (sin(rad) * (outerRadius - 2.dp.toPx())).toFloat()
                            drawLine(
                                color = if (deg == 0) accentColor else if (isCardinal) ringColor else tickColor,
                                start = Offset(sx, sy),
                                end = Offset(ex, ey),
                                strokeWidth = if (isCardinal) 2.5.dp.toPx() else 1.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Qibla directional needle
                    rotate(degrees = needleRotation, pivot = center) {
                        val tipY = center.y - outerRadius * 0.78f
                        val tailY = center.y + outerRadius * 0.26f
                        val needlePath = Path().apply {
                            moveTo(center.x, tipY)
                            lineTo(center.x - 10.dp.toPx(), center.y)
                            lineTo(center.x + 10.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(needlePath, color = if (isAligned) ringColor else ringColor.copy(alpha = 0.92f))

                        val tailPath = Path().apply {
                            moveTo(center.x, tailY)
                            lineTo(center.x - 7.dp.toPx(), center.y)
                            lineTo(center.x + 7.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(tailPath, color = tickColor.copy(alpha = 0.45f))

                        // Kaaba marker diamond at needle tip
                        val kY = center.y - outerRadius * 0.87f
                        val kSize = 7.dp.toPx()
                        val kaabaMarker = Path().apply {
                            moveTo(center.x, kY - kSize)
                            lineTo(center.x + kSize, kY)
                            lineTo(center.x, kY + kSize)
                            lineTo(center.x - kSize, kY)
                            close()
                        }
                        drawPath(kaabaMarker, color = accentColor)
                    }

                    // Center pivot
                    drawCircle(color = accentColor, radius = 6.dp.toPx(), center = center)
                    drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = center)
                }

                // Fixed bearing readout chip near bottom
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(DmColors.surface.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${bearing.roundToInt()}° $cardinal",
                        color = DmColors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Direction guidance text
            Text(
                text = when {
                    !sensorState.sensorAvailable -> tx(
                        "Qibla bearing is ${bearing.roundToInt()}° ($cardinal) from North",
                        "উত্তর দিক থেকে কিবলার কোণ ${bearing.roundToInt()}° ($cardinal)"
                    )
                    isAligned -> tx("You are facing Qibla", "আপনি কিবলার দিকে মুখ করে আছেন")
                    hasHeading -> {
                        val turnDeg = abs(signedOffset).roundToInt()
                        if (signedOffset > 0) tx("Turn right $turnDeg° toward Qibla", "কিবলার দিকে ডানে $turnDeg° ঘোরান")
                        else tx("Turn left $turnDeg° toward Qibla", "কিবলার দিকে বামে $turnDeg° ঘোরান")
                    }
                    else -> tx("Hold device flat to read compass…", "কম্পাস পড়তে ফোন সমতল করে ধরুন…")
                },
                color = if (isAligned) DmColors.statusSuccess else DmColors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            // Location + GPS status row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = DmColors.textMuted,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = placeName.ifBlank { String.format(Locale.US, "%.2f°, %.2f°", latitude, longitude) } +
                        " • " + when {
                        !hasLocationPermission -> tx("Saved coords", "সংরক্ষিত অবস্থান")
                        gpsEnabled -> tx("GPS ready", "GPS চালু")
                        else -> tx("GPS off", "GPS বন্ধ")
                    },
                    color = DmColors.textMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Calibration / Fallback Notice
            if (needsCalibration) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DmColors.statusWarning.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DmColors.statusWarning.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tx(
                            "Low sensor accuracy. Move your phone in a figure-8 pattern away from magnets or metal objects to calibrate.",
                            "সেন্সরের নির্ভুলতা কম। চুম্বক বা ধাতব বস্তু থেকে দূরে রেখে ফোনটি '8' আকারে ঘুরিয়ে ক্যালিব্রেট করুন।"
                        ),
                        color = DmColors.statusWarning,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (!sensorState.sensorAvailable) {
                Text(
                    text = tx(
                        "This device lacks compass sensors (rotation vector / magnetometer). Showing calculated bearing from true north only.",
                        "এই ডিভাইসে কম্পাস সেন্সর নেই। শুধুমাত্র উত্তর দিক থেকে গাণিতিক কিবলা কোণ দেখানো হচ্ছে।"
                    ),
                    color = DmColors.textMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center
                )
            }

            // Optional action buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (onUpdateLocation != null) {
                    OutlinedButton(
                        onClick = onUpdateLocation,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(tx("Location", "অবস্থান"), fontSize = 12.sp)
                    }
                }
                if (onOpenFullQibla != null) {
                    Button(
                        onClick = onOpenFullQibla,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text(tx("Full Compass", "বড় কম্পাস"), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    DmCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        ToolInnerRow(icon = icon, title = title, subtitle = subtitle, onClick = null)
    }
}

@Composable
private fun ToolInnerRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?
) {
    val mod = if (onClick != null) Modifier.fillMaxWidth().clickable(onClick = onClick) else Modifier.fillMaxWidth()
    Row(
        modifier = mod.padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DmIconBadge(icon = icon, size = 40.dp, iconSize = 20.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = DmColors.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = DmColors.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = DmColors.textMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}
