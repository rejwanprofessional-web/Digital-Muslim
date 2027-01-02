package com.digitalmuslim.app

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

internal enum class TafsirLanguage(
    val code: String,
    val nativeLabel: String,
    val editionSlug: String,
    val editionTitle: String,
    val attribution: String,
    val sourceRef: String,
    val isRtl: Boolean
) {
    BENGALI(
        code = "bn",
        nativeLabel = "বাংলা",
        editionSlug = "bn-tafseer-ibn-e-kaseer",
        editionTitle = "Tafsir Ibn Kathir (তাফসীর ইবনে কাসীর)",
        attribution = "Hafiz Ibn Kathir · Tawheed Publication (Bengali Edition)",
        sourceRef = "Source: Tafsir Ibn Kathir (Tawheed Publication)",
        isRtl = false
    ),
    ENGLISH(
        code = "en",
        nativeLabel = "English",
        editionSlug = "en-tafisr-ibn-kathir",
        editionTitle = "Tafsir Ibn Kathir (Abridged)",
        attribution = "Hafiz Ibn Kathir · Darussalam Abridged English Edition",
        sourceRef = "Source: Tafsir Ibn Kathir (Darussalam Abridged)",
        isRtl = false
    ),
    URDU(
        code = "ur",
        nativeLabel = "اردو",
        editionSlug = "tafseer-ibn-e-kaseer-urdu",
        editionTitle = "تفسیر ابنِ کثیر (اردو)",
        attribution = "Hafiz Ibn Kathir · Verified Urdu Translation (Tafsir al-Qur'an al-Azim)",
        sourceRef = "Source: Tafsir Ibn Kathir (Urdu Edition)",
        isRtl = true
    );

    companion object {
        fun fromAppLanguage(lang: String): TafsirLanguage = when (lang) {
            "bn" -> BENGALI
            "ur" -> URDU
            else -> ENGLISH
        }
    }
}

internal sealed class TafsirLoadState {
    data object Loading : TafsirLoadState()
    data class Success(val text: String, val fromOfflineCache: Boolean) : TafsirLoadState()
    data class Unavailable(val reason: String) : TafsirLoadState()
    data class Error(val message: String) : TafsirLoadState()
}

internal object TafsirIbnKathirRepository {
    private const val PINNED_TAG = "v1.2.3"
    private val memoryCache = mutableMapOf<String, Map<Int, String>>()

    private fun primaryUrl(slug: String, surah: Int): String =
        "https://raw.githubusercontent.com/spa5k/tafsir_api/$PINNED_TAG/tafsir/$slug/$surah.json"

    private fun mirrorUrl(slug: String, surah: Int): String =
        "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@$PINNED_TAG/tafsir/$slug/$surah.json"

    private fun cacheDir(context: Context, slug: String): File =
        File(context.filesDir, "tafsir_cache/$slug").apply { mkdirs() }

    private fun cacheFile(context: Context, slug: String, surah: Int): File =
        File(cacheDir(context, slug), "$surah.json")

    fun peekCachedAyah(edition: TafsirLanguage, surah: Int, ayah: Int): TafsirLoadState? {
        val cached = synchronized(memoryCache) { memoryCache["${edition.editionSlug}:$surah"] } ?: return null
        val text = cached[ayah]
        return if (!text.isNullOrBlank()) {
            TafsirLoadState.Success(text, fromOfflineCache = true)
        } else {
            TafsirLoadState.Unavailable(
                "Verified Tafsir Ibn Kathir text is unavailable for Surah $surah, Ayah $ayah in ${edition.editionTitle}."
            )
        }
    }

