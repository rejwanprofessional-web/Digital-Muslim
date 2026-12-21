package com.digitalmuslim.app

import android.content.Context
import android.util.Xml
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private const val QURAN_BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
private const val INDOPAK_BASMALA = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ"
private data class QuranVerse(val surah: Int, val ayah: Int, val text: String, val indopakText: String)
private data class QuranSurah(val index: Int, val arabicName: String, val transliteration: String, val englishName: String, val verses: Int, val revelation: String, val start: Int)
private data class QuranJuz(val index: Int, val surah: Int, val ayah: Int)
private data class QuranData(val verses: List<QuranVerse>, val surahs: List<QuranSurah>, val juz: List<QuranJuz>)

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
    var readerTitle by rememberSaveable { mutableStateOf("") }
    var readerStart by rememberSaveable { mutableIntStateOf(0) }
    var readerEnd by rememberSaveable { mutableIntStateOf(6235) }
    val readerPrefs = remember { context.getSharedPreferences("quran_reader", Context.MODE_PRIVATE) }
    var readingTheme by rememberSaveable { mutableStateOf(readerPrefs.getString("theme", "Paper") ?: "Paper") }
    var quranScript by rememberSaveable { mutableStateOf(readerPrefs.getString("script", "IndoPak") ?: "IndoPak") }
    var arabicFont by rememberSaveable { mutableStateOf((readerPrefs.getString("font", "Amiri") ?: "Amiri").let { if (it == "Naskh") "Amiri" else it }) }
    var arabicSize by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("font_size", 30f)) }
    var showReaderSettings by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = page != "home") { page = "home" }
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
        val first = data.verses.indexOfFirst { it.surah == number }
        val last = data.verses.indexOfLast { it.surah == number }
        readerStart = first.coerceAtLeast(0)
        readerEnd = last.coerceAtLeast(readerStart)
        readerTitle = title ?: data.surahs.first { it.index == number }.transliteration
        page = "reader"
    }
    val openJuz: (Int) -> Unit = { number ->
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
            onDismiss = { showReaderSettings = false }
        )
    }

    when (page) {
        "surahs" -> SurahIndexScreen(modifier, data.surahs, mode, onBack = { page = "home" }, onSelect = { openSurah(it, null) })
        "juz" -> JuzIndexScreen(modifier, onBack = { page = "home" }, onSelect = openJuz)
        "reader" -> {
            val endExclusive = (readerEnd + 1).coerceIn((readerStart + 1).coerceAtMost(data.verses.size), data.verses.size)
            val selectedVerses = data.verses.subList(readerStart.coerceIn(0, data.verses.size - 1), endExclusive)
            QuranReaderScreen(modifier, readerTitle, mode, selectedVerses, data.surahs, readingTheme, quranScript, arabicFont, arabicSize, { showReaderSettings = true }) { page = "home" }
        }
        else -> QuranLandingScreen(modifier, mode,
            onMode = { mode = it; page = "surahs" },
            onSurahs = { page = "surahs" }, onJuz = { page = "juz" },
            onQuickSurah = { openSurah(it, null) },
            onAyatKursi = {
                val index = data.verses.indexOfFirst { it.surah == 2 && it.ayah == 255 }
                readerStart = index; readerEnd = index; readerTitle = "Ayat al-Kursi"; page = "reader"
            })
    }
}

