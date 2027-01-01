package com.digitalmuslim.app

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

internal data class TranslationEdition(
    val id: String,
    val langCode: String,
    val nativeLang: String,
    val translatorName: String,
    val shortLabel: String,
    val isRtl: Boolean,
    val isBundledOffline: Boolean = false
)

internal val DmTranslationEditions = listOf(
    TranslationEdition("bn.bengali", "bn", "বাংলা", "Muhiuddin Khan (মুহিউদ্দীন খান)", "Muhiuddin Khan", false),
    TranslationEdition("bn.hoque", "bn", "বাংলা", "Zohurul Hoque (জহুরুল হক)", "Zohurul Hoque", false),
    TranslationEdition("en.sahih", "en", "English", "Saheeh International", "Saheeh Int.", false),
    TranslationEdition("en.pickthall", "en", "English", "Mohammed Marmaduke Pickthall", "Pickthall", false),
    TranslationEdition("en.yusufali", "en", "English", "Abdullah Yusuf Ali", "Yusuf Ali", false),
    TranslationEdition(
        "ur.taqiusmani",
        "ur",
        "اردو",
        "Mufti Muhammad Taqi Usmani (آسان ترجمۂ قرآن)",
        "Taqi Usmani",
        true,
        isBundledOffline = true
    ),
    TranslationEdition("ur.jalandhry", "ur", "اردو", "Fateh Muhammad Jalandhry (فتح محمد جالندھری)", "Jalandhry", true),
    TranslationEdition("ur.junagarhi", "ur", "اردو", "Muhammad Junagarhi (محمد جوناگڑھی)", "Junagarhi", true)
)

internal fun defaultTranslationForLanguage(langCode: String): TranslationEdition =
    when (langCode) {
        "bn" -> DmTranslationEditions.first { it.id == "bn.bengali" }
        "ur" -> DmTranslationEditions.first { it.id == "ur.taqiusmani" }
        else -> DmTranslationEditions.first { it.id == "en.sahih" }
    }

internal sealed class TranslationLoadState {
    data object Loading : TranslationLoadState()
    data class Success(val ayahs: Map<Int, String>, val fromCache: Boolean) : TranslationLoadState()
    data class Error(val message: String) : TranslationLoadState()
}

internal object QuranTranslationRepository {
    private val memoryCache = mutableMapOf<String, Map<Int, String>>()
    @Volatile
    private var bundledTaqiUsmani: Map<Int, Map<Int, String>>? = null

    private fun getBundledTaqiUsmani(context: Context): Map<Int, Map<Int, String>> {
        bundledTaqiUsmani?.let { return it }
        return synchronized(this) {
            bundledTaqiUsmani ?: loadBundledAsset(context, "quran-ur-taqi-usmani.txt").also {
                bundledTaqiUsmani = it
            }
        }
    }