    internal fun splitParagraphs(text: String): List<String> =
        text.split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(text) }

    fun isSurahCached(context: Context, edition: TafsirLanguage, surah: Int): Boolean {
        val f = cacheFile(context, edition.editionSlug, surah)
        return f.exists() && f.length() > 16L
    }

    fun cachedSurahCount(context: Context, edition: TafsirLanguage): Int {
        val dir = File(context.filesDir, "tafsir_cache/${edition.editionSlug}")
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.name.endsWith(".json") && it.length() > 16L } ?: 0
    }

    fun clearCache(context: Context, edition: TafsirLanguage) {
        val dir = File(context.filesDir, "tafsir_cache/${edition.editionSlug}")
        if (dir.exists()) dir.deleteRecursively()
        synchronized(memoryCache) {
            memoryCache.keys.removeAll { it.startsWith("${edition.editionSlug}:") }
        }
    }

    /**
     * Parses a verified Surah JSON strictly matching surah == expectedSurah.
     * Supports both top-level JSONArray and {"ayahs": [...]} wrapper used by spa5k/tafsir_api.
     */
    internal fun parseSurahJson(raw: String, expectedSurah: Int): Map<Int, String> {
        val trimmed = raw.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONObject(trimmed).getJSONArray("ayahs")
        }
        val result = linkedMapOf<Int, String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val itemSurah = obj.optInt("surah", -1)
            val itemAyah = obj.optInt("ayah", -1)
            // Strict verification: reject mismatched Surah/Ayah indexing
            if (itemSurah != expectedSurah || itemAyah <= 0) continue
            val text = cleanTafsirText(obj.optString("text", ""))
            if (text.isNotBlank()) {
                result[itemAyah] = text
            }
        }
        return result
    }

    internal fun cleanTafsirText(raw: String): String {
        if (raw.isBlank()) return ""
        val withBreaks = if (raw.contains('<') && raw.contains('>')) {
            raw
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("(?i)</(p|div|h[1-6]|li)>"), "\n\n")
                .replace(Regex("<[^>]+>"), "")
        } else {
            raw
        }
        val decoded = withBreaks
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.let { code ->
                    runCatching { String(Character.toChars(code)) }.getOrNull()
                } ?: m.value
            }
        return decoded
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun downloadRaw(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 25_000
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

    suspend fun loadAyah(
        context: Context,
        edition: TafsirLanguage,
        surah: Int,
        ayah: Int
    ): TafsirLoadState = withContext(Dispatchers.IO) {
        if (surah !in 1..114 || ayah <= 0) {
            return@withContext TafsirLoadState.Unavailable("Invalid Surah or Ayah reference.")
        }
        val memKey = "${edition.editionSlug}:$surah"
        synchronized(memoryCache) { memoryCache[memKey] }?.let { cached ->
            val text = cached[ayah]
            return@withContext if (!text.isNullOrBlank()) {
                TafsirLoadState.Success(text, fromOfflineCache = true)
            } else {
                TafsirLoadState.Unavailable(
                    "Verified Tafsir Ibn Kathir text is unavailable for Surah $surah, Ayah $ayah in ${edition.editionTitle}."
                )
            }
        }

        val file = cacheFile(context, edition.editionSlug, surah)
        if (file.exists() && file.length() > 16L) {
            val parsed = runCatching { parseSurahJson(file.readText(Charsets.UTF_8), surah) }.getOrNull()
            if (parsed != null && parsed.isNotEmpty()) {
                synchronized(memoryCache) { memoryCache[memKey] = parsed }
                val text = parsed[ayah]
                return@withContext if (!text.isNullOrBlank()) {
                    TafsirLoadState.Success(text, fromOfflineCache = true)
                } else {
                    TafsirLoadState.Unavailable(
                        "Verified Tafsir Ibn Kathir text is unavailable for Surah $surah, Ayah $ayah in ${edition.editionTitle}."
                    )
                }
            }
        }

        val rawResult = runCatching { downloadRaw(primaryUrl(edition.editionSlug, surah)) }
            .recoverCatching { downloadRaw(mirrorUrl(edition.editionSlug, surah)) }

        val raw = rawResult.getOrElse { err ->
            return@withContext TafsirLoadState.Error(
                err.message ?: "Unable to connect. Download this Surah when online for offline reading."
            )
        }

        val parsed = runCatching { parseSurahJson(raw, surah) }.getOrElse { err ->
            return@withContext TafsirLoadState.Error("Verified Tafsir parsing failed: ${err.message}")
        }
        if (parsed.isEmpty()) {
            return@withContext TafsirLoadState.Unavailable(
                "Verified Tafsir Ibn Kathir entries were not found for Surah $surah in this edition."
            )
        }

        // Persist valid Surah JSON for offline reading
        runCatching { file.writeText(raw, Charsets.UTF_8) }
        synchronized(memoryCache) { memoryCache[memKey] = parsed }

        val text = parsed[ayah]
        if (!text.isNullOrBlank()) {
            TafsirLoadState.Success(text, fromOfflineCache = false)
        } else {
            TafsirLoadState.Unavailable(
                "Verified Tafsir Ibn Kathir text is unavailable for Surah $surah, Ayah $ayah in ${edition.editionTitle}."
            )
        }
    }

    suspend fun downloadSurahForOffline(
        context: Context,
        edition: TafsirLanguage,
        surah: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = cacheFile(context, edition.editionSlug, surah)
            if (file.exists() && file.length() > 16L) return@runCatching
            val raw = runCatching { downloadRaw(primaryUrl(edition.editionSlug, surah)) }
                .recoverCatching { downloadRaw(mirrorUrl(edition.editionSlug, surah)) }
                .getOrThrow()
            val parsed = parseSurahJson(raw, surah)
            require(parsed.isNotEmpty()) { "Empty or mismatched Tafsir response for Surah $surah" }
            file.writeText(raw, Charsets.UTF_8)
            synchronized(memoryCache) {
                memoryCache["${edition.editionSlug}:$surah"] = parsed
            }
        }
    }
}