@Composable
private fun QuranLandingScreen(
    modifier: Modifier, mode: String, onMode: (String) -> Unit, onSurahs: () -> Unit,
    onJuz: () -> Unit, onQuickSurah: (Int) -> Unit, onAyatKursi: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val quick = listOf(
        "Ayat al-Kursi" to onAyatKursi,
        "Ya-Sin" to { onQuickSurah(36) },
        "Al-Kahf" to { onQuickSurah(18) },
        "Al-Mulk" to { onQuickSurah(67) },
        "Al-Waqi'ah" to { onQuickSurah(56) }
    )
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("الْقُرْآنُ الْكَرِيمُ", fontSize = 32.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontFamily = FontFamily(Font(R.font.amiri_regular)))
                Text("THE NOBLE QURAN", fontSize = 11.sp, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("IndoPak Quran · Offline · 114 Surahs · 30 Juz", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Text("Choose your reading mode", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ReadingModeCard("Nazra Quran", "Continuous reading", Icons.Outlined.MenuBook, Modifier.weight(1f)) { onMode("Nazra") }
                ReadingModeCard("Hifz Quran", "Verse-focused reading", Icons.Outlined.Book, Modifier.weight(1f)) { onMode("Hifz") }
            }
        }
        item {
            Text("Quick Access", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(quick) { item -> AssistChip(onClick = item.second, label = { Text(item.first) }) }
            }
        }
        item {
            Text("Browse Quran", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrowseQuranCard("Surah", "114 chapters", Modifier.weight(1f), onSurahs)
                BrowseQuranCard("Para / Juz", "30 sections", Modifier.weight(1f), onJuz)
            }
        }
        item {
            Text("IndoPak text: DigitalKhatt · MIT licence", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { uriHandler.openUri("https://github.com/DigitalKhatt/digitalkhatt-js") })
            Text("Uthmani text: Tanzil Project · CC BY 3.0. Font: DigitalKhatt · SIL OFL 1.1.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReadingModeCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .18f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BrowseQuranCard(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .07f))) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SurahIndexScreen(modifier: Modifier, surahs: List<QuranSurah>, mode: String, onBack: () -> Unit, onSelect: (Int) -> Unit) {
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
                        }
                        Text(surah.arabicName, fontSize = 25.sp, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily(Font(R.font.amiri_regular)), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun JuzIndexScreen(modifier: Modifier, onBack: () -> Unit, onSelect: (Int) -> Unit) {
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
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(number) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(number.toString().padStart(2, '0'), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("  Juz $number", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("الْجُزْءُ $number", fontFamily = FontFamily(Font(R.font.amiri_regular)), color = MaterialTheme.colorScheme.primary, fontSize = 21.sp)
                    }
                }
            }
        }
    }
}


@Composable
private fun QuranReaderSettingsDialog(
    theme: String, script: String, font: String, fontSize: Float, onTheme: (String) -> Unit,
    onScript: (String) -> Unit, onFont: (String) -> Unit, onFontSize: (Float) -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reading appearance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Page theme", fontWeight = FontWeight.SemiBold)
                listOf("Paper", "White", "Sepia", "Green", "Night").chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { option ->
                            FilterChip(selected = theme == option, onClick = { onTheme(option) }, label = { Text(option, fontSize = 11.sp) })
                        }
                    }
                }
                HorizontalDivider()
                Text("Quran script", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("IndoPak", "Uthmani").forEach { option ->
                        FilterChip(selected = script == option, onClick = { onScript(option) }, label = { Text(option) })
                    }
                }
                HorizontalDivider()
                if (script == "IndoPak") {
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
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun QuranReaderScreen(
    modifier: Modifier, title: String, mode: String, verses: List<QuranVerse>,
    surahs: List<QuranSurah>, readingTheme: String, quranScript: String, arabicFont: String, arabicSize: Float,
    onSettings: () -> Unit, onBack: () -> Unit
) {
    val palette = when (readingTheme) {
        "Night" -> Triple(Color(0xFF101412), Color(0xFFE7E9E5), Color(0xFFB8D2C2))
        "Sepia" -> Triple(Color(0xFFF1E4C8), Color(0xFF493B2A), Color(0xFF80613A))
        "Green" -> Triple(Color(0xFFE7F0E5), Color(0xFF263D2B), Color(0xFF356B48))
        "White" -> Triple(Color(0xFFFFFFFF), Color(0xFF202020), Color(0xFF245B78))
        else -> Triple(Color(0xFFFAF7EF), Color(0xFF292821), Color(0xFF35634D))
    }
    val arabicFamily = if (quranScript == "IndoPak") FontFamily(Font(R.font.digitalkhatt_indopak)) else when (arabicFont) {
        "Amiri" -> FontFamily(Font(R.font.amiri_regular))
        "Scheherazade" -> FontFamily(Font(R.font.scheherazade_new_regular))
        "System Sans" -> FontFamily.SansSerif
        "System Arabic" -> FontFamily.Default
        else -> FontFamily(Font(R.font.amiri_regular))
    }
    Column(modifier.fillMaxSize().background(palette.first)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = palette.second) }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.second)
                Text("$mode Quran · Arabic only", fontSize = 11.sp, color = palette.second.copy(alpha = .68f))
            }
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Tune, contentDescription = "Reading settings", tint = palette.third) }
        }
        val groups = verses.groupBy { it.surah }.toList()package com.digitalmuslim.app

