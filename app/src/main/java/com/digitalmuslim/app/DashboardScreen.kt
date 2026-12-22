package com.digitalmuslim.app

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val HadithArabicFont = FontFamily(Font(R.font.amiri_regular))

@Composable
internal fun DashboardScreen(
    modules: List<AppModule>,
    modifier: Modifier = Modifier,
    onModule: (String) -> Unit,
    isNightMode: Boolean,
    onToggleDayNight: () -> Unit
) {
    val context = LocalContext.current
    val bn = LocalDmLanguage.current == "bn"
    val location = DmLocationManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var placeName by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var hadithState by remember { mutableStateOf<DailyHadithResult>(DailyHadithResult.Loading) }
    var hadithRetrySignal by remember { mutableIntStateOf(0) }
    var hadithExpanded by remember { mutableStateOf(false) }

    // Read cached weather temperature shared with existing widget (no duplicate weather engine)
    val weatherPrefs = remember { context.getSharedPreferences("widget_weather", Context.MODE_PRIVATE) }
    var cachedTemp by remember { mutableStateOf(weatherPrefs.getString("temperature", null)) }
    var cachedWeatherCode by remember { mutableIntStateOf(weatherPrefs.getInt("weather_code", -1)) }

    // Tick every 30s only while visible/resumed
    DisposableEffect(lifecycleOwner) {
        var active = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, event ->
            active = event == Lifecycle.Event.ON_RESUME
            if (active) nowMs = System.currentTimeMillis()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Resolve human-readable location name using shared LocationNameCache
    LaunchedEffect(location.latitude, location.longitude) {
        placeName = LocationNameCache.resolve(context, location.latitude, location.longitude)
    }

    // Softly refresh shared cached weather reading if older than 30 min
    LaunchedEffect(location.latitude, location.longitude) {
        val lastUpdated = weatherPrefs.getLong("updated_at", 0L)
        val lastKey = weatherPrefs.getString("loc_key", "").orEmpty()
        val curKey = String.format(Locale.US, "%.2f,%.2f", location.latitude, location.longitude)
        if (System.currentTimeMillis() - lastUpdated > 30 * 60_000L || lastKey != curKey) {
            val fetched = withContext(Dispatchers.IO) {
                runCatching {
                    val url = URL("https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}&current=temperature_2m,weather_code&timezone=auto")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    try {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val current = JSONObject(body).getJSONObject("current")
                        val tempStr = String.format(Locale.US, "%.0f", current.getDouble("temperature_2m"))
                        val code = current.optInt("weather_code", -1)
                        tempStr to code
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
            }
            if (fetched != null) {
                cachedTemp = fetched.first
                cachedWeatherCode = fetched.second
                weatherPrefs.edit()
                    .putString("temperature", fetched.first)
                    .putInt("weather_code", fetched.second)
                    .putString("loc_key", curKey)
                    .putLong("updated_at", System.currentTimeMillis())
                    .apply()
            }
        }
    }

    // Load Daily Hadith (verified API + offline cache)
    LaunchedEffect(hadithRetrySignal) {
        hadithState = DailyHadithResult.Loading
        hadithState = DailyHadithRepository.loadToday(context, forceRefresh = hadithRetrySignal > 0)
    }

    val hijriOffset = remember(nowMs) { HijriDateHelper.getOffsetDays(context) }
    val hijriLabel = remember(nowMs, hijriOffset, bn) { HijriDateHelper.formatToday(hijriOffset, bn) }
    val gregorianLabel = remember(nowMs, bn) {
        SimpleDateFormat("EEEE, dd MMMM yyyy", if (bn) Locale("bn", "IN") else Locale.ENGLISH).format(Date(nowMs))
    }

    val schedule = remember(location.latitude, location.longitude, nowMs / 60_000L) {
        PrayerScheduleHelper.loadSchedule(context, nowMs)
    }
    val nextPrayer = schedule.nextEntry
    val remainingMs = (nextPrayer?.timestampMs ?: nowMs) - nowMs

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DmSpacing.ScreenHorizontal,
            end = DmSpacing.ScreenHorizontal,
            top = 12.dp,
            bottom = 26.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ── A. Top Information Area: Location + Hijri Date + Gregorian Date ──
        item(key = "top_info") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.clickable { onModule("Prayer Times") }
                    ) {
                        Icon(
                            Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = DmColors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = placeName.ifBlank {
                                String.format(Locale.US, "%.2f°, %.2f°", location.latitude, location.longitude)
                            },
                            color = DmColors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = hijriLabel,
                        color = DmColors.primary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = gregorianLabel,
                        color = DmColors.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onToggleDayNight,
                    shape = RoundedCornerShape(14.dp),
                    color = DmColors.primarySoft,
                    border = BorderStroke(1.dp, DmColors.borderColor),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isNightMode) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                            contentDescription = if (isNightMode) tx("Switch to day mode", "ডে মোড চালু করুন") else tx("Switch to night mode", "নাইট মোড চালু করুন"),
                            tint = DmColors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // ── B. Daily Hadith Card (verified API + offline cache) ──────────────
        item(key = "daily_hadith") {
            DailyHadithCard(
                state = hadithState,
                expanded = hadithExpanded,
                onToggleExpand = { hadithExpanded = !hadithExpanded },
                onRetry = { hadithRetrySignal++ },
                bn = bn
            )
        }

        // ── C. Animated Sunrise-Sunset Visualization (+ Weather chip) ────────
        item(key = "sun_path") {
            SunPathCard(
                schedule = schedule,
                nowMs = nowMs,
                bn = bn,
                weatherTemp = cachedTemp,
                weatherCode = cachedWeatherCode,
                onWeatherClick = { onModule("Weather") }
            )
        }

        // ── D. Next Prayer Spotlight Banner ──────────────────────────────────
        if (nextPrayer != null) {
            item(key = "next_prayer_hero") {
                Surface(
                    onClick = { onModule("Prayer Times") },
                    shape = RoundedCornerShape(DmSpacing.CardRadius),
                    color = DmColors.heroContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        DmGeometricOrnament(
                            modifier = Modifier
                                .matchParentSize(),
                            color = DmColors.accent.copy(alpha = 0.16f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = tx("NEXT PRAYER", "পরবর্তী নামাজ"),
                                    color = DmColors.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = if (bn) nextPrayer.labelBn else nextPrayer.labelEn,
                                    color = DmColors.onHero,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tx(
                                        "In ${PrayerScheduleHelper.formatCountdown(remainingMs)}",
                                        "${PrayerScheduleHelper.formatCountdown(remainingMs)} পর"
                                    ),
                                    color = DmColors.onHeroMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = nextPrayer.displayTime,
                                    color = DmColors.onHero,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = tx("Timetable", "সময়সূচি"),
                                        color = DmColors.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        Icons.Outlined.ArrowForward,
                                        contentDescription = null,
                                        tint = DmColors.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── E. Quick Access Grid ─────────────────────────────────────────────
        item(key = "quick_header") {
            DmSectionHeader(
                title = tx("Quick access", "দ্রুত ব্যবহার"),
                subtitle = tx("Daily essentials", "প্রতিদিনের প্রয়োজনীয় সুবিধা")
            )
        }

        item(key = "quick_grid") {
            val quickTitles = listOf("Prayer Tracker", "Tasbih", "Qibla", "Hijri Calendar")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                modules.filter { it.title in quickTitles }
                    .chunked(2)
                    .forEach { rowModules ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowModules.forEach { module ->
                                DmCard(
                                    modifier = Modifier.weight(1f),
                                    onClick = { onModule(module.title) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        DmIconBadge(icon = module.icon, size = 38.dp, iconSize = 19.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = moduleLabel(module.title, bn),
                                                color = DmColors.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = moduleSubtitle(module.title, bn),
                                                color = DmColors.textMuted,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowModules.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
            }
        }
    }
}

@Composable
private fun DailyHadithCard(
    state: DailyHadithResult,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRetry: () -> Unit,
    bn: Boolean
) {
    DmCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(220)),
        borderColor = DmColors.accent.copy(alpha = if (DmColors.isDark) 0.30f else 0.36f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DmSpacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DmIconBadge(
                    icon = Icons.Outlined.AutoStories,
                    size = 32.dp,
                    iconSize = 17.dp,
                    containerColor = DmColors.accentSoft,
                    tint = DmColors.accent,
                    radius = 10.dp
                )
                Text(
                    text = tx("DAILY HADITH", "আজকের হাদিস"),
                    color = DmColors.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.weight(1f)
                )
                if (state is DailyHadithResult.Success) {
                    DmStatusPill(
                        text = if (state.data.isFromCache) tx("Cached", "ক্যাশড") else tx("Verified", "যাচাইকৃত"),
                        containerColor = if (state.data.isFromCache) DmColors.accentSoft else DmColors.primarySoft,
                        contentColor = if (state.data.isFromCache) DmColors.statusWarning else DmColors.primary
                    )
                }
            }

            when (state) {
                is DailyHadithResult.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = DmColors.primary
                        )
                        Text(
                            text = tx("Loading today's Hadith…", "আজকের হাদিস লোড হচ্ছে…"),
                            color = DmColors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                is DailyHadithResult.Error -> {
                    Text(
                        text = if (bn) state.messageBn else state.messageEn,
                        color = DmColors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tx("Retry", "আবার চেষ্টা করুন"), fontSize = 12.sp)
                    }
                }

                is DailyHadithResult.Success -> {
                    val data = state.data
                    val translation = if (bn) {
                        data.bengaliText
                    } else {
                        data.englishText.ifBlank { data.bengaliText }
                    }
                    val maxLines = if (expanded) Int.MAX_VALUE else 4

                    if (data.arabicText.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = data.arabicText,
                                fontFamily = HadithArabicFont,
                                fontSize = 18.sp,
                                lineHeight = 30.sp,
                                color = DmColors.textPrimary,
                                textAlign = TextAlign.Right,
                                maxLines = if (expanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Text(
                        text = translation,
                        color = DmColors.textSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        maxLines = maxLines,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${data.collectionName} • #${data.hadithNumber}",
                            color = DmColors.textMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (translation.length > 160 || data.arabicText.length > 110) {
                            TextButton(
                                onClick = onToggleExpand,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (expanded) tx("Show less", "সংক্ষেপে") else tx("Read full", "পুরো পড়ুন"),
                                    fontSize = 12.sp,
                                    color = DmColors.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SunPathCard(
    schedule: PrayerDaySchedule,
    nowMs: Long,
    bn: Boolean,
    weatherTemp: String?,
    weatherCode: Int,
    onWeatherClick: () -> Unit
) {
    val sunriseMs = schedule.sunriseMs
    val sunsetMs = schedule.sunsetMs
    val sunriseLabel = schedule.entries.firstOrNull { it.key == "sunrise" }?.displayTime ?: "—"
    val sunsetLabel = schedule.entries.firstOrNull { it.key == "maghrib" }?.displayTime ?: "—"

    val sunPhase = when {
        sunriseMs == null || sunsetMs == null || sunsetMs <= sunriseMs -> "unknown"
        nowMs < sunriseMs -> "before_sunrise"
        nowMs > sunsetMs -> "after_sunset"
        else -> "daytime"
    }
    val rawProgress = if (sunPhase == "daytime" && sunriseMs != null && sunsetMs != null) {
        ((nowMs - sunriseMs).toFloat() / (sunsetMs - sunriseMs).toFloat()).coerceIn(0f, 1f)
    } else if (sunPhase == "after_sunset") {
        1f
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "sun_path_progress"
    )

    val phaseText = when (sunPhase) {
        "before_sunrise" -> tx("Before Sunrise", "সূর্যোদয়ের আগে")
        "daytime" -> tx("Daylight", "দিনকাল")
        "after_sunset" -> tx("After Sunset", "সূর্যাস্তের পর")
        else -> tx("Solar Path", "সূর্যের গতিপথ")
    }

    val arcTrackColor = DmColors.onSurface.copy(alpha = 0.14f)
    val arcActiveColor = DmColors.accent
    val sunGlowColor = if (sunPhase == "daytime") DmColors.accent else DmColors.primary.copy(alpha = 0.55f)
    val horizonColor = DmColors.borderColor

    DmCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = if (sunPhase == "daytime") Icons.Outlined.WbSunny else Icons.Outlined.NightsStay,
                        contentDescription = null,
                        tint = DmColors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = phaseText,
                        color = DmColors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Integrated Weather Chip (reuses Open-Meteo cache, opens WeatherScreen)
                Surface(
                    onClick = onWeatherClick,
                    shape = RoundedCornerShape(50),
                    color = DmColors.primarySoft,
                    border = BorderStroke(1.dp, DmColors.borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                weatherCode in 95..99 -> Icons.Outlined.Thunderstorm
                                weatherCode in 51..82 -> Icons.Outlined.Umbrella
                                weatherCode in 1..3 || weatherCode in 45..48 -> Icons.Outlined.Cloud
                                else -> Icons.Outlined.Thermostat
                            },
                            contentDescription = null,
                            tint = DmColors.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = weatherTemp?.let { "$it°C" } ?: tx("Weather", "আবহাওয়া"),
                            color = DmColors.primary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Curved Sun Path Arc
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            ) {
                val padX = 24.dp.toPx()
                val horizonY = size.height - 14.dp.toPx()
                val radiusX = (size.width - padX * 2f) / 2f
                val radiusY = (horizonY - 14.dp.toPx()).coerceAtLeast(24f)
                val centerX = size.width / 2f

                // Horizon line
                drawLine(
                    color = horizonColor,
                    start = Offset(8.dp.toPx(), horizonY),
                    end = Offset(size.width - 8.dp.toPx(), horizonY),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Dashed full arc path
                val fullPath = Path()
                val steps = 48
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val theta = PI * (1.0 - t)
                    val x = centerX + (cos(theta) * radiusX).toFloat()
                    val y = horizonY - (sin(theta) * radiusY).toFloat()
                    if (i == 0) fullPath.moveTo(x, y) else fullPath.lineTo(x, y)
                }
                drawPath(
                    path = fullPath,
                    color = arcTrackColor,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    )
                )

                // Elapsed solid arc
                if (animatedProgress > 0f) {
                    val activePath = Path()
                    val activeSteps = (steps * animatedProgress).toInt().coerceAtLeast(2)
                    for (i in 0..activeSteps) {
                        val t = (i.toFloat() / activeSteps) * animatedProgress
                        val theta = PI * (1.0 - t)
                        val x = centerX + (cos(theta) * radiusX).toFloat()
                        val y = horizonY - (sin(theta) * radiusY).toFloat()
                        if (i == 0) activePath.moveTo(x, y) else activePath.lineTo(x, y)
                    }
                    drawPath(
                        path = activePath,
                        color = arcActiveColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Horizon anchor dots
                drawCircle(color = arcActiveColor.copy(alpha = 0.65f), radius = 3.5.dp.toPx(), center = Offset(centerX - radiusX, horizonY))
                drawCircle(color = arcActiveColor.copy(alpha = 0.65f), radius = 3.5.dp.toPx(), center = Offset(centerX + radiusX, horizonY))

                // Sun/Moon marker at real-time position
                if (sunPhase != "unknown") {
                    val theta = PI * (1.0 - animatedProgress)
                    val sx = centerX + (cos(theta) * radiusX).toFloat()
                    val sy = horizonY - (sin(theta) * radiusY).toFloat()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(sunGlowColor.copy(alpha = 0.36f), Color.Transparent),
                            center = Offset(sx, sy),
                            radius = 18.dp.toPx()
                        ),
                        radius = 18.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                    drawCircle(color = sunGlowColor, radius = 6.5.dp.toPx(), center = Offset(sx, sy))
                    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 2.8.dp.toPx(), center = Offset(sx, sy))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(tx("Sunrise", "সূর্যোদয়"), fontSize = 11.sp, color = DmColors.textMuted)
                    Text(sunriseLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                }
                if (sunPhase == "daytime") {
                    Text(
                        text = "${(animatedProgress * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = DmColors.accent
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(tx("Sunset", "সূর্যাস্ত"), fontSize = 11.sp, color = DmColors.textMuted)
                    Text(sunsetLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                }
            }
        }
    }
}
