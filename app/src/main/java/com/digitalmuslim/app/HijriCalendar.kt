package com.digitalmuslim.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val HijriArabicFont = FontFamily(Font(R.font.amiri_regular))

internal data class IslamicObservance(
    val month: Int,
    val day: Int,
    val titleEn: String,
    val titleBn: String,
    val titleUr: String,
    val isEstimatedObservance: Boolean = false,
    val noteEn: String = "",
    val noteBn: String = "",
    val noteUr: String = ""
)

/**
 * Established Islamic dates & observances aligned with the civil Hijri calendar.
 * All displayed dates are calculated estimates and must be confirmed with local moon sighting.
 */
internal object IslamicCalendarMath {
    private const val ISLAMIC_EPOCH = 1948440 // Exact match with civilHijri() in FeatureScreens.kt

    val observances: List<IslamicObservance> = listOf(
        IslamicObservance(1, 1, "Islamic New Year", "ইসলামি নববর্ষ", "اسلامی نیا سال"),
        IslamicObservance(1, 10, "Day of Ashura", "আশুরা", "یومِ عاشوراء"),
        IslamicObservance(3, 12, "12 Rabi al-Awwal", "১২ রবিউল আউয়াল", "12 ربیع الاول"),
        IslamicObservance(7, 27, "27 Rajab (Isra & Mi'raj)", "২৭ রজব (শবে মেরাজ)", "27 رجب (شبِ معراج)"),
        IslamicObservance(8, 15, "15 Sha'ban (Mid-Sha'ban)", "১৫ শাবান (শবে বরাত)", "15 شعبان (شبِ برأت)"),
        IslamicObservance(9, 1, "Start of Ramadan", "রমজান শুরু", "رمضان کا آغاز"),
        IslamicObservance(
            9, 21, "Laylat al-Qadr (est.)", "লাইলাতুল কদর (সম্ভাব্য)", "لیلۃ القدر (متوقع)",
            isEstimatedObservance = true,
            noteEn = "Seek in the odd nights of the last 10 nights",
            noteBn = "শেষ দশকের বিজোড় রাতে তালাশ করুন",
            noteUr = "آخری عشرہ کی طاق راتوں میں تلاش کریں"
        ),
        IslamicObservance(
            9, 23, "Laylat al-Qadr (est.)", "লাইলাতুল কদর (সম্ভাব্য)", "لیلۃ القدر (متوقع)",
            isEstimatedObservance = true
        ),
        IslamicObservance(
            9, 25, "Laylat al-Qadr (est.)", "লাইলাতুল কদর (সম্ভাব্য)", "لیلۃ القدر (متوقع)",
            isEstimatedObservance = true
        ),
        IslamicObservance(
            9, 27, "Laylat al-Qadr (common est.)", "লাইলাতুল কদর (সম্ভাব্য রাত)", "لیلۃ القدر (متوقع شب)",
            isEstimatedObservance = true,
            noteEn = "Widely observed as an estimated night; exact night is unknown",
            noteBn = "সম্ভাব্য রাত হিসেবে পালিত; নিশ্চিত তারিখ অজানা",
            noteUr = "یہ متوقع رات ہے؛ حتمی رات اللہ ہی بہتر جانتا ہے"
        ),
        IslamicObservance(
            9, 29, "Laylat al-Qadr (est.)", "লাইলাতুল কদর (সম্ভাব্য)", "لیلۃ القدر (متوقع)",
            isEstimatedObservance = true
        ),
        IslamicObservance(10, 1, "Eid al-Fitr", "ঈদুল ফিতর", "عید الفطر"),
        IslamicObservance(12, 9, "Day of Arafah", "আরাফার দিন", "یومِ عرفہ"),
        IslamicObservance(12, 10, "Eid al-Adha", "ঈদুল আজহা", "عید الاضحیٰ")
    )

    fun observancesForMonth(month: Int): List<IslamicObservance> =
        observances.filter { it.month == month }

    fun observancesForDate(month: Int, day: Int): List<IslamicObservance> =
        observances.filter { it.month == month && it.day == day }

    /** Tabular Islamic civil leap year rule (11 leap years in a 30-year cycle). */
    fun isHijriLeapYear(year: Int): Boolean = ((11 * year + 14) % 30) < 11

    fun hijriMonthLength(year: Int, month: Int): Int {
        return when {
            month == 12 && isHijriLeapYear(year) -> 30
            month % 2 == 1 -> 30
            else -> 29
        }
    }