    private fun loadBundledAsset(context: Context, assetName: String): Map<Int, Map<Int, String>> {
        val bySurah = HashMap<Int, LinkedHashMap<Int, String>>(114)
        runCatching {
            context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { reader ->
                reader.forEachLine { line ->
                    if (line.isNotBlank() && line.first().isDigit()) {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) {
                            val s = parts[0].toIntOrNull()
                            val a = parts[1].toIntOrNull()
                            val t = stripUrduKashida(parts[2].trim())
                            if (s != null && a != null && s in 1..114 && a > 0 && t.isNotBlank()) {
                                bySurah.getOrPut(s) { linkedMapOf() }[a] = t
                            }
                        }
                    }
                }
            }
        }
        return bySurah
    }

    private fun surahUrl(editionId: String, surah: Int): String =
        "https://api.alquran.cloud/v1/surah/$surah/$editionId"

    private fun cacheDir(context: Context, editionId: String): File =
        File(context.filesDir, "translation_cache/$editionId").apply { mkdirs() }

    private fun cacheFile(context: Context, editionId: String, surah: Int): File =
        File(cacheDir(context, editionId), "$surah.json")

    fun isSurahCached(context: Context, editionId: String, surah: Int): Boolean {
        if (editionId == "ur.taqiusmani") return true
        val f = cacheFile(context, editionId, surah)
        return f.exists() && f.length() > 16L
    }

    fun cachedSurahCount(context: Context, editionId: String): Int {
        if (editionId == "ur.taqiusmani") return 114
        val dir = File(context.filesDir, "translation_cache/$editionId")
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.name.endsWith(".json") && it.length() > 16L } ?: 0
    }

    fun clearCache(context: Context, editionId: String) {
        if (editionId == "ur.taqiusmani") return
        val dir = File(context.filesDir, "translation_cache/$editionId")
        if (dir.exists()) dir.deleteRecursively()
        synchronized(memoryCache) {
            memoryCache.keys.removeAll { it.startsWith("$editionId:") }
        }
    }

    /** Strictly verifies surah number matches expectedSurah and numberInSurah > 0. */
    internal fun parseSurahResponse(raw: String, expectedSurah: Int): Map<Int, String> {
        val root = JSONObject(raw)
        val data = root.getJSONObject("data")
        val actualSurah = data.optInt("number", -1)
        require(actualSurah == expectedSurah) { "Surah mismatch: expected $expectedSurah, got $actualSurah" }
        val ayahsArr = data.getJSONArray("ayahs")
        val map = linkedMapOf<Int, String>()
        for (i in 0 until ayahsArr.length()) {
            val obj = ayahsArr.optJSONObject(i) ?: continue
            val ayahNum = obj.optInt("numberInSurah", -1)
            val text = obj.optString("text", "").trim()
            if (ayahNum > 0 && text.isNotBlank()) {
                map[ayahNum] = text
            }
        }
        return map
    }

    private fun downloadRaw(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun loadSurah(
        context: Context,
        edition: TranslationEdition,
        surah: Int
    ): TranslationLoadState = withContext(Dispatchers.IO) {
        if (surah !in 1..114) return@withContext TranslationLoadState.Error("Invalid Surah number.")
        if (edition.isBundledOffline && edition.id == "ur.taqiusmani") {
            val map = getBundledTaqiUsmani(context)[surah]
            return@withContext if (!map.isNullOrEmpty()) {
                TranslationLoadState.Success(map, fromCache = true)
            } else {
                TranslationLoadState.Error("Offline Taqi Usmani dataset could not be loaded for Surah $surah.")
            }
        }
        val memKey = "${edition.id}:$surah"
        synchronized(memoryCache) { memoryCache[memKey] }?.let { cached ->
            return@withContext TranslationLoadState.Success(cached, fromCache = true)
        }
        val file = cacheFile(context, edition.id, surah)
        if (file.exists() && file.length() > 16L) {
            val parsed = runCatching { parseSurahResponse(file.readText(Charsets.UTF_8), surah) }.getOrNull()
            if (parsed != null && parsed.isNotEmpty()) {
                synchronized(memoryCache) { memoryCache[memKey] = parsed }
                return@withContext TranslationLoadState.Success(parsed, fromCache = true)
            }
        }
        val raw = runCatching { downloadRaw(surahUrl(edition.id, surah)) }.getOrElse { err ->
            return@withContext TranslationLoadState.Error(
                err.message ?: "Unable to fetch translation. Check your internet connection."
            )
        }
        val parsed = runCatching { parseSurahResponse(raw, surah) }.getOrElse { err ->
            return@withContext TranslationLoadState.Error("Translation parsing error: ${err.message}")
        }
        if (parsed.isEmpty()) {
            return@withContext TranslationLoadState.Error("No verified translation text returned for Surah $surah.")
        }
        runCatching { file.writeText(raw, Charsets.UTF_8) }
        synchronized(memoryCache) { memoryCache[memKey] = parsed }
        TranslationLoadState.Success(parsed, fromCache = false)
    }

    suspend fun downloadSurahForOffline(
        context: Context,
        edition: TranslationEdition,
        surah: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (edition.isBundledOffline) return@withContext Result.success(Unit)
        runCatching {
            val file = cacheFile(context, edition.id, surah)
            if (file.exists() && file.length() > 16L) return@runCatching
            val raw = downloadRaw(surahUrl(edition.id, surah))
            val parsed = parseSurahResponse(raw, surah)
            require(parsed.isNotEmpty()) { "Empty translation response for Surah $surah" }
            file.writeText(raw, Charsets.UTF_8)
            synchronized(memoryCache) { memoryCache["${edition.id}:$surah"] = parsed }
        }
    }
}

