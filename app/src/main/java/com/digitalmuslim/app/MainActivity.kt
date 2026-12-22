package com.digitalmuslim.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


internal data class DmPalette(
    val id: String, val name: String, val primary: Color, val accent: Color,
    val background: Color, val surface: Color, val onSurface: Color
) {
    fun scheme() = if (isDark)
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimaryColor,
            primaryContainer = heroContainer,
            onPrimaryContainer = onHero,
            secondary = accent,
            onSecondary = Color(0xFF1B160C),
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceSubtle,
            onSurfaceVariant = textSecondary,
            outline = borderStrong,
            outlineVariant = borderColor
        )
    else lightColorScheme(
        primary = primary,
        onPrimary = onPrimaryColor,
        primaryContainer = primary.copy(alpha = 0.11f),
        onPrimaryContainer = primary,
        secondary = accent,
        onSecondary = Color(0xFFFFFFFF),
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceSubtle,
        onSurfaceVariant = textSecondary,
        outline = borderStrong,
        outlineVariant = borderColor
    )
}
internal val LocalDmPalette = androidx.compose.runtime.staticCompositionLocalOf {
    DmPalette("light", "Ivory Emerald", Color(0xFF145B46), Color(0xFFC5A46D), Color(0xFFF5F2E9), Color(0xFFFFFEFA), Color(0xFF202C26))
}
private val KalpurushFont = FontFamily(Font(R.font.kalpurush, FontWeight.Normal))
internal val DmColors: DmPalette @Composable get() = LocalDmPalette.current
val LocalDmLanguage = androidx.compose.runtime.staticCompositionLocalOf { "bn" }
@Composable fun tx(english: String, bangla: String): String =
    if (LocalDmLanguage.current == "bn") bangla else english

private val themeOptions = listOf(
    DmPalette("light", "Ivory Emerald", Color(0xFF145B46), Color(0xFFC5A46D), Color(0xFFF5F2E9), Color(0xFFFFFEFA), Color(0xFF202C26)),
    DmPalette("dark", "Forest Night", Color(0xFFD1E4D8), Color(0xFFC5A46D), Color(0xFF101C18), Color(0xFF1A2923), Color(0xFFEAF1EC)),
    DmPalette("ocean", "Coastal Blue", Color(0xFF245B78), Color(0xFFC6A878), Color(0xFFF0F5F7), Color(0xFFFFFFFF), Color(0xFF1D303A)),
    DmPalette("rose", "Terracotta", Color(0xFF895044), Color(0xFFD3AD79), Color(0xFFF7F0E9), Color(0xFFFFFCF8), Color(0xFF382B27)),
    DmPalette("amoled", "Pure AMOLED", Color(0xFFB7D9C8), Color(0xFFCEB47C), Color(0xFF000000), Color(0xFF111714), Color(0xFFF0F4F1))
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(247, 246, 241)
        window.navigationBarColor = android.graphics.Color.rgb(247, 246, 241)
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        DmLocationManager.initialize(this)
        setContent { DigitalMuslimApp() }
        PrayerNotificationScheduler.scheduleNext(this)
    }
}

internal data class AppModule(val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val group: String)
internal fun moduleLabel(title: String, bn: Boolean): String = if (!bn) title else when(title) {
    "Prayer Times" -> "নামাজের সময়"
    "Prayer Tracker" -> "নামাজের হিসাব"
    "Quran" -> "আল-কুরআন"
    "Hadith" -> "হাদিস"
    "Duas & Adhkar" -> "দোয়া ও যিকির"
    "Tasbih" -> "তাসবিহ"
    "Qibla" -> "কিবলা"
    "Weather" -> "আবহাওয়া"
    "Ramadan" -> "রমজান"
    "Zakat" -> "যাকাত হিসাব"
    "Hijri Calendar" -> "হিজরি ক্যালেন্ডার"
    "Prayer Alerts" -> "নামাজের নোটিফিকেশন"
    "Backup" -> "ব্যাকআপ"
    else -> title
}
internal fun moduleSubtitle(title: String, bn: Boolean): String = if (!bn) when(title) {
    "Prayer Times" -> "Daily salah schedule"
    "Prayer Tracker" -> "Record your salah"
    "Quran" -> "Read and continue"
    "Hadith" -> "Browse collections"
    "Duas & Adhkar" -> "Daily remembrance"
    "Tasbih" -> "Digital counter"
    "Qibla" -> "Direction finder"
    "Weather" -> "Local conditions"
    "Ramadan" -> "Fasting planner"
    "Zakat" -> "Wealth calculator"
    "Hijri Calendar" -> "Islamic dates"
    "Prayer Alerts" -> "Prayer notifications"
    else -> "Export and restore"
} else when(title) {
    "Prayer Times" -> "পাঁচ ওয়াক্ত নামাজের সময়"
    "Prayer Tracker" -> "দৈনিক নামাজের হিসাব রাখুন"
    "Quran" -> "কুরআন পড়ুন"
    "Hadith" -> "হাদিসের সংকলন"
    "Duas & Adhkar" -> "দৈনন্দিন দোয়া ও যিকির"
    "Tasbih" -> "ডিজিটাল গণনা"
    "Qibla" -> "কিবলার দিক নির্ণয়"
    "Weather" -> "স্থানীয় আবহাওয়া"
    "Ramadan" -> "রোজার পরিকল্পনা"
    "Zakat" -> "যাকাতের হিসাব"
    "Hijri Calendar" -> "ইসলামি তারিখ"
    "Prayer Alerts" -> "নামাজের নোটিফিকেশন"
    else -> "তথ্য সংরক্ষণ ও পুনরুদ্ধার"
}

