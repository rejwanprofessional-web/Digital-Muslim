package com.digitalmuslim.app

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class TajweedCategory(
    val codes: Set<Char>,
    val labelEn: String,
    val labelBn: String,
    val labelUr: String,
    val descEn: String,
    val descBn: String,
    val descUr: String,
    val lightColor: Color,
    val darkColor: Color
) {
    GHUNNAH(
        codes = setOf('g'),
        labelEn = "Ghunnah",
        labelBn = "গুন্নাহ",
        labelUr = "غنہ",
        descEn = "Nasalization (2 counts) on نّ or مّ",
        descBn = "নুন ও মীম মুশাদ্দাদে ২ আলিফ নাসিক্য ধ্বনি",
        descUr = "نون یا میم مشدد پر 2 حرکت غنہ",
        lightColor = Color(0xFF0E8A4E),
        darkColor = Color(0xFF4ADE80)
    ),
    IDGHAM_GHUNNAH(
        codes = setOf('a', 'w'),
        labelEn = "Idgham w/ Ghunnah",
        labelBn = "ইদগাম (গুন্নাহসহ)",
        labelUr = "ادغام مع الغنہ",
        descEn = "Merging with nasalization (incl. Shafawi)",
        descBn = "গুন্নাহসহ মিলিয়ে পড়া (ইদগামে শাফাওয়ীসহ)",
        descUr = "غنہ کے ساتھ ملا کر پڑھنا (شفوی سمیت)",
        lightColor = Color(0xFF0F766E),
        darkColor = Color(0xFF2DD4BF)
    ),
    IDGHAM_NO_GHUNNAH(
        codes = setOf('u', 'd', 'b'),
        labelEn = "Idgham (no Ghunnah)",
        labelBn = "ইদগাম (গুন্নাহ ছাড়া)",
        labelUr = "ادغام بلا غنہ",
        descEn = "Merging without nasalization (incl. Mutajanisayn / Mutaqaribayn)",
        descBn = "গুন্নাহ ছাড়া মিলিয়ে পড়া (মুতাযানিসাইন/মুতাকারিবাইনসহ)",
        descUr = "بغیر غنہ ملا کر پڑھنا",
        lightColor = Color(0xFF4F627A),
        darkColor = Color(0xFF94A3B8)
    ),
    IQLAB(
        codes = setOf('i'),
        labelEn = "Iqlab",
        labelBn = "ইকলাব",
        labelUr = "اقلاب",
        descEn = "Noon sakinah/tanween changed into light meem before ب",
        descBn = "ব-এর আগে নুন সাকিন/তানভীনকে মীমে পরিবর্তন",
        descUr = "ب سے پہلے نون ساکن/تنوین کو میم میں بدلنا",
        lightColor = Color(0xFF7C3AED),
        darkColor = Color(0xFFC084FC)
    ),
    IKHFA(
        codes = setOf('f', 'c'),
        labelEn = "Ikhfa",
        labelBn = "ইখফা",
        labelUr = "اخفاء",
        descEn = "Concealed nasal sound (incl. Ikhfa Shafawi)",
        descBn = "গোপন গুন্নাহসহ উচ্চারণ (ইখফা শাফাওয়ীসহ)",
        descUr = "اخفاء اور اخفائے شفوی",
        lightColor = Color(0xFFB45309),
        darkColor = Color(0xFFFBBF24)
    ),
    QALQALAH(
        codes = setOf('q'),
        labelEn = "Qalqalah",
        labelBn = "কলকলা",
        labelUr = "قلقلہ",
        descEn = "Echoing bounce on ق ط ب ج د with sukun",
        descBn = "সুকুনযুক্ত ক্ব, ত্ব, বা, জীম, দাল-এ প্রতিধ্বনি",
        descUr = "ق ط ب ج د ساکن پر گونج دار آواز",
        lightColor = Color(0xFFDC2626),
        darkColor = Color(0xFFF87171)
    ),
    MADD_NORMAL(
        codes = setOf('n'),
        labelEn = "Madd Asli (2)",
        labelBn = "মাদ্দে আসলি (২)",
        labelUr = "مدِ اصلی (2)",
        descEn = "Natural elongation (2 counts)",
        descBn = "স্বাভাবিক দীর্ঘ উচ্চারণ (২ হরকত)",
        descUr = "طبعی لمبائی (2 حرکات)",
        lightColor = Color(0xFF0284C7),
        darkColor = Color(0xFF38BDF8)
    ),
    MADD_OBLIGATORY(
        codes = setOf('o'),
        labelEn = "Madd Wajib/Jaiz",
        labelBn = "মাদ্দে ওয়াজিব/জায়েজ",
        labelUr = "مدِ واجب/جائز",
        descEn = "Connected or separated elongation (4–5 counts)",
        descBn = "মাদ্দে মুত্তাসিল বা মুনফাসিল (৪–৫ হরকত)",
        descUr = "مد متصل یا منفصل (4–5 حرکات)",
        lightColor = Color(0xFF1D4ED8),
        darkColor = Color(0xFF60A5FA)
    ),
    MADD_LONG(
        codes = setOf('m', 'p'),
        labelEn = "Madd Lazim/Arid",
        labelBn = "মাদ্দে লাজিম/আরিজ",
        labelUr = "مدِ لازم/عارض",
        descEn = "6-count necessary or 2/4/6-count pausing elongation",
        descBn = "৬ হরকত বা ওয়াকফকালীন দীর্ঘ মাদ্দ",
        descUr = "6 حرکات یا وقف پر عارضی مد",
        lightColor = Color(0xFFBE185D),
        darkColor = Color(0xFFF472B6)
    ),
    SILENT(
        codes = setOf('h', 'l', 's'),
        labelEn = "Silent / Wasl / Lam",
        labelBn = "নীরব / ওয়াসল / লাম",
        labelUr = "خاموش / وصل / لام شمسیہ",
        descEn = "Hamzat Wasl, Lam Shamsiyyah, and silent letters",
        descBn = "হামযাতুল ওয়াসল, লাম শামসিয়্যাহ ও অনুচ্চারিত হরফ",
        descUr = "ہمزۃ الوصل، لام شمسیہ اور خاموش حروف",
        lightColor = Color(0xFF7B8794),
        darkColor = Color(0xFF94A3B8)
    );

    fun colorFor(isDark: Boolean): Color = if (isDark) darkColor else lightColor

    fun titleFor(language: String): String = when (language) {
        "bn" -> labelBn
        "ur" -> labelUr
        else -> labelEn
    }

    fun descFor(language: String): String = when (language) {
        "bn" -> descBn
        "ur" -> descUr
        else -> descEn
    }
}