import android.content.Context
import android.util.Xml
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private const val QURAN_BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
private const val INDOPAK_BASMALA = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ"
private data class QuranVerse(val surah: Int, val ayah: Int, val text: String, val indopakText: String)
private data class QuranSurah(val index: Int, val arabicName: String, val transliteration: String, val englishName: String, val verses: Int, val revelation: String, val start: Int)
private data class QuranJuz(val index: Int, val surah: Int, val ayah: Int)
private data class QuranData(val verses: List<QuranVerse>, val surahs: List<QuranSurah>, val juz: List<QuranJuz>)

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
    var readerTitle by rememberSaveable { mutableStateOf("") }
    var readerStart by rememberSaveable { mutableIntStateOf(0) }
    var readerEnd by rememberSaveable { mutableIntStateOf(6235) }
    val readerPrefs = remember { context.getSharedPreferences("quran_reader", Context.MODE_PRIVATE) }
    var readingTheme by rememberSaveable { mutableStateOf(readerPrefs.getString("theme", "Paper") ?: "Paper") }
    var quranScript by rememberSaveable { mutableStateOf(readerPrefs.getString("script", "IndoPak") ?: "IndoPak") }
    var arabicFont by rememberSaveable { mutableStateOf((readerPrefs.getString("font", "Amiri") ?: "Amiri").let { if (it == "Naskh") "Amiri" else it }) }
    var arabicSize by rememberSaveable { mutableFloatStateOf(readerPrefs.getFloat("font_size", 30f)) }
    var showReaderSettings by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = page != "home") { page = "home" }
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
        val first = data.verses.indexOfFirst { it.surah == number }
        val last = data.verses.indexOfLast { it.surah == number }
        readerStart = first.coerceAtLeast(0)
        readerEnd = last.coerceAtLeast(readerStart)
        readerTitle = title ?: data.surahs.first { it.index == number }.transliteration
        page = "reader"
    }
    val openJuz: (Int) -> Unit = { number ->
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
            onDismiss = { showReaderSettings = false }
        )
    }

    when (page) {
        "surahs" -> SurahIndexScreen(modifier, data.surahs, mode, onBack = { page = "home" }, onSelect = { openSurah(it, null) })
        "juz" -> JuzIndexScreen(modifier, onBack = { page = "home" }, onSelect = openJuz)
        "reader" -> {
            val endExclusive = (readerEnd + 1).coerceIn((readerStart + 1).coerceAtMost(data.verses.size), data.verses.size)
            val selectedVerses = data.verses.subList(readerStart.coerceIn(0, data.verses.size - 1), endExclusive)
            QuranReaderScreen(modifier, readerTitle, mode, selectedVerses, data.surahs, readingTheme, quranScript, arabicFont, arabicSize, { showReaderSettings = true }) { page = "home" }
        }
        else -> QuranLandingScreen(modifier, mode,
            onMode = { mode = it; page = "surahs" },
            onSurahs = { page = "surahs" }, onJuz = { page = "juz" },
            onQuickSurah = { openSurah(it, null) },
            onAyatKursi = {
                val index = data.verses.indexOfFirst { it.surah == 2 && it.ayah == 255 }
                readerStart = index; readerEnd = index; readerTitle = "Ayat al-Kursi"; page = "reader"
            })
    }
}

