package com.digitalmuslim.app

import android.content.Context
import android.util.Xml
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import kotlin.math.roundToInt

private const val QURAN_BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
private const val INDOPAK_BASMALA = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ"
private const val NAZRA_CHUNK_SIZE = 5
private val WHITESPACE_REGEX = Regex("\\s+")

// Cache bundled Arabic fonts once instead of allocating FontFamily on every recomposition.
private val ReemKufiFont: FontFamily by lazy { FontFamily(Font(R.font.reem_kufi_variable)) }
private val AmiriFont: FontFamily by lazy { FontFamily(Font(R.font.amiri_regular)) }
private val ScheherazadeFont: FontFamily by lazy { FontFamily(Font(R.font.scheherazade_new_regular)) }
private val DigitalKhattIndoPakFont: FontFamily by lazy { FontFamily(Font(R.font.digitalkhatt_indopak)) }

internal data class QuranVerse(val surah: Int, val ayah: Int, val text: String, val indopakText: String)
internal data class QuranSurah(
    val index: Int,
    val arabicName: String,
    val transliteration: String,
    val englishName: String,
    val verses: Int,
    val revelation: String,
    val start: Int
)
private data class QuranJuz(val index: Int, val surah: Int, val ayah: Int)
private data class QuranData(val verses: List<QuranVerse>, val surahs: List<QuranSurah>, val juz: List<QuranJuz>)

private data class QuranLastRead(
    val title: String,
    val start: Int,
    val end: Int,
    val mode: String,
    val scrollIndex: Int
)

private data class QuranSurahChunk(
    val key: String,
    val surahNumber: Int,
    val isFirstInSurah: Boolean,
    val isFirstInReader: Boolean,
    val ayahs: List<QuranVerse>
)

private data class QuranNavState(
    val page: String,
    val readerKey: Int = 0,
    val direction: Int = 1 // 1 = forward, -1 = backward
)

internal fun filterSurahs(surahs: List<QuranSurah>, query: String): List<QuranSurah> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return surahs
    val lower = trimmed.lowercase()
    return surahs.filter { surah ->
        surah.index.toString() == trimmed ||
            surah.transliteration.lowercase().contains(lower) ||
            surah.englishName.lowercase().contains(lower) ||
            surah.arabicName.contains(trimmed) ||
            surah.revelation.lowercase().contains(lower)
    }
}

internal fun chunkVersesForNazra(verses: List<QuranVerse>, chunkSize: Int = NAZRA_CHUNK_SIZE): List<List<QuranVerse>> {
    val safeSize = chunkSize.coerceAtLeast(1)
    if (verses.isEmpty()) return emptyList()
    return verses.chunked(safeSize)
}

internal fun formatBookmarkKey(surah: Int, ayah: Int): String = "$surah:$ayah"

internal fun parseBookmarkKey(key: String): Pair<Int, Int>? {
    val parts = key.split(":")
    if (parts.size != 2) return null
    val surah = parts[0].toIntOrNull() ?: return null
    val ayah = parts[1].toIntOrNull() ?: return null
    if (surah !in 1..114 || ayah <= 0) return null
    return surah to ayah
}

