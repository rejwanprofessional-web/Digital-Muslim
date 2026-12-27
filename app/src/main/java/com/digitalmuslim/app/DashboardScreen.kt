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
import androidx.lifecycle.repeatOnLifecycle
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
    val lang = LocalDmLanguage.current
    val bn = lang == "bn"
    val locationSnapshot = DmLocationManager.snapshot
    val location = locationSnapshot.location
    val lifecycleOwner = LocalLifecycleOwner.current

    var placeName by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var hadithState by remember { mutableStateOf<DailyHadithResult>(DailyHadithResult.Loading) }
    var hadithRetrySignal by remember { mutableIntStateOf(0) }
    var hadithExpanded by remember { mutableStateOf(false) }

    val weatherPrefs = remember { context.getSharedPreferences("widget_weather", Context.MODE_PRIVATE) }
    var cachedTemp by remember { mutableStateOf<String?>(null) }
    var cachedWeatherCode by remember { mutableIntStateOf(-1) }

    // Lifecycle-aware ticker: runs only while screen is RESUMED (no background churn)
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }

    // Resolve location name using shared LocationNameCache (never show stale name when unset/changed)
    LaunchedEffect(location?.latitude, location?.longitude, locationSnapshot.label, lang) {
        if (location == null) {
            placeName = ""
        } else {
            val resolved = LocationNameCache.resolve(context, location.latitude, location.longitude, lang)
            placeName = resolved.ifBlank { locationSnapshot.label }
        }
    }

    // Softly refresh shared cached weather reading strictly for the active location
    LaunchedEffect(location?.latitude, location?.longitude) {
        if (location == null) {
            cachedTemp = null
            cachedWeatherCode = -1
            return@LaunchedEffect
        }
        val curKey = String.format(Locale.US, "%.2f,%.2f", location.latitude, location.longitude)
        val lastKey = weatherPrefs.getString("loc_key", "").orEmpty()
        val lastUpdated = weatherPrefs.getLong("updated_at", 0L)
        if (lastKey == curKey) {
            cachedTemp = weatherPrefs.getString("temperature", null)
            cachedWeatherCode = weatherPrefs.getInt("weather_code", -1)
        } else {
            cachedTemp = null
            cachedWeatherCode = -1
        }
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

    // Track current date key so Daily Hadith automatically updates across midnight
    val todayDateKey = remember(nowMs / 60_000L) { DailyHadithRepository.todayDateKey(nowMs) }
    LaunchedEffect(todayDateKey, hadithRetrySignal) {
        hadithState = DailyHadithResult.Loading
        hadithState = DailyHadithRepository.loadToday(context, forceRefresh = hadithRetrySignal > 0)
    }

    val hijriOffset = remember(nowMs / 60_000L) { HijriDateHelper.getOffsetDays(context) }
    val hijriLabel = remember(todayDateKey, hijriOffset, lang) { HijriDateHelper.formatToday(hijriOffset, lang) }
    val gregLocale = remember(lang) {
        when (lang) {
            "bn" -> Locale("bn", "IN")
            "ur" -> Locale("ur", "PK")
            else -> Locale.ENGLISH
        }
    }
    val gregorianLabel = remember(todayDateKey, gregLocale) {
        SimpleDateFormat("EEEE, dd MMMM yyyy", gregLocale).format(Date(nowMs))
    }

    val schedule = remember(location?.latitude, location?.longitude, nowMs / 60_000L) {
        if (location != null) PrayerScheduleHelper.loadScheduleOrNull(context, nowMs) else null
    }
    val liveState = remember(location?.latitude, location?.longitude, nowMs / 60_000L) {
        if (location != null) PrayerTimeEngine.getLiveState(context, nowMs) else null
    }
    val nextPrayer = schedule?.nextEntry
    val remainingMs = (nextPrayer?.timestampMs ?: nowMs) - nowMs
    val resolvedPlace = when {
        location == null -> tx3("Location not set", "অবস্থান নির্ধারিত হয়নি", "مقام منتخب نہیں")
        placeName.isNotBlank() -> placeName
        else -> String.format(Locale.US, "%.2f°, %.2f°", location.latitude, location.longitude)
    }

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
                            if (location == null) Icons.Outlined.LocationOff else Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = DmColors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = resolvedPlace,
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
                            contentDescription = if (isNightMode) tx3("Switch to day mode", "ডে মোড চালু করুন", "دن کا موڈ آن کریں") else tx3("Switch to night mode", "নাইট মোড চালু করুন", "رات کا موڈ آن کریں"),
                            tint = DmColors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // ── B. Daily Hadith Card (API + offline cache, source-honest) ────────
        item(key = "daily_hadith") {
            DailyHadithCard(
                state = hadithState,
                expanded = hadithExpanded,
                onToggleExpand = { hadithExpanded = !hadithExpanded },
                onRetry = { hadithRetrySignal++ },
                bn = bn
            )
        }

        // ── C. Animated Sunrise/Sunset Orbital Card OR Location-Not-Set Card ─
        item(key = "sun_path") {
            if (location == null || schedule == null) {
                DmLocationNotSetCard()
            } else {
                Solar3DCard(
                    solar = schedule.solarTimes,
                    liveState = liveState,
                    latitude = location.latitude,
                    locationName = resolvedPlace,
                    nowMs = nowMs,
                    bn = bn,
                    weatherTemp = cachedTemp,
                    weatherCode = cachedWeatherCode,
                    onWeatherClick = { onModule("Weather") },
                    onCardClick = { onModule("Prayer Times") }
                )
            }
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
                            modifier = Modifier.matchParentSize(),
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
                                    text = tx3("NEXT PRAYER", "পরবর্তী নামাজ", "اگلی نماز"),
                                    color = DmColors.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = if (lang == "ur") 0.sp else 1.sp
                                )
                                Text(
                                    text = prayerLabelForLanguage(nextPrayer.key, nextPrayer.labelEn, nextPrayer.labelBn, lang),
                                    color = DmColors.onHero,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tx3(
                                        "In ${PrayerScheduleHelper.formatCountdown(remainingMs)}",
                                        "${PrayerScheduleHelper.formatCountdown(remainingMs)} পর",
                                        "${PrayerScheduleHelper.formatCountdown(remainingMs)} بعد"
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
                                        text = tx3("Timetable", "সময়সূচি", "اوقاتِ نماز"),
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
                title = tx3("Quick access", "দ্রুত ব্যবহার", "فوری رسائی"),
                subtitle = tx3("Daily essentials", "প্রতিদিনের প্রয়োজনীয় সুবিধা", "روزمرہ ضروریات")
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
                                                text = moduleLabelForLanguage(module.title, lang),
                                                color = DmColors.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = moduleSubtitleForLanguage(module.title, lang),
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
    val lang = LocalDmLanguage.current
    val isUr = lang == "ur"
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
                    text = tx3("DAILY HADITH", "আজকের হাদিস", "آج کی حدیث"),
                    color = DmColors.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = if (isUr) 0.sp else 0.8.sp,
                    modifier = Modifier.weight(1f)
                )
                if (state is DailyHadithResult.Success) {
                    DmStatusPill(
                        text = if (state.data.isFromCache) tx3("Cached", "ক্যাশড", "محفوظ شدہ") else tx3("Synced", "সিঙ্ককৃত", "تازہ شدہ"),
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
                            text = tx3("Loading today's Hadith…", "আজকের হাদিস লোড হচ্ছে…", "آج کی حدیث لوڈ ہو رہی ہے…"),
                            color = DmColors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                is DailyHadithResult.Error -> {
                    Text(
                        text = when (lang) {
                            "bn" -> state.messageBn
                            "ur" -> state.messageUr
                            else -> state.messageEn
                        },
                        color = DmColors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = if (isUr) 24.sp else 19.sp
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tx3("Retry", "আবার চেষ্টা করুন", "دوبارہ کوشش کریں"), fontSize = 12.sp)
                    }
                }

                is DailyHadithResult.Success -> {
                    val data = state.data
                    val translation = when (lang) {
                        "bn" -> data.bengaliText
                        "ur" -> stripUrduKashida(data.urduText)
                        else -> data.englishText
                    }
                    val translationMissing = translation.isBlank()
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

                    if (translationMissing) {
                        Text(
                            text = tx3(
                                "Translation unavailable offline. Connect to the internet and tap Retry.",
                                "অনুবাদ অফলাইনে পাওয়া যায়নি। ইন্টারনেট সংযোগ দিয়ে আবার চেষ্টা করুন।",
                                "اس حدیث کا اردو ترجمہ ابھی دستیاب نہیں ہے۔ انٹرنیٹ آن کر کے دوبارہ کوشش کریں۔"
                            ),
                            color = DmColors.textMuted,
                            fontSize = 13.sp,
                            lineHeight = if (isUr) 24.sp else 19.sp
                        )
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tx3("Retry", "আবার চেষ্টা করুন", "دوبارہ کوشش کریں"), fontSize = 12.sp)
                        }
                    } else if (isUr) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = translation,
                                fontFamily = UrduDisplayFont,
                                color = DmColors.textSecondary,
                                fontSize = 15.5.sp,
                                lineHeight = 29.sp,
                                textAlign = TextAlign.Start,
                                letterSpacing = 0.sp,
                                maxLines = maxLines,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Text(
                            text = translation,
                            color = DmColors.textSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 21.sp,
                            maxLines = maxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val refParts = buildList {
                        add("${data.collectionName} • #${data.hadithNumber}")
                        if (data.sectionName.isNotBlank()) add(data.sectionName)
                        if (data.apiGrades.isNotBlank()) add(data.apiGrades)
                    }.joinToString(" • ")

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = refParts,
                            color = DmColors.textMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = if (expanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (translation.length > 160 || data.arabicText.length > 110) {
                            TextButton(
                                onClick = onToggleExpand,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (expanded) tx3("Show less", "সংক্ষেপে", "مختصر دیکھیں") else tx3("Read full", "পুরো পড়ুন", "مکمل پڑھیں"),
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

/**
 * Minimal, theme-adaptive 3D-inspired Sunrise & Sunset visualization using
 * true astronomical solar times (completely independent of Maghrib prayer time).
 */
@Composable
private fun Solar3DCard(
    solar: SolarTimes,
    liveState: LivePrayerState?,
    latitude: Double,
    locationName: String,
    nowMs: Long,
    bn: Boolean,
    weatherTemp: String?,
    weatherCode: Int,
    onWeatherClick: () -> Unit,
    onCardClick: () -> Unit
) {
    val lang = LocalDmLanguage.current
    val sunriseMs = solar.sunriseMs
    val sunsetMs = solar.sunsetMs

    val isDaytime = when {
        !solar.isValid || sunriseMs == null || sunsetMs == null -> true
        else -> nowMs in sunriseMs until sunsetMs
    }

    val rawProgress = if (solar.isValid && sunriseMs != null && sunsetMs != null) {
        if (isDaytime) {
            ((nowMs - sunriseMs).toFloat() / (sunsetMs - sunriseMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        } else {
            val dayMs = 86_400_000L
            val nightStart = if (nowMs >= sunsetMs) sunsetMs else sunsetMs - dayMs
            val nightEnd = if (nowMs >= sunsetMs) sunriseMs + dayMs else sunriseMs
            ((nowMs - nightStart).toFloat() / (nightEnd - nightStart).coerceAtLeast(1L)).coerceIn(0f, 1f)
        }
    } else 0.5f

    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "home_orbital_progress"
    )

    val fmtCompact = remember { SimpleDateFormat("h:mm", Locale.US) }
    val sunriseCompact = sunriseMs?.let { fmtCompact.format(Date(it)) } ?: "—"
    val sunsetCompact = sunsetMs?.let { fmtCompact.format(Date(it)) } ?: "—"
    val peakMs = if (sunriseMs != null && sunsetMs != null) {
        if (isDaytime) {
            (sunriseMs + sunsetMs) / 2L
        } else {
            val dayMs = 86_400_000L
            val nightLen = (sunriseMs + dayMs - sunsetMs).coerceAtLeast(1L)
            sunsetMs + nightLen / 2L
        }
    } else null
    val peakCompact = peakMs?.let { fmtCompact.format(Date(it)) } ?: "—"

    val leftLabel = if (isDaytime) tx3("Sunrise", "সূর্যোদয়", "طلوعِ آفتاب") else tx3("Sunset", "সূর্যাস্ত", "غروبِ آفتاب")
    val rightLabel = if (isDaytime) tx3("Sunset", "সূর্যাস্ত", "غروبِ آفتاب") else tx3("Sunrise", "সূর্যোদয়", "طلوعِ آفتاب")
    val leftTime = if (isDaytime) sunriseCompact else sunsetCompact
    val rightTime = if (isDaytime) sunsetCompact else sunriseCompact

    // Active prayer window & prohibited period status from the authoritative engine
    val activeKarahah = remember(liveState, nowMs / 60_000L) {
        liveState?.todaySchedule?.karahah?.activePeriod(nowMs)
    }
    val activePrayerKey = liveState?.currentKey ?: "isha"
    val activePrayerEntry = liveState?.todaySchedule?.entries?.firstOrNull { it.key == activePrayerKey }
    val activePrayerName = when {
        activeKarahah != null -> tx3("Prohibited Time", "নিষিদ্ধ সময়", "مکروہ وقت")
        activePrayerEntry != null -> prayerLabelForLanguage(activePrayerEntry.key, activePrayerEntry.labelEn, activePrayerEntry.labelBn, lang)
        else -> prayerLabelForLanguage(activePrayerKey, activePrayerKey.replaceFirstChar { it.uppercase() }, activePrayerKey, lang)
    }
    val windowRangeText = if (liveState != null) {
        "${fmtCompact.format(Date(liveState.intervalStartMs))} - ${fmtCompact.format(Date(liveState.intervalEndMs))}"
    } else {
        "$leftTime - $rightTime"
    }
    val waqtProgressTarget = (liveState?.progress ?: rawProgress).coerceIn(0f, 1f)
    val waqtAnimatedProgress by animateFloatAsState(
        targetValue = waqtProgressTarget,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "home_waqt_progress"
    )
    val remainingLabel = liveState?.let {
        val safe = it.remainingMs.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe / 60_000L) % 60L
        if (hours > 0) {
            tx3("$hours h $minutes min left", "$hours ঘ $minutes মি বাকি", "$hours گھنٹے $minutes منٹ باقی")
        } else {
            tx3("$minutes min left", "$minutes মি বাকি", "$minutes منٹ باقی")
        }
    } ?: ""

    // Visual palette matching the uploaded reference screenshot
    val bgTop = if (isDaytime) Color(0xFF123063) else Color(0xFF0E1D38)
    val bgBottom = if (isDaytime) Color(0xFF0C1E3F) else Color(0xFF0A1426)
    val pillBg = Color(0xFF1A3562).copy(alpha = 0.88f)
    val onCard = Color(0xFFF5F7FA)
    val onCardMuted = Color(0xFFA8B4C7)
    val arcTrackColor = if (isDaytime) Color(0xFFF0BE68).copy(alpha = 0.36f) else Color(0xFFC0C6D4).copy(alpha = 0.34f)
    val arcActiveColor = if (isDaytime) Color(0xFFF7C96E) else Color(0xFFE8EEF8)
    val fillTopColor = if (isDaytime) Color(0xFFEBA849).copy(alpha = 0.28f) else Color(0xFF5D8AD8).copy(alpha = 0.26f)
    val statusDotColor = when {
        activeKarahah != null -> Color(0xFFEF4444)
        liveState?.isEmergency == true -> Color(0xFFF59E0B)
        else -> Color(0xFF60A5FA)
    }
    val statusText = when {
        activeKarahah != null -> tx3("Avoid Salah", "নামাজ নিষিদ্ধ", "نماز مکروہ")
        liveState?.isEmergency == true -> tx3("Ending soon", "সময় শেষ প্রায়", "وقت ختم ہونے والا")
        else -> tx3("Running", "চলমান", "جاری")
    }
    val progressColor = when {
        activeKarahah != null -> Color(0xFFEF4444)
        liveState?.isEmergency == true -> Color(0xFFF59E0B)
        else -> Color(0xFF4F83D9)
    }
    val latLabel = SolarCalculationHelper.formatLatitude(latitude)

    Card(
        onClick = onCardClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F254A)),
        border = BorderStroke(1.dp, Color(0xFFC0C6D4).copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(colors = listOf(bgTop, bgBottom)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Subtle top metadata row: location/latitude + weather chip (zero clutter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isDaytime) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay,
                        contentDescription = null,
                        tint = if (isDaytime) Color(0xFFFFD56B) else Color(0xFFC0C6D4),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$locationName · $latLabel",
                        color = onCardMuted,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    onClick = onWeatherClick,
                    shape = RoundedCornerShape(50),
                    color = pillBg,
                    border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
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
                            tint = Color(0xFFC0C6D4),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = weatherTemp?.let { "$it°C" } ?: tx3("Weather", "আবহাওয়া", "موسم"),
                            color = onCard,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!solar.isValid) {
                Text(
                    text = tx3(
                        "Sunrise and sunset cannot be computed for this location/date.",
                        "এই অবস্থান বা তারিখের জন্য সূর্যোদয় ও সূর্যাস্তের সময় হিসাব করা যায়নি।",
                        "اس مقام یا تاریخ کے لیے طلوع و غروب کا حساب ممکن نہیں۔"
                    ),
                    fontSize = 12.sp,
                    color = onCardMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                // Keep orbital arc consistently Left -> Right like standard astronomical charts
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val startX = 16.dp.toPx()
                            val endX = w - 16.dp.toPx()
                            val baseY = h - 18.dp.toPx()
                            val ctrlX = w / 2f
                            val ctrlY = 14.dp.toPx()

                            // Subtle architectural mosque silhouette watermark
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

                            // Dashed full orbital arc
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

                            // Soft gradient fill under traveled arc
                            val steps = 40
                            val activeSteps = (steps * animatedProgress).toInt().coerceAtLeast(1)
                            val curPos = arcPoint(animatedProgress)
                            val fillPath = Path().apply {
                                moveTo(startX, baseY)
                                for (i in 1..activeSteps) {
                                    val pt = arcPoint(animatedProgress * (i.toFloat() / activeSteps))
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

                            // Traveled solid glowing curve
                            val activePath = Path().apply {
                                moveTo(startX, baseY)
                                for (i in 1..activeSteps) {
                                    val pt = arcPoint(animatedProgress * (i.toFloat() / activeSteps))
                                    lineTo(pt.x, pt.y)
                                }
                            }
                            drawPath(
                                path = activePath,
                                color = arcActiveColor,
                                style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round)
                            )

                            // Subtle horizon baseline
                            drawLine(
                                color = Color.White.copy(alpha = 0.14f),
                                start = Offset(startX - 4.dp.toPx(), baseY),
                                end = Offset(endX + 4.dp.toPx(), baseY),
                                strokeWidth = 1.dp.toPx()
                            )

                            // Horizon anchor dots
                            drawCircle(color = arcActiveColor.copy(alpha = 0.72f), radius = 3.dp.toPx(), center = Offset(startX, baseY))
                            drawCircle(color = arcTrackColor, radius = 3.dp.toPx(), center = Offset(endX, baseY))

                            // Center midday/midnight divider tick
                            drawLine(
                                color = Color.White.copy(alpha = 0.36f),
                                start = Offset(w / 2f, baseY - 38.dp.toPx()),
                                end = Offset(w / 2f, baseY - 12.dp.toPx()),
                                strokeWidth = 1.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )

                            // Celestial orb glow + Sun / Crescent Moon
                            val orbRadius = 11.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        (if (isDaytime) Color(0xFFFFD56B) else Color(0xFFC0D4F7)).copy(alpha = 0.48f),
                                        Color.Transparent
                                    ),
                                    center = curPos,
                                    radius = orbRadius * 2.6f
                                ),
                                radius = orbRadius * 2.6f,
                                center = curPos
                            )
                            if (isDaytime) {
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
                                    color = bgTop,
                                    radius = orbRadius * 0.80f,
                                    center = Offset(curPos.x + 5.dp.toPx(), curPos.y - 4.dp.toPx())
                                )
                            }
                        }

                        // Peak midpoint pill (Midday / Midnight)
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 1.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = pillBg,
                            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDaytime) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay,
                                    contentDescription = null,
                                    tint = if (isDaytime) Color(0xFFFFD56B) else Color(0xFFC0C6D4),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(peakCompact, color = onCard, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Left horizon label + pill
                        Column(
                            modifier = Modifier.align(Alignment.CenterStart).padding(top = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = leftLabel,
                                color = onCard,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = pillBg,
                                border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDaytime) Icons.Outlined.WbTwilight else Icons.Outlined.NightsStay,
                                        contentDescription = null,
                                        tint = if (isDaytime) Color(0xFFFFD56B) else Color(0xFFC0C6D4),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(leftTime, color = onCard, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Right horizon label + pill
                        Column(
                            modifier = Modifier.align(Alignment.CenterEnd).padding(top = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = rightLabel,
                                color = onCard,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = pillBg,
                                border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDaytime) Icons.Outlined.NightsStay else Icons.Outlined.WbTwilight,
                                        contentDescription = null,
                                        tint = if (isDaytime) Color(0xFFC0C6D4) else Color(0xFFFFD56B),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(rightTime, color = onCard, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Active Prayer Name + Time Window (matching uploaded reference screenshot)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activePrayerName,
                    color = onCard,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = windowRangeText,
                    color = onCardMuted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Horizontal Waqt Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = waqtAnimatedProgress.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(progressColor)
                )
            }

            // Bottom Status Row: • Running  |  8 h 5 min left
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusText,
                        color = statusDotColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = remainingLabel,
                    color = onCard,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
