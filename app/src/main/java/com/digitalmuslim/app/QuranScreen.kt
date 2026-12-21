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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import org.xmlpull.v1.XmlPullParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val QURAN_BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
private data class QuranVerse(val surah: Int, val ayah: Int, val text: String)
private data class QuranSurah(val index: Int, val arabicName: String, val transliteration: String, val englishName: String, val verses: Int, val revelation: String, val start: Int)
private data class QuranJuz(val index: Int, val surah: Int, val ayah: Int)
private data class QuranData(val verses: List<QuranVerse>, val surahs: List<QuranSurah>, val juz: List<QuranJuz>)

private fun loadQuranData(context: Context): QuranData {
    val verses = mutableListOf<QuranVerse>()
    context.assets.open("quran-uthmani.txt").bufferedReader(Charsets.UTF_8).use { reader ->
        reader.forEachLine { line ->
            if (line.isNotBlank() && line.first().isDigit()) {
                val parts = line.split("|", limit = 3)
                if (parts.size == 3) {
                    val surah = parts[0].toIntOrNull()
                    val ayah = parts[1].toIntOrNull()
                    if (surah != null && ayah != null) verses += QuranVerse(surah, ayah, parts[2])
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

    when (page) {
        "surahs" -> SurahIndexScreen(modifier, data.surahs, mode, onBack = { page = "home" }, onSelect = { openSurah(it, null) })
        "juz" -> JuzIndexScreen(modifier, onBack = { page = "home" }, onSelect = openJuz)
        "reader" -> {
            val endExclusive = (readerEnd + 1).coerceIn((readerStart + 1).coerceAtMost(data.verses.size), data.verses.size)
            val selectedVerses = data.verses.subList(readerStart.coerceIn(0, data.verses.size - 1), endExclusive)
            QuranReaderScreen(modifier, readerTitle, mode, selectedVerses, data.surahs) { page = "home" }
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
                Text("Arabic Uthmani text · 114 Surahs · 30 Juz", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text("Quran text source: Tanzil Project · Uthmani script", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { uriHandler.openUri("https://tanzil.net") })
            Text("Attribution and licence are included in the app.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun QuranReaderScreen(
    modifier: Modifier, title: String, mode: String, verses: List<QuranVerse>,
    surahs: List<QuranSurah>, onBack: () -> Unit
) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("$mode Quran · Arabic Uthmani", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 17.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (mode == "Hifz") 12.dp else 4.dp)) {
            items(verses, key = { "${it.surah}:${it.ayah}" }) { verse ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (verse.ayah == 1) {
                        val surah = surahs.firstOrNull { it.index == verse.surah }
                        if (surah != null) {
                            if (verse != verses.firstOrNull()) Spacer(Modifier.height(20.dp))
                            Text(surah.arabicName, color = MaterialTheme.colorScheme.primary, fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                            Text(surah.transliteration, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            if (verse.surah != 1 && verse.surah != 9) {
                                Spacer(Modifier.height(12.dp))
                                Text(QURAN_BASMALA, fontSize = 25.sp, lineHeight = 48.sp, textAlign = TextAlign.Center, fontFamily = FontFamily.Serif)
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                    val displayText = if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9)
                        verse.text.removePrefix(QURAN_BASMALA).trimStart() else verse.text
                    if (mode == "Hifz") {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(displayText, fontSize = 27.sp, lineHeight = 52.sp, textAlign = TextAlign.Center, fontFamily = FontFamily.Serif)
                                Spacer(Modifier.height(7.dp))
                                Text("۞ ${verse.ayah} ۞", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(displayText, Modifier.weight(1f), fontSize = 27.sp, lineHeight = 53.sp, textAlign = TextAlign.Center, fontFamily = FontFamily.Serif)
                            Text("۝${arabicIndic(verse.ayah)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(18.dp))
                Text("Tanzil Project · Uthmani Quran Text", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun arabicIndic(number: Int): String {
    val digits = "٠١٢٣٤٥٦٧٨٩"
    return number.toString().map { digits[it.digitToInt()] }.joinToString("")
}
