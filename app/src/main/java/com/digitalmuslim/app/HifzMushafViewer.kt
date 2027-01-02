package com.digitalmuslim.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val INDOPAK_15_TOTAL_PAGES = 610

internal object IndoPakMushafRepository {
    private const val BASE_URL = "https://pages.quietquran.com/indopak-15-kfgqpc"

    private val memoryCache = object : LruCache<Int, Bitmap>(28 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    private fun pageFileName(page: Int): String = "page%03d.png".format(page)
    private fun pageUrl(page: Int): String = "$BASE_URL/${pageFileName(page)}"
    private fun cacheDir(context: Context): File =
        File(context.filesDir, "indopak_15_pages").apply { mkdirs() }
    private fun cacheFile(context: Context, page: Int): File =
        File(cacheDir(context), pageFileName(page))

    fun isPageCached(context: Context, page: Int): Boolean {
        if (page !in 1..INDOPAK_15_TOTAL_PAGES) return false
        val f = cacheFile(context, page)
        return f.exists() && f.length() > 1024L
    }

    fun cachedPageCount(context: Context): Int {
        val dir = File(context.filesDir, "indopak_15_pages")
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.name.endsWith(".png") && it.length() > 1024L } ?: 0
    }

    fun clearCache(context: Context) {
        val dir = File(context.filesDir, "indopak_15_pages")
        if (dir.exists()) dir.deleteRecursively()
        memoryCache.evictAll()
    }

    /**
     * Safely trims uniform blank white outer margins from scanned Mushaf PNGs
     * while preserving a comfortable breathing margin so NO printed Surah name,
     * Juz name, page number, Ruku, or Waqf mark is ever clipped.
     */
    private fun trimOuterWhiteMargins(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 64 || h < 64) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        fun isInk(color: Int): Boolean {
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            return r < 244 || g < 244 || b < 244
        }

        val step = 2
        var top = 0
        var found = false
        while (top < h / 3 && !found) {
            var x = 0
            while (x < w) {
                if (isInk(pixels[top * w + x])) { found = true; break }
                x += step
            }
            if (!found) top += step
        }

        var bottom = h - 1
        found = false
        while (bottom > h * 2 / 3 && !found) {
            var x = 0
            while (x < w) {
                if (isInk(pixels[bottom * w + x])) { found = true; break }
                x += step
            }
            if (!found) bottom -= step
        }

        var left = 0
        found = false
        while (left < w / 3 && !found) {
            var y = top
            while (y <= bottom) {
                if (isInk(pixels[y * w + left])) { found = true; break }
                y += step
            }
            if (!found) left += step
        }

        var right = w - 1
        found = false
        while (right > w * 2 / 3 && !found) {
            var y = top
            while (y <= bottom) {
                if (isInk(pixels[y * w + right])) { found = true; break }
                y += step
            }
            if (!found) right -= step
        }

        // Preserve a safe ~1.2% margin around all detected ink
        val padX = max(6, (w * 0.012f).toInt())
        val padY = max(6, (h * 0.012f).toInt())
        val cropLeft = max(0, left - padX)
        val cropTop = max(0, top - padY)
        val cropRight = min(w - 1, right + padX)
        val cropBottom = min(h - 1, bottom + padY)
        val cropW = cropRight - cropLeft + 1
        val cropH = cropBottom - cropTop + 1

