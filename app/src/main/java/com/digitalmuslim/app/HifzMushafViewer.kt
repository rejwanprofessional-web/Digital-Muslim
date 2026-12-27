package com.digitalmuslim.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

internal const val INDOPAK_15_TOTAL_PAGES = 610

internal object IndoPakMushafRepository {
    private const val BASE_URL = "https://pages.quietquran.com/indopak-15-kfgqpc"

    // Keep up to ~24 MB of decoded bitmaps in memory for smooth RTL turning on mid-range devices
    private val memoryCache = object : LruCache<Int, Bitmap>(24 * 1024 * 1024) {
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

    private fun decodeSafe(file: File): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            val maxDim = 1800
            while (bounds.outHeight / sample > maxDim || bounds.outWidth / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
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
        if (page !in 1..INDOPAK_15_TOTAL_PAGES) return@withContext
        if (isPageCached(context, page)) return@withContext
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
internal fun HifzMushafDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hifz_mushaf_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    val savedPage = remember { prefs.getInt("last_page", 1).coerceIn(1, INDOPAK_15_TOTAL_PAGES) }
    val pagerState = rememberPagerState(
        initialPage = savedPage - 1,
        pageCount = { INDOPAK_15_TOTAL_PAGES }
    )
    val currentPage = pagerState.currentPage + 1

    var bookmarks by remember {
        val raw = prefs.getStringSet("bookmarks", emptySet()) ?: emptySet()
        mutableStateOf(raw.mapNotNull { it.toIntOrNull() }.toSet())
    }
    val isBookmarked = currentPage in bookmarks

    var showJumpDialog by remember { mutableStateOf(false) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var cachedCount by remember { mutableIntStateOf(IndoPakMushafRepository.cachedPageCount(context)) }
    var bulkJob by remember { mutableStateOf<Job?>(null) }
    var bulkProgress by remember { mutableIntStateOf(0) }
    var bulkStatus by remember { mutableStateOf("") }

    // Persist reading progress & prefetch neighbouring pages
    LaunchedEffect(currentPage) {
        prefs.edit().putInt("last_page", currentPage).apply()
        launch { IndoPakMushafRepository.prefetchPage(context, currentPage + 1) }
        launch { IndoPakMushafRepository.prefetchPage(context, currentPage - 1) }
    }

    val mushafPaperBg = Color(0xFFFFFDF7)
    val mushafGreen = Color(0xFF145B46)
    val mushafBorder = Color(0xFF1E7358).copy(alpha = 0.35f)
    val mushafInk = Color(0xFF161616)

    if (showJumpDialog) {
        var pageInput by remember { mutableStateOf(currentPage.toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text(tx3("Go to Mushaf Page", "পৃষ্ঠায় যান", "صفحے پر جائیں"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tx3(
                            "Enter a page number between 1 and $INDOPAK_15_TOTAL_PAGES.",
                            "১ থেকে $INDOPAK_15_TOTAL_PAGES-এর মধ্যে একটি পৃষ্ঠা নম্বর লিখুন।",
                            "1 سے $INDOPAK_15_TOTAL_PAGES کے درمیان صفحہ نمبر درج کریں۔"
                        ),
                        fontSize = 12.5.sp
                    )
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) pageInput = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(tx3("Page number", "পৃষ্ঠা নম্বর", "صفحہ نمبر")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (bookmarks.isNotEmpty()) {
                        Text(
                            tx3("Bookmarks:", "বুকমার্ক:", "بُک مارک:"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = mushafGreen
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            bookmarks.sorted().take(5).forEach { bp ->
                                AssistChip(
                                    onClick = {
                                        showJumpDialog = false
                                        scope.launch { pagerState.animateScrollToPage(bp - 1) }
                                    },
                                    label = { Text("p.$bp", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pageInput.toIntOrNull()?.coerceIn(1, INDOPAK_15_TOTAL_PAGES)
                        showJumpDialog = false
                        if (target != null) {
                            scope.launch { pagerState.animateScrollToPage(target - 1) }
                        }
                    }
                ) { Text(tx3("Go", "যান", "جائیں")) }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text(tx3("Cancel", "বাতিল", "منسوخ"))
                }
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
                        LinearProgressIndicator(
                            progress = { bulkProgress.toFloat() / INDOPAK_15_TOTAL_PAGES },
                            modifier = Modifier.fillMaxWidth()
                        )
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
                                bulkStatus = if (fails == 0) {
                                    "All $INDOPAK_15_TOTAL_PAGES pages saved offline."
                                } else {
                                    "Finished with $fails failed page(s). Tap again to retry."
                                }
                            } catch (_: CancellationException) {
                                bulkStatus = "Paused at $bulkProgress / $INDOPAK_15_TOTAL_PAGES."
                            } finally {
                                cachedCount = IndoPakMushafRepository.cachedPageCount(context)
                                bulkJob = null
                            }
                        }
                    }) { Text(tx3("Download All", "সব ডাউনলোড", "سب ڈاؤن لوڈ")) }
                } else {
                    TextButton(onClick = { bulkJob?.cancel() }) {
                        Text(tx3("Pause", "থামান", "روکیں"))
                    }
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
                    TextButton(onClick = { showOfflineDialog = false }) {
                        Text(tx3("Close", "বন্ধ", "بند"))
                    }
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = mushafPaperBg
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Surface(color = mushafPaperBg, tonalElevation = 1.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = mushafInk)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx3("IndoPak 15-Line Mushaf", "IndoPak ১৫-লাইন মুসহাফ", "IndoPak ۱۵ سطری مصحف"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = mushafGreen,
                                    maxLines = 1
                                )
                                Text(
                                    text = tx3(
                                        "Page $currentPage of $INDOPAK_15_TOTAL_PAGES",
                                        "পৃষ্ঠা $currentPage / $INDOPAK_15_TOTAL_PAGES",
                                        "صفحہ $currentPage / $INDOPAK_15_TOTAL_PAGES"
                                    ),
                                    fontSize = 11.sp,
                                    color = mushafInk.copy(alpha = 0.65f)
                                )
                            }
                            IconButton(onClick = {
                                val next = if (isBookmarked) bookmarks - currentPage else bookmarks + currentPage
                                bookmarks = next
                                prefs.edit().putStringSet("bookmarks", next.map { it.toString() }.toSet()).apply()
                            }) {
                                Icon(
                                    if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = "Bookmark",
                                    tint = if (isBookmarked) mushafGreen else mushafInk.copy(alpha = 0.7f)
                                )
                            }
                            IconButton(onClick = { showJumpDialog = true }) {
                                Icon(Icons.Outlined.Pin, contentDescription = "Jump to page", tint = mushafGreen)
                            }
                            IconButton(onClick = {
                                cachedCount = IndoPakMushafRepository.cachedPageCount(context)
                                showOfflineDialog = true
                            }) {
                                Icon(
                                    if (cachedCount >= INDOPAK_15_TOTAL_PAGES) Icons.Outlined.DownloadDone else Icons.Outlined.CloudDownload,
                                    contentDescription = "Offline cache",
                                    tint = if (cachedCount >= INDOPAK_15_TOTAL_PAGES) DmBrandColors.Success else mushafInk.copy(alpha = 0.75f)
                                )
                            }
                        }
                        HorizontalDivider(color = mushafBorder, thickness = 0.8.dp)
                    }
                }

                // Right-to-Left Physical Page-Turn Pager (NO continuous vertical scrolling)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFFF3EFE6))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        beyondViewportPageCount = 1
                    ) { pageIndex ->
                        val pageNumber = pageIndex + 1
                        val pageOffset = (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                        val absOffset = abs(pageOffset).coerceIn(0f, 1f)

                        // Realistic book-spine 3D page-turn transform
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    cameraDistance = 14f * density
                                    // Rotate around the right spine edge for authentic RTL Quran turning
                                    transformOrigin = if (pageOffset >= 0f) {
                                        TransformOrigin(1f, 0.5f)
                                    } else {
                                        TransformOrigin(0f, 0.5f)
                                    }
                                    rotationY = (pageOffset * -24f).coerceIn(-32f, 32f)
                                    val s = 1f - (absOffset * 0.04f)
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - (absOffset * 0.18f)
                                }
                                .shadow(
                                    elevation = (4.dp * (1f - absOffset * 0.4f)),
                                    shape = RoundedCornerShape(6.dp)
                                ),
                            shape = RoundedCornerShape(6.dp),
                            color = mushafPaperBg,
                            border = BorderStroke(1.2.dp, mushafBorder)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                MushafPageContent(
                                    pageNumber = pageNumber,
                                    accentColor = mushafGreen,
                                    inkColor = mushafInk
                                )
                                // Subtle spine crease shadow when turning
                                if (absOffset > 0.02f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(
                                                        Color.Black.copy(alpha = 0.08f * absOffset),
                                                        Color.Transparent,
                                                        Color.Black.copy(alpha = 0.10f * absOffset)
                                                    )
                                                )
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Page Controls (RTL aligned: Next on left, Previous on right)
                Surface(color = mushafPaperBg, tonalElevation = 2.dp) {
                    Column {
                        HorizontalDivider(color = mushafBorder, thickness = 0.8.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (currentPage < INDOPAK_15_TOTAL_PAGES) {
                                        scope.launch { pagerState.animateScrollToPage(currentPage) }
                                    }
                                },
                                enabled = currentPage < INDOPAK_15_TOTAL_PAGES,
                                colors = ButtonDefaults.buttonColors(containerColor = mushafGreen),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tx3("‹ Next Page", "‹ পরের পৃষ্ঠা", "‹ اگلا صفحہ"), fontSize = 12.sp, maxLines = 1)
                            }
                            TextButton(onClick = { showJumpDialog = true }) {
                                Text(
                                    "$currentPage / $INDOPAK_15_TOTAL_PAGES",
                                    fontWeight = FontWeight.Bold,
                                    color = mushafGreen,
                                    fontSize = 12.5.sp
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (currentPage > 1) {
                                        scope.launch { pagerState.animateScrollToPage(currentPage - 2) }
                                    }
                                },
                                enabled = currentPage > 1,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tx3("Prev Page ›", "আগের পৃষ্ঠা ›", "پچھلا صفحہ ›"), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MushafPageContent(
    pageNumber: Int,
    accentColor: Color,
    inkColor: Color
) {
    val context = LocalContext.current
    var bitmap by remember(pageNumber) { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember(pageNumber) { mutableStateOf<String?>(null) }
    var retryTick by remember(pageNumber) { mutableIntStateOf(0) }

    LaunchedEffect(pageNumber, retryTick) {
        bitmap = null
        errorMsg = null
        val res = IndoPakMushafRepository.loadPageBitmap(context, pageNumber)
        res.onSuccess { bitmap = it }
            .onFailure { errorMsg = it.message ?: "Unable to load page." }
    }

    // Subtle printed decorative green frame around the 15-line page
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(6.dp)
            .clip(RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center
    ) {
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
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = accentColor, modifier = Modifier.size(32.dp))
                    Text(
                        tx3(
                            "Page $pageNumber is not cached offline yet.",
                            "পৃষ্ঠা $pageNumber এখনো অফলাইনে সংরক্ষিত নেই।",
                            "صفحہ $pageNumber ابھی آف لائن محفوظ نہیں ہے۔"
                        ),
                        textAlign = TextAlign.Center,
                        color = inkColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedButton(onClick = { retryTick++ }) {
                        Text(tx3("Retry Download", "আবার চেষ্টা করুন", "دوبارہ کوشش کریں"))
                    }
                }
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
                    Text(
                        tx3("Loading page $pageNumber...", "পৃষ্ঠা $pageNumber লোড হচ্ছে...", "صفحہ $pageNumber لوڈ ہو رہا ہے..."),
                        fontSize = 12.sp,
                        color = inkColor.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}