private fun android.content.Context.findComponentActivity(): ComponentActivity? {
    var current: android.content.Context = this
    while (current is android.content.ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return current as? ComponentActivity
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DigitalMuslimApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val saveableStateHolder = rememberSaveableStateHolder()
    val prefs = remember { context.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE) }
    var themeId by remember { mutableStateOf(prefs.getString("theme_id", "light") ?: "light") }
    var language by remember {
        mutableStateOf(
            if (!prefs.getBoolean("language_default_migrated", false)) {
                prefs.edit().putString("language", "en").putBoolean("language_default_migrated", true).apply()
                "en"
            } else prefs.getString("language", "en") ?: "en"
        )
    }
    val initialScreen = remember {
        context.findComponentActivity()?.intent?.getStringExtra("open_screen") ?: "Home"
    }
    val navigationStack = remember { mutableStateListOf(initialScreen) }
    val selected = navigationStack.lastOrNull() ?: "Home"
    var showExitConfirmation by remember { mutableStateOf(false) }

    fun navigateTo(screen: String) {
        if (screen != selected) {
            navigationStack.add(screen)
        }
    }

    BackHandler {
        if (showExitConfirmation) {
            showExitConfirmation = false
        } else if (navigationStack.size > 1) {
            navigationStack.removeAt(navigationStack.lastIndex)
        } else {
            showExitConfirmation = true
        }
    }
    val palette = themeOptions.firstOrNull { it.id == themeId } ?: themeOptions.first()
    val modules = listOf(
        AppModule("Prayer Times", "", Icons.Outlined.AccessTime, "worship"),
        AppModule("Prayer Tracker", "", Icons.Outlined.FactCheck, "worship"),
        AppModule("Tasbih", "", Icons.Outlined.Grain, "worship"),
        AppModule("Qibla", "", Icons.Outlined.Explore, "tools"),
        AppModule("Weather", "", Icons.Outlined.Cloud, "tools"),
        AppModule("Zakat", "", Icons.Outlined.Calculate, "tools"),
        AppModule("Hijri Calendar", "", Icons.Outlined.CalendarMonth, "tools"),
        AppModule("Prayer Alerts", "", Icons.Outlined.NotificationsActive, "tools"),
        AppModule("Backup", "", Icons.Outlined.Backup, "tools")
    )
    val appFont = if (language == "bn") KalpurushFont else FontFamily.Default
    val baseTypography = Typography()
    val appTypography = baseTypography.copy(
        displayLarge = baseTypography.displayLarge.copy(fontFamily = appFont),
        displayMedium = baseTypography.displayMedium.copy(fontFamily = appFont),
        displaySmall = baseTypography.displaySmall.copy(fontFamily = appFont),
        headlineLarge = baseTypography.headlineLarge.copy(fontFamily = appFont),
        headlineMedium = baseTypography.headlineMedium.copy(fontFamily = appFont),
        headlineSmall = baseTypography.headlineSmall.copy(fontFamily = appFont),
        titleLarge = baseTypography.titleLarge.copy(fontFamily = appFont),
        titleMedium = baseTypography.titleMedium.copy(fontFamily = appFont),
        titleSmall = baseTypography.titleSmall.copy(fontFamily = appFont),
        bodyLarge = baseTypography.bodyLarge.copy(fontFamily = appFont),
        bodyMedium = baseTypography.bodyMedium.copy(fontFamily = appFont),
        bodySmall = baseTypography.bodySmall.copy(fontFamily = appFont),
        labelLarge = baseTypography.labelLarge.copy(fontFamily = appFont),
        labelMedium = baseTypography.labelMedium.copy(fontFamily = appFont),
        labelSmall = baseTypography.labelSmall.copy(fontFamily = appFont)
    )
    MaterialTheme(colorScheme = palette.scheme(), typography = appTypography) {
        androidx.compose.runtime.CompositionLocalProvider(LocalDmPalette provides palette, LocalDmLanguage provides language) {
            androidx.compose.runtime.SideEffect {
                val activity = context.findComponentActivity()
                val dark = themeId == "dark" || themeId == "amoled"
                val barColor = palette.background.toArgb()
                activity?.window?.statusBarColor = barColor
                activity?.window?.navigationBarColor = barColor
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    activity?.window?.decorView?.systemUiVisibility =
                        if (dark) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                }
            }
            Scaffold(
                containerColor = DmColors.background,
                topBar = {
                    Column {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        "Digital Muslim",
                                        fontWeight = FontWeight.Bold,
                                        color = DmColors.primary,
                                        fontSize = 19.sp
                                    )
                                    Text(
                                        tx("A calmer companion for worship", "ইবাদতের প্রশান্ত সঙ্গী"),
                                        fontSize = 11.sp,
                                        color = DmColors.textMuted
                                    )
                                }
                            },
                            actions = {
                                Surface(
                                    onClick = {
                                        language = if (language == "bn") "en" else "bn"
                                        prefs.edit().putString("language", language).apply()
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = DmColors.primarySoft,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.borderColor),
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        if (language == "bn") "EN" else "বাংলা",
                                        color = DmColors.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                IconButton(onClick = { navigateTo("Appearance") }) {
                                    Icon(
                                        Icons.Outlined.Palette,
                                        contentDescription = tx("Appearance", "থিম ও ডিজাইন"),
                                        tint = DmColors.primary
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = DmColors.background)
                        )
                        HorizontalDivider(color = DmColors.borderColor, thickness = 0.7.dp)
                    }
                },
                bottomBar = {
                    Column {
                        HorizontalDivider(color = DmColors.borderColor, thickness = 0.7.dp)
                        NavigationBar(containerColor = DmColors.surface, tonalElevation = 0.dp) {
                            val tabs = listOf(
                                Triple("Home", Icons.Outlined.Home, tx("Home", "হোম")),
                                Triple("Worship", Icons.Outlined.AccountBalance, tx("Worship", "ইবাদত")),
                                Triple("Quran", Icons.Outlined.MenuBook, tx("Quran", "কুরআন")),
                                Triple("Tools", Icons.Outlined.GridView, tx("Tools", "টুলস")),
                                Triple("Support", Icons.Outlined.FavoriteBorder, tx("Support", "সহায়তা"))
                            )
                            tabs.forEach { (key, icon, label) ->
                                NavigationBarItem(
                                    selected = selected == key,
                                    onClick = { navigateTo(key) },
                                    icon = {
                                        if (key == "Worship") {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_mosque),
                                                contentDescription = label,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else {
                                            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
                                        }
                                    },
                                    label = { Text(label, maxLines = 1, fontSize = 11.sp, fontWeight = if (selected == key) FontWeight.SemiBold else FontWeight.Normal) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = DmColors.primary,
                                        selectedTextColor = DmColors.primary,
                                        indicatorColor = DmColors.primarySoft,
                                        unselectedIconColor = DmColors.textMuted,
                                        unselectedTextColor = DmColors.textMuted
                                    )
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = {
                        fadeIn(tween(180)).togetherWith(fadeOut(tween(130)))
                    },
                    label = "screen_transition"
                ) { screen ->
                    saveableStateHolder.SaveableStateProvider(screen) {
                    when (screen) {
                        "Support" -> SupportScreen(Modifier.padding(padding))
                        "Quran" -> QuranScreen(Modifier.padding(padding))
                        "Appearance" -> AppearanceScreen(Modifier.padding(padding), themeId,
                            onThemeSelected = { id -> themeId = id; prefs.edit().putString("theme_id", id).apply() })
                        "Tools" -> ToolsHubScreen(Modifier.padding(padding), onModule = { navigateTo(it) })
                        "Worship" -> WorshipDashboardScreen(
                            Modifier.padding(padding),
                            onOpenPrayerTimes = { navigateTo("Prayer Times") },
                            onOpenPrayerTracker = { navigateTo("Prayer Tracker") },
                            onOpenTasbih = { navigateTo("Tasbih") }
                        )
                        "Prayer Tracker" -> PrayerTrackerScreen(Modifier.padding(padding))
                        "Tasbih" -> TasbihScreen(Modifier.padding(padding))
                        "Zakat" -> ZakatCalculatorScreen(Modifier.padding(padding))
                        "Prayer Times" -> PrayerTimesScreen(Modifier.padding(padding))
                        "Qibla" -> QiblaScreen(Modifier.padding(padding))
                        "Weather" -> WeatherScreen(Modifier.padding(padding))
                        "Hijri Calendar" -> HijriCalendarScreen(Modifier.padding(padding))
                        "Prayer Alerts" -> PrayerNotificationsScreen(Modifier.padding(padding))
                        "Backup" -> BackupScreen(Modifier.padding(padding))
                        else -> if (modules.any { it.title == screen }) ModulePlaceholder(screen, Modifier.padding(padding))
                        else DashboardScreen(
                            modules,
                            Modifier.padding(padding),
                            onModule = { navigateTo(it) },
                            isNightMode = themeId == "dark" || themeId == "amoled",
                            onToggleDayNight = {
                                val next = if (themeId == "dark" || themeId == "amoled") "light" else "dark"
                                themeId = next
                                prefs.edit().putString("theme_id", next).apply()
                            }
                        )
                    }
                    }
                }
            }
            if (showExitConfirmation) {
                AlertDialog(
                    onDismissRequest = { showExitConfirmation = false },
                    title = { Text(tx("Exit Digital Muslim?", "Digital Muslim থেকে বের হবেন?")) },
                    text = { Text(tx("Are you sure you want to close the app?", "আপনি কি নিশ্চিতভাবে অ্যাপটি বন্ধ করতে চান?")) },
                    confirmButton = {
                        TextButton(onClick = {
                            showExitConfirmation = false
                            (context as? ComponentActivity)?.finish()
                        }) { Text(tx("Exit", "বের হোন")) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitConfirmation = false }) {
                            Text(tx("Cancel", "বাতিল"))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AppearanceScreen(modifier: Modifier = Modifier, selectedTheme: String, onThemeSelected: (String) -> Unit) {
    Column(modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(tx("Appearance", "থিম ও ডিজাইন"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text(tx("Choose a visual style for Digital Muslim.", "Digital Muslim-এর জন্য আপনার পছন্দের রং নির্বাচন করুন।"),
            fontSize = 13.sp, color = DmColors.onSurface.copy(alpha = .68f))
        themeOptions.forEach { option ->
            val selected = selectedTheme == option.id
            val animatedBorder by animateColorAsState(
                targetValue = if (selected) option.primary else option.onSurface.copy(alpha = .08f),
                animationSpec = tween(260), label = "theme_border"
            )
            Card(modifier = Modifier.fillMaxWidth().clickable { onThemeSelected(option.id) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = option.surface),
                border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, animatedBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 2.dp else 0.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(option.name, modifier = Modifier.weight(1f), color = option.onSurface,
                            fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        if (selected) Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = option.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(option.primary, option.accent, option.background, option.surface, option.onSurface).forEach { swatch ->
                            Box(Modifier.weight(1f).height(34.dp).background(swatch, RoundedCornerShape(9.dp))
                                .border(1.dp, option.onSurface.copy(alpha = .10f), RoundedCornerShape(9.dp)))
                        }
                    }
                    Text(if (selected) tx("Currently selected", "বর্তমানে নির্বাচিত") else tx("Tap to apply", "প্রয়োগ করতে ট্যাপ করুন"),
                        color = option.onSurface.copy(alpha = .58f), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    modules: List<AppModule>,
    modifier: Modifier = Modifier,
    onModule: (String) -> Unit,
    isNightMode: Boolean,
    onToggleDayNight: () -> Unit
) {
    val bn = LocalDmLanguage.current == "bn"
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tx("ASSALAMU ALAIKUM", "আসসালামু আলাইকুম"), color = DmColors.primary,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(tx("A mindful day starts here.", "ইবাদতে সাজুক প্রতিটি দিন।"),
                        color = DmColors.onSurface, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
                    Text(java.text.SimpleDateFormat("EEEE, dd MMMM yyyy",
                        if (bn) java.util.Locale("bn", "IN") else java.util.Locale.ENGLISH).format(java.util.Date()),
                        color = DmColors.onSurface.copy(alpha = .58f), fontSize = 12.sp)
                }
                androidx.compose.material3.IconButton(
                    onClick = onToggleDayNight,
                    modifier = Modifier.size(42.dp).background(DmColors.primary.copy(alpha = .09f), RoundedCornerShape(15.dp))
                ) {
                    Icon(
                        if (isNightMode) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                        contentDescription = if (isNightMode) tx("Switch to day mode", "ডে মোড চালু করুন") else tx("Switch to night mode", "নাইট মোড চালু করুন"),
                        tint = DmColors.primary
                    )
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = DmColors.primary),
                shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tx("YOUR DAILY COMPANION", "দৈনন্দিন ইবাদতের সঙ্গী"), modifier = Modifier.weight(1f),
                            color = DmColors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Icon(painter = painterResource(R.drawable.ic_mosque), contentDescription = null, tint = DmColors.accent, modifier = Modifier.size(22.dp))
                    }
                    Text(tx("Prayer brings structure to your day.", "নামাজ আপনার দিনকে সুশৃঙ্খল করে।"),
                        color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)
                    Text(tx("View today's prayer timetable and settings.", "আজকের নামাজের সময়সূচি ও সেটিংস দেখুন।"),
                        color = Color.White.copy(alpha = .76f), fontSize = 12.sp)
                    OutlinedButton(onClick = { onModule("Prayer Times") },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .42f)),
                        shape = RoundedCornerShape(12.dp)) {
                        Text(tx("Prayer times", "নামাজের সময়"))
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tx("Quick access", "দ্রুত ব্যবহার"), modifier = Modifier.weight(1f),
                    color = DmColors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(tx("Essentials", "প্রয়োজনীয়"), color = DmColors.onSurface.copy(alpha = .52f), fontSize = 11.sp)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                modules.filter { it.title in listOf("Prayer Tracker", "Tasbih", "Qibla", "Hijri Calendar") }
                    .chunked(2).forEach { rowModules ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowModules.forEach { module ->
                                ModuleCard(module, Modifier.weight(1f)) { onModule(module.title) }
                            }
                            if (rowModules.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
            }
        }
        item {
            Text(tx("All features", "সব সুবিধা"), color = DmColors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                modules.forEach { module ->
                    ListItem(
                        headlineContent = { Text(moduleLabel(module.title, bn), color = DmColors.onSurface, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text(moduleSubtitle(module.title, bn), color = DmColors.onSurface.copy(alpha = .58f), fontSize = 12.sp) },
                        leadingContent = {
                            Box(Modifier.size(38.dp).background(DmColors.primary.copy(alpha = .08f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center) {
                                Icon(module.icon, contentDescription = null, tint = DmColors.primary, modifier = Modifier.size(20.dp))
                            }
                        },
                        trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DmColors.onSurface.copy(alpha = .42f)) },
                        modifier = Modifier.clickable { onModule(module.title) },
                        colors = ListItemDefaults.colors(containerColor = DmColors.background)
                    )
                    HorizontalDivider(color = DmColors.onSurface.copy(alpha = .07f))
                }
            }
        }
    }
}

@Composable
private fun ModuleGrid(modules: List<AppModule>, modifier: Modifier = Modifier, onModule: (String) -> Unit) {
    val bn = LocalDmLanguage.current == "bn"
    Column(modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (modules.firstOrNull()?.group == "worship") tx("Worship", "ইবাদত") else tx("Tools", "প্রয়োজনীয় টুলস"),
            color = DmColors.primary, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(if (modules.firstOrNull()?.group == "worship") tx("Your daily worship tools", "দৈনন্দিন ইবাদতের প্রয়োজনীয় সুবিধা")
            else tx("Useful tools in one place", "প্রয়োজনীয় সব টুলস এক জায়গায়"),
            color = DmColors.onSurface.copy(alpha = .62f), fontSize = 13.sp)
        LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(modules) { module -> ModuleCard(module, Modifier.fillMaxWidth()) { onModule(module.title) } }
        }
    }
}

@Composable
private fun ModuleCard(module: AppModule, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bn = LocalDmLanguage.current == "bn"
    Card(modifier = modifier.height(126.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = DmColors.surface),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.onSurface.copy(alpha = .07f))) {
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(42.dp).background(DmColors.primary.copy(alpha = .09f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Icon(module.icon, contentDescription = null, tint = DmColors.primary, modifier = Modifier.size(23.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(moduleLabel(module.title, bn), modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold, color = DmColors.onSurface, fontSize = 14.sp, maxLines = 1)
                Icon(Icons.Outlined.ArrowForward, contentDescription = null,
                    tint = DmColors.onSurface.copy(alpha = .42f), modifier = Modifier.size(15.dp))
            }
        }
    }
}

private const val SUPPORT_UPI_ID = "8101531164@axisbank"
private const val SUPPORT_UPI_NAME = "REZ"
private const val SUPPORT_UPI_URI = "upi://pay?pa=8101531164%40axisbank&pn=REZ&cu=INR"

@Composable
private fun SupportScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = LocalClipboardManager.current
    val copiedMessage = tx("UPI ID copied", "UPI ID কপি হয়েছে")
    val noUpiMessage = tx("No UPI app found", "কোনও UPI অ্যাপ পাওয়া যায়নি")
    val qrBitmap = remember {
        runCatching {
            val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
                SUPPORT_UPI_URI,
                com.google.zxing.BarcodeFormat.QR_CODE,
                720,
                720
            )
            val bitmap = android.graphics.Bitmap.createBitmap(720, 720, android.graphics.Bitmap.Config.ARGB_8888)
            for (y in 0 until 720) {
                for (x in 0 until 720) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            bitmap.asImageBitmap()
        }.getOrNull()
    }
        Column(
        modifier
            .fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DmScreenHeader(
            title = tx("Support Digital Muslim", "Digital Muslim-কে সহায়তা করুন"),
            subtitle = tx(
                "If you find this project useful, consider supporting its development. Your contribution helps us improve and expand Digital Muslim.",
                "অ্যাপটি আপনার উপকারে এলে এর উন্নয়নে স্বেচ্ছায় সহায়তা করতে পারেন। আপনার সহযোগিতা Digital Muslim-কে আরও উন্নত করতে সাহায্য করবে।"
            )
        )
        DmCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = DmColors.accent.copy(alpha = 0.34f)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DmIconBadge(
                        icon = Icons.Outlined.VolunteerActivism,
                        size = 42.dp,
                        iconSize = 21.dp,
                        containerColor = DmColors.accentSoft,
                        tint = DmColors.accent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tx("Creator", "নির্মাতা"), color = DmColors.textMuted, fontSize = 11.sp)
                        Text(
                            "Mufti Rejwan Madini",
                            color = DmColors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    }
                    DmStatusPill(
                        text = tx("Voluntary", "স্বেচ্ছামূলক"),
                        containerColor = DmColors.primarySoft,
                        contentColor = DmColors.primary
                    )
                }
                HorizontalDivider(color = DmColors.borderColor)
                Text(
                    tx("Scan & Pay with any UPI app", "যেকোনো UPI অ্যাপ দিয়ে স্ক্যান করে পেমেন্ট করুন"),
                    fontWeight = FontWeight.SemiBold,
                    color = DmColors.textPrimary,
                    fontSize = 14.sp
                )
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.borderColor)
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = qrBitmap,
                            contentDescription = tx("UPI payment QR code", "UPI পেমেন্ট QR কোড"),
                            modifier = Modifier.size(216.dp).padding(10.dp)
                        )
                    }
                } else {
                    Text(
                        tx("QR code could not be generated on this device.", "এই ডিভাইসে QR কোড তৈরি করা যায়নি।"),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(SUPPORT_UPI_ID, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
                    Text(tx("UPI name: REZ", "UPI নাম: REZ"), color = DmColors.textMuted, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(SUPPORT_UPI_ID))
                            Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tx("Copy UPI ID", "UPI ID কপি"), fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(SUPPORT_UPI_URI)))
                            }.onFailure {
                                Toast.makeText(context, noUpiMessage, Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tx("Pay now", "পেমেন্ট করুন"), fontSize = 12.sp)
                    }
                }
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val whatsappErrorMessage = tx("Unable to open WhatsApp", "WhatsApp খোলা যাচ্ছে না")
                val emailErrorMessage = tx("No email app found", "কোনও ইমেল অ্যাপ পাওয়া যায়নি")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DmIconBadge(icon = Icons.Outlined.SupportAgent, size = 38.dp, iconSize = 19.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tx("Developer Support", "ডেভেলপার সাপোর্ট"),
                            color = DmColors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            tx(
                                "Help, bug reports, or suggestions",
                                "সাহায্য, সমস্যা জানানো বা পরামর্শ"
                            ),
                            color = DmColors.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    tx(
                        "Need help, want to report a problem, or have a suggestion? Contact the developer directly.",
                        "সাহায্য প্রয়োজন, কোনও সমস্যা জানাতে চান, অথবা পরামর্শ আছে? সরাসরি ডেভেলপারের সঙ্গে যোগাযোগ করুন।"
                    ),
                    color = DmColors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                OutlinedButton(
                    onClick = {
                        val whatsappUri = android.net.Uri.parse(
                            "https://wa.me/918101531164?text=" +
                                android.net.Uri.encode("Assalamu Alaikum. I need support regarding the Digital Muslim app.")
                        )
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, whatsappUri))
                        }.onFailure {
                            Toast.makeText(context, whatsappErrorMessage, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Chat, contentDescription = null, tint = Color(0xFF25D366), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text(tx("WhatsApp", "হোয়াটসঅ্যাপ"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                        Text("+91 81015 31164", fontSize = 12.sp, color = DmColors.textMuted)
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = DmColors.textMuted, modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = {
                        val emailUri = android.net.Uri.parse(
                            "mailto:rejwanprofessional@gmail.com?subject=" +
                                android.net.Uri.encode("Digital Muslim App Support")
                        )
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, emailUri))
                        }.onFailure {
                            Toast.makeText(context, emailErrorMessage, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = DmColors.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text(tx("Email Developer", "ডেভেলপারকে ইমেল করুন"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                        Text("rejwanprofessional@gmail.com", fontSize = 12.sp, color = DmColors.textMuted)
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = DmColors.textMuted, modifier = Modifier.size(18.dp))
                }
                Text(
                    tx("Developer: Mufti Rejwan Madini", "ডেভেলপার: মুফতি রেজওয়ান মাদানী"),
                    color = DmColors.textMuted,
                    fontSize = 12.sp
                )
            }
        }
        Text(
            tx("Contributions are voluntary. The app is free to use.", "সহায়তা সম্পূর্ণ স্বেচ্ছামূলক। অ্যাপটি ব্যবহার করতে কোনও অর্থ দিতে হয় না."),
            color = DmColors.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Digital Muslim • 1.1.0",
            color = DmColors.textMuted.copy(alpha = 0.7f),
            fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ModulePlaceholder(title: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(moduleLabel(title, LocalDmLanguage.current == "bn"), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = DmColors.primary)
        Text(tx("This module is not available yet. It will be enabled after its content and calculations are verified.",
            "এই সুবিধাটি এখনও প্রস্তুত নয়। প্রয়োজনীয় তথ্য ও হিসাব যাচাই করার পর এটি চালু করা হবে।"),
            color = DmColors.onSurface.copy(alpha=.72f), fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun PrayerTrackerScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("prayer_tracker", android.content.Context.MODE_PRIVATE) }
    val prayers = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
    var selectedDate by remember { mutableStateOf(java.util.Calendar.getInstance()) }
    val dateKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(selectedDate.time)
    val dateLabel = java.text.SimpleDateFormat("EEE, dd MMM yyyy", java.util.Locale.getDefault()).format(selectedDate.time)
    val today = java.util.Calendar.getInstance()
    val isTodayOrPast = !selectedDate.after(today)
    var checked by remember(dateKey) {
        mutableStateOf(prayers.associateWith { prefs.getBoolean("${dateKey}_$it", false) })
    }
    var qaza by remember(dateKey) {
        mutableStateOf(prayers.associateWith { prefs.getBoolean("${dateKey}_${it}_qaza", false) })
    }
    var note by remember(dateKey) {
        mutableStateOf(prefs.getString("${dateKey}_note", "") ?: "")
    }

    val monthCalendar = (selectedDate.clone() as java.util.Calendar).apply {
        set(java.util.Calendar.DAY_OF_MONTH, 1)
    }
    val monthDays = monthCalendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val currentMonth = today.get(java.util.Calendar.MONTH) == selectedDate.get(java.util.Calendar.MONTH) &&
        today.get(java.util.Calendar.YEAR) == selectedDate.get(java.util.Calendar.YEAR)
    val daysToCount = if (currentMonth) today.get(java.util.Calendar.DAY_OF_MONTH) else if (
        selectedDate.before(today) && selectedDate.get(java.util.Calendar.MONTH) == today.get(java.util.Calendar.MONTH) &&
        selectedDate.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR)
    ) today.get(java.util.Calendar.DAY_OF_MONTH) else monthDays
    var monthCompleted = 0
    var monthQaza = 0
    for (day in 1..daysToCount) {
        val dayCalendar = (monthCalendar.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.DAY_OF_MONTH, day)
        }
        val key = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(dayCalendar.time)
        prayers.forEach { prayer ->
            if (prefs.getBoolean("${key}_$prayer", false)) monthCompleted++
            if (prefs.getBoolean("${key}_${prayer}_qaza", false)) monthQaza++
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DmScreenHeader(
            title = tx("Prayer Tracker", "নামাজের হিসাব"),
            subtitle = tx("Your prayer records are saved locally on this device.", "আপনার নামাজের হিসাব এই ডিভাইসেই সংরক্ষিত থাকে।")
        )
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = {
                    selectedDate = (selectedDate.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_MONTH, -1)
                    }
                }) { Text(tx("‹ Previous", "‹ আগের দিন")) }
                Text(dateLabel, color = DmColors.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                TextButton(
                    enabled = !selectedDate.after(today),
                    onClick = {
                        selectedDate = (selectedDate.clone() as java.util.Calendar).apply {
                            add(java.util.Calendar.DAY_OF_MONTH, 1)
                        }
                    }
                ) { Text(tx("Next ›", "পরের দিন ›")) }
            }
        }
        prayers.forEach { prayer ->
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(prayer, modifier = Modifier.weight(1f), color = DmColors.primary, fontWeight = FontWeight.SemiBold)
                        Text(tx("Prayed", "আদায় হয়েছে"), color = DmColors.textMuted, fontSize = 12.sp)
                        Checkbox(
                            checked = checked[prayer] == true,
                            enabled = isTodayOrPast,
                            onCheckedChange = { value ->
                                checked = checked.toMutableMap().apply { put(prayer, value) }
                                prefs.edit().putBoolean("${dateKey}_${prayer}", value).apply()
                            }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tx("Qaza completed", "কাযা আদায় হয়েছে"), modifier = Modifier.weight(1f), color = DmColors.textMuted, fontSize = 12.sp)
                        Checkbox(
                            checked = qaza[prayer] == true,
                            enabled = isTodayOrPast,
                            onCheckedChange = { value ->
                                qaza = qaza.toMutableMap().apply { put(prayer, value) }
                                prefs.edit().putBoolean("${dateKey}_${prayer}_qaza", value).apply()
                            }
                        )
                    }
                }
            }
        }
        Text(
            tx(
                "Today selected: ${checked.values.count { it }} / 5 prayed  •  ${qaza.values.count { it }} qaza completed",
                "আজকের হিসাব: ৫টির মধ্যে ${checked.values.count { it }} ওয়াক্ত আদায়  •  ${qaza.values.count { it }} ওয়াক্ত কাযা আদায়"
            ),
            color = DmColors.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tx("Monthly progress", "মাসিক অগ্রগতি"), color = DmColors.primary, fontWeight = FontWeight.Bold)
                Text(
                    "$monthCompleted prayers marked as prayed • $monthQaza qaza marked completed",
                    color = DmColors.textSecondary,
                    fontSize = 12.sp
                )
                Text(
                    tx(
                        "Based on records saved in this app. This is a personal tracker, not a religious ruling.",
                        "এই অ্যাপে সংরক্ষিত তথ্যের ভিত্তিতে হিসাব দেখানো হয়। এটি ব্যক্তিগত ট্র্যাকার, শরয়ি ফতোয়া নয়।"
                    ),
                    color = DmColors.textMuted,
                    fontSize = 11.sp
                )
            }
        }
        Text(tx("Personal note", "ব্যক্তিগত নোট"), color = DmColors.primary, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it
                prefs.edit().putString("${dateKey}_note", it).apply()
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(tx("Add a note for this date", "এই তারিখের জন্য নোট লিখুন")) },
            minLines = 2,
            maxLines = 4
        )
        TextButton(
            enabled = isTodayOrPast,
            onClick = {
                checked = prayers.associateWith { false }
                qaza = prayers.associateWith { false }
                prefs.edit().apply {
                    prayers.forEach {
                        remove("${dateKey}_$it")
                        remove("${dateKey}_${it}_qaza")
                    }
                }.apply()
            }
        ) { Text(tx("Reset this date's prayer records", "এই দিনের নামাজের হিসাব মুছুন")) }
    }
}
@Composable
private fun ZakatCalculatorScreen(modifier: Modifier = Modifier) {
    var cash by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var gold by remember { mutableStateOf("") }
    var silver by remember { mutableStateOf("") }
    var business by remember { mutableStateOf("") }
    var investments by remember { mutableStateOf("") }
    var receivables by remember { mutableStateOf("") }
    var liabilities by remember { mutableStateOf("") }
    var nisab by remember { mutableStateOf("") }

    fun amount(value: String): Double = value.trim().replace(",", "").toDoubleOrNull() ?: 0.0
    val gross = amount(cash) + amount(bank) + amount(gold) + amount(silver) +
        amount(business) + amount(investments) + amount(receivables)
    val net = (gross - amount(liabilities)).coerceAtLeast(0.0)
    val threshold = amount(nisab)
    val eligible = threshold > 0.0 && net >= threshold
    val zakat = if (eligible) net * 0.025 else 0.0
    val currency = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("en", "IN")).apply {
        maximumFractionDigits = 2
    }

    Column(
        modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(tx("Zakat Calculator", "যাকাতের হিসাব"), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text(tx("Enter the current values of your zakatable assets and eligible liabilities. All values are in INR.", "যাকাতযোগ্য সম্পদ ও প্রযোজ্য দায়ের বর্তমান মূল্য লিখুন। সব হিসাব ভারতীয় রুপিতে।"),
            color = Color.Gray, fontSize = 13.sp)
        Text(tx("Assets", "সম্পদ"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        @Composable
        fun amountField(label: String, value: String, onValueChange: (String) -> Unit) {
            OutlinedTextField(
                value = value,
                onValueChange = { input -> onValueChange(input.filter { it.isDigit() || it == '.' || it == ',' }) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                )
            )
        }
        amountField(tx("Cash in hand", "নগদ অর্থ"), cash) { cash = it }
        amountField(tx("Bank balances", "ব্যাংকে জমা অর্থ"), bank) { bank = it }
        amountField(tx("Gold value", "স্বর্ণের বর্তমান মূল্য"), gold) { gold = it }
        amountField(tx("Silver value", "রুপার বর্তমান মূল্য"), silver) { silver = it }
        amountField(tx("Business stock / trade inventory", "ব্যবসার পণ্য ও মজুত"), business) { business = it }
        amountField(tx("Eligible investments", "যাকাতযোগ্য বিনিয়োগ"), investments) { investments = it }
        amountField(tx("Money owed to you (receivables)", "আপনার পাওনা অর্থ"), receivables) { receivables = it }
        Text(tx("Deductions and Nisab", "বাদ ও নিসাব"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        amountField(tx("Eligible short-term liabilities", "বাদযোগ্য স্বল্পমেয়াদি দায়"), liabilities) { liabilities = it }
        amountField(tx("Nisab threshold in INR (enter current value)", "নিসাবের পরিমাণ (বর্তমান রুপিতে)"), nisab) { nisab = it }
        Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx("Calculation summary", "হিসাবের সারাংশ"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(tx("Total entered assets: ${currency.format(gross)}", "মোট সম্পদ: ${currency.format(gross)}"))
                Text(tx("Net zakatable amount: ${currency.format(net)}", "নিট যাকাতযোগ্য সম্পদ: ${currency.format(net)}"))
                Text(if (threshold <= 0.0) tx("Enter a Nisab threshold to check eligibility.", "নিসাবের পরিমাণ লিখে যাকাত প্রযোজ্য কি না যাচাই করুন।")
                    else if (eligible) "The entered amount meets or exceeds the entered Nisab threshold."
                    else "The entered amount is below the entered Nisab threshold.",
                    color = if (eligible) DmColors.primary else Color.DarkGray, fontWeight = FontWeight.SemiBold)
                Divider()
                Text(tx("Estimated Zakat at 2.5%", "২.৫% হারে আনুমানিক যাকাত"), color = Color.Gray, fontSize = 12.sp)
                Text(currency.format(zakat), color = DmColors.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Important: This is a basic arithmetic aid, not a fatwa. Asset eligibility, debt deductions, ownership period (hawl), business assets, gold/silver valuation and applicable Nisab can differ by madhhab and circumstances. Confirm the inputs and method with a qualified scholar.",
            color = Color.Gray, fontSize = 12.sp, lineHeight = 18.sp
        )
    }
}

internal data class DhikrLibraryItem(
    val id: String,
    val arabic: String,
    val benefitBn: String,
    val benefitEn: String,
    val target: Int?,
    val repetitionBn: String,
    val repetitionEn: String
)

internal val dhikrLibrary = listOf(
    DhikrLibraryItem(
        id = "tasbih_fatimah",
        arabic = "سُبْحَانَ اللَّهِ\nالْحَمْدُ لِلَّهِ\nاللَّهُ أَكْبَرُ",
        benefitBn = "(আল্লাহর পবিত্রতা, প্রশংসা ও বড়ত্ব ঘোষণা করার অত্যন্ত ফজিলতপূর্ণ আমল। রাসূলুল্লাহ ﷺ এটি ঘুমানোর আগে পড়তে শিক্ষা দিয়েছেন।)",
        benefitEn = "(A highly virtuous practice declaring Allah's purity, praise, and greatness. The Messenger of Allah ﷺ taught reciting it before sleeping.)",
        target = 100,
        repetitionBn = "৩৩ + ৩৩ + ৩৪ = ১০০ বার",
        repetitionEn = "33 + 33 + 34 = 100 times"
    ),
    DhikrLibraryItem(
        id = "astaghfirullah_100",
        arabic = "أَسْتَغْفِرُ اللَّهَ",
        benefitBn = "(ক্ষমা ও রহমতের মাধ্যম।)",
        benefitEn = "(A means of seeking Allah's forgiveness and mercy.)",
        target = 100,
        repetitionBn = "১০০ বার।",
        repetitionEn = "100 times"
    ),
    DhikrLibraryItem(
        id = "la_ilaha_illallah",
        arabic = "لَا إِلَهَ إِلَّا اللَّهُ",
        benefitBn = "(তাওহিদের ঘোষণা ও আল্লাহর একত্বের স্বীকৃতি।)",
        benefitEn = "(Declaration of Tawhid and affirmation of the Oneness of Allah.)",
        target = null,
        repetitionBn = "যতবার ইচ্ছা।",
        repetitionEn = "As many times as desired"
    ),
    DhikrLibraryItem(
        id = "subhanallah_wabihamdihi_alazim",
        arabic = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
        benefitBn = "(আল্লাহর কাছে অত্যন্ত প্রিয় ও ফজিলতপূর্ণ জিকির।)",
        benefitEn = "(A dhikr deeply beloved to Allah and rich in virtue.)",
        target = null,
        repetitionBn = "যতবার ইচ্ছা।",
        repetitionEn = "As many times as desired"
    ),
    DhikrLibraryItem(
        id = "bismillah_protection_3",
        arabic = "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ",
        benefitBn = "(আল্লাহর নামের বরকতে আসমান-জমিনের কোনো কিছু ক্ষতি করতে পারে না।)",
        benefitEn = "(By the blessing of Allah's name, nothing on earth or in the heavens can cause harm.)",
        target = 3,
        repetitionBn = "৩ বার।",
        repetitionEn = "3 times"
    ),
    DhikrLibraryItem(
        id = "evening_protection_3",
        arabic = "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ",
        benefitBn = "(আল্লাহর সৃষ্টির অনিষ্ট, ক্ষতিকর বস্তু ও অকল্যাণ থেকে তাঁর কাছে নিরাপত্তা প্রার্থনার দোয়া। বিশেষত সন্ধ্যায় পড়ার ফজিলত বর্ণিত হয়েছে।)",
        benefitEn = "(A supplication seeking protection from the harm of Allah's creation, harmful things, and evil. Its virtue is especially mentioned for the evening.)",
        target = 3,
        repetitionBn = "৩ বার।",
        repetitionEn = "3 times"
    ),
    DhikrLibraryItem(
        id = "dua_yunus",
        arabic = "لَا إِلَهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ",
        benefitBn = "(বিপদ-আপদ, দুশ্চিন্তা ও সংকটের সময় আল্লাহর কাছে ক্ষমা ও সাহায্য প্রার্থনার অত্যন্ত গুরুত্বপূর্ণ দোয়া। এই দোয়ার মাধ্যমে আল্লাহ ইউনুস عليه السلام-কে বিপদ থেকে উদ্ধার করেছিলেন।)",
        benefitEn = "(A deeply important supplication seeking Allah's forgiveness and help during hardship, worry, and distress. Through this dua, Allah rescued Yunus عليه السلام from calamity.)",
        target = null,
        repetitionBn = "যতবার ইচ্ছা।",
        repetitionEn = "As many times as desired"
    ),
    DhikrLibraryItem(
        id = "dua_spouse_children",
        arabic = "رَبَّنَا هَبْ لَنَا مِنْ أَزْوَاجِنَا وَذُرِّيَّاتِنَا قُرَّةَ أَعْيُنٍ وَاجْعَلْنَا لِلْمُتَّقِينَ إِمَامًا",
        benefitBn = "(নেককার স্ত্রী, সন্তান ও পরিবার লাভ এবং তাদের মাধ্যমে চোখের শীতলতা অর্জনের কুরআনি দোয়া।)",
        benefitEn = "(A Quranic supplication for a righteous spouse, children, and family, and for finding comfort of the eyes through them.)",
        target = null,
        repetitionBn = "যতবার ইচ্ছা। নির্দিষ্ট সংখ্যা নেই।",
        repetitionEn = "As many times as desired. No fixed number."
    ),
    DhikrLibraryItem(
        id = "dhikr_allah",
        arabic = "اللَّهُ",
        benefitBn = "(সর্বদা আল্লাহকে স্মরণ করা, তাঁর প্রতি ভালোবাসা ও অন্তরের সম্পর্ক দৃঢ় রাখার জন্য জিকির।)",
        benefitEn = "(Remembrance to keep Allah in mind at all times and strengthen love and connection with Him.)",
        target = null,
        repetitionBn = "যতবার ইচ্ছা।",
        repetitionEn = "As many times as desired"
    ),
    DhikrLibraryItem(
        id = "short_durood",
        arabic = "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ",
        benefitBn = "(রাসূলুল্লাহ ﷺ-এর প্রতি দরুদ পাঠ করলে আল্লাহর পক্ষ থেকে রহমত ও বিশেষ প্রতিদান লাভ হয়।)",
        benefitEn = "(Sending blessings upon the Messenger of Allah ﷺ brings mercy and special reward from Allah.)",
        target = null,
        repetitionBn = "যতবার ইচ্ছা।",
        repetitionEn = "As many times as desired"
    )
)
