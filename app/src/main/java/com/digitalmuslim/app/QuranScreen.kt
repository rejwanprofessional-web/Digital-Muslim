package com.digitalmuslim.app

import android.content.Context
import android.util.Xml
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.Layout
import kotlin.math.roundToInt
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import org.xmlpull.v1.XmlPullParser
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.withFrameNanos

private const val QURAN_BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
internal const val INDOPAK_BASMALA = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ"

/**
 * Aligns DigitalKhatt IndoPak Surah 1 (where Basmala is unnumbered and the final verse is
 * split into 6+7) to the standard Hafs/Kufi 1:1..1:7 numbering used by quran-uthmani.txt,
 * transliteration, translations (EN/BN/UR), and Tafsir Ibn Kathir. Surahs 2..114 match 1:1.
 */
internal fun hafsAlignedIndopakArabic(
    surah: Int,
    ayah: Int,
    lookupIndopak: (Int, Int) -> String
): String {
    if (surah != 1) return lookupIndopak(surah, ayah)
    return when (ayah) {
        1 -> INDOPAK_BASMALA
        in 2..6 -> lookupIndopak(1, ayah - 1)
        7 -> listOf(lookupIndopak(1, 6), lookupIndopak(1, 7))
            .filter { it.isNotBlank() }
            .joinToString(" ")
        else -> ""
    }
}

private data class QuranVerse(val surah: Int, val ayah: Int, val text: String, val indopakText: String)
private data class QuranSurah(val index: Int, val arabicName: String, val transliteration: String, val englishName: String, val verses: Int, val revelation: String, val start: Int)
private data class QuranJuz(val index: Int, val surah: Int, val ayah: Int)
private data class QuranData(val verses: List<QuranVerse>, val surahs: List<QuranSurah>, val juz: List<QuranJuz>)
private data class QuranReaderChunk(val surah: Int, val ayahs: List<QuranVerse>, val showHeader: Boolean)

private fun loadIndopakText(context: Context): Map<String, String> {
    val json = context.assets.open("quran-indopak.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    val root = JSONObject(json)
    val verses = mutableMapOf<String, String>()
    for (surah in 1..114) {
        val chapter = root.getJSONArray(surah.toString())
        for (i in 0 until chapter.length()) {
            val verse = chapter.getJSONObject(i)
            val chapterNumber = verse.getInt("chapter")
            val verseNumber = verse.getInt("verse")
            val text = verse.getString("text")
            require(chapterNumber == surah && verseNumber > 0 && text.isNotBlank()) { "Invalid IndoPak verse $surah at index $i" }
            require(verses.put("$chapterNumber:$verseNumber", text) == null) { "Duplicate IndoPak verse $chapterNumber:$verseNumber" }
        }
    }
    require(verses.size == 6236) { "IndoPak Quran integrity check failed" }
    return verses
}

private fun loadQuranData(context: Context): QuranData {
    val indopakTexts = loadIndopakText(context)
    val verses = mutableListOf<QuranVerse>()
    context.assets.open("quran-uthmani.txt").bufferedReader(Charsets.UTF_8).use { reader ->
        reader.forEachLine { line ->
            if (line.isNotBlank() && line.first().isDigit()) {
                val parts = line.split("|", limit = 3)
                if (parts.size == 3) {
                    val surah = parts[0].toIntOrNull()
                    val ayah = parts[1].toIntOrNull()
                    if (surah != null && ayah != null) verses += QuranVerse(surah, ayah, parts[2], indopakTexts["$surah:$ayah"] ?: error("Missing IndoPak verse $surah:$ayah"))
                }
            }
        }
    }
    val surahs = mutableListOf<QuranSurah>()
    val juz = mutableListOf<QuranJuz>()
    context.assets.open("quran-data.xml").use { input ->
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "sura" -> {
                        val index = parser.getAttributeValue(null, "index")?.toIntOrNull()
                        val count = parser.getAttributeValue(null, "ayas")?.toIntOrNull()
                        if (index != null && count != null) {
                            surahs += QuranSurah(index, parser.getAttributeValue(null, "name") ?: "",
                                parser.getAttributeValue(null, "tname") ?: "", parser.getAttributeValue(null, "ename") ?: "",
                                count, parser.getAttributeValue(null, "type") ?: "",
                                parser.getAttributeValue(null, "start")?.toIntOrNull() ?: 0)
                        }
                    }
                    "juz" -> {
                        val index = parser.getAttributeValue(null, "index")?.toIntOrNull()
                        val surah = parser.getAttributeValue(null, "sura")?.toIntOrNull()
                        val ayah = parser.getAttributeValue(null, "aya")?.toIntOrNull()
                        if (index != null && surah != null && ayah != null) juz += QuranJuz(index, surah, ayah)
                    }
                }
            }
            event = parser.next()
        }
    }
    require(verses.size == 6236 && surahs.size == 114 && juz.size == 30) { "Quran data integrity check failed" }
    return QuranData(verses, surahs.sortedBy { it.index }, juz.sortedBy { it.index })
}

private object QuranDataStore {
    @Volatile private var cached: QuranData? = null
    fun get(context: Context): QuranData {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: loadQuranData(context).also { cached = it }
        }
    }
}