private fun cleanVerseText(verse: QuranVerse, quranScript: String): String =
    if (quranScript == "IndoPak") verse.indopakText
    else if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9)
        verse.text.removePrefix(QURAN_BASMALA).trimStart()
    else verse.text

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
                    if (surah != null && ayah != null) {
                        verses += QuranVerse(
                            surah,
                            ayah,
                            parts[2],
                            indopakTexts["$surah:$ayah"] ?: error("Missing IndoPak verse $surah:$ayah")
                        )
                    }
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
                            surahs += QuranSurah(
                                index,
                                parser.getAttributeValue(null, "name") ?: "",
                                parser.getAttributeValue(null, "tname") ?: "",
                                parser.getAttributeValue(null, "ename") ?: "",
                                count,
                                parser.getAttributeValue(null, "type") ?: "",
                                parser.getAttributeValue(null, "start")?.toIntOrNull() ?: 0
                            )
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
fun QuranScreen(
    modifier: Modifier = Modifier,
    onReaderActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val dataResult by produceState<Result<QuranData>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { runCatching { QuranDataStore.get(context) } }
    }
    val data = dataResult?.getOrNull()
    val readerPrefs = remember { context.getSharedPreferences("quran_reader", Context.MODE_PRIVATE) }

    var mode by rememberSaveable { mutableStateOf(readerPrefs.getString("last_mode", "Nazra") ?: "Nazra") }
    var page by rememberSaveable { mutableStateOf("home") }
    var readerOriginPage by rememberSaveable { mutableStateOf("home") }
    var readerKey by rememberSaveable { mutableIntStateOf(0) }
    var navDirection by rememberSaveable { mutableIntStateOf(1) }
    var readerTitle by rememberSaveable { mutableStateOf("") }
    var readerStart by rememberSaveable { mutableIntStateOf(0) }
    var readerEnd by rememberSaveable { mutableIntStateOf(6235) }
    var readerInitialIndex by rememberSaveable { mutableIntStateOf(0) }

    var readingTheme by rememberSaveable { mutableStateOf(readerPrefs.getString("theme", "Paper") ?: "Paper") }
    var quranScript by rememberSaveable { mutableStateOf(readerPrefs.getString("script", "IndoPak") ?: "IndoPak") }
    var arabicFont by rememberSaveable {
        mutableStateOf((readerPrefs.getString("font", "Amiri") ?: "Amiri").let { if (it == "Naskh") "Amiri" else it })
    }
    var arabicSize by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("font_size", 30f)) }
    var wordSpacing by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("word_spacing", 0f)) }
    var lineSpacing by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("line_spacing", 1.95f)) }
    var showReaderSettings by rememberSaveable { mutableStateOf(false) }

    var bookmarks by remember {
        mutableStateOf(readerPrefs.getStringSet("quran_bookmarks", emptySet())?.toSet() ?: emptySet())
    }
    var lastRead by remember {
        val savedTitle = readerPrefs.getString("last_title", null)
        val savedStart = readerPrefs.getInt("last_start", -1)
        val savedEnd = readerPrefs.getInt("last_end", -1)
        val savedMode = readerPrefs.getString("last_mode", "Nazra") ?: "Nazra"
        val savedIndex = readerPrefs.getInt("last_scroll_index", 0)
        mutableStateOf(
            if (!savedTitle.isNullOrBlank() && savedStart >= 0 && savedEnd >= savedStart) {
                QuranLastRead(savedTitle, savedStart, savedEnd, savedMode, savedIndex.coerceAtLeast(0))
            } else null
        )
    }

    val navigateTo: (String, Int) -> Unit = { target, dir ->
        navDirection = dir
        page = target
    }

    val goBack: () -> Unit = {
        when (page) {
            "reader" -> navigateTo(readerOriginPage, -1)
            "surahs", "juz" -> navigateTo("home", -1)
            else -> navigateTo("home", -1)
        }
    }

    val toggleBookmark: (Int, Int) -> Unit = { surah, ayah ->
        val key = formatBookmarkKey(surah, ayah)
        val updated = bookmarks.toMutableSet()
        val added = if (updated.contains(key)) {
            updated.remove(key)
            false
        } else {
            updated.add(key)
            true
        }
        bookmarks = updated
        readerPrefs.edit().putStringSet("quran_bookmarks", updated).apply()
        val msg = if (added) "Bookmark saved ($surah:$ayah)" else "Bookmark removed ($surah:$ayah)"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    val saveLastRead: (String, Int, Int, String, Int) -> Unit = { title, start, end, activeMode, scrollIndex ->
        val entry = QuranLastRead(title, start, end, activeMode, scrollIndex.coerceAtLeast(0))
        lastRead = entry
        readerPrefs.edit()
            .putString("last_title", title)
            .putInt("last_start", start)
            .putInt("last_end", end)
            .putString("last_mode", activeMode)
            .putInt("last_scroll_index", scrollIndex.coerceAtLeast(0))
            .apply()
    }

    LaunchedEffect(page) {
        onReaderActiveChanged(page == "reader")
    }
    DisposableEffect(Unit) {
        onDispose { onReaderActiveChanged(false) }
    }

    BackHandler(enabled = page != "home") { goBack() }

    if (dataResult == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (data == null) {
        Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tx("Quran data could not be loaded", "কুরআনের তথ্য লোড করা যায়নি"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(dataResult?.exceptionOrNull()?.message ?: "The bundled Quran data failed its integrity check.")
        }
        return
    }

    val openReader: (Int, Int, String, Int, Int, String) -> Unit = { start, end, title, initialIndex, dir, origin ->
        readerOriginPage = origin
        readerStart = start.coerceIn(0, data.verses.lastIndex)
        readerEnd = end.coerceIn(readerStart, data.verses.lastIndex)
        readerTitle = title
        readerInitialIndex = initialIndex.coerceAtLeast(0)
        readerKey += 1
        navDirection = dir
        page = "reader"
        saveLastRead(title, readerStart, readerEnd, mode, readerInitialIndex)
    }

    val openSurah: (Int, String?, Int, Int, String) -> Unit = { number, title, initialIndex, dir, origin ->
        val first = data.verses.indexOfFirst { it.surah == number }.coerceAtLeast(0)
        val last = data.verses.indexOfLast { it.surah == number }.coerceAtLeast(first)
        val surahTitle = title ?: data.surahs.first { it.index == number }.transliteration
        openReader(first, last, surahTitle, initialIndex, dir, origin)
    }

    val openJuz: (Int, String) -> Unit = { number, origin ->
        val marker = data.juz.first { it.index == number }
        val first = data.verses.indexOfFirst { it.surah == marker.surah && it.ayah == marker.ayah }.coerceAtLeast(0)
        val next = data.juz.firstOrNull { it.index == number + 1 }
        val last = (if (next == null) data.verses.lastIndex else
            data.verses.indexOfFirst { it.surah == next.surah && it.ayah == next.ayah } - 1).coerceAtLeast(first)
        openReader(first, last, "Juz $number", 0, 1, origin)
    }

    val openBookmark: (String) -> Unit = { key ->
        val parsed = parseBookmarkKey(key)
        if (parsed != null) {
            val (surah, ayah) = parsed
            val scrollIdx = if (mode == "Hifz") {
                (ayah - 1).coerceAtLeast(0)
            } else {
                ((ayah - 1) / NAZRA_CHUNK_SIZE).coerceAtLeast(0)
            }
            openSurah(surah, null, scrollIdx, 1, "home")
        }
    }

    val navState = QuranNavState(page = page, readerKey = if (page == "reader") readerKey else 0, direction = navDirection)
    AnimatedContent(
        targetState = navState,
        transitionSpec = {
            val forward = targetState.direction >= 0
            val enterOffset: (Int) -> Int = { width -> if (forward) (width * 0.16f).roundToInt() else -(width * 0.16f).roundToInt() }
            val exitOffset: (Int) -> Int = { width -> if (forward) -(width * 0.12f).roundToInt() else (width * 0.12f).roundToInt() }
            (slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing), initialOffsetX = enterOffset) +
                fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing), targetOffsetX = exitOffset) +
                    fadeOut(tween(150)))
        },
        label = "quran_page_transition"
    ) { state ->
        when (state.page) {
            "surahs" -> SurahIndexScreen(
                modifier = modifier,
                surahs = data.surahs,
                mode = mode,
                onBack = goBack,
                onSelect = { openSurah(it, null, 0, 1, "surahs") }
            )
            "juz" -> JuzIndexScreen(
                modifier = modifier,
                onBack = goBack,
                onSelect = { openJuz(it, "juz") }
            )
            "reader" -> {
                val endExclusive = (readerEnd + 1).coerceIn((readerStart + 1).coerceAtMost(data.verses.size), data.verses.size)
                val selectedVerses = data.verses.subList(readerStart.coerceIn(0, data.verses.size - 1), endExclusive)
                val selectedSurahNumber = selectedVerses.firstOrNull()?.surah
                val navigationSurah = selectedSurahNumber?.takeIf {
                    !readerTitle.startsWith("Juz ") && readerTitle != "Ayat al-Kursi"
                }?.let { number -> data.surahs.firstOrNull { it.index == number } }
                QuranReaderScreen(
                    modifier = modifier,
                    title = readerTitle,
                    mode = mode,
                    onModeChange = { nextMode ->
                        mode = nextMode
                        readerPrefs.edit().putString("last_mode", nextMode).apply()
                    },
                    verses = selectedVerses,
                    surahs = data.surahs,
                    readingTheme = readingTheme,
                    quranScript = quranScript,
                    arabicFont = arabicFont,
                    arabicSize = arabicSize,
                    wordSpacing = wordSpacing,
                    lineSpacing = lineSpacing,
                    initialScrollIndex = readerInitialIndex,
                    bookmarks = bookmarks,
                    onToggleBookmark = toggleBookmark,
                    onScrollPositionChanged = { index ->
                        saveLastRead(readerTitle, readerStart, readerEnd, mode, index)
                    },
                    onSettings = { showReaderSettings = true },
                    onBack = goBack,
                    navigationSurah = navigationSurah,
                    onPreviousSurah = { number -> if (number >= 1) openSurah(number, null, 0, -1, readerOriginPage) },
                    onNextSurah = { number -> if (number <= 114) openSurah(number, null, 0, 1, readerOriginPage) }
                )
            }
            else -> QuranLandingScreen(
                modifier = modifier,
                mode = mode,
                lastRead = lastRead,
                bookmarks = bookmarks,
                surahs = data.surahs,
                onResumeLastRead = { entry ->
                    mode = entry.mode
                    openReader(entry.start, entry.end, entry.title, entry.scrollIndex, 1, "home")
                },
                onOpenBookmark = openBookmark,
                onMode = {
                    mode = it
                    readerPrefs.edit().putString("last_mode", it).apply()
                    navigateTo("surahs", 1)
                },
                onSurahs = { navigateTo("surahs", 1) },
                onJuz = { navigateTo("juz", 1) },
                onQuickSurah = { openSurah(it, null, 0, 1, "home") },
                onAyatKursi = {
                    val index = data.verses.indexOfFirst { it.surah == 2 && it.ayah == 255 }.coerceAtLeast(0)
                    openReader(index, index, "Ayat al-Kursi", 0, 1, "home")
                }
            )
        }
    }

    if (showReaderSettings) {
        QuranReaderSettingsSheet(
            theme = readingTheme,
            script = quranScript,
            font = arabicFont,
            fontSize = arabicSize,
            wordSpacing = wordSpacing,
            lineSpacing = lineSpacing,
            onTheme = { readingTheme = it; readerPrefs.edit().putString("theme", it).apply() },
            onScript = { quranScript = it; readerPrefs.edit().putString("script", it).apply() },
            onFont = { arabicFont = it; readerPrefs.edit().putString("font", it).apply() },
            onFontSize = { arabicSize = it; readerPrefs.edit().putFloat("font_size", it).apply() },
            onWordSpacing = { wordSpacing = it; readerPrefs.edit().putFloat("word_spacing", it).apply() },
            onLineSpacing = { lineSpacing = it; readerPrefs.edit().putFloat("line_spacing", it).apply() },
            onDismiss = { showReaderSettings = false }
        )
    }
}