@Composable
private fun QuranLandingScreen(
    modifier: Modifier, mode: String, onMode: (String) -> Unit, onSurahs: () -> Unit,
    onJuz: () -> Unit, onQuickSurah: (Int) -> Unit, onAyatKursi: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val quick = listOf(
        "Ayat al-Kursi" to onAyatKursi,
        "Ya-Sin" to { onQuickSurah(36) },
        "Al-Kahf" to { onQuickSurah(18) },
        "Al-Mulk" to { onQuickSurah(67) },
        "Al-Waqi'ah" to { onQuickSurah(56) }
    )
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("الْقُرْآنُ الْكَرِيمُ", fontSize = 30.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("THE NOBLE QURAN", fontSize = 11.sp, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("IndoPak Quran · Offline · 114 Surahs · 30 Juz", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Text("Choose your reading mode", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ReadingModeCard("Nazra Quran", "Continuous reading", Icons.Outlined.MenuBook, Modifier.weight(1f)) { onMode("Nazra") }
                ReadingModeCard("Hifz Quran", "Verse-focused reading", Icons.Outlined.Book, Modifier.weight(1f)) { onMode("Hifz") }
            }
        }
        item {
            Text("Quick Access", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(quick) { item -> AssistChip(onClick = item.second, label = { Text(item.first) }) }
            }
        }
        item {
            Text("Browse Quran", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrowseQuranCard("Surah", "114 chapters", Modifier.weight(1f), onSurahs)
                BrowseQuranCard("Para / Juz", "30 sections", Modifier.weight(1f), onJuz)
            }
        }
        item {
            Text("IndoPak text: DigitalKhatt · MIT licence", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { uriHandler.openUri("https://github.com/DigitalKhatt/digitalkhatt-js") })
            Text("Uthmani text: Tanzil Project · CC BY 3.0. Font: DigitalKhatt · SIL OFL 1.1.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReadingModeCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .18f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BrowseQuranCard(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .07f))) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SurahIndexScreen(modifier: Modifier, surahs: List<QuranSurah>, mode: String, onBack: () -> Unit, onSelect: (Int) -> Unit) {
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
                        }
                        Text(surah.arabicName, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Serif)
                    }
                }
            }
        }
    }
}

@Composable
private fun JuzIndexScreen(modifier: Modifier, onBack: () -> Unit, onSelect: (Int) -> Unit) {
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
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(number) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(number.toString().padStart(2, '0'), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("  Juz $number", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("الجزء $number", fontFamily = FontFamily.Serif, color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)
                    }
                }
            }
        }
    }
}