@Composable
fun QuranScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dataResult by produceState<Result<QuranData>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { runCatching { QuranDataStore.get(context) } }
    }
    val data = dataResult?.getOrNull()
    var mode by rememberSaveable { mutableStateOf("Nazra") }
    var page by rememberSaveable { mutableStateOf("home") }
    var readerReturnPage by rememberSaveable { mutableStateOf("home") }
    var readerTitle by rememberSaveable { mutableStateOf("") }
    var readerStart by rememberSaveable { mutableIntStateOf(0) }
    var readerEnd by rememberSaveable { mutableIntStateOf(6235) }
    val readerPrefs = remember { context.getSharedPreferences("quran_reader", Context.MODE_PRIVATE) }
    val surahProgress = remember { mutableStateMapOf<Int, Int>().apply {
        (1..114).forEach { number -> put(number, readerPrefs.getInt("surah_progress_$number", 0)) }
    } }
    val juzProgress = remember { mutableStateMapOf<Int, Int>().apply {
        (1..30).forEach { number -> put(number, readerPrefs.getInt("juz_progress_$number", 0)) }
    } }
    var readingTheme by rememberSaveable { mutableStateOf(readerPrefs.getString("theme", "Paper") ?: "Paper") }
    var quranScript by rememberSaveable { mutableStateOf(readerPrefs.getString("script", "IndoPak") ?: "IndoPak") }
    var arabicFont by rememberSaveable { mutableStateOf((readerPrefs.getString("font", "Amiri") ?: "Amiri").let { if (it == "Naskh") "Amiri" else it }) }
    var arabicSize by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("font_size", 30f)) }
    var wordSpacing by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("word_spacing", 0f)) }
    var lineSpacing by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("line_spacing", 1.95f)) }
    var tajweedEnabled by rememberSaveable { mutableStateOf(readerPrefs.getBoolean("tajweed_enabled", false)) }
    var showTajweedLegend by rememberSaveable { mutableStateOf(readerPrefs.getBoolean("show_tajweed_legend", true)) }
    var showReaderSettings by rememberSaveable { mutableStateOf(false) }
    var showLandingTranslation by rememberSaveable { mutableStateOf(false) }
    var showHifzMushaf by rememberSaveable { mutableStateOf(false) }
    var landingTranslationSurah by rememberSaveable { mutableIntStateOf(1) }
    var landingTafsirTarget by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val tajweedMap by produceState<Map<String, String>>(initialValue = emptyMap(), tajweedEnabled, context) {
        if (tajweedEnabled) {
            value = withContext(Dispatchers.IO) { TajweedDataStore.getRawMap(context) }
        }
    }

    BackHandler(enabled = page != "home") {
        page = if (page == "reader") readerReturnPage else "home"
    }
    if (dataResult == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (data == null) {
        Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Quran data could not be loaded", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(dataResult?.exceptionOrNull()?.message ?: "The bundled Quran data failed its integrity check.")
        }
        return
    }

    val openSurah: (Int, String?) -> Unit = { number, title ->
        if (page != "reader") readerReturnPage = page
        val first = data.verses.indexOfFirst { it.surah == number }
        val last = data.verses.indexOfLast { it.surah == number }
        readerStart = first.coerceAtLeast(0)
        readerEnd = last.coerceAtLeast(readerStart)
        readerTitle = title ?: data.surahs.first { it.index == number }.transliteration
        page = "reader"
    }
    val openJuz: (Int) -> Unit = { number ->
        if (page != "reader") readerReturnPage = page
        val marker = data.juz.first { it.index == number }
        val first = data.verses.indexOfFirst { it.surah == marker.surah && it.ayah == marker.ayah }
        val next = data.juz.firstOrNull { it.index == number + 1 }
        val last = if (next == null) data.verses.lastIndex else
            data.verses.indexOfFirst { it.surah == next.surah && it.ayah == next.ayah } - 1
        readerStart = first.coerceAtLeast(0)
        readerEnd = last.coerceAtLeast(readerStart)
        readerTitle = "Juz $number"
        page = "reader"
    }

    if (showReaderSettings) {
        QuranReaderSettingsDialog(
            theme = readingTheme, script = quranScript, font = arabicFont, fontSize = arabicSize,
            onTheme = { readingTheme = it; readerPrefs.edit().putString("theme", it).apply() },
            onScript = { quranScript = it; readerPrefs.edit().putString("script", it).apply() },
            onFont = { arabicFont = it; readerPrefs.edit().putString("font", it).apply() },
            onFontSize = { arabicSize = it; readerPrefs.edit().putFloat("font_size", it).apply() },
            wordSpacing = wordSpacing, lineSpacing = lineSpacing,
            onWordSpacing = { wordSpacing = it; readerPrefs.edit().putFloat("word_spacing", it).apply() },
            onLineSpacing = { lineSpacing = it; readerPrefs.edit().putFloat("line_spacing", it).apply() },
            tajweedEnabled = tajweedEnabled,
            onTajweedEnabled = {
                tajweedEnabled = it
                readerPrefs.edit().putBoolean("tajweed_enabled", it).apply()
            },
            showTajweedLegend = showTajweedLegend,
            onShowTajweedLegend = {
                showTajweedLegend = it
                readerPrefs.edit().putBoolean("show_tajweed_legend", it).apply()
            },
            onDismiss = { showReaderSettings = false }
        )
    }

    when (page) {
        "surahs" -> SurahIndexScreen(modifier, data.surahs, mode, surahProgress, onBack = { page = "home" }, onSelect = { openSurah(it, null) })
        "juz" -> JuzIndexScreen(modifier, data, juzProgress, onBack = { page = "home" }, onSelect = openJuz)
        "reader" -> {
            val endExclusive = (readerEnd + 1).coerceIn((readerStart + 1).coerceAtMost(data.verses.size), data.verses.size)
            val selectedVerses = data.verses.subList(readerStart.coerceIn(0, data.verses.size - 1), endExclusive)
            val selectedSurahNumber = selectedVerses.firstOrNull()?.surah
            val navigationSurah = selectedSurahNumber?.takeIf {
                !readerTitle.startsWith("Juz ") && readerTitle != "Ayat al-Kursi"
            }?.let { number -> data.surahs.firstOrNull { it.index == number } }
            val navigationJuz = readerTitle.removePrefix("Juz ").toIntOrNull()?.takeIf { it in 1..30 }
            val progressKey = navigationJuz?.let { -it } ?: navigationSurah?.index
            QuranReaderScreen(
                modifier, readerTitle, mode, selectedVerses, data.surahs, readingTheme, quranScript, arabicFont,
                arabicSize, wordSpacing, lineSpacing,
                tajweedEnabled = tajweedEnabled,
                showTajweedLegend = showTajweedLegend,
                tajweedMap = tajweedMap,
                onToggleTajweedLegend = {
                    val next = !showTajweedLegend
                    showTajweedLegend = next
                    readerPrefs.edit().putBoolean("show_tajweed_legend", next).apply()
                },
                allVerses = data.verses,
                onSettings = { showReaderSettings = true }, onBack = { page = "home" },
                navigationSurah = navigationSurah,
                navigationJuz = navigationJuz,
                progressAyah = navigationSurah?.let { surahProgress[it.index] ?: 0 } ?: navigationJuz?.let { juzProgress[it] ?: 0 } ?: 0,
                progressTotal = navigationSurah?.verses ?: selectedVerses.size,
                savedScrollIndex = progressKey?.let { readerPrefs.getInt("reader_scroll_index_$it", 0) } ?: 0,
                savedScrollOffset = progressKey?.let { readerPrefs.getInt("reader_scroll_offset_$it", 0) } ?: 0,
                onScrollPosition = { key, index, offset ->
                    readerPrefs.edit().putInt("reader_scroll_index_$key", index)
                        .putInt("reader_scroll_offset_$key", offset).apply()
                },
                onProgress = { key, value ->
                    if (key > 0) {
                        if (value > (surahProgress[key] ?: 0)) {
                            surahProgress[key] = value
                            readerPrefs.edit().putInt("surah_progress_$key", value).apply()
                        }
                    } else {
                        val n = -key
                        if (value > (juzProgress[n] ?: 0)) {
                            juzProgress[n] = value
                            readerPrefs.edit().putInt("juz_progress_$n", value).apply()
                        }
                    }
                },
                onResetProgress = {
                    if (navigationSurah != null) {
                        val n = navigationSurah.index
                        surahProgress[n] = 0
                        readerPrefs.edit().putInt("surah_progress_$n", 0)
                            .remove("reader_scroll_index_$n").remove("reader_scroll_offset_$n")
                            .remove("surah_scroll_index_$n").remove("surah_scroll_offset_$n").apply()
                    } else if (navigationJuz != null) {
                        juzProgress[navigationJuz] = 0
                        val key = -navigationJuz
                        readerPrefs.edit().putInt("juz_progress_$navigationJuz", 0)
                            .remove("reader_scroll_index_$key").remove("reader_scroll_offset_$key").apply()
                    }
                },
                onPreviousSurah = { number -> if (number >= 1) openSurah(number, null) },
                onNextSurah = { number -> if (number <= 114) openSurah(number, null) }
            )
        }
        else -> QuranLandingScreen(modifier, mode,
            tajweedEnabled = tajweedEnabled,
            onTajweedMode = { enabled ->
                tajweedEnabled = enabled
                readerPrefs.edit().putBoolean("tajweed_enabled", enabled).apply()
            },
            onMode = {
                mode = it
                if (it == "Hifz") {
                    showHifzMushaf = true
                } else {
                    page = "surahs"
                }
            },
            onSurahs = { page = "surahs" }, onJuz = { page = "juz" },
            onQuickSurah = { openSurah(it, null) },
            onAyatKursi = {
                val index = data.verses.indexOfFirst { it.surah == 2 && it.ayah == 255 }
                readerReturnPage = page
                readerStart = index; readerEnd = index; readerTitle = "Ayat al-Kursi"; page = "reader"
            },
            onOpenTranslation = {
                landingTranslationSurah = 1
                showLandingTranslation = true
            })
    }
    if (showHifzMushaf) {
        HifzMushafDialog(onDismiss = { showHifzMushaf = false })
    }
    if (showLandingTranslation) {
        val landingFont = if (quranScript == "IndoPak") FontFamily(Font(R.font.digitalkhatt_indopak))
            else FontFamily(Font(R.font.amiri_regular))
        val landingVerseMap = remember(data.verses) { data.verses.associateBy { "${it.surah}:${it.ayah}" } }
        val landingSurahMap = remember(data.surahs) { data.surahs.associateBy { it.index } }
        val bgCol = if (readingTheme == "Night") DmBrandColors.DarkBackground else DmColors.background
        val txtCol = if (readingTheme == "Night") DmBrandColors.DarkMainText else DmColors.textPrimary
        val accCol = if (readingTheme == "Night") Color(0xFF8FB4EE) else DmColors.primary
        QuranTranslationDialog(
            initialSurah = landingTranslationSurah,
            surahList = data.surahs.map { it.index to it.transliteration },
            getSurahArabicName = { landingSurahMap[it]?.arabicName.orEmpty() },
            getSurahTotalAyahs = { landingSurahMap[it]?.verses ?: 0 },
            getAyahArabic = { s, a ->
                val v = landingVerseMap["$s:$a"]
                if (v == null) "" else if (quranScript == "IndoPak") {
                    hafsAlignedIndopakArabic(s, a) { ss, aa -> landingVerseMap["$ss:$aa"]?.indopakText.orEmpty() }
                } else if (v.ayah == 1 && v.surah != 1 && v.surah != 9) {
                    v.text.removePrefix(QURAN_BASMALA).trimStart()
                } else {
                    v.text
                }
            },
            arabicFontFamily = landingFont,
            readingBg = bgCol,
            readingText = txtCol,
            readingAccent = accCol,
            onOpenTafsir = { s, a -> landingTafsirTarget = s to a },
            onPreviousSurah = { landingTranslationSurah = it },
            onNextSurah = { landingTranslationSurah = it },
            onDismiss = { showLandingTranslation = false }
        )
    }
    landingTafsirTarget?.let { (s, a) ->
        val sMeta = data.surahs.firstOrNull { it.index == s }
        if (sMeta != null) {
            val landingFont = if (quranScript == "IndoPak") FontFamily(Font(R.font.digitalkhatt_indopak))
                else FontFamily(Font(R.font.amiri_regular))
            val landingVerseMap = remember(data.verses) { data.verses.associateBy { "${it.surah}:${it.ayah}" } }
            val bgCol = if (readingTheme == "Night") DmBrandColors.DarkBackground else DmColors.background
            val txtCol = if (readingTheme == "Night") DmBrandColors.DarkMainText else DmColors.textPrimary
            val accCol = if (readingTheme == "Night") Color(0xFF8FB4EE) else DmColors.primary
            TafsirIbnKathirDialog(
                surahNumber = s,
                surahArabicName = sMeta.arabicName,
                surahTransliteration = sMeta.transliteration,
                surahTotalAyahs = sMeta.verses,
                initialAyah = a,
                getAyahArabic = { ayahNum ->
                    hafsAlignedIndopakArabic(s, ayahNum) { ss, aa -> landingVerseMap["$ss:$aa"]?.indopakText.orEmpty() }
                },
                arabicFontFamily = FontFamily(Font(R.font.digitalkhatt_indopak)),
                readingBg = bgCol,
                readingText = txtCol,
                readingAccent = accCol,
                onDismiss = { landingTafsirTarget = null }
            )
        }
    }
}