    /** Exact inverse of civilHijri() in FeatureScreens.kt (Julian day number). */
    fun hijriToJulianDay(year: Int, month: Int, day: Int): Int {
        return day +
            kotlin.math.ceil(29.5 * (month - 1)).toInt() +
            (year - 1) * 354 +
            kotlin.math.floor((3 + 11 * year) / 30.0).toInt() +
            ISLAMIC_EPOCH - 1
    }

    /** Fliegel–Van Flandern algorithm: Julian day number -> Gregorian (year, month 1..12, day). */
    fun julianDayToGregorian(jd: Int): Triple<Int, Int, Int> {
        var l = jd + 68569
        val n = (4 * l) / 146097
        l -= (146097 * n + 3) / 4
        val i = (4000 * (l + 1)) / 1461001
        l = l - (1461 * i) / 4 + 31
        val j = (80 * l) / 2447
        val day = l - (2447 * j) / 80
        l = j / 11
        val month = j + 2 - 12 * l
        val year = 100 * (n - 49) + i + l
        return Triple(year, month, day)
    }

    /** Converts a Hijri date (with user moon-sighting offset subtracted) to its Gregorian Calendar. */
    fun hijriToGregorianCalendar(year: Int, month: Int, day: Int, offsetDays: Int): Calendar {
        val jd = hijriToJulianDay(year, month, day) - offsetDays
        val (gy, gm, gd) = julianDayToGregorian(jd)
        return Calendar.getInstance().apply {
            clear()
            set(gy, gm - 1, gd, 12, 0, 0)
        }
    }
}

internal data class HijriCalendarCell(
    val day: Int,
    val gregorian: Calendar,
    val isToday: Boolean,
    val isFriday: Boolean,
    val observances: List<IslamicObservance>
)