        if (cropW < w / 2 || cropH < h / 2 || (cropW >= w - 16 && cropH >= h - 16)) {
            return src
        }
        return runCatching {
            val cropped = Bitmap.createBitmap(src, cropLeft, cropTop, cropW, cropH)
            if (cropped !== src) src.recycle()
            cropped
        }.getOrDefault(src)
    }

    private fun decodeSafe(file: File): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            val maxDim = 2000
            while (bounds.outHeight / sample > maxDim || bounds.outWidth / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            trimOuterWhiteMargins(raw)
        }.getOrNull()
    }

    private fun downloadPageBytes(page: Int): ByteArray {
        val conn = (URL(pageUrl(page)).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            requestMethod = "GET"
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun loadPageBitmap(context: Context, page: Int): Result<Bitmap> = withContext(Dispatchers.IO) {
        if (page !in 1..INDOPAK_15_TOTAL_PAGES) {
            return@withContext Result.failure(IllegalArgumentException("Invalid page $page"))
        }
        memoryCache.get(page)?.let { if (!it.isRecycled) return@withContext Result.success(it) }

        val file = cacheFile(context, page)
        if (file.exists() && file.length() > 1024L) {
            decodeSafe(file)?.let { bmp ->
                memoryCache.put(page, bmp)
                return@withContext Result.success(bmp)
            }
        }

        runCatching {
            val bytes = downloadPageBytes(page)
            require(bytes.size > 1024) { "Incomplete image received for page $page" }
            val tmp = File(cacheDir(context), "${pageFileName(page)}.tmp")
            tmp.writeBytes(bytes)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
            val bmp = decodeSafe(file) ?: error("Unable to decode page $page")
            memoryCache.put(page, bmp)
            bmp
        }
    }

    suspend fun prefetchPage(context: Context, page: Int) = withContext(Dispatchers.IO) {
        if (page !in 1..INDOPAK_15_TOTAL_PAGES || isPageCached(context, page)) return@withContext
        runCatching {
            val bytes = downloadPageBytes(page)
            if (bytes.size > 1024) {
                val file = cacheFile(context, page)
                val tmp = File(cacheDir(context), "${pageFileName(page)}.tmp")
                tmp.writeBytes(bytes)
                if (file.exists()) file.delete()
                tmp.renameTo(file)
            }
        }
    }

    suspend fun downloadPageForOffline(context: Context, page: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (isPageCached(context, page)) return@runCatching
            val bytes = downloadPageBytes(page)
            require(bytes.size > 1024) { "Incomplete page $page" }
            val file = cacheFile(context, page)
            val tmp = File(cacheDir(context), "${pageFileName(page)}.tmp")
            tmp.writeBytes(bytes)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }
}

@Composable
internal fun HifzMushafDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hifz_mushaf_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    val savedPage = remember { prefs.getInt("last_page", 1).coerceIn(1, INDOPAK_15_TOTAL_PAGES) }
    val pagerState = rememberPagerState(
        initialPage = savedPage - 1,
        pageCount = { INDOPAK_15_TOTAL_PAGES }
    )
    val currentPage = pagerState.currentPage + 1

    // Live current Surah & Para/Juz computed from verified 610-page index
    val currentSurah = remember(currentPage) {
        IndoPak15SurahIndex.lastOrNull { it.startPage <= currentPage } ?: IndoPak15SurahIndex.first()
    }
    val currentJuz = remember(currentPage) {
        IndoPak15JuzIndex.lastOrNull { it.startPage <= currentPage } ?: IndoPak15JuzIndex.first()
    }

    var bookmarks by remember {
        val raw = prefs.getStringSet("bookmarks", emptySet()) ?: emptySet()
        mutableStateOf(raw.mapNotNull { it.toIntOrNull() }.toSet())
    }
    val isBookmarked = currentPage in bookmarks

    // Start in full-screen immersive mode so ONLY the Mushaf page fills the screen.
    // Tapping the page toggles the overlay controls smoothly.
    var showControls by remember { mutableStateOf(false) }
    var showNavPicker by remember { mutableStateOf(false) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var cachedCount by remember { mutableIntStateOf(IndoPakMushafRepository.cachedPageCount(context)) }
    var bulkJob by remember { mutableStateOf<Job?>(null) }
    var bulkProgress by remember { mutableIntStateOf(0) }
    var bulkStatus by remember { mutableStateOf("") }

    LaunchedEffect(currentPage) {
        prefs.edit().putInt("last_page", currentPage).apply()
        launch { IndoPakMushafRepository.prefetchPage(context, currentPage + 1) }
        launch { IndoPakMushafRepository.prefetchPage(context, currentPage - 1) }
    }

    val mushafPaperBg = Color(0xFFFFFDF7)
    val mushafGreen = Color(0xFF145B46)
    val mushafBorder = Color(0xFF1E7358).copy(alpha = 0.35f)
    val mushafInk = Color(0xFF161616)
    val overlayBg = Color(0xF7FFFDF7)

    // Combined Surah / Para (Juz) / Page Navigation Picker
    if (showNavPicker) {
        var selectedTab by remember { mutableIntStateOf(0) } // 0=Surah, 1=Para/Juz, 2=Page
        var searchQuery by remember { mutableStateOf("") }
        var pageInput by remember { mutableStateOf(currentPage.toString()) }
        val arabicFont = remember { FontFamily(Font(R.font.amiri_regular)) }

        AlertDialog(
            onDismissRequest = { showNavPicker = false },
            title = {
                Text(
                    tx3("Jump to Surah / Para", "সূরা / পারা নির্বাচন করুন", "سورت / پارہ منتخب کریں"),
                    fontWeight = FontWeight.Bold,
                    color = mushafGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent) {
                        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                            Text(tx3("Surah", "সূরা", "سورت"), modifier = Modifier.padding(vertical = 8.dp), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                            Text(tx3("Para / Juz", "পারা", "پارہ"), modifier = Modifier.padding(vertical = 8.dp), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                            Text(tx3("Page", "পৃষ্ঠা", "صفحہ"), modifier = Modifier.padding(vertical = 8.dp), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            val filtered = remember(searchQuery) {
                                val q = searchQuery.trim().lowercase()
                                if (q.isEmpty()) IndoPak15SurahIndex
                                else IndoPak15SurahIndex.filter {
                                    it.number.toString() == q ||
                                        it.nameEn.lowercase().contains(q) ||
                                        it.nameAr.contains(searchQuery.trim())
                                }
                            }
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                placeholder = { Text(tx3("Search Surah...", "সূরা খুঁজুন...", "سورت تلاش کریں..."), fontSize = 12.sp) }
                            )
                            LazyColumn(modifier = Modifier.heightIn(max = 320.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                items(filtered, key = { it.number }) { s ->
                                    val active = s.number == currentSurah.number
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) mushafGreen.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable {
                                                showNavPicker = false
                                                showControls = false
                                                scope.launch { pagerState.scrollToPage((s.startPage - 1).coerceIn(0, INDOPAK_15_TOTAL_PAGES - 1)) }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("${s.number}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = mushafGreen, modifier = Modifier.width(26.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(s.nameEn, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("p.${s.startPage} · ${s.totalAyahs} Ayahs", fontSize = 10.sp, color = Color.Gray)
                                        }
                                        Text(s.nameAr, fontFamily = arabicFont, fontSize = 16.sp, color = mushafGreen)
                                    }
                                }
                            }
                        }

                        1 -> {
                            LazyColumn(modifier = Modifier.heightIn(max = 360.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                items(IndoPak15JuzIndex, key = { it.number }) { j ->
                                    val active = j.number == currentJuz.number
                                    val startSurahName = remember(j.startSurah) {
                                        IndoPak15SurahIndex.firstOrNull { it.number == j.startSurah }?.nameEn ?: "Surah ${j.startSurah}"
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) mushafGreen.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable {
                                                showNavPicker = false
                                                showControls = false
                                                scope.launch { pagerState.scrollToPage((j.startPage - 1).coerceIn(0, INDOPAK_15_TOTAL_PAGES - 1)) }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                tx3("Para / Juz ${j.number}", "পারা ${j.number}", "پارہ ${j.number}"),
                                                fontSize = 13.5.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                                color = if (active) mushafGreen else mushafInk
                                            )
                                            Text("$startSurahName ${j.startSurah}:${j.startAyah}", fontSize = 10.5.sp, color = Color.Gray)
                                        }
                                        Text(
                                            tx3("Page ${j.startPage}", "পৃষ্ঠা ${j.startPage}", "صفحہ ${j.startPage}"),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = mushafGreen
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = pageInput,
                                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) pageInput = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    label = { Text(tx3("Page (1–$INDOPAK_15_TOTAL_PAGES)", "পৃষ্ঠা (১–$INDOPAK_15_TOTAL_PAGES)", "صفحہ (1–$INDOPAK_15_TOTAL_PAGES)")) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val target = pageInput.toIntOrNull()?.coerceIn(1, INDOPAK_15_TOTAL_PAGES)
                                        showNavPicker = false
                                        showControls = false
                                        if (target != null) scope.launch { pagerState.scrollToPage(target - 1) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = mushafGreen),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(tx3("Go to Page", "পৃষ্ঠায় যান", "صفحے پر جائیں")) }
                                if (bookmarks.isNotEmpty()) {
                                    Text(tx3("Saved Bookmarks:", "বুকমার্ক:", "محفوظ بُک مارک:"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = mushafGreen)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        bookmarks.sorted().take(5).forEach { bp ->
                                            AssistChip(
                                                onClick = {
                                                    showNavPicker = false
                                                    showControls = false
                                                    scope.launch { pagerState.scrollToPage(bp - 1) }
                                                },
                                                label = { Text("p.$bp", fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNavPicker = false }) { Text(tx3("Close", "বন্ধ করুন", "بند کریں")) }
            }
        )
    }

    if (showOfflineDialog) {
        AlertDialog(
            onDismissRequest = { showOfflineDialog = false },
            title = { Text(tx3("Offline 15-Line Mushaf", "অফলাইন ১৫-লাইন মুসহাফ", "آف لائن ۱۵ سطری مصحف"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tx3(
                            "Pages saved offline: $cachedCount / $INDOPAK_15_TOTAL_PAGES\nSource: King Fahd Complex IndoPak 15-Line Mushaf (Qudratullah layout).",
                            "অফলাইনে সংরক্ষিত পৃষ্ঠা: $cachedCount / $INDOPAK_15_TOTAL_PAGES\nউৎস: কিং ফাহাদ কমপ্লেক্স IndoPak ১৫-লাইন মুসহাফ।",
                            "آف لائن محفوظ صفحات: $cachedCount / $INDOPAK_15_TOTAL_PAGES\nماخذ: شاہ فہد کمپلیکس IndoPak ۱۵ سطری مصحف۔"
                        ),
                        fontSize = 12.5.sp
                    )
                    if (bulkJob != null) {
                        LinearProgressIndicator(progress = { bulkProgress.toFloat() / INDOPAK_15_TOTAL_PAGES }, modifier = Modifier.fillMaxWidth())
                        Text("Downloading: $bulkProgress / $INDOPAK_15_TOTAL_PAGES", fontSize = 11.5.sp, color = mushafGreen)
                    } else if (bulkStatus.isNotBlank()) {
                        Text(bulkStatus, fontSize = 11.5.sp, color = mushafGreen)
                    }
                }
            },
            confirmButton = {
                if (bulkJob == null) {
                    Button(onClick = {
                        bulkProgress = 0
                        bulkStatus = ""
                        bulkJob = scope.launch {
                            var fails = 0
                            try {
                                for (p in 1..INDOPAK_15_TOTAL_PAGES) {
                                    if (!isActive) break
                                    val r = IndoPakMushafRepository.downloadPageForOffline(context, p)
                                    if (r.isFailure) fails++
                                    bulkProgress = p
                                    if (p % 5 == 0 || p == INDOPAK_15_TOTAL_PAGES) {
                                        cachedCount = IndoPakMushafRepository.cachedPageCount(context)
                                    }
                                }
                                bulkStatus = if (fails == 0) "All $INDOPAK_15_TOTAL_PAGES pages saved offline." else "Finished with $fails failed page(s)."
                            } catch (_: CancellationException) {
                                bulkStatus = "Paused at $bulkProgress / $INDOPAK_15_TOTAL_PAGES."
                            } finally {
                                cachedCount = IndoPakMushafRepository.cachedPageCount(context)
                                bulkJob = null
                            }
                        }
                    }) { Text(tx3("Download All", "সব ডাউনলোড", "سب ڈاؤن لوڈ")) }
                } else {
                    TextButton(onClick = { bulkJob?.cancel() }) { Text(tx3("Pause", "থামান", "روکیں")) }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (cachedCount > 0 && bulkJob == null) {
                        TextButton(onClick = {
                            IndoPakMushafRepository.clearCache(context)
                            cachedCount = 0
                            bulkStatus = "Cache cleared."
                        }) { Text(tx3("Clear", "মুছুন", "صاف")) }
                    }
                    TextButton(onClick = { showOfflineDialog = false }) { Text(tx3("Close", "বন্ধ", "بند")) }
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        // True edge-to-edge immersive reading: hide status & navigation bars when controls are tucked away
        val dialogView = LocalView.current
        val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow, showControls) {
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                val controller = WindowInsetsControllerCompat(dialogWindow, dialogView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (showControls) {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        DisposableEffect(dialogWindow) {
            onDispose {
                if (dialogWindow != null) {
                    WindowInsetsControllerCompat(dialogWindow, dialogView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        val pageGlideEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(mushafPaperBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showControls = !showControls }
        ) {
            // FULL-SCREEN RTL REALISTIC CURVED 3D BOOK PAGE-TURN ANIMATION
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { pageIndex ->
                    val pageNumber = pageIndex + 1
                    val pageOffset = (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                    val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                    val eased = FastOutSlowInEasing.transform(absOffset)
                    val curve = sin(absOffset * PI).toFloat()
                    // Right-bound Arabic Mushaf: outgoing page peels from LEFT edge over the RIGHT spine
                    val isPeelingOut = pageOffset > 0f
                    val isIncomingUnder = pageOffset < 0f

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isPeelingOut) 2f else if (isIncomingUnder) 0f else 1f)
                            .graphicsLayer {
                                cameraDistance = 14f * density
                                if (isIncomingUnder) {
                                    // Keep the revealed next page centered directly beneath the lifting sheet
                                    translationX = -pageOffset * size.width
                                    val depthScale = 0.962f + (1f - eased) * 0.038f
                                    scaleX = depthScale
                                    scaleY = depthScale
                                    alpha = 0.88f + (1f - eased) * 0.12f
                                } else {
                                    // Anchor to the right spine; swing left edge TOWARD viewer (negative rotationY)
                                    transformOrigin = TransformOrigin(1f, 0.5f)
                                    rotationY = -(eased * 96f).coerceIn(0f, 96f)
                                    translationX = pageOffset * size.width * 0.08f
                                    // Subtle physical paper lift/arch distortion at mid-turn
                                    scaleY = 1f - (0.035f * curve)
                                    shadowElevation = (24f * curve) * density
                                    alpha = if (absOffset > 0.88f) ((1f - absOffset) / 0.12f).coerceIn(0f, 1f) else 1f
                                }
                            }
                            .background(mushafPaperBg)
                    ) {
                        MushafPageContent(pageNumber = pageNumber, accentColor = mushafGreen, inkColor = mushafInk)

                        if (isPeelingOut && absOffset > 0.01f) {
                            // Soft curved paper sheen + right spine crease + lifted outer edge shadow
                            Box(
                                modifier = Modifier.fillMaxSize().background(
                                    Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Black.copy(alpha = 0.22f * curve),
                                            0.12f to Color.White.copy(alpha = 0.18f * curve),
                                            0.42f to Color.White.copy(alpha = 0.05f * curve),
                                            0.78f to Color.Black.copy(alpha = 0.08f * eased),
                                            1.0f to Color.Black.copy(alpha = 0.28f * eased)
                                        )
                                    )
                                )
                            )
                        } else if (isIncomingUnder && absOffset > 0.01f) {
                            // Dynamic feathered shadow cast by the turning sheet onto the revealed page
                            Box(
                                modifier = Modifier.fillMaxSize().background(
                                    Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Black.copy(alpha = 0.42f * absOffset),
                                            0.48f to Color.Black.copy(alpha = 0.20f * absOffset),
                                            1.0f to Color.Black.copy(alpha = 0.03f * absOffset)
                                        )
                                    )
                                )
                            )
                        }
                    }
                }
            }

            // Overlay TOP Bar (shown on tap — respects status bar padding when visible)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { -it },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(color = overlayBg, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = mushafInk) }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showNavPicker = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "${currentSurah.number}. ${currentSurah.nameEn} ▾",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = mushafGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    tx3(
                                        "Para ${currentJuz.number} · Page $currentPage / $INDOPAK_15_TOTAL_PAGES",
                                        "পারা ${currentJuz.number} · পৃষ্ঠা $currentPage / $INDOPAK_15_TOTAL_PAGES",
                                        "پارہ ${currentJuz.number} · صفحہ $currentPage / $INDOPAK_15_TOTAL_PAGES"
                                    ),
                                    fontSize = 11.sp,
                                    color = mushafInk.copy(alpha = 0.72f)
                                )
                            }
                            IconButton(onClick = { showNavPicker = true }) {
                                Icon(Icons.Outlined.MenuBook, contentDescription = "Surah & Para", tint = mushafGreen)
                            }
                            IconButton(onClick = {
                                val next = if (isBookmarked) bookmarks - currentPage else bookmarks + currentPage
                                bookmarks = next
                                prefs.edit().putStringSet("bookmarks", next.map { it.toString() }.toSet()).apply()
                            }) {
                                Icon(
                                    if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = "Bookmark",
                                    tint = if (isBookmarked) mushafGreen else mushafInk.copy(alpha = 0.75f)
                                )
                            }
                            IconButton(onClick = {
                                cachedCount = IndoPakMushafRepository.cachedPageCount(context)
                                showOfflineDialog = true
                            }) {
                                Icon(
                                    if (cachedCount >= INDOPAK_15_TOTAL_PAGES) Icons.Outlined.DownloadDone else Icons.Outlined.CloudDownload,
                                    contentDescription = "Offline",
                                    tint = if (cachedCount >= INDOPAK_15_TOTAL_PAGES) DmBrandColors.Success else mushafInk.copy(alpha = 0.75f)
                                )
                            }
                        }
                        HorizontalDivider(color = mushafBorder, thickness = 0.8.dp)
                    }
                }
            }

            // Overlay BOTTOM Bar (shown on tap — respects navigation bar padding)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(color = overlayBg, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = mushafBorder, thickness = 0.8.dp)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Slider(
                                value = currentPage.toFloat(),
                                onValueChange = { target ->
                                    val idx = (target.toInt() - 1).coerceIn(0, INDOPAK_15_TOTAL_PAGES - 1)
                                    scope.launch { pagerState.scrollToPage(idx) }
                                },
                                valueRange = 1f..INDOPAK_15_TOTAL_PAGES.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = mushafGreen,
                                    activeTrackColor = mushafGreen,
                                    inactiveTrackColor = mushafBorder
                                ),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(26.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (currentPage < INDOPAK_15_TOTAL_PAGES) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(
                                                page = currentPage,
                                                animationSpec = tween(620, easing = pageGlideEasing)
                                            )
                                        }
                                    }
                                },
                                enabled = currentPage < INDOPAK_15_TOTAL_PAGES,
                                colors = ButtonDefaults.buttonColors(containerColor = mushafGreen),
                                modifier = Modifier.weight(1f)
                            ) { Text(tx3("‹ Next", "‹ পরের পৃষ্ঠা", "‹ اگلا"), fontSize = 12.sp, maxLines = 1) }
                            OutlinedButton(
                                onClick = { showNavPicker = true },
                                modifier = Modifier.weight(1.1f)
                            ) {
                                Text(tx3("Surah / Para", "সূরা / পারা", "سورت / پارہ"), fontSize = 11.5.sp, color = mushafGreen, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (currentPage > 1) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(
                                                page = currentPage - 2,
                                                animationSpec = tween(620, easing = pageGlideEasing)
                                            )
                                        }
                                    }
                                },
                                enabled = currentPage > 1,
                                modifier = Modifier.weight(1f)
                            ) { Text(tx3("Prev ›", "আগের পৃষ্ঠা ›", "پچھلا ›"), fontSize = 12.sp, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MushafPageContent(pageNumber: Int, accentColor: Color, inkColor: Color) {
    val context = LocalContext.current
    var bitmap by remember(pageNumber) { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember(pageNumber) { mutableStateOf<String?>(null) }
    var retryTick by remember(pageNumber) { mutableIntStateOf(0) }

    LaunchedEffect(pageNumber, retryTick) {
        bitmap = null
        errorMsg = null
        IndoPakMushafRepository.loadPageBitmap(context, pageNumber)
            .onSuccess { bitmap = it }
            .onFailure { errorMsg = it.message ?: "Unable to load page." }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        when {
            bmp != null && !bmp.isRecycled -> {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "IndoPak 15-line Mushaf page $pageNumber",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            errorMsg != null -> {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = accentColor, modifier = Modifier.size(32.dp))
                    Text(
                        tx3("Page $pageNumber is not cached offline yet.", "পৃষ্ঠা $pageNumber এখনো অফলাইনে সংরক্ষিত নেই।", "صفحہ $pageNumber ابھی آف لائن محفوظ نہیں ہے۔"),
                        textAlign = TextAlign.Center,
                        color = inkColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedButton(onClick = { retryTick++ }) { Text(tx3("Retry Download", "আবার চেষ্টা করুন", "دوبارہ کوشش کریں")) }
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DmReadingShimmerSkeleton(baseColor = inkColor)
                    Text(tx3("Loading page $pageNumber...", "পৃষ্ঠা $pageNumber লোড হচ্ছে...", "صفحہ $pageNumber لوڈ ہو رہا ہے..."), fontSize = 12.sp, color = inkColor.copy(alpha = 0.65f))
                }
            }
        }
    }
}