@Composable
internal fun TafsirIbnKathirDialog(
    surahNumber: Int,
    surahArabicName: String,
    surahTransliteration: String,
    surahTotalAyahs: Int,
    initialAyah: Int,
    getAyahArabic: (Int) -> String,
    arabicFontFamily: FontFamily,
    readingBg: Color,
    readingText: Color,
    readingAccent: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appLang = LocalDmLanguage.current
    val prefs = remember { context.getSharedPreferences("tafsir_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var currentAyah by remember(surahNumber, initialAyah) {
        mutableIntStateOf(initialAyah.coerceIn(1, surahTotalAyahs.coerceAtLeast(1)))
    }
    var selectedEdition by remember {
        val saved = prefs.getString("last_lang", null)
        val initial = TafsirLanguage.values().firstOrNull { it.code == saved }
            ?: TafsirLanguage.fromAppLanguage(appLang)
        mutableStateOf(initial)
    }
    var textSizeSp by remember { mutableFloatStateOf(prefs.getFloat("text_size", 16f).coerceIn(13f, 26f)) }
    var lineSpacingMult by remember { mutableFloatStateOf(prefs.getFloat("line_spacing", 1.65f).coerceIn(1.35f, 2.2f)) }
    var showTextControls by remember { mutableStateOf(false) }
    var showOfflinePanel by remember { mutableStateOf(false) }
    var showDownloadAllConfirm by remember { mutableStateOf(false) }

    var state by remember { mutableStateOf<TafsirLoadState>(TafsirLoadState.Loading) }
    var retryTick by remember { mutableIntStateOf(0) }
    var cachedCount by remember { mutableIntStateOf(0) }
    var surahCached by remember { mutableStateOf(false) }
    var downloadingSurah by remember { mutableStateOf(false) }
    var offlineStatusMsg by remember { mutableStateOf("") }
    var bulkJob by remember { mutableStateOf<Job?>(null) }
    var bulkProgress by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    var lastDirection by remember { mutableIntStateOf(1) }
    var parsedParagraphs by remember { mutableStateOf<List<AnnotatedString>>(emptyList()) }

    // Scan disk cache count off the main thread only when edition/surah changes
    LaunchedEffect(selectedEdition, surahNumber) {
        val (cached, count) = withContext(Dispatchers.IO) {
            TafsirIbnKathirRepository.isSurahCached(context, selectedEdition, surahNumber) to
                TafsirIbnKathirRepository.cachedSurahCount(context, selectedEdition)
        }
        surahCached = cached
        cachedCount = count
    }

    LaunchedEffect(selectedEdition, surahNumber, currentAyah, retryTick) {
        val instant = if (retryTick == 0) {
            TafsirIbnKathirRepository.peekCachedAyah(selectedEdition, surahNumber, currentAyah)
        } else null
        if (instant != null) {
            state = instant
        } else {
            state = TafsirLoadState.Loading
            parsedParagraphs = emptyList()
            val loaded = TafsirIbnKathirRepository.loadAyah(context, selectedEdition, surahNumber, currentAyah)
            state = loaded
            if (loaded is TafsirLoadState.Success && !surahCached) {
                val (cached, count) = withContext(Dispatchers.IO) {
                    TafsirIbnKathirRepository.isSurahCached(context, selectedEdition, surahNumber) to
                        TafsirIbnKathirRepository.cachedSurahCount(context, selectedEdition)
                }
                surahCached = cached
                cachedCount = count
            }
        }
        listState.scrollToItem(0)
    }

    // Parse heavy Arabic/Urdu typography runs on Dispatchers.Default so UI stays 60fps
    LaunchedEffect(state, selectedEdition, textSizeSp) {
        val success = state as? TafsirLoadState.Success ?: run {
            parsedParagraphs = emptyList()
            return@LaunchedEffect
        }
        val edition = selectedEdition
        val sizeSp = textSizeSp
        val blocks = withContext(Dispatchers.Default) {
            TafsirIbnKathirRepository.splitParagraphs(success.text).map { para ->
                TafsirTypographySegmenter.buildAnnotated(
                    rawText = para,
                    language = edition,
                    indopakFont = AppFonts.IndoPak,
                    arabicSizeSp = sizeSp * 1.16f
                )
            }
        }
        parsedParagraphs = blocks
    }

    DisposableEffect(Unit) {
        onDispose { bulkJob?.cancel() }
    }

    val tafsirFont = when (selectedEdition) {
        TafsirLanguage.BENGALI -> UrduKalpurushFont
        TafsirLanguage.URDU -> UrduDisplayFont
        TafsirLanguage.ENGLISH -> FontFamily.Default
    }
    val tafsirDir = if (selectedEdition.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val effectiveLineHeight = if (selectedEdition == TafsirLanguage.URDU) {
        (textSizeSp * (lineSpacingMult + 0.35f)).sp
    } else {
        (textSizeSp * lineSpacingMult).sp
    }

    val ayahArabic = remember(surahNumber, currentAyah) { getAyahArabic(currentAyah) }
    val surfaceBorder = readingText.copy(alpha = 0.14f)
    val subtleSurface = readingText.copy(alpha = 0.06f)

    if (showDownloadAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDownloadAllConfirm = false },
            title = { Text(tx3("Download Full Tafsir Offline?", "সম্পূর্ণ তাফসীর ডাউনলোড করবেন?", "مکمل تفسیر ڈاؤن لوڈ کریں؟")) },
            text = {
                Text(
                    tx3(
                        "This downloads all 114 Surahs of ${selectedEdition.editionTitle} for offline reading. Requires internet and device storage (approx. 15–45 MB depending on language). You can cancel or clear cache anytime.",
                        "এটি অফলাইনে পড়ার জন্য ${selectedEdition.editionTitle}-এর ১১৪টি সূরা ডাউনলোড করবে। আনুমানিক ১৫–৪৫ MB জায়গা প্রয়োজন হতে পারে। যেকোনো সময় বাতিল বা মুছে ফেলা যাবে।",
                        "اس سے آف لائن مطالعے کے لیے ${selectedEdition.editionTitle} کی تمام 114 سورتیں ڈاؤن لوڈ ہوں گی۔ تقریباً 15–45 MB جگہ درکار ہوگی۔ کسی بھی وقت منسوخ یا صاف کیا جا سکتا ہے۔"
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadAllConfirm = false
                    bulkJob?.cancel()
                    bulkProgress = 0
                    offlineStatusMsg = ""
                    val edition = selectedEdition
                    bulkJob = scope.launch {
                        var failures = 0
                        try {
                            for (s in 1..114) {
                                if (!isActive) break
                                val res = TafsirIbnKathirRepository.downloadSurahForOffline(context, edition, s)
                                if (res.isFailure) failures++
                                bulkProgress = s
                                cachedCount = TafsirIbnKathirRepository.cachedSurahCount(context, edition)
                            }
                            offlineStatusMsg = if (failures == 0) {
                                "All 114 Surahs saved offline for ${edition.nativeLabel}."
                            } else {
                                "Saved with $failures failed Surah(s). Tap again to retry missing Surahs."
                            }
                            surahCached = TafsirIbnKathirRepository.isSurahCached(context, edition, surahNumber)
                        } catch (_: CancellationException) {
                            offlineStatusMsg = "Download paused at $bulkProgress/114."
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
        DmSheetEntrance {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = readingBg
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ── Top Bar ──────────────────────────────────────────────────
                Surface(
                    color = readingBg,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = tx3("Close", "বন্ধ করুন", "بند کریں"),
                                    tint = readingText
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx3("Tafsir Ibn Kathir", "তাফসীর ইবনে কাসীর", "تفسیر ابنِ کثیر"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = readingAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Surah $surahNumber: $surahTransliteration · Ayah $currentAyah / $surahTotalAyahs",
                                    fontFamily = FontFamily.Default,
                                    fontSize = 11.5.sp,
                                    color = readingText.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { showTextControls = !showTextControls }) {
                                Icon(
                                    Icons.Outlined.FormatSize,
                                    contentDescription = tx3("Text size", "ফন্ট সাইজ", "خط کا سائز"),
                                    tint = if (showTextControls) readingAccent else readingText.copy(alpha = 0.78f)
                                )
                            }
                            IconButton(onClick = { showOfflinePanel = !showOfflinePanel }) {
                                Icon(
                                    if (surahCached) Icons.Outlined.DownloadDone else Icons.Outlined.CloudDownload,
                                    contentDescription = tx3("Offline download", "অফলাইন ডাউনলোড", "آف لائن ڈاؤن لوڈ"),
                                    tint = if (surahCached) DmBrandColors.Success else readingText.copy(alpha = 0.78f)
                                )
                            }
                        }

                        // Language Switcher (Bengali / English / Urdu)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TafsirLanguage.values().forEach { lang ->
                                val selected = selectedEdition == lang
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedEdition = lang
                                        prefs.edit().putString("last_lang", lang.code).apply()
                                    },
                                    label = {
                                        Text(
                                            text = lang.nativeLabel,
                                            fontFamily = when (lang) {
                                                TafsirLanguage.BENGALI -> UrduKalpurushFont
                                                TafsirLanguage.URDU -> UrduDisplayFont
                                                TafsirLanguage.ENGLISH -> FontFamily.Default
                                            },
                                            fontSize = if (lang == TafsirLanguage.URDU) 15.sp else 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Adjustable Text Size & Line Spacing panel
                        AnimatedVisibility(visible = showTextControls) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = subtleSurface,
                                border = BorderStroke(0.8.dp, surfaceBorder)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "Text size · ${textSizeSp.toInt()} sp",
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
                                    Text(
                                        "Line spacing · ${"%.2f".format(lineSpacingMult)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = readingText
                                    )
                                    Slider(
                                        value = lineSpacingMult,
                                        onValueChange = {
                                            lineSpacingMult = it
                                            prefs.edit().putFloat("line_spacing", it).apply()
                                        },
                                        valueRange = 1.35f..2.2f,
                                        steps = 7
                                    )
                                }
                            }
                        }

                        // Offline Download Panel (User-Consented Only)
                        AnimatedVisibility(visible = showOfflinePanel) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = subtleSurface,
                                border = BorderStroke(0.8.dp, surfaceBorder)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Offline Cache (${selectedEdition.nativeLabel})",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = readingText
                                        )
                                        Text(
                                            text = "$cachedCount / 114 Surahs",
                                            fontSize = 11.5.sp,
                                            color = readingAccent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (downloadingSurah) return@OutlinedButton
                                                downloadingSurah = true
                                                offlineStatusMsg = ""
                                                val edition = selectedEdition
                                                scope.launch {
                                                    val res = TafsirIbnKathirRepository.downloadSurahForOffline(context, edition, surahNumber)
                                                    downloadingSurah = false
                                                    surahCached = TafsirIbnKathirRepository.isSurahCached(context, edition, surahNumber)
                                                    cachedCount = TafsirIbnKathirRepository.cachedSurahCount(context, edition)
                                                    offlineStatusMsg = if (res.isSuccess) {
                                                        "Surah $surahNumber saved for offline reading."
                                                    } else {
                                                        "Failed: ${res.exceptionOrNull()?.message}"
                                                    }
                                                }
                                            },
                                            enabled = !surahCached && !downloadingSurah && bulkJob == null,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (surahCached) "Surah Saved" else if (downloadingSurah) "Saving…" else "Save Surah",
                                                fontSize = 11.5.sp,
                                                maxLines = 1
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                if (bulkJob != null) {
                                                    bulkJob?.cancel()
                                                } else {
                                                    showDownloadAllConfirm = true
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                if (bulkJob != null) "Cancel ($bulkProgress/114)" else "Download All",
                                                fontSize = 11.5.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (bulkJob != null) {
                                        LinearProgressIndicator(
                                            progress = { bulkProgress / 114f },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50))
                                        )
                                    }
                                    if (offlineStatusMsg.isNotBlank()) {
                                        Text(offlineStatusMsg, fontSize = 11.sp, color = readingText.copy(alpha = 0.78f))
                                    }
                                    if (cachedCount > 0 && bulkJob == null) {
                                        TextButton(
                                            onClick = {
                                                TafsirIbnKathirRepository.clearCache(context, selectedEdition)
                                                surahCached = false
                                                cachedCount = 0
                                                offlineStatusMsg = "Offline cache cleared for ${selectedEdition.nativeLabel}."
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) {
                                            Text("Clear cached files", fontSize = 11.sp, color = DmBrandColors.Error)
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = surfaceBorder, thickness = 0.8.dp)
                    }
                }

                // ── Main Scrollable Content (LazyColumn + smooth directional transition) ──
                AnimatedContent(
                    targetState = Triple(selectedEdition, currentAyah, state),
                    transitionSpec = {
                        val dir = if (lastDirection >= 0) 1 else -1
                        (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { w -> dir * (w / 10) } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { w -> -dir * (w / 12) } + fadeOut(tween(130)))
                    },
                    contentKey = { (ed, ayah, st) -> "${ed.code}:$ayah:${st::class.simpleName}" },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "tafsir_ayah_transition"
                ) { (edition, ayah, current) ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Surah & Original Arabic Ayah Card
                        item(key = "ayah_card_$ayah") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = subtleSurface,
                                border = BorderStroke(0.8.dp, surfaceBorder)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$surahTransliteration ($surahNumber:$ayah)",
                                            fontFamily = FontFamily.Default,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = readingAccent
                                        )
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Text(
                                                text = surahArabicName,
                                                fontFamily = AppFonts.Amiri,
                                                fontSize = 18.sp,
                                                color = readingAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = ayahArabic,
                                            fontFamily = AppFonts.IndoPak,
                                            fontSize = 25.sp,
                                            lineHeight = 46.sp,
                                            color = readingText,
                                            textAlign = TextAlign.Right,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Source Attribution Banner
                        item(key = "attribution") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = readingAccent.copy(alpha = 0.08f),
                                border = BorderStroke(0.6.dp, readingAccent.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = edition.editionTitle,
                                        fontFamily = tafsirFont,
                                        fontSize = if (edition == TafsirLanguage.URDU) 15.sp else 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = readingAccent
                                    )
                                    Text(
                                        text = edition.attribution,
                                        fontFamily = FontFamily.Default,
                                        fontSize = 11.sp,
                                        color = readingText.copy(alpha = 0.78f)
                                    )
                                    Text(
                                        text = edition.sourceRef,
                                        fontFamily = FontFamily.Default,
                                        fontSize = 10.sp,
                                        color = readingText.copy(alpha = 0.62f)
                                    )
                                }
                            }
                        }

                        // Tafsir Body State
                        when (current) {
                            is TafsirLoadState.Loading -> {
                                item(key = "skeleton") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        DmReadingShimmerSkeleton(baseColor = readingText)
                                        Text(
                                            text = tx3(
                                                "Loading verified Tafsir Ibn Kathir…",
                                                "তাফসীর ইবনে কাসীর লোড হচ্ছে…",
                                                "تفسیر ابنِ کثیر لوڈ ہو رہی ہے…"
                                            ),
                                            fontSize = 12.sp,
                                            color = readingText.copy(alpha = 0.62f)
                                        )
                                    }
                                }
                            }

                            is TafsirLoadState.Success -> {
                                if (current.fromOfflineCache) {
                                    item(key = "cache_badge") {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.OfflinePin,
                                                contentDescription = null,
                                                tint = DmBrandColors.Success,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                tx3("Loaded from offline cache", "অফলাইন ক্যাশ থেকে লোড হয়েছে", "آف لائن کیش سے لوڈ ہوا"),
                                                fontFamily = if (edition == TafsirLanguage.URDU) UrduDisplayFont else FontFamily.Default,
                                                fontSize = 10.5.sp,
                                                color = DmBrandColors.Success,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                if (parsedParagraphs.isEmpty()) {
                                    item(key = "parsing_skeleton") {
                                        DmReadingShimmerSkeleton(baseColor = readingText)
                                    }
                                } else {
                                    itemsIndexed(
                                        items = parsedParagraphs,
                                        key = { idx, _ -> "p_${edition.code}_${ayah}_$idx" }
                                    ) { _, para ->
                                        CompositionLocalProvider(LocalLayoutDirection provides tafsirDir) {
                                            Text(
                                                text = para,
                                                fontFamily = tafsirFont,
                                                fontSize = textSizeSp.sp,
                                                lineHeight = effectiveLineHeight,
                                                letterSpacing = 0.sp,
                                                color = readingText,
                                                textAlign = if (edition.isRtl) TextAlign.Right else TextAlign.Start,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                                item(key = "inline_nav") {
                                    Column {
                                        Spacer(Modifier.height(6.dp))
                                        HorizontalDivider(color = surfaceBorder, thickness = 0.7.dp)
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = { if (currentAyah > 1) { lastDirection = -1; currentAyah-- } },
                                                enabled = currentAyah > 1,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(tx3("‹ Previous Ayah", "‹ আগের আয়াত", "‹ پچھلی آیت"), fontSize = 12.sp, maxLines = 1)
                                            }
                                            Button(
                                                onClick = { if (currentAyah < surahTotalAyahs) { lastDirection = 1; currentAyah++ } },
                                                enabled = currentAyah < surahTotalAyahs,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(tx3("Next Ayah ›", "পরের আয়াত ›", "اگلی آیت ›"), fontSize = 12.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }

                            is TafsirLoadState.Unavailable -> {
                                item(key = "unavail") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        color = subtleSurface,
                                        border = BorderStroke(0.8.dp, DmBrandColors.Warning.copy(alpha = 0.4f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Info,
                                                    contentDescription = null,
                                                    tint = DmBrandColors.Warning,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    "Content Unavailable",
                                                    fontFamily = FontFamily.Default,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = readingText
                                                )
                                            }
                                            Text(
                                                text = current.reason,
                                                fontFamily = FontFamily.Default,
                                                fontSize = 12.5.sp,
                                                color = readingText.copy(alpha = 0.8f),
                                                lineHeight = 19.sp
                                            )
                                            Text(
                                                text = "Per our authenticity policy, Digital Muslim never generates or substitutes missing Tafsir commentary.",
                                                fontFamily = FontFamily.Default,
                                                fontSize = 11.5.sp,
                                                color = readingText.copy(alpha = 0.62f),
                                                lineHeight = 17.sp
                                            )
                                        }
                                    }
                                }
                            }

                            is TafsirLoadState.Error -> {
                                item(key = "error") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        color = subtleSurface,
                                        border = BorderStroke(0.8.dp, DmBrandColors.Error.copy(alpha = 0.4f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                "Could not load Tafsir",
                                                fontFamily = FontFamily.Default,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = readingText
                                            )
                                            Text(
                                                current.message,
                                                fontFamily = FontFamily.Default,
                                                fontSize = 12.5.sp,
                                                color = readingText.copy(alpha = 0.78f)
                                            )
                                            OutlinedButton(onClick = { retryTick++ }) {
                                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(tx3("Retry", "আবার চেষ্টা করুন", "دوبارہ کوشش کریں"))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "bottom_pad") { Spacer(Modifier.height(10.dp)) }
                    }
                }

                // ── Bottom Ayah Navigation Bar ───────────────────────────────
                Surface(
                    color = readingBg,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        HorizontalDivider(color = surfaceBorder, thickness = 0.8.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { if (currentAyah > 1) { lastDirection = -1; currentAyah-- } },
                                enabled = currentAyah > 1,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tx3("‹ Prev Ayah", "‹ আগের আয়াত", "‹ پچھلی آیت"), fontSize = 12.sp, maxLines = 1)
                            }
                            Text(
                                text = "$currentAyah / $surahTotalAyahs",
                                fontFamily = FontFamily.Default,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = readingAccent
                            )
                            Button(
                                onClick = { if (currentAyah < surahTotalAyahs) { lastDirection = 1; currentAyah++ } },
                                enabled = currentAyah < surahTotalAyahs,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tx3("Next Ayah ›", "পরের আয়াত ›", "اگلی آیت ›"), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