internal data class TajweedSpan(val rule: Char, val start: Int, val end: Int)
internal data class ParsedTajweedVerse(val plainText: String, val spans: List<TajweedSpan>)

internal object TajweedDataStore {
    private val codeToCategory: Map<Char, TajweedCategory> = buildMap {
        TajweedCategory.values().forEach { cat ->
            cat.codes.forEach { put(it, cat) }
        }
    }

    @Volatile
    private var cached: Map<String, String>? = null

    fun getRawMap(context: Context): Map<String, String> {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: loadAsset(context).also { cached = it }
        }
    }

    private fun loadAsset(context: Context): Map<String, String> {
        val map = HashMap<String, String>(6300)
        runCatching {
            context.assets.open("quran-uthmani-tajweed.txt").bufferedReader(Charsets.UTF_8).use { reader ->
                reader.forEachLine { line ->
                    if (line.isNotBlank() && line.first().isDigit()) {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) {
                            val key = "${parts[0]}:${parts[1]}"
                            map[key] = parts[2]
                        }
                    }
                }
            }
        }
        return map
    }

    /**
     * Proper stack parser supporting nested inline tags like [o[ُوٓ[s[اْ]‌ۚ].
     * Returns null if any tag is malformed or unclosed so caller falls back to uncolored text.
     */
    internal fun parseTaggedVerse(raw: String): ParsedTajweedVerse? {
        val plain = StringBuilder(raw.length)
        val stack = ArrayDeque<Pair<Char, Int>>()
        val spans = mutableListOf<TajweedSpan>()
        var i = 0
        val n = raw.length
        while (i < n) {
            val c = raw[i]
            if (c == '[') {
                var j = i + 1
                if (j < n && raw[j] in 'a'..'z') {
                    val code = raw[j]
                    j++
                    if (j < n && raw[j] == ':') {
                        j++
                        while (j < n && raw[j].isDigit()) j++
                    }
                    if (j < n && raw[j] == '[') {
                        stack.addLast(code to plain.length)
                        i = j + 1
                        continue
                    }
                }
                // Unrecognized/malformed tag -> abort to uncolored fallback
                return null
            } else if (c == ']' && stack.isNotEmpty()) {
                val (code, start) = stack.removeLast()
                val end = plain.length
                if (end > start && code in codeToCategory) {
                    spans.add(TajweedSpan(code, start, end))
                }
                i++
                continue
            } else if (c == ']') {
                return null
            }
            plain.append(c)
            i++
        }
        if (stack.isNotEmpty()) return null
        return ParsedTajweedVerse(plain.toString(), spans)
    }

    fun categoryFor(code: Char): TajweedCategory? = codeToCategory[code]

    /**
     * Appends a single Tajweed-annotated verse onto an AnnotatedString.Builder.
     * Uses identical font metrics on all spans so HarfBuzz preserves connected Arabic ligatures.
     * Falls back to uncolored fallbackText if verified annotations are absent or invalid.
     */
    fun appendVerse(
        builder: AnnotatedString.Builder,
        rawTagged: String?,
        fallbackText: String,
        isDark: Boolean
    ): Boolean {
        if (rawTagged.isNullOrBlank()) {
            builder.append(fallbackText)
            return false
        }
        val parsed = parseTaggedVerse(rawTagged)
        if (parsed == null) {
            builder.append(fallbackText)
            return false
        }
        val baseOffset = builder.length
        builder.append(parsed.plainText)
        // Apply outer spans first, then inner nested spans so inner rules take precedence cleanly
        val ordered = parsed.spans.sortedByDescending { it.end - it.start }
        ordered.forEach { span ->
            val cat = categoryFor(span.rule) ?: return@forEach
            val s = baseOffset + span.start
            val e = baseOffset + span.end
            if (s in baseOffset until e && e <= builder.length) {
                builder.addStyle(
                    style = SpanStyle(color = cat.colorFor(isDark)),
                    start = s,
                    end = e
                )
            }
        }
        return true
    }
}