@Composable
private fun QuranLandingScreen(
    modifier: Modifier,
    mode: String,
    lastRead: QuranLastRead?,
    bookmarks: Set<String>,
    surahs: List<QuranSurah>,
    onResumeLastRead: (QuranLastRead) -> Unit,
    onOpenBookmark: (String) -> Unit,
    onMode: (String) -> Unit,
    onSurahs: () -> Unit,
    onJuz: () -> Unit,
    onQuickSurah: (Int) -> Unit,
    onAyatKursi: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val quick = listOf(
        "Ayat al-Kursi" to onAyatKursi,
        "Ya-Sin" to { onQuickSurah(36) },
        "Al-Kahf" to { onQuickSurah(18) },
        "Al-Mulk" to { onQuickSurah(67) },
        "Al-Waqi'ah" to { onQuickSurah(56) }
    )
    val sortedBookmarks = remember(bookmarks) {
        bookmarks.mapNotNull { key -> parseBookmarkKey(key)?.let { key to it } }
            .sortedWith(compareBy({ it.second.first }, { it.second.second }))
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    "القرآن الكريم",
                    fontSize = 43.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontFamily = ReemKufiFont,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                Text("THE NOBLE QURAN", fontSize = 11.sp, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("IndoPak Quran · Offline · 114 Surahs · 30 Juz", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (lastRead != null) {
            item(key = "last_read") {
                ContinueReadingCard(lastRead = lastRead, onClick = { onResumeLastRead(lastRead) })
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tx("Choose your reading mode", "পড়ার ধরন নির্বাচন করুন"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ReadingModeCard(
                        title = tx("Nazra Quran", "নাজেরা কুরআন"),
                        subtitle = tx("Continuous reading", "একটানা তিলাওয়াত"),
                        icon = Icons.Outlined.MenuBook,
                        selected = mode == "Nazra",
                        modifier = Modifier.weight(1f)
                    ) { onMode("Nazra") }
                    ReadingModeCard(
                        title = tx("Hifz Quran", "হিফজ কুরআন"),
                        subtitle = tx("Hide/reveal & repeat", "মুখস্থ ও পুনরাবৃত্তি"),
                        icon = Icons.Outlined.Book,
                        selected = mode == "Hifz",
                        modifier = Modifier.weight(1f)
                    ) { onMode("Hifz") }
                }
            }
        }
        if (sortedBookmarks.isNotEmpty()) {
            item(key = "bookmarks") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tx("Saved Bookmarks", "সংরক্ষিত বুকমার্ক"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sortedBookmarks, key = { it.first }) { (key, pair) ->
                            val surahName = surahs.firstOrNull { it.index == pair.first }?.transliteration ?: "Surah ${pair.first}"
                            AssistChip(
                                onClick = { onOpenBookmark(key) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                },
                                label = { Text("$surahName · ${pair.second}") }
                            )
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx("Quick Access", "দ্রুত প্রবেশ"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                    items(quick) { item -> AssistChip(onClick = item.second, label = { Text(item.first) }) }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tx("Browse Quran", "কুরআন ব্রাউজ করুন"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BrowseQuranCard(tx("Surah", "সূরা"), tx("114 chapters", "১১৪টি সূরা"), Modifier.weight(1f), onSurahs)
                    BrowseQuranCard(tx("Para / Juz", "পারা / জুয"), tx("30 sections", "৩০টি পারা"), Modifier.weight(1f), onJuz)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "IndoPak text: DigitalKhatt · MIT licence",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { uriHandler.openUri("https://github.com/DigitalKhatt/digitalkhatt-js") }
                )
                Text(
                    "Uthmani text: Tanzil Project · CC BY 3.0. Font: DigitalKhatt · SIL OFL 1.1.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(lastRead: QuranLastRead, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "resume_scale")
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(40.dp).background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tx("CONTINUE READING", "সর্বশেষ পড়া থেকে শুরু"), color = Color.White.copy(alpha = 0.78f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(lastRead.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${lastRead.mode} mode · ${tx("Tap to resume", "পড়া চালিয়ে যেতে ট্যাপ করুন")}", color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ReadingModeCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(120), label = "mode_card_scale")
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
        animationSpec = tween(220),
        label = "mode_card_border"
    )
    Card(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, borderColor)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun BrowseQuranCard(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(120), label = "browse_card_scale")
    Card(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .07f))
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SurahIndexScreen(
    modifier: Modifier,
    surahs: List<QuranSurah>,
    mode: String,
    onBack: () -> Unit,
    onSelect: (Int) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(surahs, query) { filterSurahs(surahs, query) }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Column {
                Text(tx("Choose a Surah", "সূরা নির্বাচন করুন"), fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text("$mode · ${filtered.size} / 114 ${tx("Surahs", "সূরা")}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            placeholder = { Text(tx("Search by name, number, or Arabic…", "নাম, নম্বর বা আরবি দিয়ে খুঁজুন…"), fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp)
        )
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(tx("No matching Surah found.", "কোনো সূরা পাওয়া যায়নি।"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(filtered, key = { it.index }) { surah ->
                    Card(
                        modifier = Modifier.fillMaxWidth().animateItem().clickable { onSelect(surah.index) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(38.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = .09f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(surah.index.toString(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(surah.transliteration, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${surah.englishName} · ${surah.verses} Ayahs · ${surah.revelation}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                surah.arabicName,
                                fontSize = 25.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = AmiriFont,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JuzIndexScreen(modifier: Modifier, onBack: () -> Unit, onSelect: (Int) -> Unit) {
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Column {
                Text(tx("Choose a Para / Juz", "পারা / জুয নির্বাচন করুন"), fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text(tx("30 sections of the Quran", "কুরআনের ৩০টি পারা"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items((1..30).toList(), key = { it }) { number ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(number) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(number.toString().padStart(2, '0'), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("  Juz $number", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("الْجُزْءُ $number", fontFamily = AmiriFont, color = MaterialTheme.colorScheme.primary, fontSize = 21.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuranReaderSettingsSheet(
    theme: String,
    script: String,
    font: String,
    fontSize: Float,
    wordSpacing: Float,
    lineSpacing: Float,
    onTheme: (String) -> Unit,
    onScript: (String) -> Unit,
    onFont: (String) -> Unit,
    onFontSize: (Float) -> Unit,
    onWordSpacing: (Float) -> Unit,
    onLineSpacing: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        scrimColor = Color.Black.copy(alpha = 0.20f)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tx("Reading appearance", "পড়ার সাজসজ্জা"), fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(tx("Done", "সম্পন্ন")) }
            }
            Text(tx("Page theme (live preview)", "পেজ থিম (লাইভ প্রিভিউ)"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("Paper", "White", "Sepia", "Green", "Night")) { option ->
                    FilterChip(
                        selected = theme == option,
                        onClick = { onTheme(option) },
                        label = { Text(option, fontSize = 12.sp) }
                    )
                }
            }
            HorizontalDivider()
            Text(tx("Quran script", "কুরআনের লিপি"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("IndoPak", "Uthmani").forEach { option ->
                    FilterChip(selected = script == option, onClick = { onScript(option) }, label = { Text(option) })
                }
            }
            HorizontalDivider()
            if (script == "IndoPak") {
                Text(
                    tx("Compatible DigitalKhatt IndoPak font is applied automatically.", "ইন্দোপাক লিপির জন্য DigitalKhatt ফন্ট স্বয়ংক্রিয়ভাবে ব্যবহৃত হচ্ছে।"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(tx("Arabic font style", "আরবি ফন্ট স্টাইল"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                listOf("Amiri", "Scheherazade", "System Arabic", "System Sans").forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onFont(option) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = font == option, onClick = { onFont(option) })
                        Text(
                            when (option) {
                                "Amiri" -> "Amiri · Classical Naskh"
                                "Scheherazade" -> "Scheherazade New · Naskh"
                                "System Arabic" -> "Device Arabic"
                                else -> "System Sans"
                            }
                        )
                    }
                }
            }
            HorizontalDivider()
            Text("${tx("Arabic text size", "আরবি লেখার সাইজ")} · ${fontSize.toInt()} sp", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Slider(value = fontSize, onValueChange = onFontSize, valueRange = 22f..44f, steps = 10)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(tx("Small", "ছোট"), fontSize = 11.sp)
                Text(tx("Large", "বড়"), fontSize = 11.sp)
            }
            HorizontalDivider()
            Text("${tx("Word spacing", "শব্দের দূরত্ব")} · ${wordSpacing.toInt() + 1}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Slider(value = wordSpacing, onValueChange = onWordSpacing, valueRange = 0f..3f, steps = 2)
            Text("${tx("Line spacing", "লাইনের দূরত্ব")} · ${"%.2f".format(lineSpacing)}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Slider(value = lineSpacing, onValueChange = onLineSpacing, valueRange = 1.5f..2.4f, steps = 8)
        }
    }
}

/** Full rows are justified; a short final row is centered with equal side margins. */
@Composable
private fun JustifiedArabicFlow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val spacingPx = horizontalSpacing.roundToPx()
        val rows = mutableListOf<MutableList<androidx.compose.ui.layout.Placeable>>()
        var current = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var currentWidth = 0
        measurables.forEach { measurable ->
            val placeable = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = maxWidth))
            val needed = placeable.width + if (current.isEmpty()) 0 else spacingPx
            if (current.isNotEmpty() && currentWidth + needed > maxWidth) {
                rows.add(current)
                current = mutableListOf()
                currentWidth = 0
            }
            if (current.isNotEmpty()) currentWidth += spacingPx
            current.add(placeable)
            currentWidth += placeable.width
        }
        if (current.isNotEmpty()) rows.add(current)
        val heights = rows.map { row -> row.maxOfOrNull { it.height } ?: 0 }
        val desiredHeight = heights.sum().coerceAtLeast(constraints.minHeight)
        val layoutHeight = if (constraints.hasBoundedHeight) desiredHeight.coerceAtMost(constraints.maxHeight) else desiredHeight
        layout(maxWidth, layoutHeight) {
            var y = 0
            rows.forEachIndexed { index, row ->
                val contentWidth = row.sumOf { it.width }
                val isLast = index == rows.lastIndex
                val gap = if (!isLast && row.size > 1 && contentWidth < maxWidth) {
                    (maxWidth - contentWidth).toFloat() / (row.size - 1)
                } else spacingPx.toFloat()
                val rowWidth = contentWidth + gap * (row.size - 1).coerceAtLeast(0)
                var x = if (isLast || row.size == 1) ((maxWidth - rowWidth) / 2f).coerceAtLeast(0f) else 0f
                row.forEach { placeable ->
                    placeable.placeRelative(x.roundToInt(), y + (heights[index] - placeable.height) / 2)
                    x += placeable.width + gap
                }
                y += heights[index]
            }
        }
    }
}

@Composable
private fun QuranReaderScreen(
    modifier: Modifier,
    title: String,
    mode: String,
    onModeChange: (String) -> Unit,
    verses: List<QuranVerse>,
    surahs: List<QuranSurah>,
    readingTheme: String,
    quranScript: String,
    arabicFont: String,
    arabicSize: Float,
    wordSpacing: Float,
    lineSpacing: Float,
    initialScrollIndex: Int,
    bookmarks: Set<String>,
    onToggleBookmark: (Int, Int) -> Unit,
    onScrollPositionChanged: (Int) -> Unit,
    onSettings: () -> Unit,
    onBack: () -> Unit,
    navigationSurah: QuranSurah?,
    onPreviousSurah: (Int) -> Unit,
    onNextSurah: (Int) -> Unit
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current

    // Keep the screen awake only while the Quran reader is visible.
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    val targetColors = when (readingTheme) {
        "Night" -> Triple(Color(0xFF101412), Color(0xFFE7E9E5), Color(0xFFB8D2C2))
        "Sepia" -> Triple(Color(0xFFF1E4C8), Color(0xFF493B2A), Color(0xFF80613A))
        "Green" -> Triple(Color(0xFFE7F0E5), Color(0xFF263D2B), Color(0xFF356B48))
        "White" -> Triple(Color(0xFFFFFFFF), Color(0xFF202020), Color(0xFF245B78))
        else -> Triple(Color(0xFFFAF7EF), Color(0xFF292821), Color(0xFF35634D))
    }
    val bgColor by animateColorAsState(targetColors.first, tween(280), label = "reader_bg")
    val textColor by animateColorAsState(targetColors.second, tween(280), label = "reader_text")
    val accentColor by animateColorAsState(targetColors.third, tween(280), label = "reader_accent")

    val arabicFamily = if (quranScript == "IndoPak") DigitalKhattIndoPakFont else when (arabicFont) {
        "Amiri" -> AmiriFont
        "Scheherazade" -> ScheherazadeFont
        "System Sans" -> FontFamily.SansSerif
        "System Arabic" -> FontFamily.Default
        else -> AmiriFont
    }
    val markerSize = with(LocalDensity.current) { (arabicSize * 1.08f).sp.toDp() }
    val wordGap = with(LocalDensity.current) { (arabicSize * (0.10f + wordSpacing * 0.10f)).sp.toDp() }

    val nazraChunks = remember(verses) {
        val grouped = verses.groupBy { it.surah }.toList()
        buildList {
            grouped.forEachIndexed { groupIdx, (surahNumber, ayahs) ->
                chunkVersesForNazra(ayahs, NAZRA_CHUNK_SIZE).forEachIndexed { chunkIdx, chunkAyahs ->
                    add(
                        QuranSurahChunk(
                            key = "$surahNumber-$chunkIdx",
                            surahNumber = surahNumber,
                            isFirstInSurah = chunkIdx == 0,
                            isFirstInReader = groupIdx == 0 && chunkIdx == 0,
                            ayahs = chunkAyahs
                        )
                    )
                }
            }
        }
    }

    val preSplitWords = remember(verses, quranScript) {
        verses.associate { verse ->
            val cleaned = cleanVerseText(verse, quranScript)
            formatBookmarkKey(verse.surah, verse.ayah) to cleaned.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        }
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollIndex.coerceIn(
            0,
            (if (mode == "Hifz") verses.lastIndex else nazraChunks.lastIndex).coerceAtLeast(0)
        )
    )

    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var hifzHideAll by rememberSaveable { mutableStateOf(false) }
    val revealedKeys = remember { mutableStateMapOf<String, Boolean>() }
    val repeatCounts = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(listState, title, mode) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx -> onScrollPositionChanged(idx) }
    }

    val scrollProgress by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 1) 1f
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                ((lastVisible + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f)
            }
        }
    }
    val animatedProgress by animateFloatAsState(scrollProgress, tween(180), label = "reader_progress")

    Box(modifier.fillMaxSize().background(bgColor)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controlsVisible = !controlsVisible },
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 74.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(if (mode == "Hifz") 12.dp else 6.dp)
        ) {
            if (mode == "Hifz") {
                items(verses, key = { formatBookmarkKey(it.surah, it.ayah) }) { verse ->
                    val verseKey = formatBookmarkKey(verse.surah, verse.ayah)
                    val isBookmarked = bookmarks.contains(verseKey)
                    val isRevealed = revealedKeys[verseKey] ?: !hifzHideAll
                    val repeats = repeatCounts[verseKey] ?: 0
                    val surah = surahs.firstOrNull { it.index == verse.surah }

                    Column(Modifier.fillMaxWidth()) {
                        if (verse.ayah == 1 && surah != null) {
                            SurahHeaderBlock(
                                surah = surah,
                                addTopGap = verses.firstOrNull() != verse,
                                showBasmala = (quranScript == "IndoPak" && verse.surah != 9) ||
                                    (quranScript == "Uthmani" && verse.surah != 1 && verse.surah != 9),
                                quranScript = quranScript,
                                arabicFamily = arabicFamily,
                                arabicSize = arabicSize,
                                textColor = textColor,
                                accentColor = accentColor
                            )
                        }
                        HifzVerseCard(
                            verse = verse,
                            verseText = cleanVerseText(verse, quranScript),
                            arabicFamily = arabicFamily,
                            arabicSize = arabicSize,
                            lineSpacing = lineSpacing,
                            textColor = textColor,
                            accentColor = accentColor,
                            isRevealed = isRevealed,
                            isBookmarked = isBookmarked,
                            repeatCount = repeats,
                            onToggleReveal = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                revealedKeys[verseKey] = !isRevealed
                            },
                            onToggleBookmark = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleBookmark(verse.surah, verse.ayah)
                            },
                            onIncrementRepeat = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                repeatCounts[verseKey] = repeats + 1
                            },
                            onResetRepeat = {
                                repeatCounts[verseKey] = 0
                            }
                        )
                    }
                }
            } else {
                items(nazraChunks, key = { it.key }) { chunk ->
                    val surah = if (chunk.isFirstInSurah) surahs.firstOrNull { it.index == chunk.surahNumber } else null
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (surah != null) {
                            SurahHeaderBlock(
                                surah = surah,
                                addTopGap = !chunk.isFirstInReader,
                                showBasmala = chunk.ayahs.firstOrNull()?.ayah == 1 &&
                                    ((quranScript == "IndoPak" && chunk.surahNumber != 9) ||
                                        (quranScript == "Uthmani" && chunk.surahNumber != 1 && chunk.surahNumber != 9)),
                                quranScript = quranScript,
                                arabicFamily = arabicFamily,
                                arabicSize = arabicSize,
                                textColor = textColor,
                                accentColor = accentColor
                            )
                        }
                        // Render Arabic words and ayah medallions as separate layout children.
                        // Chunking by 5 ayahs keeps large Surahs fast while preserving justified RTL layout.
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            JustifiedArabicFlow(
                                modifier = Modifier.fillMaxWidth().padding(top = if (chunk.isFirstInSurah) 8.dp else 0.dp),
                                horizontalSpacing = wordGap
                            ) {
                                chunk.ayahs.forEach { verse ->
                                    val verseKey = formatBookmarkKey(verse.surah, verse.ayah)
                                    val isBookmarked = bookmarks.contains(verseKey)
                                    val words = preSplitWords[verseKey].orEmpty()
                                    words.dropLast(1).forEach { word ->
                                        Text(
                                            text = word,
                                            fontSize = arabicSize.sp,
                                            lineHeight = (arabicSize * lineSpacing).sp,
                                            fontFamily = arabicFamily,
                                            color = textColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (words.isNotEmpty()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(wordGap),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = words.last(),
                                                fontSize = arabicSize.sp,
                                                lineHeight = (arabicSize * lineSpacing).sp,
                                                fontFamily = arabicFamily,
                                                color = textColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(markerSize)
                                                    .clip(CircleShape)
                                                    .background(if (isBookmarked) accentColor.copy(alpha = 0.22f) else Color.Transparent)
                                                    .border(BorderStroke(if (isBookmarked) 1.5.dp else 1.1.dp, accentColor), CircleShape)
                                                    .padding(2.dp)
                                                    .border(BorderStroke(.65.dp, accentColor.copy(alpha = .85f)), CircleShape)
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onToggleBookmark(verse.surah, verse.ayah)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    arabicIndic(verse.ayah),
                                                    color = accentColor,
                                                    fontSize = (arabicSize * .46f).sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontFamily = AmiriFont,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (navigationSurah != null) {
                item(key = "surah_navigation") {
                    val number = navigationSurah.index
                    Column(
                        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = accentColor.copy(alpha = .35f))
                        Text(tx("Continue reading", "পরবর্তী সূরা পড়ুন"), color = textColor.copy(alpha = .7f), fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (number > 1) {
                                OutlinedButton(
                                    onClick = { onPreviousSurah(number - 1) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(tx("‹ Previous", "‹ পূর্ববর্তী"), fontSize = 12.sp)
                                        Text(surahs.first { it.index == number - 1 }.transliteration, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                            if (number < 114) {
                                Button(
                                    onClick = { onNextSurah(number + 1) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(tx("Next ›", "পরবর্তী ›"), fontSize = 12.sp)
                                        Text(surahs.first { it.index == number + 1 }.transliteration, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "attribution") {
                Text(
                    if (quranScript == "IndoPak") "DigitalKhatt IndoPak · Offline Quran Text" else "Tanzil Project · Uthmani Quran Text",
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 10.sp,
                    color = textColor.copy(alpha = .6f)
                )
            }
        }

        // Floating top bar + progress indicator that slides cleanly out for distraction-free reading.
        AnimatedVisibility(
            visible = controlsVisible,
            enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(200)) { -it } + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(Modifier.fillMaxWidth().background(bgColor.copy(alpha = 0.96f))) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = textColor)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "$mode · ${if (mode == "Hifz") tx("Memorization view", "হিফজ মোড") else tx("Tap ayah # to bookmark", "বুকমার্কে আয়াত নম্বরে ট্যাপ করুন")}",
                            fontSize = 10.sp,
                            color = textColor.copy(alpha = .66f),
                            maxLines = 1
                        )
                    }
                    if (mode == "Hifz") {
                        IconButton(onClick = {
                            hifzHideAll = !hifzHideAll
                            revealedKeys.clear()
                        }) {
                            Icon(
                                if (hifzHideAll) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle hide all",
                                tint = accentColor
                            )
                        }
                    }
                    TextButton(onClick = { onModeChange(if (mode == "Nazra") "Hifz" else "Nazra") }) {
                        Text(if (mode == "Nazra") "Hifz" else "Nazra", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Tune, contentDescription = "Reading settings", tint = accentColor)
                    }
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth().height(2.5.dp),
                    color = accentColor,
                    trackColor = accentColor.copy(alpha = 0.14f)
                )
            }
        }
    }
}

@Composable
private fun SurahHeaderBlock(
    surah: QuranSurah,
    addTopGap: Boolean,
    showBasmala: Boolean,
    quranScript: String,
    arabicFamily: FontFamily,
    arabicSize: Float,
    textColor: Color,
    accentColor: Color
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (addTopGap) Spacer(Modifier.height(14.dp))
        Text(
            surah.arabicName,
            color = accentColor,
            fontSize = 27.sp,
            fontFamily = AmiriFont,
            fontWeight = FontWeight.Bold
        )
        Text(surah.transliteration, color = textColor.copy(alpha = .65f), fontSize = 11.sp)
        if (showBasmala) {
            Spacer(Modifier.height(9.dp))
            val basmala = if (quranScript == "IndoPak") INDOPAK_BASMALA else QURAN_BASMALA
            Text(
                basmala,
                fontSize = (arabicSize * .88f).sp,
                lineHeight = (arabicSize * 1.55f).sp,
                textAlign = TextAlign.Center,
                fontFamily = arabicFamily,
                color = textColor
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun HifzVerseCard(
    verse: QuranVerse,
    verseText: String,
    arabicFamily: FontFamily,
    arabicSize: Float,
    lineSpacing: Float,
    textColor: Color,
    accentColor: Color,
    isRevealed: Boolean,
    isBookmarked: Boolean,
    repeatCount: Int,
    onToggleReveal: () -> Unit,
    onToggleBookmark: () -> Unit,
    onIncrementRepeat: () -> Unit,
    onResetRepeat: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = accentColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = if (isBookmarked) 0.45f else 0.16f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).border(1.dp, accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(arabicIndic(verse.ayah), color = accentColor, fontSize = 13.sp, fontFamily = AmiriFont, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                Text("${verse.surah}:${verse.ayah}", fontSize = 11.sp, color = textColor.copy(alpha = 0.65f), modifier = Modifier.weight(1f))
                AssistChip(
                    onClick = onIncrementRepeat,
                    label = { Text("${tx("Repeat", "পুনরাবৃত্তি")}: $repeatCount", fontSize = 11.sp, color = accentColor) }
                )
                if (repeatCount > 0) {
                    IconButton(onClick = onResetRepeat, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Reset repeat", tint = textColor.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                    }
                }
                IconButton(onClick = onToggleReveal, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (isRevealed) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = "Reveal or hide ayah",
                        tint = accentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onToggleBookmark, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Bookmark ayah",
                        tint = accentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            AnimatedContent(
                targetState = isRevealed,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "hifz_reveal"
            ) { revealed ->
                if (revealed) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = verseText,
                            fontSize = arabicSize.sp,
                            lineHeight = (arabicSize * lineSpacing).sp,
                            fontFamily = arabicFamily,
                            color = textColor,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth().clickable { onToggleReveal() }
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.12f))
                            .clickable { onToggleReveal() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            tx("Tap to reveal ayah", "আয়াতটি দেখতে ট্যাপ করুন"),
                            color = accentColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

private fun arabicIndic(number: Int): String {
    val digits = "٠١٢٣٤٥٦٧٨٩"
    return number.toString().map { digits[it.digitToInt()] }.joinToString("")
}