@Composable
internal fun EnhancedHijriCalendarScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lang = LocalDmLanguage.current
    val isUrdu = lang == "ur"
    val isBn = lang == "bn"

    var offsetDays by remember { mutableIntStateOf(HijriDateHelper.getOffsetDays(context)) }
    val todayTriple = remember(offsetDays) { HijriDateHelper.todayTriple(offsetDays) }
    val todayYear = todayTriple.first
    val todayMonth = todayTriple.second
    val todayDay = todayTriple.third

    var viewYear by remember { mutableIntStateOf(todayYear) }
    var viewMonth by remember { mutableIntStateOf(todayMonth) }
    var selectedDay by remember { mutableIntStateOf(todayDay) }

    val locale = remember(lang) {
        when (lang) {
            "bn" -> Locale("bn", "IN")
            "ur" -> Locale("ur", "PK")
            else -> Locale.ENGLISH
        }
    }

    val monthLength = remember(viewYear, viewMonth) {
        IslamicCalendarMath.hijriMonthLength(viewYear, viewMonth)
    }
    val cells = remember(viewYear, viewMonth, offsetDays, todayYear, todayMonth, todayDay) {
        (1..monthLength).map { d ->
            val cal = IslamicCalendarMath.hijriToGregorianCalendar(viewYear, viewMonth, d, offsetDays)
            HijriCalendarCell(
                day = d,
                gregorian = cal,
                isToday = (viewYear == todayYear && viewMonth == todayMonth && d == todayDay),
                isFriday = cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY,
                observances = IslamicCalendarMath.observancesForDate(viewMonth, d)
            )
        }
    }
    val leadingBlanks = remember(cells) {
        // Sunday = 1 -> 0 blanks, ..., Saturday = 7 -> 6 blanks
        (cells.firstOrNull()?.gregorian?.get(Calendar.DAY_OF_WEEK) ?: Calendar.SUNDAY) - 1
    }

    val todayGregorian = remember(lang) {
        SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(Calendar.getInstance().time)
    }
    val gregRangeLabel = remember(cells) {
        if (cells.isEmpty()) "" else {
            val fmtShort = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
            val start = fmtShort.format(cells.first().gregorian.time)
            val end = fmtShort.format(cells.last().gregorian.time)
            if (start == end) start else "$start – $end"
        }
    }
    val monthIdx = (viewMonth - 1).coerceIn(0, 11)
    val monthObservances = remember(viewMonth) { IslamicCalendarMath.observancesForMonth(viewMonth) }
    val selectedCell = cells.firstOrNull { it.day == selectedDay.coerceIn(1, monthLength) }

    val weekdayHeaders = remember(lang) {
        when (lang) {
            "bn" -> listOf("রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ", "শুক্র", "শনি")
            "ur" -> listOf("اتوار", "پیر", "منگل", "بدھ", "جمعرات", "جمعہ", "ہفتہ")
            else -> listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        }
    }

    fun goPrevMonth() {
        if (viewMonth == 1) {
            viewYear -= 1
            viewMonth = 12
        } else {
            viewMonth -= 1
        }
        selectedDay = 1
    }

    fun goNextMonth() {
        if (viewMonth == 12) {
            viewYear += 1
            viewMonth = 1
        } else {
            viewMonth += 1
        }
        selectedDay = 1
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DmScreenHeader(
            title = tx3("Hijri Calendar", "হিজরি ক্যালেন্ডার", "ہجری کیلنڈر"),
            subtitle = tx3(
                "Calculated lunar calendar with local moon-sighting adjustment",
                "স্থানীয় চাঁদ দেখা সমন্বয়সহ গাণিতিক হিজরি ক্যালেন্ডার",
                "مقامی رویتِ ہلال کی ترمیم کے ساتھ ہجری کیلنڈر"
            )
        )

        // ── Today Hero Card ──────────────────────────────────────────────────
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = DmColors.heroContainer,
            border = BorderStroke(1.dp, DmColors.accent.copy(alpha = 0.34f))
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                DmGeometricOrnament(
                    modifier = Modifier.matchParentSize(),
                    color = DmColors.accent.copy(alpha = 0.14f)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tx3("TODAY (HIJRI)", "আজ (হিজরি)", "آج (ہجری)"),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (isUrdu) 0.sp else 1.sp,
                            color = DmColors.accent
                        )
                        DmStatusPill(
                            text = if (offsetDays == 0) {
                                tx3("Calculated", "গাণিতিক", "حسابی تاریخ")
                            } else {
                                val sign = if (offsetDays > 0) "+$offsetDays" else "$offsetDays"
                                tx3("Calculated ($sign d)", "সমন্বিত ($sign দিন)", "ترمیم شدہ ($sign دن)")
                            },
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = DmColors.onHero
                        )
                    }
                    Text(
                        text = HijriDateHelper.formatToday(offsetDays, lang),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = DmColors.onHero,
                        lineHeight = if (isUrdu) 40.sp else 32.sp
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "$todayDay ${HijriDateHelper.monthsAr[(todayMonth - 1).coerceIn(0, 11)]} $todayYear هـ",
                            fontFamily = HijriArabicFont,
                            fontSize = 19.sp,
                            color = DmColors.accent,
                            textAlign = TextAlign.Start
                        )
                    }
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = todayGregorian,
                            fontSize = 12.5.sp,
                            color = DmColors.onHeroMuted
                        )
                        if (viewYear != todayYear || viewMonth != todayMonth) {
                            TextButton(
                                onClick = {
                                    viewYear = todayYear
                                    viewMonth = todayMonth
                                    selectedDay = todayDay
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    tx3("Today", "আজ", "آج"),
                                    color = DmColors.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Monthly Calendar Card ────────────────────────────────────────────
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Month navigation header with Arabic, English, Bengali, Urdu names
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { goPrevMonth() }) {
                        Icon(
                            Icons.Outlined.ChevronLeft,
                            contentDescription = tx3("Previous month", "আগের মাস", "پچھلا مہینہ"),
                            tint = DmColors.primary
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = HijriDateHelper.monthsAr[monthIdx],
                                fontFamily = HijriArabicFont,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = DmColors.primary
                            )
                        }
                        Text(
                            text = "${HijriDateHelper.monthsEn[monthIdx]} $viewYear AH",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DmColors.textPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = HijriDateHelper.monthsBn[monthIdx],
                                fontSize = 11.sp,
                                color = DmColors.textMuted
                            )
                            Text("·", fontSize = 11.sp, color = DmColors.textMuted)
                            Text(
                                text = HijriDateHelper.monthsUr[monthIdx],
                                fontFamily = UrduDisplayFont,
                                fontSize = 12.sp,
                                color = DmColors.textMuted
                            )
                        }
                        Text(
                            text = gregRangeLabel,
                            fontSize = 10.5.sp,
                            color = DmColors.textSecondary
                        )
                    }
                    IconButton(onClick = { goNextMonth() }) {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = tx3("Next month", "পরের মাস", "اگلا مہینہ"),
                            tint = DmColors.primary
                        )
                    }
                }

                // Weekday headers
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdayHeaders.forEachIndexed { idx, label ->
                        val isFri = idx == 5
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = if (isUrdu) 11.sp else 11.sp,
                            fontWeight = if (isFri) FontWeight.Bold else FontWeight.Medium,
                            color = if (isFri) DmColors.statusSuccess else DmColors.textMuted,
                            maxLines = 1
                        )
                    }
                }

                HorizontalDivider(color = DmColors.borderColor, thickness = 0.7.dp)

                // Month day grid (LTR grid ordering so Sun..Sat stays intuitive across locales)
                val totalSlots = leadingBlanks + cells.size
                val rows = (totalSlots + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (c in 0 until 7) {
                                val slotIdx = r * 7 + c
                                val cellIdx = slotIdx - leadingBlanks
                                if (cellIdx !in cells.indices) {
                                    Spacer(modifier = Modifier.weight(1f).height(46.dp))
                                } else {
                                    val cell = cells[cellIdx]
                                    val isSelected = selectedDay == cell.day
                                    val hasEvent = cell.observances.isNotEmpty()
                                    val bg = when {
                                        cell.isToday -> DmColors.primary
                                        isSelected -> DmColors.primarySoft
                                        cell.isFriday -> DmColors.statusSuccess.copy(alpha = 0.09f)
                                        else -> Color.Transparent
                                    }
                                    val borderColor = when {
                                        cell.isToday -> DmColors.primary
                                        isSelected -> DmColors.primary.copy(alpha = 0.6f)
                                        cell.isFriday -> DmColors.statusSuccess.copy(alpha = 0.25f)
                                        else -> Color.Transparent
                                    }
                                    val dayColor = when {
                                        cell.isToday -> DmColors.onPrimaryColor
                                        cell.isFriday -> DmColors.statusSuccess
                                        else -> DmColors.textPrimary
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bg)
                                            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                                            .clickable { selectedDay = cell.day }
                                            .padding(vertical = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = cell.day.toString(),
                                            fontSize = 13.5.sp,
                                            fontWeight = if (cell.isToday || cell.isFriday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = dayColor
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = cell.gregorian.get(Calendar.DAY_OF_MONTH).toString(),
                                                fontSize = 9.sp,
                                                color = if (cell.isToday) DmColors.onPrimaryColor.copy(alpha = 0.8f) else DmColors.textMuted
                                            )
                                            if (hasEvent) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (cell.isToday) DmColors.accent else DmColors.statusWarning
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact legend
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(DmColors.primary))
                        Text(tx3("Today", "আজ", "آج"), fontSize = 10.5.sp, color = DmColors.textMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(DmColors.statusSuccess))
                        Text(tx3("Friday", "জুমুআ", "جمعہ"), fontSize = 10.5.sp, color = DmColors.textMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(DmColors.statusWarning))
                        Text(tx3("Islamic date", "ইসলামি তারিখ", "اسلامی دن"), fontSize = 10.5.sp, color = DmColors.textMuted)
                    }
                }

                // Selected day detail strip
                if (selectedCell != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = DmColors.surfaceSubtle,
                        border = BorderStroke(0.8.dp, DmColors.borderColor)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val gregStr = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(selectedCell.gregorian.time)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${selectedCell.day} ${
                                        when (lang) {
                                            "bn" -> HijriDateHelper.monthsBn[monthIdx]
                                            "ur" -> HijriDateHelper.monthsUr[monthIdx]
                                            else -> HijriDateHelper.monthsEn[monthIdx]
                                        }
                                    } $viewYear",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = DmColors.primary
                                )
                                if (selectedCell.isFriday) {
                                    DmStatusPill(
                                        text = tx3("Jumu'ah", "জুমুআ", "جمعۃ المبارک"),
                                        containerColor = DmColors.statusSuccess.copy(alpha = 0.14f),
                                        contentColor = DmColors.statusSuccess
                                    )
                                }
                            }
                            Text(gregStr, fontSize = 12.sp, color = DmColors.textSecondary)
                            selectedCell.observances.forEach { ev ->
                                Text(
                                    text = "• ${
                                        when (lang) {
                                            "bn" -> ev.titleBn
                                            "ur" -> ev.titleUr
                                            else -> ev.titleEn
                                        }
                                    }",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DmColors.statusWarning
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Important Dates This Month ───────────────────────────────────────
        if (monthObservances.isNotEmpty()) {
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tx3("Islamic Dates This Month", "এই মাসের গুরুত্বপূর্ণ তারিখ", "اس ماہ کے اہم اسلامی ایام"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = DmColors.textPrimary
                        )
                        DmStatusPill(
                            text = tx3("Estimated", "আনুমানিক", "متوقع"),
                            containerColor = DmColors.accentSoft,
                            contentColor = DmColors.statusWarning
                        )
                    }
                    monthObservances.forEach { ev ->
                        val greg = IslamicCalendarMath.hijriToGregorianCalendar(viewYear, ev.month, ev.day, offsetDays)
                        val gregDate = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(greg.time)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DmColors.surfaceSubtle)
                                .clickable { selectedDay = ev.day }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(DmColors.primarySoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ev.day.toString(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DmColors.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (lang) {
                                        "bn" -> ev.titleBn
                                        "ur" -> ev.titleUr
                                        else -> ev.titleEn
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DmColors.textPrimary
                                )
                                val note = when (lang) {
                                    "bn" -> ev.noteBn
                                    "ur" -> ev.noteUr
                                    else -> ev.noteEn
                                }
                                if (note.isNotBlank()) {
                                    Text(note, fontSize = 10.5.sp, color = DmColors.textMuted)
                                }
                            }
                            Text(
                                text = gregDate,
                                fontSize = 11.sp,
                                color = DmColors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // ── Manual Moon-Sighting Adjustment ──────────────────────────────────
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    tx3("Local Moon-Sighting Adjustment", "স্থানীয় চাঁদ দেখা অনুযায়ী সমন্বয়", "مقامی رویتِ ہلال کے مطابق ترمیم"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DmColors.textPrimary
                )
                Text(
                    tx3(
                        "Adjust by ±1 or ±2 days if your local moon sighting differs from the calculated calendar.",
                        "আপনার এলাকার চাঁদ দেখার সঙ্গে গাণিতিক তারিখের পার্থক্য থাকলে ±১ বা ±২ দিন সমন্বয় করুন।",
                        "اگر آپ کے علاقے کی رویتِ ہلال اور حسابی تاریخ میں فرق ہو تو ±1 یا ±2 دن کی ترمیم کریں۔"
                    ),
                    fontSize = 12.sp,
                    color = DmColors.textSecondary,
                    lineHeight = if (isUrdu) 22.sp else 17.sp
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
                                val updated = HijriDateHelper.todayTriple(delta)
                                viewYear = updated.first
                                viewMonth = updated.second
                                selectedDay = updated.third
                            },
                            label = {
                                Text(
                                    if (delta > 0) "+$delta" else "$delta",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // ── Accuracy Notice ──────────────────────────────────────────────────
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = DmColors.surfaceSubtle,
            border = BorderStroke(0.8.dp, DmColors.borderColor)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    tint = DmColors.statusWarning,
                    modifier = Modifier.size(18.dp).padding(top = 1.dp)
                )
                Text(
                    tx3(
                        "Calculated dates use the offline tabular Islamic civil calendar and may differ by 1–2 days from regional moon sighting. Religious observances (including Eid and Laylat al-Qadr) are shown as calculated estimates—always confirm officially with your local Islamic authority.",
                        "এই তারিখগুলো অফলাইন গাণিতিক ইসলামি নাগরিক ক্যালেন্ডার অনুযায়ী প্রদর্শিত, যা আঞ্চলিক চাঁদ দেখার সঙ্গে ১–২ দিন ভিন্ন হতে পারে। ঈদ ও লাইলাতুল কদরসহ সব তারিখ আনুমানিক—সর্বদা স্থানীয় ইসলামি কর্তৃপক্ষের সাথে নিশ্চিত করুন।",
                        "یہ تاریخیں آف لائن حسابی اسلامی کیلنڈر پر مبنی ہیں اور علاقائی رویتِ ہلال سے 1 تا 2 دن مختلف ہو سکتی ہیں۔ عید اور لیلۃ القدر سمیت تمام مواقع متوقع ہیں؛ ہمیشہ مقامی شرعی اتھارٹی سے تصدیق کریں۔"
                    ),
                    fontSize = 11.5.sp,
                    color = DmColors.textMuted,
                    lineHeight = if (isUrdu) 21.sp else 17.sp
                )
            }
        }
    }
}