@Composable
internal fun TajweedLegendStrip(
    isDark: Boolean,
    bgColor: Color,
    textColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val lang = LocalDmLanguage.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(0.7.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(TajweedCategory.values().toList()) { cat ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cat.colorFor(isDark).copy(alpha = if (isDark) 0.16f else 0.10f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(cat.colorFor(isDark))
                        )
                        Text(
                            text = cat.titleFor(lang),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TajweedLegendDialog(
    isDark: Boolean,
    onDismiss: () -> Unit
) {
    val lang = LocalDmLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tx3("Tajweed Color Legend", "তাজবীদ কালার লিজেন্ড", "تجوید رنگ کی رہنمائی"),
                fontWeight = FontWeight.Bold,
                color = DmColors.primary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tx3(
                        "Uthmani Tajweed annotations are sourced from Quran.com / AlQuran Cloud (CC BY 4.0). Verse 32:3 falls back to uncolored text due to an upstream markup issue.",
                        "উসমানী তাজবীদ টীকা Quran.com / AlQuran Cloud (CC BY 4.0) থেকে সংগৃহীত। যাচাইকৃত টীকা না থাকলে সাধারণ অরঙিন পাঠ দেখানো হয়।",
                        "عثمانی تجوید نشانات Quran.com / AlQuran Cloud (CC BY 4.0) سے حاصل کیے گئے ہیں۔ تصدیق شدہ نشانات دستیاب نہ ہونے پر سادہ متن دکھایا جاتا ہے۔"
                    ),
                    fontSize = 11.sp,
                    color = DmColors.textMuted,
                    lineHeight = 16.sp
                )
                HorizontalDivider(color = DmColors.borderColor)
                TajweedCategory.values().forEach { cat ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(cat.colorFor(isDark))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.titleFor(lang),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = cat.colorFor(isDark)
                            )
                            Text(
                                text = cat.descFor(lang),
                                fontSize = 11.sp,
                                color = DmColors.textSecondary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tx3("Close", "বন্ধ করুন", "بند کریں"))
            }
        }
    )
}