@Composable
private fun QuranReaderSettingsDialog(
    theme: String, script: String, font: String, fontSize: Float, onTheme: (String) -> Unit,
    onScript: (String) -> Unit, onFont: (String) -> Unit, onFontSize: (Float) -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reading appearance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Page theme", fontWeight = FontWeight.SemiBold)
                listOf("Paper", "White", "Sepia", "Green", "Night").chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { option ->
                            FilterChip(selected = theme == option, onClick = { onTheme(option) }, label = { Text(option, fontSize = 11.sp) })
                        }
                    }
                }
                HorizontalDivider()
                Text("Quran script", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("IndoPak", "Uthmani").forEach { option ->
                        FilterChip(selected = script == option, onClick = { onScript(option) }, label = { Text(option) })
                    }
                }
                HorizontalDivider()
                if (script == "IndoPak") {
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
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun QuranReaderScreen(
    modifier: Modifier, title: String, mode: String, verses: List<QuranVerse>,
    surahs: List<QuranSurah>, readingTheme: String, quranScript: String, arabicFont: String, arabicSize: Float,
    onSettings: () -> Unit, onBack: () -> Unit
) {
    val palette = when (readingTheme) {
        "Night" -> Triple(Color(0xFF101412), Color(0xFFE7E9E5), Color(0xFFB8D2C2))
        "Sepia" -> Triple(Color(0xFFF1E4C8), Color(0xFF493B2A), Color(0xFF80613A))
        "Green" -> Triple(Color(0xFFE7F0E5), Color(0xFF263D2B), Color(0xFF356B48))
        "White" -> Triple(Color(0xFFFFFFFF), Color(0xFF202020), Color(0xFF245B78))
        else -> Triple(Color(0xFFFAF7EF), Color(0xFF292821), Color(0xFF35634D))
    }
    val arabicFamily = if (quranScript == "IndoPak") FontFamily(Font(R.font.digitalkhatt_indopak)) else when (arabicFont) {
        "Amiri" -> FontFamily(Font(R.font.amiri_regular))
        "Scheherazade" -> FontFamily(Font(R.font.scheherazade_new_regular))
        "System Sans" -> FontFamily.SansSerif
        "System Arabic" -> FontFamily.Default
        else -> FontFamily(Font(R.font.amiri_regular))
    }
    Column(modifier.fillMaxSize().background(palette.first)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = palette.second) }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.second)
                Text("$mode Quran · Arabic only", fontSize = 11.sp, color = palette.second.copy(alpha = .68f))
            }
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Tune, contentDescription = "Reading settings", tint = palette.third) }
        }
        if (mode == "Hifz") {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 17.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(verses, key = { "${it.surah}:${it.ayah}" }) { verse ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (verse.ayah == 1) {
                            val surah = surahs.firstOrNull { it.index == verse.surah }
                            if (surah != null) {
                                if (verse != verses.firstOrNull()) Spacer(Modifier.height(18.dp))
                                Text(surah.arabicName, color = palette.third, fontSize = 27.sp, fontFamily = FontFamily(Font(R.font.amiri_regular)), fontWeight = FontWeight.Bold)
                                Text(surah.transliteration, color = palette.second.copy(alpha = .7f), fontSize = 11.sp)
                                if ((quranScript == "IndoPak" && verse.surah != 9) || (quranScript == "Uthmani" && verse.surah != 1 && verse.surah != 9)) {
                                    Spacer(Modifier.height(10.dp))
                                    val basmala = if (quranScript == "IndoPak") INDOPAK_BASMALA else QURAN_BASMALA
                                    Text(basmala, fontSize = arabicSize.sp, lineHeight = (arabicSize * 1.8f).sp,
                                        textAlign = TextAlign.Center, fontFamily = arabicFamily, color = palette.second)
                                }
                            }
                        }
                        val displayText = if (quranScript == "IndoPak") verse.indopakText
                            else if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9)
                                verse.text.removePrefix(QURAN_BASMALA).trimStart() else verse.text
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = palette.first),
                            border = BorderStroke(1.dp, palette.third.copy(alpha = .25f))) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(displayText, fontSize = arabicSize.sp, lineHeight = (arabicSize * 1.8f).sp,
                                    textAlign = TextAlign.Center, fontFamily = arabicFamily, color = palette.second)
                                Spacer(Modifier.height(7.dp))
                                Text("۞ ${arabicIndic(verse.ayah)} ۞", fontSize = 12.sp, color = palette.third)
                            }
                        }
                    }
                }
            }
        } else {
            val groups = verses.groupBy { it.surah }.toList()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(groups, key = { it.first }) { (surahNumber, ayahs) ->
                    val surah = surahs.firstOrNull { it.index == surahNumber }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (surah != null) {
                            if (groups.firstOrNull()?.first != surahNumber) Spacer(Modifier.height(10.dp))
                            Text(surah.arabicName, color = palette.third, fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                            Text(surah.transliteration, color = palette.second.copy(alpha = .65f), fontSize = 11.sp)
                            if (ayahs.firstOrNull()?.ayah == 1 && ((quranScript == "IndoPak" && surahNumber != 9) || (quranScript == "Uthmani" && surahNumber != 1 && surahNumber != 9))) {
                                Spacer(Modifier.height(9.dp))
                                val basmala = if (quranScript == "IndoPak") INDOPAK_BASMALA else QURAN_BASMALA
                                Text(basmala, fontSize = (arabicSize * .88f).sp,
                                    lineHeight = (arabicSize * 1.55f).sp, textAlign = TextAlign.Center,
                                    fontFamily = arabicFamily, color = palette.second)
                            }
                        }
                        val continuousText = buildAnnotatedString {
                            ayahs.forEach { verse ->
                                val text = if (quranScript == "IndoPak") verse.indopakText
                                    else if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9)
                                        verse.text.removePrefix(QURAN_BASMALA).trimStart() else verse.text
                                append(text)
                                append("  ۞")
                                pushStyle(SpanStyle(color = palette.third, fontSize = (arabicSize * .62f).sp))
                                append(arabicIndic(verse.ayah))\n                                append("۞")
                                pop()
                                append("  ")
                            }
                        }
                        Text(continuousText, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            fontSize = arabicSize.sp, lineHeight = (arabicSize * 1.95f).sp,
                            textAlign = TextAlign.Justify, fontFamily = arabicFamily, color = palette.second)
                    }
                }
                item {
                    Text(if (quranScript == "IndoPak") "DigitalKhatt IndoPak · Offline Quran Text" else "Tanzil Project · Uthmani Quran Text",
                        Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center,
                        fontSize = 10.sp, color = palette.second.copy(alpha = .6f))
                }
            }
        }
    }
}

private fun arabicIndic(number: Int): String {
    val digits = "٠١٢٣٤٥٦٧٨٩"
    return number.toString().map { digits[it.digitToInt()] }.joinToString("")
}