@Composable
internal fun QuranTranslationDialog(
    initialSurah: Int,
    surahList: List<Pair<Int, String>>, // (index, transliteration)
    getSurahArabicName: (Int) -> String,
    getSurahTotalAyahs: (Int) -> Int,
    getAyahArabic: (Int, Int) -> String,
    arabicFontFamily: FontFamily,
    readingBg: Color,
    readingText: Color,
    readingAccent: Color,
    onOpenTafsir: (Int, Int) -> Unit,
    onPreviousSurah: (Int) -> Unit,
    onNextSurah: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appLang = LocalDmLanguage.current
    val prefs = remember { context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var currentSurah by remember(initialSurah) { mutableIntStateOf(initialSurah.coerceIn(1, 114)) }
    var selectedEdition by remember(appLang) {
        val savedId = prefs.getString("edition_id_$appLang", null)
        mutableStateOf(
            DmTranslationEditions.firstOrNull { it.id == savedId && it.langCode == appLang }
                ?: defaultTranslationForLanguage(appLang)
        )
    }
    // Preserve legacy show_arabic preference when migrating to the new reading modes
    val legacyShowArabic = remember { prefs.getBoolean("show_arabic", true) }
    var readingMode by remember {
        mutableStateOf(QuranReadingMode.fromPrefs(prefs.getString("reading_mode", null), legacyShowArabic))
    }
    var showTransliteration by remember { mutableStateOf(prefs.getBoolean("show_transliteration", true)) }
    val showArabic = readingMode.showsArabic
    val showTransliterationEffective = readingMode.showsTransliterationByMode && showTransliteration
    val showTranslation = readingMode.showsTranslation
    var textSizeSp by remember { mutableFloatStateOf(prefs.getFloat("text_size", 16f).coerceIn(13f, 26f)) }
    var transliterationSizeSp by remember { mutableFloatStateOf(prefs.getFloat("transliteration_size", 14.5f).coerceIn(11f, 24f)) }
    var arabicSizeSp by remember { mutableFloatStateOf(prefs.getFloat("arabic_size", 24f).coerceIn(18f, 38f)) }
    var showSettings by remember { mutableStateOf(false) }
    var showOfflinePanel by remember { mutableStateOf(false) }
    var showDownloadAllConfirm by remember { mutableStateOf(false) }
    var showSurahPicker by remember { mutableStateOf(false) }

    var state by remember { mutableStateOf<TranslationLoadState>(TranslationLoadState.Loading) }
    var transliterationAyahs by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var retryTick by remember { mutableIntStateOf(0) }
    var surahCached by remember { mutableStateOf(false) }
    var cachedCount by remember { mutableIntStateOf(0) }
    var savingSurah by remember { mutableStateOf(false) }
    var offlineMsg by remember { mutableStateOf("") }
    var bulkJob by remember { mutableStateOf<Job?>(null) }
    var bulkProgress by remember { mutableIntStateOf(0) }

    val surahName = remember(currentSurah, surahList) {
        surahList.firstOrNull { it.first == currentSurah }?.second ?: "Surah $currentSurah"
    }
    val surahArabic = remember(currentSurah) { getSurahArabicName(currentSurah) }
    val totalAyahs = remember(currentSurah) { getSurahTotalAyahs(currentSurah) }

    if (showSurahPicker) {
        var searchQuery by remember { mutableStateOf("") }
        val filteredSurahs = remember(searchQuery, surahList) {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) surahList
            else surahList.filter { (num, name) ->
                num.toString() == q ||
                    name.lowercase().contains(q) ||
                    getSurahArabicName(num).contains(searchQuery.trim())
            }
        }
        AlertDialog(
            onDismissRequest = { showSurahPicker = false },
            title = { Text(tx3("Select Surah", "সূরা নির্বাচন করুন", "سورت منتخب کریں"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        placeholder = {
                            Text(
                                tx3("Search number or name...", "নম্বর বা নাম খুঁজুন...", "نمبر یا نام تلاش کریں..."),
                                fontSize = 12.5.sp
                            )
                        }
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredSurahs, key = { it.first }) { (num, name) ->
                            val active = num == currentSurah
                            val ayahs = getSurahTotalAyahs(num)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) DmColors.primarySoft else Color.Transparent)
                                    .clickable {
                                        currentSurah = num
                                        showSurahPicker = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) DmColors.primary else DmColors.primarySoft,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = num.toString(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else DmColors.primary
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        color = DmColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tx3("$ayahs Ayahs", "$ayahs আয়াত", "$ayahs آیات"),
                                        fontSize = 10.5.sp,
                                        color = DmColors.textMuted
                                    )
                                }
                                Text(
                                    text = getSurahArabicName(num),
                                    fontFamily = FontFamily(Font(R.font.amiri_regular)),
                                    fontSize = 17.sp,
                                    color = DmColors.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSurahPicker = false }) {
                    Text(tx3("Close", "বন্ধ করুন", "بند کریں"))
                }
            }
        )
    }

    LaunchedEffect(currentSurah) {
        transliterationAyahs = QuranTransliterationRepository.loadSurah(context, currentSurah)
    }

    LaunchedEffect(selectedEdition, currentSurah, retryTick, showTranslation) {
        surahCached = QuranTranslationRepository.isSurahCached(context, selectedEdition.id, currentSurah)
        cachedCount = QuranTranslationRepository.cachedSurahCount(context, selectedEdition.id)
        if (!showTranslation) return@LaunchedEffect
        state = TranslationLoadState.Loading
        state = QuranTranslationRepository.loadSurah(context, selectedEdition, currentSurah)
        surahCached = QuranTranslationRepository.isSurahCached(context, selectedEdition.id, currentSurah)
        cachedCount = QuranTranslationRepository.cachedSurahCount(context, selectedEdition.id)
    }

    DisposableEffect(Unit) {
        onDispose { bulkJob?.cancel() }
    }

    val translationFont = when (selectedEdition.langCode) {
        "bn" -> UrduKalpurushFont
        "ur" -> UrduDisplayFont
        else -> FontFamily.Default
    }
    val translationDir = if (selectedEdition.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val translationLineHeight = if (selectedEdition.langCode == "ur") (textSizeSp * 2.05f).sp else (textSizeSp * 1.6f).sp
    val borderColor = readingText.copy(alpha = 0.14f)
    val cardBg = readingText.copy(alpha = 0.05f)

    if (showDownloadAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDownloadAllConfirm = false },
            title = { Text(tx3("Download Full Translation?", "সম্পূর্ণ অনুবাদ ডাউনলোড করবেন?", "مکمل ترجمہ ڈاؤن لوڈ کریں؟")) },
            text = {
                Text(
                    tx3(
                        "Downloads all 114 Surahs of ${selectedEdition.translatorName} (${selectedEdition.nativeLang}) for offline reading (approx. 1.5–3 MB). You can cancel or clear cache anytime.",
                        "অফলাইনে পড়ার জন্য ${selectedEdition.translatorName}-এর ১১৪টি সূরার অনুবাদ ডাউনলোড হবে (প্রায় ১.৫–৩ MB)। যেকোনো সময় বাতিল বা মুছে ফেলা যাবে।",
                        "آف لائن مطالعے کے لیے ${selectedEdition.translatorName} کی تمام 114 سورتوں کا ترجمہ ڈاؤن لوڈ ہوگا (تقریباً 1.5–3 MB)۔"
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadAllConfirm = false
                    bulkJob?.cancel()
                    bulkProgress = 0
                    offlineMsg = ""
                    val ed = selectedEdition
                    bulkJob = scope.launch {
                        var fails = 0
                        try {
                            for (s in 1..114) {
                                if (!isActive) break
                                val r = QuranTranslationRepository.downloadSurahForOffline(context, ed, s)
                                if (r.isFailure) fails++
                                bulkProgress = s
                                cachedCount = QuranTranslationRepository.cachedSurahCount(context, ed.id)
                            }
                            offlineMsg = if (fails == 0) {
                                "All 114 Surahs saved offline."
                            } else {
                                "Saved with $fails failed Surah(s). Tap again to retry."
                            }
                            surahCached = QuranTranslationRepository.isSurahCached(context, ed.id, currentSurah)
                        } catch (_: CancellationException) {
                            offlineMsg = "Paused at $bulkProgress / 114."
                        } finally {
                            bulkJob = null
                        }
                    }
                }) { Text(tx3("Download", "ডাউনলোড", "ڈاؤن لوڈ")) }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadAllConfirm = false }) {
                    Text(tx3("Cancel", "বাতিল", "منسوخ"))
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = readingBg) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ── Header Bar ───────────────────────────────────────────────
                Surface(color = readingBg, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = readingText)
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = readingAccent.copy(alpha = 0.08f),
                                border = BorderStroke(0.8.dp, readingAccent.copy(alpha = 0.25f)),
                                onClick = { showSurahPicker = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$currentSurah. $surahName",
                                            fontFamily = FontFamily.Default,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = readingAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when (readingMode) {
                                                QuranReadingMode.ARABIC_ONLY -> "Arabic Only · $totalAyahs Ayahs"
                                                QuranReadingMode.ARABIC_TRANSLITERATION -> "Arabic + Transliteration · $totalAyahs Ayahs"
                                                else -> "${selectedEdition.shortLabel} · ${selectedEdition.nativeLang} · $totalAyahs Ayahs"
                                            },
                                            fontFamily = FontFamily.Default,
                                            fontSize = 10.5.sp,
                                            color = readingText.copy(alpha = 0.72f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = tx3("Select Surah", "সূরা নির্বাচন করুন", "سورت منتخب کریں"),
                                        tint = readingAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { showSettings = !showSettings }) {
                                Icon(
                                    Icons.Outlined.Tune,
                                    contentDescription = "Display settings",
                                    tint = if (showSettings) readingAccent else readingText.copy(alpha = 0.78f)
                                )
                            }
                            IconButton(onClick = { showOfflinePanel = !showOfflinePanel }) {
                                Icon(
                                    if (surahCached) Icons.Outlined.DownloadDone else Icons.Outlined.CloudDownload,
                                    contentDescription = "Offline download",
                                    tint = if (surahCached) DmBrandColors.Success else readingText.copy(alpha = 0.78f)
                                )
                            }
                        }

                        // Reading Mode selector (3 primary modes + legacy Translation Only)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val modes = listOf(
                                QuranReadingMode.ARABIC_ONLY to tx3("Arabic Only", "শুধু আরবি", "صرف عربی"),
                                QuranReadingMode.ARABIC_TRANSLITERATION to tx3("Arabic + Transliteration", "আরবি + উচ্চারণ", "عربی + تلفظ"),
                                QuranReadingMode.ARABIC_TRANSLITERATION_TRANSLATION to tx3("Arabic + Transliteration + Translation", "আরবি + উচ্চারণ + অনুবাদ", "عربی + تلفظ + ترجمہ"),
                                QuranReadingMode.TRANSLATION_ONLY to tx3("Translation Only", "শুধু অনুবাদ", "صرف ترجمہ")
                            )
                            items(modes, key = { it.first.prefValue }) { (mode, label) ->
                                FilterChip(
                                    selected = readingMode == mode,
                                    onClick = {
                                        readingMode = mode
                                        val editor = prefs.edit()
                                            .putString("reading_mode", mode.prefValue)
                                            .putBoolean("show_arabic", mode.showsArabic)
                                        if (mode == QuranReadingMode.ARABIC_TRANSLITERATION) {
                                            showTransliteration = true
                                            editor.putBoolean("show_transliteration", true)
                                        }
                                        editor.apply()
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 11.5.sp,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }

                        // Language Switcher & Translator Edition selector (when Translation is visible)
                        if (showTranslation) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("bn" to "বাংলা", "en" to "English", "ur" to "اردو").forEach { (code, label) ->
                                    val active = selectedEdition.langCode == code
                                    FilterChip(
                                        selected = active,
                                        onClick = {
                                            if (!active) {
                                                val savedForLang = prefs.getString("edition_id_$code", null)
                                                val ed = DmTranslationEditions.firstOrNull { it.id == savedForLang && it.langCode == code }
                                                    ?: defaultTranslationForLanguage(code)
                                                selectedEdition = ed
                                                prefs.edit().putString("edition_id_${ed.langCode}", ed.id).apply()
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                fontFamily = when (code) {
                                                    "bn" -> UrduKalpurushFont
                                                    "ur" -> UrduDisplayFont
                                                    else -> FontFamily.Default
                                                },
                                                fontSize = if (code == "ur") 14.sp else 12.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            val langEditions = remember(selectedEdition.langCode) {
                                DmTranslationEditions.filter { it.langCode == selectedEdition.langCode }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                items(langEditions) { ed ->
                                    val active = selectedEdition.id == ed.id
                                    AssistChip(
                                        onClick = {
                                            selectedEdition = ed
                                            prefs.edit().putString("edition_id_${ed.langCode}", ed.id).apply()
                                        },
                                        label = {
                                            Text(
                                                ed.shortLabel,
                                                fontFamily = FontFamily.Default,
                                                fontSize = 11.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                                color = if (active) readingAccent else readingText.copy(alpha = 0.78f)
                                            )
                                        },
                                        border = BorderStroke(
                                            if (active) 1.2.dp else 0.7.dp,
                                            if (active) readingAccent else borderColor
                                        )
                                    )
                                }
                            }
                        }

                        // Settings Panel (transliteration visibility + text sizes)
                        AnimatedVisibility(visible = showSettings) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = cardBg,
                                border = BorderStroke(0.8.dp, borderColor)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (readingMode.showsTransliterationByMode) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    tx3("Show Transliteration", "ইংরেজি উচ্চারণ দেখান", "انگریزی تلفظ دکھائیں"),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = readingText
                                                )
                                                Text(
                                                    if (showTransliteration) {
                                                        tx3("Enabled · diacritic-based (offline)", "চালু · ডায়াক্রিটিক ভিত্তিক (অফলাইন)", "فعال · اعرابی تلفظ (آف لائن)")
                                                    } else {
                                                        tx3("Hidden", "লুকানো", "چھپا ہوا")
                                                    },
                                                    fontSize = 10.5.sp,
                                                    color = readingText.copy(alpha = 0.68f)
                                                )
                                            }
                                            Switch(
                                                checked = showTransliteration,
                                                onCheckedChange = { enabled ->
                                                    showTransliteration = enabled
                                                    prefs.edit().putBoolean("show_transliteration", enabled).apply()
                                                }
                                            )
                                        }
                                        HorizontalDivider(color = borderColor, thickness = 0.6.dp)
                                    }
                                    if (showArabic) {
                                        Text(
                                            "Arabic size · ${arabicSizeSp.toInt()} sp",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = readingText
                                        )
                                        Slider(
                                            value = arabicSizeSp,
                                            onValueChange = {
                                                arabicSizeSp = it
                                                prefs.edit().putFloat("arabic_size", it).apply()
                                            },
                                            valueRange = 18f..38f,
                                            steps = 10
                                        )
                                    }
                                    if (showTransliterationEffective) {
                                        Text(
                                            "Transliteration size · ${transliterationSizeSp.toInt()} sp",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = readingText
                                        )
                                        Slider(
                                            value = transliterationSizeSp,
                                            onValueChange = {
                                                transliterationSizeSp = it
                                                prefs.edit().putFloat("transliteration_size", it).apply()
                                            },
                                            valueRange = 11f..24f,
                                            steps = 12
                                        )
                                    }
                                    if (showTranslation) {
                                        Text(
                                            "Translation size · ${textSizeSp.toInt()} sp",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = readingText
                                        )
                                        Slider(
                                            value = textSizeSp,
                                            onValueChange = {
                                                textSizeSp = it
                                                prefs.edit().putFloat("text_size", it).apply()
                                            },
                                            valueRange = 13f..26f,
                                            steps = 12
                                        )
                                    }
                                }
                            }
                        }

                        // Offline Download Panel
                        AnimatedVisibility(visible = showOfflinePanel) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = cardBg,
                                border = BorderStroke(0.8.dp, borderColor)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "Offline (${selectedEdition.shortLabel})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = readingText
                                        )
                                        Text(
                                            "$cachedCount / 114 Surahs",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = readingAccent
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                if (savingSurah) return@OutlinedButton
                                                savingSurah = true
                                                offlineMsg = ""
                                                val ed = selectedEdition
                                                scope.launch {
                                                    val res = QuranTranslationRepository.downloadSurahForOffline(context, ed, currentSurah)
                                                    savingSurah = false
                                                    surahCached = QuranTranslationRepository.isSurahCached(context, ed.id, currentSurah)
                                                    cachedCount = QuranTranslationRepository.cachedSurahCount(context, ed.id)
                                                    offlineMsg = if (res.isSuccess) "Surah $currentSurah saved offline."
                                                    else "Failed: ${res.exceptionOrNull()?.message}"
                                                }
                                            },
                                            enabled = !surahCached && !savingSurah && bulkJob == null,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (surahCached) "Saved" else if (savingSurah) "Saving…" else "Save Surah", fontSize = 11.5.sp)
                                        }
                                        Button(
                                            onClick = {
                                                if (bulkJob != null) bulkJob?.cancel()
                                                else showDownloadAllConfirm = true
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (bulkJob != null) "Cancel ($bulkProgress/114)" else "Download All", fontSize = 11.5.sp)
                                        }
                                    }
                                    if (bulkJob != null) {
                                        LinearProgressIndicator(
                                            progress = { bulkProgress / 114f },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50))
                                        )
                                    }
                                    if (offlineMsg.isNotBlank()) {
                                        Text(offlineMsg, fontSize = 11.sp, color = readingText.copy(alpha = 0.78f))
                                    }
                                    if (cachedCount > 0 && bulkJob == null) {
                                        TextButton(
                                            onClick = {
                                                QuranTranslationRepository.clearCache(context, selectedEdition.id)
                                                surahCached = false
                                                cachedCount = 0
                                                offlineMsg = "Cache cleared for ${selectedEdition.shortLabel}."
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text("Clear cached files", fontSize = 11.sp, color = DmBrandColors.Error)
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = borderColor, thickness = 0.8.dp)
                    }
                }

                // ── Main Content ─────────────────────────────────────────────
                val current = state
                val shouldBlockOnTranslation = showTranslation && current !is TranslationLoadState.Success
                when {
                    shouldBlockOnTranslation && current is TranslationLoadState.Loading -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = readingAccent, strokeWidth = 2.5.dp)
                                Text(
                                    tx3("Loading verified translation…", "অনুবাদ লোড হচ্ছে…", "ترجمہ لوڈ ہو رہا ہے…"),
                                    fontSize = 13.sp,
                                    color = readingText.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    shouldBlockOnTranslation && current is TranslationLoadState.Error -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cardBg,
                                border = BorderStroke(0.8.dp, DmBrandColors.Error.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Translation unavailable", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = readingText)
                                    Text(current.message, fontSize = 12.5.sp, color = readingText.copy(alpha = 0.78f), textAlign = TextAlign.Center)
                                    OutlinedButton(onClick = { retryTick++ }) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tx3("Retry", "আবার চেষ্টা করুন", "دوبارہ کوشش کریں"))
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val successState = current as? TranslationLoadState.Success
                        val translationAyahs = successState?.ayahs.orEmpty()
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Surah Title & Attribution Header
                            item(key = "surah_header") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = readingAccent.copy(alpha = 0.08f),
                                    border = BorderStroke(0.7.dp, readingAccent.copy(alpha = 0.25f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Text(
                                                text = surahArabic,
                                                fontFamily = FontFamily(Font(R.font.amiri_regular)),
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = readingAccent
                                            )
                                        }
                                        Text(
                                            text = "$surahName · $totalAyahs Ayahs",
                                            fontFamily = FontFamily.Default,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = readingText
                                        )
                                        if (showTranslation) {
                                            Text(
                                                text = "Translator: ${selectedEdition.translatorName}",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 10.5.sp,
                                                color = readingText.copy(alpha = 0.72f),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        if (showTransliterationEffective) {
                                            Text(
                                                text = "Transliteration: ${QuranTransliterationRepository.SOURCE_LABEL} · Rule-based reading aid; not a substitute for Arabic, Tajweed, or Makharij.",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 10.sp,
                                                lineHeight = 14.sp,
                                                color = readingText.copy(alpha = 0.68f),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        if (!showTranslation || selectedEdition.isBundledOffline || successState?.fromCache == true) {
                                            Text(
                                                text = if (!showTranslation || selectedEdition.isBundledOffline) {
                                                    tx3("Available offline", "অফলাইনে সংরক্ষিত", "آف لائن دستیاب")
                                                } else {
                                                    tx3("Saved offline", "অফলাইনে সংরক্ষিত", "آف لائن محفوظ")
                                                },
                                                fontFamily = FontFamily.Default,
                                                fontSize = 10.sp,
                                                color = DmBrandColors.Success
                                            )
                                        }
                                    }
                                }
                            }

                            // Ayah-by-Ayah Cards (1. Arabic -> 2. Transliteration -> 3. Translation)
                            items((1..totalAyahs).toList(), key = { "tr_${currentSurah}_$it" }) { ayahNum ->
                                val trText = if (showTranslation) translationAyahs[ayahNum] else null
                                val translitText = if (showTransliterationEffective) transliterationAyahs[ayahNum] else null
                                val arText = if (showArabic) getAyahArabic(currentSurah, ayahNum) else ""
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = cardBg,
                                    border = BorderStroke(0.7.dp, borderColor)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = readingAccent.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "$currentSurah:$ayahNum",
                                                    fontFamily = FontFamily.Default,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = readingAccent,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            TextButton(
                                                onClick = { onOpenTafsir(currentSurah, ayahNum) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.AutoStories,
                                                    contentDescription = null,
                                                    tint = readingAccent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    tx3("Tafsir", "তাফসীর", "تفسیر"),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = readingAccent
                                                )
                                            }
                                        }
                                        // 1. Original Arabic Quranic Text (RTL)
                                        if (showArabic && arText.isNotBlank()) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                                Text(
                                                    text = arText,
                                                    fontFamily = arabicFontFamily,
                                                    fontSize = arabicSizeSp.sp,
                                                    lineHeight = (arabicSizeSp * 1.85f).sp,
                                                    color = readingText,
                                                    textAlign = TextAlign.Right,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                            if (showTransliterationEffective || showTranslation) {
                                                HorizontalDivider(color = borderColor, thickness = 0.6.dp)
                                            }
                                        }
                                        // 2. English Transliteration (Diacritic-Based, LTR, subtle distinct style)
                                        if (showTransliterationEffective && !translitText.isNullOrBlank()) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                Surface(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = readingAccent.copy(alpha = 0.06f),
                                                    border = BorderStroke(0.6.dp, readingAccent.copy(alpha = 0.16f))
                                                ) {
                                                    Text(
                                                        text = translitText,
                                                        fontFamily = FontFamily.SansSerif,
                                                        fontSize = transliterationSizeSp.sp,
                                                        lineHeight = (transliterationSizeSp * 1.55f).sp,
                                                        letterSpacing = 0.1.sp,
                                                        color = readingAccent.copy(alpha = 0.90f),
                                                        textAlign = TextAlign.Start,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                                    )
                                                }
                                            }
                                        }
                                        // 3. Existing Translation (LTR/RTL per edition)
                                        if (showTranslation) {
                                            if (!trText.isNullOrBlank()) {
                                                CompositionLocalProvider(LocalLayoutDirection provides translationDir) {
                                                    Text(
                                                        text = if (selectedEdition.langCode == "ur") stripUrduKashida(trText) else trText,
                                                        fontFamily = translationFont,
                                                        fontSize = textSizeSp.sp,
                                                        lineHeight = translationLineHeight,
                                                        letterSpacing = 0.sp,
                                                        color = readingText.copy(alpha = 0.92f),
                                                        textAlign = if (selectedEdition.isRtl) TextAlign.Right else TextAlign.Start,
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    "Translation unavailable for $currentSurah:$ayahNum in ${selectedEdition.shortLabel}.",
                                                    fontFamily = FontFamily.Default,
                                                    fontSize = 12.sp,
                                                    color = readingText.copy(alpha = 0.6f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Previous / Next Surah navigation
                            item(key = "surah_nav") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (currentSurah > 1) {
                                        OutlinedButton(
                                            onClick = {
                                                currentSurah -= 1
                                                onPreviousSurah(currentSurah)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(tx3("‹ Prev Surah", "‹ আগের সূরা", "‹ پچھلی سورت"), fontSize = 12.sp)
                                        }
                                    }
                                    if (currentSurah < 114) {
                                        Button(
                                            onClick = {
                                                currentSurah += 1
                                                onNextSurah(currentSurah)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(tx3("Next Surah ›", "পরের সূরা ›", "اگلی سورت ›"), fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Always-visible bottom Surah Navigation Bar (handles Surah 1 and 114 boundaries)
                Surface(
                    color = readingBg,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        HorizontalDivider(color = borderColor, thickness = 0.7.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (currentSurah > 1) {
                                        currentSurah -= 1
                                        onPreviousSurah(currentSurah)
                                    }
                                },
                                enabled = currentSurah > 1,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tx3("‹ Prev Surah", "‹ আগের সূরা", "‹ پچھلی سورت"), fontSize = 12.sp, maxLines = 1)
                            }
                            Text(
                                text = "$currentSurah / 114",
                                fontFamily = FontFamily.Default,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = readingAccent
                            )
                            Button(
                                onClick = {
                                    if (currentSurah < 114) {
                                        currentSurah += 1
                                        onNextSurah(currentSurah)
                                    }
                                },
                                enabled = currentSurah < 114,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tx3("Next Surah ›", "পরের সূরা ›", "اگلی سورت ›"), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
