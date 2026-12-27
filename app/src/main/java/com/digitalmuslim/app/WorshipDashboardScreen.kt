package com.digitalmuslim.app

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WorshipArabicFont = FontFamily(Font(R.font.amiri_regular))

@Composable
internal fun WorshipDashboardScreen(
    modifier: Modifier = Modifier,
    onOpenPrayerTimes: () -> Unit,
    onOpenPrayerTracker: () -> Unit,
    onOpenTasbih: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalDmLanguage.current
    val bn = lang == "bn"
    val location = DmLocationManager.currentOrNull
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val schedule = remember(location?.latitude, location?.longitude, nowMs / 60_000L) {
        if (location != null) PrayerScheduleHelper.loadScheduleOrNull(context, nowMs) else null
    }
    val nextPrayer = schedule?.nextEntry
    val remainingMs = (nextPrayer?.timestampMs ?: nowMs) - nowMs

    // Shared prayer_tracker persistence (single source of truth)
    val trackerPrefs = remember { context.getSharedPreferences("prayer_tracker", Context.MODE_PRIVATE) }
    val prayers = remember { listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha") }
    val todayKey = remember(nowMs / 3_600_000L) {
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
    }
    var checkedMap by remember(todayKey) {
        mutableStateOf(prayers.associateWith { trackerPrefs.getBoolean("${todayKey}_$it", false) })
    }
    val completedCount = checkedMap.values.count { it }
    val trackerProgress by animateFloatAsState(
        targetValue = completedCount / 5f,
        animationSpec = tween(300),
        label = "worship_tracker_progress"
    )

    // Shared tasbih persistence (read-only preview on dashboard)
    val tasbihPrefs = remember { context.getSharedPreferences("tasbih", Context.MODE_PRIVATE) }
    val featuredDhikr = remember {
        dhikrLibrary.firstOrNull { tasbihPrefs.getInt("new_${it.id}", 0) > 0 } ?: dhikrLibrary.first()
    }
    val featuredCount = remember(nowMs) { tasbihPrefs.getInt("new_${featuredDhikr.id}", 0).coerceAtLeast(0) }
    val totalTasbihCount = remember(nowMs) {
        dhikrLibrary.sumOf { tasbihPrefs.getInt("new_${it.id}", 0).coerceAtLeast(0) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DmSpacing.ScreenHorizontal,
            end = DmSpacing.ScreenHorizontal,
            top = DmSpacing.ScreenVertical,
            bottom = 26.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            DmScreenHeader(
                title = tx3("Ibadat", "ইবাদত", "عبادت"),
                subtitle = tx3("Daily prayers, tracking, and remembrance", "দৈনন্দিন নামাজ, হিসাব ও যিকির", "روزانہ کی نمازیں، حساب اور ذکر")
            )
        }

        // ── 1. Tasbeeh Card (opens full 3D wooden bead TasbihScreen) ─────────
        item(key = "tasbeeh_card") {
            DmCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = DmColors.accent.copy(alpha = 0.34f),
                onClick = onOpenTasbih
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DmSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DmIconBadge(
                            icon = Icons.Outlined.Grain,
                            size = 38.dp,
                            iconSize = 19.dp,
                            containerColor = DmColors.accentSoft,
                            tint = DmColors.accent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx3("Tasbeeh", "তাসবিহ", "تسبیح"),
                                color = DmColors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tx3(
                                    "3D wooden bead counter • $totalTasbihCount total",
                                    "কাঠের দানার তাসবিহ • মোট $totalTasbihCount",
                                    "لکڑی کے دانوں کی تسبیح • کل $totalTasbihCount"
                                ),
                                color = DmColors.textMuted,
                                fontSize = 11.5.sp
                            )
                        }
                        Icon(
                            Icons.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = DmColors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DmColors.surfaceSubtle,
                        border = BorderStroke(1.dp, DmColors.borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = featuredDhikr.arabic.lineSequence().firstOrNull().orEmpty(),
                                        fontFamily = WorshipArabicFont,
                                        fontSize = 20.sp,
                                        color = DmColors.primary,
                                        textAlign = TextAlign.Right,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(
                                    text = when (lang) {
                                        "bn" -> featuredDhikr.repetitionBn
                                        "ur" -> featuredDhikr.repetitionEn
                                            .replace("times", "مرتبہ")
                                            .replace("Daily", "روزانہ")
                                        else -> featuredDhikr.repetitionEn
                                    },
                                    fontSize = 11.sp,
                                    color = DmColors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(DmColors.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = featuredCount.toString(),
                                    color = DmColors.primary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tx3("10 Adhkar & Duas included", "১০টি যিকির ও দোয়া অন্তর্ভুক্ত", "10 اذکار اور دعائیں شامل ہیں"),
                            color = DmColors.textSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = tx3("Open Tasbeeh", "তাসবিহ খুলুন", "تسبیح کھولیں"),
                            color = DmColors.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // ── 2. Prayer Times Card ─────────────────────────────────────────────
        item(key = "prayer_times_card") {
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DmSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DmIconBadge(icon = Icons.Outlined.AccessTime, size = 38.dp, iconSize = 19.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx3("Prayer Times", "নামাজের সময়", "اوقاتِ نماز"),
                                color = DmColors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (schedule != null) {
                                    "${schedule.method} • ${if (schedule.hanafi) tx3("Hanafi", "হানাফি", "حنفی") else tx3("Standard", "সাধারণ", "عام")}"
                                } else {
                                    tx3("Location required", "অবস্থান প্রয়োজন", "مقام درکار ہے")
                                },
                                color = DmColors.textMuted,
                                fontSize = 11.sp
                            )
                        }
                        TextButton(
                            onClick = onOpenPrayerTimes,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(tx3("Settings", "সেটিংস", "ترتیبات"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DmColors.primary)
                        }
                    }

                    if (schedule == null) {
                        DmLocationNotSetCard()
                    } else {
                    if (nextPrayer != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = DmColors.heroContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = tx3("NEXT PRAYER", "পরবর্তী ওয়াক্ত", "اگلی نماز"),
                                        color = DmColors.accent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = if (LocalDmLanguage.current == "ur") 0.sp else 0.8.sp
                                    )
                                    Text(
                                        text = prayerLabelForLanguage(nextPrayer.key, nextPrayer.labelEn, nextPrayer.labelBn, LocalDmLanguage.current),
                                        color = DmColors.onHero,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = nextPrayer.displayTime,
                                        color = DmColors.onHero,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = tx3(
                                            "in ${PrayerScheduleHelper.formatCountdown(remainingMs)}",
                                            "${PrayerScheduleHelper.formatCountdown(remainingMs)} পর",
                                            "${PrayerScheduleHelper.formatCountdown(remainingMs)} بعد"
                                        ),
                                        color = DmColors.onHeroMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        schedule.entries.forEach { entry ->
                            val isNext = nextPrayer?.key == entry.key && entry.key != "sunrise"
                            val isCurrent = schedule.currentKey == entry.key && entry.key != "sunrise" && !isNext
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isNext -> DmColors.primarySoft
                                            isCurrent -> DmColors.accentSoft.copy(alpha = 0.5f)
                                            else -> DmColors.surface
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = prayerLabelForLanguage(entry.key, entry.labelEn, entry.labelBn, LocalDmLanguage.current),
                                    color = if (isNext) DmColors.primary else if (entry.key == "sunrise") DmColors.textMuted else DmColors.textPrimary,
                                    fontWeight = if (isNext || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isNext) {
                                    DmStatusPill(
                                        text = tx3("Next", "পরবর্তী", "اگلی"),
                                        containerColor = DmColors.primary.copy(alpha = 0.14f),
                                        contentColor = DmColors.primary,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                } else if (isCurrent) {
                                    DmStatusPill(
                                        text = tx3("Now", "বর্তমান", "جاری"),
                                        containerColor = DmColors.accentSoft,
                                        contentColor = DmColors.statusWarning,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                }
                                Text(
                                    text = entry.displayTime,
                                    color = if (isNext) DmColors.primary else DmColors.textSecondary,
                                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    }
                }
            }
        }

        // ── 3. Prayer Tracker Card ───────────────────────────────────────────
        item(key = "prayer_tracker_card") {
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DmSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DmIconBadge(icon = Icons.Outlined.FactCheck, size = 38.dp, iconSize = 19.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx3("Prayer Tracker", "নামাজের হিসাব", "نماز ٹریکر"),
                                color = DmColors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tx3(
                                    "$completedCount of 5 prayers completed today",
                                    "আজ ৫টির মধ্যে $completedCount ওয়াক্ত আদায় হয়েছে",
                                    "آج 5 میں سے $completedCount نمازیں ادا کی گئیں"
                                ),
                                color = DmColors.textMuted,
                                fontSize = 12.sp
                            )
                        }
                        TextButton(
                            onClick = onOpenPrayerTracker,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(tx3("History", "বিস্তারিত", "تفصیل"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DmColors.primary)
                        }
                    }

                    LinearProgressIndicator(
                        progress = { trackerProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = DmColors.primary,
                        trackColor = DmColors.accent.copy(alpha = 0.42f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        prayers.forEach { prayer ->
                            val done = checkedMap[prayer] == true
                            val pillBg by animateColorAsState(
                                targetValue = if (done) DmColors.primary else DmColors.surfaceSubtle,
                                animationSpec = tween(200),
                                label = "prayer_pill_bg"
                            )
                            val label = when (LocalDmLanguage.current) {
                                "bn" -> when (prayer) {
                                    "Fajr" -> "ফজর"
                                    "Dhuhr" -> "যোহর"
                                    "Asr" -> "আসর"
                                    "Maghrib" -> "মাগরিব"
                                    else -> "ইশা"
                                }
                                "ur" -> when (prayer) {
                                    "Fajr" -> "فجر"
                                    "Dhuhr" -> "ظہر"
                                    "Asr" -> "عصر"
                                    "Maghrib" -> "مغرب"
                                    else -> "عشاء"
                                }
                                else -> prayer
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(pillBg)
                                    .clickable {
                                        val next = !done
                                        checkedMap = checkedMap.toMutableMap().apply { put(prayer, next) }
                                        trackerPrefs.edit().putBoolean("${todayKey}_$prayer", next).apply()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = label,
                                    tint = if (done) DmColors.onPrimaryColor else DmColors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = label,
                                    color = if (done) DmColors.onPrimaryColor else DmColors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