@Composable
private fun QuranLandingScreen(
    modifier: Modifier,
    mode: String,
    tajweedEnabled: Boolean,
    onTajweedMode: (Boolean) -> Unit,
    onMode: (String) -> Unit,
    onSurahs: () -> Unit,
    onJuz: () -> Unit,
    onQuickSurah: (Int) -> Unit,
    onAyatKursi: () -> Unit,
    onOpenTranslation: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val quick = listOf(
        "Ayat al-Kursi" to onAyatKursi,
        "Ya-Sin" to { onQuickSurah(36) },
        "Al-Kahf" to { onQuickSurah(18) },
        "Al-Mulk" to { onQuickSurah(67) },
        "Al-Waqi'ah" to { onQuickSurah(56) }
    )
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DmSpacing.ScreenHorizontal,
            end = DmSpacing.ScreenHorizontal,
            top = DmSpacing.ScreenVertical,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editorial Islamic manuscript header card with subtle double border
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = DmColors.surface,
                border = BorderStroke(1.dp, DmColors.accent.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(5.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DmColors.surfaceSubtle,
                        border = BorderStroke(0.75.dp, DmColors.accent.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            DmGeometricOrnament(
                                modifier = Modifier.matchParentSize(),
                                color = DmColors.accent.copy(alpha = 0.14f)
                            )
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "القرآن الكريم",
                                    fontSize = 42.sp,
                                    color = DmColors.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily(Font(R.font.reem_kufi_variable)),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                                Text(
                                    "THE NOBLE QURAN",
                                    fontSize = 10.5.sp,
                                    letterSpacing = 2.4.sp,
                                    color = DmColors.accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    tx3(
                                        "IndoPak Default · Tajweed · Tafsir Ibn Kathir",
                                        "ইন্দোপাক ডিফল্ট · তাজবীদ · তাফসীর ইবনে কাসীর",
                                        "انڈوپاک · تجوید · تفسیر ابنِ کثیر"
                                    ),
                                    fontSize = 11.5.sp,
                                    color = DmColors.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            DmManuscriptDivider()
        }
        item {
            DmSectionHeader(title = tx3("Quran Display Style", "কুরআন পাঠের ধরন", "قرآن پڑھنے کا انداز"))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = { onTajweedMode(false) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = if (!tajweedEnabled) DmColors.primarySoft else DmColors.surface,
                    border = BorderStroke(
                        if (!tajweedEnabled) 1.5.dp else 1.dp,
                        if (!tajweedEnabled) DmColors.primary else DmColors.borderColor
                    )
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.MenuBook,
                                contentDescription = null,
                                tint = if (!tajweedEnabled) DmColors.primary else DmColors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                tx3("Standard Quran", "সাধারণ কুরআন", "عام قرآن"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (!tajweedEnabled) DmColors.primary else DmColors.textPrimary
                            )
                        }
                        Text(
                            tx3("IndoPak script (Default)", "ইন্দোপাক লিপি (ডিফল্ট)", "انڈوپاک رسم الخط"),
                            fontSize = 10.5.sp,
                            color = DmColors.textMuted
                        )
                    }
                }
                Surface(
                    onClick = { onTajweedMode(true) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = if (tajweedEnabled) DmColors.primarySoft else DmColors.surface,
                    border = BorderStroke(
                        if (tajweedEnabled) 1.5.dp else 1.dp,
                        if (tajweedEnabled) DmColors.primary else DmColors.borderColor
                    )
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = if (tajweedEnabled) DmColors.primary else DmColors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                tx3("Tajweed Color", "তাজবীদ কালার", "تجوید رنگین"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (tajweedEnabled) DmColors.primary else DmColors.textPrimary
                            )
                        }
                        Text(
                            tx3("Verified Uthmani Tajweed", "যাচাইকৃত উসমানী তাজবীদ", "تصدیق شدہ عثمانی تجوید"),
                            fontSize = 10.5.sp,
                            color = DmColors.textMuted
                        )
                    }
                }
            }
        }
        item {
            DmCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = DmColors.accent.copy(alpha = 0.36f),
                onClick = onOpenTranslation
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 15.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DmIconBadge(
                        icon = Icons.Outlined.Translate,
                        size = 40.dp,
                        iconSize = 20.dp,
                        containerColor = DmColors.primarySoft,
                        tint = DmColors.primary
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            tx3("Arabic + Translation", "আরবি + অনুবাদ", "عربی + ترجمہ"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = DmColors.textPrimary
                        )
                        Text(
                            tx3(
                                "Bengali · English · Urdu · Verified translators · Offline cache",
                                "বাংলা · English · اردو · যাচাইকৃত অনুবাদক · অফলাইন ক্যাশ",
                                "اردو · বাংলা · English · مستند تراجم · آف لائن کیش"
                            ),
                            fontSize = 11.sp,
                            color = DmColors.textMuted
                        )
                    }
                    DmStatusPill(
                        text = tx3("Read", "পড়ুন", "پڑھیں"),
                        containerColor = DmColors.primarySoft,
                        contentColor = DmColors.primary
                    )
                }
            }
        }
        item {
            DmSectionHeader(title = tx3("Choose your reading mode", "পড়ার মোড নির্বাচন করুন", "پڑھنے کا طریقہ منتخب کریں"))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ReadingModeCard(tx3("Nazra Quran", "নাজেরা কুরআন", "ناظرہ قرآن"), tx3("Continuous reading", "ধারাবাহিক পড়া", "مسلسل تلاوت"), Icons.Outlined.MenuBook, Modifier.weight(1f)) { onMode("Nazra") }
                ReadingModeCard(tx3("Hifz Quran", "হিফজ কুরআন", "حفظ قرآن"), tx3("15-line IndoPak Mushaf", "১৫-লাইন IndoPak মুসহাফ", "۱۵ سطری IndoPak مصحف"), Icons.Outlined.Book, Modifier.weight(1f)) { onMode("Hifz") }
            }
        }
        item {
            DmSectionHeader(title = "Quick Access")
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                items(quick) { item ->
                    AssistChip(
                        onClick = item.second,
                        label = { Text(item.first, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                    )
                }
            }
        }
        item {
            DmManuscriptDivider()
        }
        item {
            DmSectionHeader(
                title = "Browse Quran",
                subtitle = "Select by chapter or section"
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Distinct Card 1: Surah (Hero primary editorial identity)
                SurahBrowseCard(
                    modifier = Modifier.weight(1f),
                    onClick = onSurahs
                )
                // Distinct Card 2: Para / Juz (Parchment/accent editorial identity)
                JuzBrowseCard(
                    modifier = Modifier.weight(1f),
                    onClick = onJuz
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "IndoPak text: DigitalKhatt · MIT licence",
                    fontSize = 11.sp,
                    color = DmColors.primary,
                    modifier = Modifier.clickable { uriHandler.openUri("https://github.com/DigitalKhatt/digitalkhatt-js") }
                )
                Text(
                    "Uthmani text: Tanzil Project · CC BY 3.0. Font: DigitalKhatt · SIL OFL 1.1.",
                    fontSize = 10.sp,
                    color = DmColors.textMuted
                )
            }
        }
    }
}

@Composable
private fun ReadingModeCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    DmCard(
        modifier = modifier,
        borderColor = DmColors.borderStrong,
        onClick = onClick
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DmIconBadge(icon = icon, size = 38.dp, iconSize = 20.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = DmColors.textPrimary)
                Text(subtitle, fontSize = 11.5.sp, color = DmColors.textMuted)
            }
        }
    }
}

@Composable
private fun SurahBrowseCard(modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(148.dp),
        shape = RoundedCornerShape(20.dp),
        color = DmColors.heroContainer,
        border = BorderStroke(1.dp, DmColors.accent.copy(alpha = 0.34f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DmGeometricLattice(
                modifier = Modifier.matchParentSize(),
                color = DmColors.accent.copy(alpha = 0.16f),
                alignRight = true
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "CHAPTERS",
                        color = DmColors.accent,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = "سُورَة",
                        fontFamily = FontFamily(Font(R.font.amiri_regular)),
                        color = DmColors.accent,
                        fontSize = 24.sp,
                        lineHeight = 26.sp
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Surah",
                        color = DmColors.onHero,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "114 chapters",
                        color = DmColors.onHeroMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun JuzBrowseCard(modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(148.dp),
        shape = RoundedCornerShape(20.dp),
        color = DmColors.surface,
        border = BorderStroke(1.2.dp, DmColors.accent.copy(alpha = 0.45f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DmGeometricLattice(
                modifier = Modifier.matchParentSize(),
                color = DmColors.primary.copy(alpha = 0.11f),
                alignRight = true
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "SECTIONS",
                        color = DmColors.primary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = "الْجُزْء",
                        fontFamily = FontFamily(Font(R.font.amiri_regular)),
                        color = DmColors.primary,
                        fontSize = 24.sp,
                        lineHeight = 26.sp
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Para / Juz",
                        color = DmColors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "30 sections",
                        color = DmColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SurahIndexScreen(modifier: Modifier, surahs: List<QuranSurah>, mode: String, progress: Map<Int, Int>, onBack: () -> Unit, onSelect: (Int) -> Unit) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back") }
            Column {
                Text("Choose a Surah", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text("$mode reading · 114 Surahs", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(surahs, key = { it.index }) { surah ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(surah.index) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = .09f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Text(surah.index.toString(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(surah.transliteration, fontWeight = FontWeight.SemiBold)
                            Text("${surah.englishName} · ${surah.verses} Ayahs · ${surah.revelation}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val readAyah = (progress[surah.index] ?: 0).coerceIn(0, surah.verses)
                            if (readAyah > 0) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LinearProgressIndicator(progress = { readAyah.toFloat() / surah.verses.coerceAtLeast(1) }, modifier = Modifier.weight(1f).height(4.dp))
                                    Text("${(readAyah * 100 / surah.verses)}%", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        Text(surah.arabicName, fontSize = 25.sp, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily(Font(R.font.amiri_regular)), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun JuzIndexScreen(modifier: Modifier, data: QuranData, progress: Map<Int, Int>, onBack: () -> Unit, onSelect: (Int) -> Unit) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back") }
            Column {
                Text("Choose a Para / Juz", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text("30 sections of the Quran", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items((1..30).toList()) { number ->
                val marker = data.juz.first { it.index == number }
                val start = data.verses.indexOfFirst { it.surah == marker.surah && it.ayah == marker.ayah }.coerceAtLeast(0)
                val next = data.juz.firstOrNull { it.index == number + 1 }
                val end = if (next == null) data.verses.lastIndex else (data.verses.indexOfFirst { it.surah == next.surah && it.ayah == next.ayah } - 1).coerceAtLeast(start)
                val total = end - start + 1
                val read = (progress[number] ?: 0).coerceIn(0, total)
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(number) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(number.toString().padStart(2, '0'), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text("Juz $number", fontWeight = FontWeight.SemiBold)
                                Text("$total Ayahs", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("الْجُزْءُ $number", fontFamily = FontFamily(Font(R.font.amiri_regular)), color = MaterialTheme.colorScheme.primary, fontSize = 21.sp)
                        }
                        if (read > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(progress = { read.toFloat() / total.coerceAtLeast(1) }, modifier = Modifier.weight(1f).height(4.dp))
                            Text("${read * 100 / total.coerceAtLeast(1)}%", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun QuranReaderSettingsDialog(
    theme: String, script: String, font: String, fontSize: Float, onTheme: (String) -> Unit,
    onScript: (String) -> Unit, onFont: (String) -> Unit, onFontSize: (Float) -> Unit,
    wordSpacing: Float, lineSpacing: Float,
    onWordSpacing: (Float) -> Unit, onLineSpacing: (Float) -> Unit,
    tajweedEnabled: Boolean, onTajweedEnabled: (Boolean) -> Unit,
    showTajweedLegend: Boolean, onShowTajweedLegend: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tx3("Reading appearance", "পড়ার সেটিংস", "تلاوت کی ترتیبات")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tx3("Display style", "প্রদর্শন ধরন", "قرآن کا انداز"), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !tajweedEnabled,
                        onClick = { onTajweedEnabled(false) },
                        label = { Text(tx3("Standard", "সাধারণ", "عام"), fontSize = 11.5.sp) }
                    )
                    FilterChip(
                        selected = tajweedEnabled,
                        onClick = { onTajweedEnabled(true) },
                        label = { Text(tx3("Tajweed Color", "তাজবীদ কালার", "تجوید رنگین"), fontSize = 11.5.sp) }
                    )
                }
                if (tajweedEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tx3("Show Tajweed legend", "তাজবীদ লিজেন্ড দেখান", "تجوید رہنمائی دکھائیں"), fontSize = 12.sp)
                        Switch(checked = showTajweedLegend, onCheckedChange = onShowTajweedLegend)
                    }
                    Text(
                        tx3(
                            "Uses verified Uthmani Tajweed annotations (CC BY 4.0). IndoPak stays default in Standard mode.",
                            "যাচাইকৃত উসমানী তাজবীদ টীকা ব্যবহৃত হচ্ছে। সাধারণ মোডে ইন্দোপাক ডিফল্ট থাকে।",
                            "تصدیق شدہ عثمانی تجوید نشانات استعمال ہو رہے ہیں۔ عام موڈ میں انڈوپاک ہی رہتا ہے۔"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
                Text("Page theme", fontWeight = FontWeight.SemiBold)
                listOf("Paper", "White", "Sepia", "Green", "Night").chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { option ->
                            FilterChip(selected = theme == option, onClick = { onTheme(option) }, label = { Text(option, fontSize = 11.sp) })
                        }
                    }
                }
                HorizontalDivider()
                if (!tajweedEnabled) {
                    Text("Quran script", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("IndoPak", "Uthmani").forEach { option ->
                            FilterChip(selected = script == option, onClick = { onScript(option) }, label = { Text(option) })
                        }
                    }
                    HorizontalDivider()
                }
                if (!tajweedEnabled && script == "IndoPak") {
                    Text("Compatible DigitalKhatt IndoPak font is applied automatically.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Arabic font style", fontWeight = FontWeight.SemiBold)
                    listOf("Amiri", "Scheherazade", "System Arabic", "System Sans").forEach { option ->
                        Row(Modifier.fillMaxWidth().clickable { onFont(option) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = font == option, onClick = { onFont(option) })
                            Text(when (option) {
                                "Amiri" -> "Amiri · Classical Naskh"
                                "Scheherazade" -> "Scheherazade New · Naskh"
                                "System Arabic" -> "Device Arabic"
                                else -> "System Sans"
                            })
                        }
                    }
                }
                HorizontalDivider()
                Text("Arabic text size · ${fontSize.toInt()} sp", fontWeight = FontWeight.SemiBold)
                Slider(value = fontSize, onValueChange = onFontSize, valueRange = 22f..44f, steps = 10)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Small", fontSize = 11.sp)
                    Text("Large", fontSize = 11.sp)
                }
                HorizontalDivider()
                Text("Word spacing · ${wordSpacing.toInt() + 1}", fontWeight = FontWeight.SemiBold)
                Slider(value = wordSpacing, onValueChange = onWordSpacing, valueRange = 0f..3f, steps = 2)
                Text("Line spacing · ${"%.2f".format(lineSpacing)}", fontWeight = FontWeight.SemiBold)
                Slider(value = lineSpacing, onValueChange = onLineSpacing, valueRange = 1.5f..2.4f, steps = 8)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun QuranReaderScreen(
    modifier: Modifier, title: String, mode: String, verses: List<QuranVerse>,
    surahs: List<QuranSurah>, readingTheme: String, quranScript: String, arabicFont: String, arabicSize: Float,
    wordSpacing: Float, lineSpacing: Float,
    tajweedEnabled: Boolean,
    showTajweedLegend: Boolean,
    tajweedMap: Map<String, String>,
    onToggleTajweedLegend: () -> Unit,
    allVerses: List<QuranVerse>,
    onSettings: () -> Unit, onBack: () -> Unit,
    navigationSurah: QuranSurah?, navigationJuz: Int?, progressAyah: Int, progressTotal: Int,
    savedScrollIndex: Int, savedScrollOffset: Int,
    onScrollPosition: (Int, Int, Int) -> Unit,
    onProgress: (Int, Int) -> Unit, onResetProgress: () -> Unit,
    onPreviousSurah: (Int) -> Unit, onNextSurah: (Int) -> Unit
) {
    val palette = when (readingTheme) {
        "Night" -> Triple(DmBrandColors.DarkBackground, DmBrandColors.DarkMainText, Color(0xFF8FB4EE))
        "Sepia" -> Triple(Color(0xFFF1E4C8), Color(0xFF493B2A), Color(0xFF80613A))
        "Green" -> Triple(Color(0xFFE7F0E5), Color(0xFF263D2B), Color(0xFF356B48))
        "White" -> Triple(DmBrandColors.CardSurface, DmBrandColors.PrimaryText, DmBrandColors.PrimaryBlue)
        else -> Triple(DmBrandColors.MainBackground, DmBrandColors.PrimaryText, DmBrandColors.PrimaryBlue)
    }
    val isDarkReading = readingTheme == "Night"
    val effectiveScript = if (tajweedEnabled) "Uthmani" else quranScript
    val arabicFamily = if (effectiveScript == "IndoPak") FontFamily(Font(R.font.digitalkhatt_indopak)) else when (arabicFont) {
        "Amiri" -> FontFamily(Font(R.font.amiri_regular))
        "Scheherazade" -> FontFamily(Font(R.font.scheherazade_new_regular))
        "System Sans" -> FontFamily.SansSerif
        "System Arabic" -> FontFamily.Default
        else -> FontFamily(Font(R.font.amiri_regular))
    }
    val surahByIndex = remember(surahs) { surahs.associateBy { it.index } }
    val verseByKey = remember(allVerses) { allVerses.associateBy { "${it.surah}:${it.ayah}" } }
    val groups = remember(verses) {
        verses.groupBy { it.surah }.flatMap { (surahNumber, surahAyahs) ->
            surahAyahs.chunked(12).mapIndexed { index, chunk -> QuranReaderChunk(surahNumber, chunk, index == 0) }
        }
    }
    val listState = rememberLazyListState()
    var isNavigating by remember { mutableStateOf(false) }
    var showResetProgressDialog by remember { mutableStateOf(false) }
    var resetProgressSignal by remember { mutableIntStateOf(0) }
    var tafsirTarget by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var translationSurah by remember { mutableStateOf<Int?>(null) }
    var showTajweedLegendDialog by remember { mutableStateOf(false) }

    LaunchedEffect(title, verses.firstOrNull()?.surah, verses.firstOrNull()?.ayah, savedScrollIndex, savedScrollOffset) {
        isNavigating = true
        val hasSavedPosition = navigationSurah != null || navigationJuz != null
        val restoreIndex = if (hasSavedPosition) savedScrollIndex.coerceIn(0, (groups.size - 1).coerceAtLeast(0)) else 0
        listState.scrollToItem(restoreIndex, if (hasSavedPosition) savedScrollOffset.coerceAtLeast(0) else 0)
        withFrameNanos { }
        withFrameNanos { }
        isNavigating = false
    }
    LaunchedEffect(navigationSurah?.index, navigationJuz, groups) {
        if (navigationSurah == null && navigationJuz == null) return@LaunchedEffect
        val progressKey = navigationJuz?.let { -it } ?: navigationSurah!!.index
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.layoutInfo.visibleItemsInfo.lastOrNull { it.index in groups.indices },
                listState.layoutInfo.viewportEndOffset
            )
        }.collect { (scrolling, lastVisibleItem, viewportEnd) ->
            if (scrolling && lastVisibleItem != null && lastVisibleItem.size > 0) {
                val chunk = groups[lastVisibleItem.index]
                val visibleFraction = ((viewportEnd - lastVisibleItem.offset).toFloat() / lastVisibleItem.size)
                    .coerceIn(0f, 1f)
                val verseOffset = (visibleFraction * chunk.ayahs.size).toInt()
                    .coerceIn(0, chunk.ayahs.lastIndex)
                val visibleVerse = chunk.ayahs[verseOffset]
                val value = if (navigationJuz != null) verses.indexOfFirst { it.surah == visibleVerse.surah && it.ayah == visibleVerse.ayah } + 1 else visibleVerse.ayah
                onProgress(progressKey, value)
            }
        }
    }
    LaunchedEffect(navigationSurah?.index, navigationJuz) {
        if (navigationSurah == null && navigationJuz == null) return@LaunchedEffect
        val progressKey = navigationJuz?.let { -it } ?: navigationSurah!!.index
        snapshotFlow {
            Triple(listState.isScrollInProgress, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }.collect { (scrolling, index, offset) ->
            if (scrolling) onScrollPosition(progressKey, index, offset)
        }
    }
    LaunchedEffect(resetProgressSignal) {
        if (resetProgressSignal > 0) listState.scrollToItem(0)
    }

    // Tafsir Ibn Kathir Full-Screen Reader Dialog
    tafsirTarget?.let { (tSurah, tAyah) ->
        val sMeta = surahByIndex[tSurah]
        if (sMeta != null) {
            TafsirIbnKathirDialog(
                surahNumber = tSurah,
                surahArabicName = sMeta.arabicName,
                surahTransliteration = sMeta.transliteration,
                surahTotalAyahs = sMeta.verses,
                initialAyah = tAyah,
                getAyahArabic = { ayahNum ->
                    hafsAlignedIndopakArabic(tSurah, ayahNum) { ss, aa -> verseByKey["$ss:$aa"]?.indopakText.orEmpty() }
                },
                arabicFontFamily = FontFamily(Font(R.font.digitalkhatt_indopak)),
                readingBg = palette.first,
                readingText = palette.second,
                readingAccent = palette.third,
                onDismiss = { tafsirTarget = null }
            )
        }
    }

    translationSurah?.let { tSurah ->
        QuranTranslationDialog(
            initialSurah = tSurah,
            surahList = surahs.map { it.index to it.transliteration },
            getSurahArabicName = { surahByIndex[it]?.arabicName.orEmpty() },
            getSurahTotalAyahs = { surahByIndex[it]?.verses ?: 0 },
            getAyahArabic = { s, a ->
                val v = verseByKey["$s:$a"]
                if (v == null) "" else if (effectiveScript == "IndoPak") {
                    hafsAlignedIndopakArabic(s, a) { ss, aa -> verseByKey["$ss:$aa"]?.indopakText.orEmpty() }
                } else if (v.ayah == 1 && v.surah != 1 && v.surah != 9) {
                    v.text.removePrefix(QURAN_BASMALA).trimStart()
                } else {
                    v.text
                }
            },
            arabicFontFamily = arabicFamily,
            readingBg = palette.first,
            readingText = palette.second,
            readingAccent = palette.third,
            onOpenTafsir = { s, a -> tafsirTarget = s to a },
            onPreviousSurah = { translationSurah = it },
            onNextSurah = { translationSurah = it },
            onDismiss = { translationSurah = null }
        )
    }

    if (showTajweedLegendDialog) {
        TajweedLegendDialog(
            isDark = isDarkReading,
            onDismiss = { showTajweedLegendDialog = false }
        )
    }

    Column(modifier.fillMaxSize().background(palette.first)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = palette.second) }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.second)
                Text(
                    if (tajweedEnabled) "$mode · Tajweed Color (Uthmani)" else "$mode Quran · $effectiveScript",
                    fontSize = 11.sp,
                    color = palette.second.copy(alpha = .68f)
                )
            }
            if (tajweedEnabled) {
                IconButton(onClick = { showTajweedLegendDialog = true }) {
                    Icon(Icons.Outlined.Info, contentDescription = "Tajweed legend", tint = palette.third)
                }
            }
            IconButton(
                onClick = {
                    val s = navigationSurah?.index ?: verses.firstOrNull()?.surah
                    if (s != null) translationSurah = s
                }
            ) {
                Icon(
                    Icons.Outlined.Translate,
                    contentDescription = tx3("Translation", "অনুবাদ", "ترجمہ"),
                    tint = palette.third
                )
            }
            TextButton(
                onClick = {
                    val firstVerse = verses.firstOrNull()
                    if (firstVerse != null) {
                        val initialAyah = if (navigationSurah != null && progressAyah in 1..navigationSurah.verses) progressAyah else firstVerse.ayah
                        tafsirTarget = firstVerse.surah to initialAyah
                    }
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = palette.third, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(tx3("Tafsir", "তাফসীর", "تفسیر"), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.third)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Tune, contentDescription = "Reading settings", tint = palette.third) }
        }
        if (tajweedEnabled && showTajweedLegend) {
            TajweedLegendStrip(
                isDark = isDarkReading,
                bgColor = palette.second.copy(alpha = 0.05f),
                textColor = palette.second,
                borderColor = palette.third.copy(alpha = 0.2f),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
            )
        }
        if (navigationSurah != null || navigationJuz != null) {
            val progressUnit = if (navigationSurah != null) "Surah" else "Juz"
            val total = (navigationSurah?.verses ?: progressTotal).coerceAtLeast(1)
            val completedAyah = progressAyah.coerceIn(0, total)
            val progressFraction = completedAyah.toFloat() / total
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "$progressUnit progress · ${tx3("Tap any Ayah for Tafsir", "তাফসীরের জন্য আয়াতে ট্যাপ করুন", "تفسیر کے لیے آیت پر ٹیپ کریں")}",
                        color = palette.second.copy(alpha = .72f),
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(progressFraction * 100).toInt()}%", color = palette.third, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(
                        onClick = { showResetProgressDialog = true },
                        enabled = completedAyah > 0,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("Reset", fontSize = 11.sp, color = palette.third) }
                }
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = palette.third,
                    trackColor = palette.third.copy(alpha = .18f)
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(
                items = groups,
                key = { "surah_${it.surah}_ayah_${it.ayahs.first().ayah}" },
                contentType = { "surah_text_chunk" }
            ) { chunk ->
                val surahNumber = chunk.surah
                val ayahs = chunk.ayahs
                val surah = surahByIndex[surahNumber]
                val continuousText = remember(ayahs, effectiveScript, arabicSize, palette.third, tajweedEnabled, tajweedMap, isDarkReading) {
                    buildAnnotatedString {
                        ayahs.forEach { verse ->
                            val startOffset = length
                            val plainFallback = if (effectiveScript == "IndoPak") verse.indopakText
                                else if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9)
                                    verse.text.removePrefix(QURAN_BASMALA).trimStart() else verse.text
                            if (tajweedEnabled) {
                                val tagged = tajweedMap["${verse.surah}:${verse.ayah}"]
                                TajweedDataStore.appendVerse(
                                    builder = this,
                                    rawTagged = tagged,
                                    fallbackText = plainFallback,
                                    isDark = isDarkReading
                                )
                            } else {
                                append(plainFallback)
                            }
                            append(" ")
                            withStyle(
                                SpanStyle(
                                    fontFamily = FontFamily(Font(R.font.digitalkhatt_indopak)),
                                    fontSize = (arabicSize * .88f).sp,
                                    color = palette.third
                                )
                            ) {
                                append('\u06DD')
                                append(arabicIndic(verse.ayah))
                            }
                            val endOffset = length
                            addStringAnnotation(
                                tag = "ayah_tap",
                                annotation = "${verse.surah}:${verse.ayah}",
                                start = startOffset,
                                end = endOffset
                            )
                            append(" ")
                        }
                    }
                }
                var textLayoutResult by remember(continuousText) {
                    mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null)
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (surah != null) {
                        if (chunk.showHeader && groups.firstOrNull()?.surah != surahNumber) Spacer(Modifier.height(10.dp))
                        if (chunk.showHeader) Text(
                            surah.arabicName,
                            color = palette.third,
                            fontSize = 27.sp,
                            fontFamily = FontFamily(Font(R.font.amiri_regular)),
                            fontWeight = FontWeight.Bold
                        )
                        if (chunk.showHeader) Text(surah.transliteration, color = palette.second.copy(alpha = .65f), fontSize = 11.sp)
                        if (chunk.showHeader && ayahs.firstOrNull()?.ayah == 1 &&
                            ((effectiveScript == "IndoPak" && surahNumber != 9) ||
                             (effectiveScript == "Uthmani" && surahNumber != 1 && surahNumber != 9))) {
                            Spacer(Modifier.height(9.dp))
                            val basmala = if (effectiveScript == "IndoPak") INDOPAK_BASMALA else QURAN_BASMALA
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    basmala,
                                    fontSize = (arabicSize * .88f).sp,
                                    lineHeight = (arabicSize * 1.55f).sp,
                                    textAlign = TextAlign.Center,
                                    fontFamily = arabicFamily,
                                    color = palette.second
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = continuousText,
                            onTextLayout = { textLayoutResult = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .pointerInput(continuousText) {
                                    detectTapGestures { pos ->
                                        val layout = textLayoutResult ?: return@detectTapGestures
                                        val offset = layout.getOffsetForPosition(pos)
                                        val hit = continuousText.getStringAnnotations(
                                            tag = "ayah_tap",
                                            start = offset,
                                            end = offset
                                        ).firstOrNull()?.item
                                        if (hit != null) {
                                            val parts = hit.split(":")
                                            val s = parts.getOrNull(0)?.toIntOrNull()
                                            val a = parts.getOrNull(1)?.toIntOrNull()
                                            if (s != null && a != null) tafsirTarget = s to a
                                        }
                                    }
                                },
                            fontSize = arabicSize.sp,
                            lineHeight = (arabicSize * lineSpacing).sp,
                            textAlign = TextAlign.Justify,
                            fontFamily = arabicFamily,
                            color = palette.second,
                        )
                    }
                }
            }
            if (navigationSurah != null) {
                item(key = "surah_navigation", contentType = "navigation") {
                    val number = navigationSurah.index
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = palette.third.copy(alpha = .35f))
                        Text("Continue reading", color = palette.second.copy(alpha = .7f), fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (number > 1) {
                                OutlinedButton(
                                    onClick = { onPreviousSurah(number - 1) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("‹ Previous Surah", fontSize = 12.sp)
                                        Text(surahs.first { it.index == number - 1 }.transliteration, fontSize = 11.sp)
                                    }
                                }
                            }
                            if (number < 114) {
                                Button(
                                    onClick = { onNextSurah(number + 1) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Next Surah ›", fontSize = 12.sp)
                                        Text(surahs.first { it.index == number + 1 }.transliteration, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "quran_attribution", contentType = "footer") {
                Text(
                    when {
                        tajweedEnabled -> "Tajweed annotations: Quran.com / AlQuran Cloud (CC BY 4.0) · Uthmani Script"
                        effectiveScript == "IndoPak" -> "DigitalKhatt IndoPak · Offline Quran Text"
                        else -> "Tanzil Project · Uthmani Quran Text"
                    },
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 10.sp,
                    color = palette.second.copy(alpha = .6f)
                )
            }
        }
        if (isNavigating) {
            Box(Modifier.fillMaxSize().padding(top = 58.dp), contentAlignment = Alignment.TopCenter) {
                Surface(shape = CircleShape, color = palette.first.copy(alpha = .94f), shadowElevation = 5.dp) {
                    CircularProgressIndicator(Modifier.padding(10.dp).size(24.dp), strokeWidth = 2.5.dp, color = palette.third)
                }
            }
        }
    }
    if (showResetProgressDialog && (navigationSurah != null || navigationJuz != null)) {
        val resetTitle = navigationSurah?.transliteration ?: "Juz $navigationJuz"
        AlertDialog(
            onDismissRequest = { showResetProgressDialog = false },
            title = { Text("Reset $resetTitle progress?") },
            text = { Text("This will clear the saved reading progress and reading position for this $resetTitle only. Other Surahs and Juz will not be affected.") },
            confirmButton = {
                TextButton(onClick = {
                    onResetProgress()
                    showResetProgressDialog = false
                    resetProgressSignal++
                }) { Text("Reset progress") }
            },
            dismissButton = {
                TextButton(onClick = { showResetProgressDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun arabicIndic(number: Int): String {
    val digits = "٠١٢٣٤٥٦٧٨٩"
    return number.toString().map { digits[it.digitToInt()] }.joinToString("")
}
