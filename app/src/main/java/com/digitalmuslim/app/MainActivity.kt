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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val KalpurushFont = FontFamily(Font(R.font.kalpurush, FontWeight.Normal))
val LocalDmLanguage = androidx.compose.runtime.staticCompositionLocalOf { "bn" }
@Composable fun tx(english: String, bangla: String): String =
    if (LocalDmLanguage.current == "bn") bangla else english

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearancePrefs = getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE)
        val savedThemeId = appearancePrefs.getString("theme_id", THEME_ROYAL_BLUE_SILVER) ?: THEME_ROYAL_BLUE_SILVER
        val savedMode = appearancePrefs.getString("appearance_mode", APPEARANCE_LIGHT) ?: APPEARANCE_LIGHT
        val systemDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val initialPalette = resolveDmPalette(savedThemeId, savedMode, systemDark)
        val barColor = initialPalette.background.toArgb()
        window.statusBarColor = barColor
        window.navigationBarColor = initialPalette.surface.toArgb()
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            window.decorView.systemUiVisibility = if (initialPalette.isDark) 0 else
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        DmLocationManager.initialize(this)
        setContent { DigitalMuslimApp() }
        PrayerNotificationScheduler.scheduleNext(this)
    }
}

private data class AppModule(val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val group: String)
private fun moduleLabel(title: String, bn: Boolean): String = if (!bn) title else when(title) {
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
private fun moduleSubtitle(title: String, bn: Boolean): String = if (!bn) when(title) {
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
    var themeId by remember { mutableStateOf(prefs.getString("theme_id", THEME_ROYAL_BLUE_SILVER) ?: THEME_ROYAL_BLUE_SILVER) }
    var appearanceMode by remember { mutableStateOf(prefs.getString("appearance_mode", APPEARANCE_LIGHT) ?: APPEARANCE_LIGHT) }
    val systemIsDark = isSystemInDarkTheme()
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
    val palette = resolveDmPalette(themeId, appearanceMode, systemIsDark)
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
    MaterialTheme(colorScheme = palette.scheme(), typography = appTypography, shapes = DmShapes) {
        androidx.compose.runtime.CompositionLocalProvider(LocalDmPalette provides palette, LocalDmLanguage provides language) {
            androidx.compose.runtime.SideEffect {
                val activity = context.findComponentActivity()
                val dark = palette.isDark
                activity?.window?.statusBarColor = palette.background.toArgb()
                activity?.window?.navigationBarColor = palette.surface.toArgb()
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
                                    Text("Digital Muslim", fontWeight = FontWeight.Bold, color = DmColors.primary, fontSize = 20.sp)
                                    Text(tx("A simpler companion for worship", "ইবাদতের সহজ সঙ্গী"), fontSize = 12.sp, color = DmColors.secondaryText)
                                }
                            },
                            actions = {
                                TextButton(onClick = {
                                    language = if (language == "bn") "en" else "bn"
                                    prefs.edit().putString("language", language).apply()
                                }) { Text(if (language == "bn") "EN" else "বাংলা", color = DmColors.primary, fontWeight = FontWeight.SemiBold) }
                                IconButton(onClick = { navigateTo("Appearance") }) {
                                    Icon(Icons.Outlined.Settings, contentDescription = tx("Settings", "সেটিংস"), tint = DmColors.primary)
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = DmColors.background)
                        )
                        HorizontalDivider(color = DmColors.divider.copy(alpha = 0.65f), thickness = 1.dp)
                    }
                },
                bottomBar = {
                    Column {
                        HorizontalDivider(color = DmColors.divider, thickness = 1.dp)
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
                                    icon = { if (key == "Worship") Icon(painter = painterResource(R.drawable.ic_mosque), contentDescription = label) else Icon(icon, contentDescription = label) },
                                    label = { Text(label, maxLines = 1, fontWeight = if (selected == key) FontWeight.SemiBold else FontWeight.Normal) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = DmColors.primary,
                                        selectedTextColor = DmColors.primary,
                                        indicatorColor = DmColors.primaryContainer,
                                        unselectedIconColor = DmColors.secondaryText,
                                        unselectedTextColor = DmColors.secondaryText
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
                        "Appearance" -> AppearanceScreen(
                            modifier = Modifier.padding(padding),
                            selectedTheme = themeId,
                            appearanceMode = appearanceMode,
                            onThemeSelected = { id ->
                                themeId = id
                                prefs.edit().putString("theme_id", id).apply()
                            },
                            onAppearanceModeSelected = { mode ->
                                appearanceMode = mode
                                prefs.edit().putString("appearance_mode", mode).apply()
                            }
                        )
                        "Tools" -> ModuleGrid(modules.filter { it.group == "tools" }, Modifier.padding(padding), onModule = { navigateTo(it) })
                        "Worship" -> ModuleGrid(modules.filter { it.group == "worship" }, Modifier.padding(padding), onModule = { navigateTo(it) })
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
                        else HomeScreen(
                            modules,
                            Modifier.padding(padding),
                            onModule = { navigateTo(it) },
                            isNightMode = palette.isDark,
                            onToggleDayNight = {
                                if (themeId == THEME_ROYAL_BLUE_SILVER) {
                                    val nextMode = if (palette.isDark) APPEARANCE_LIGHT else APPEARANCE_DARK
                                    appearanceMode = nextMode
                                    prefs.edit().putString("appearance_mode", nextMode).apply()
                                } else {
                                    val next = if (palette.isDark) "light" else "dark"
                                    themeId = next
                                    prefs.edit().putString("theme_id", next).apply()
                                }
                            }
                        )
                    }
                    }
                }
            }
            if (showExitConfirmation) {
                AlertDialog(
                    onDismissRequest = { showExitConfirmation = false },
                    containerColor = DmColors.surface,
                    titleContentColor = DmColors.onSurface,
                    textContentColor = DmColors.secondaryText,
                    title = { Text(tx("Exit Digital Muslim?", "Digital Muslim থেকে বের হবেন?"), fontWeight = FontWeight.SemiBold) },
                    text = { Text(tx("Are you sure you want to close the app?", "আপনি কি নিশ্চিতভাবে অ্যাপটি বন্ধ করতে চান?")) },
                    confirmButton = {
                        Button(onClick = {
                            showExitConfirmation = false
                            (context as? ComponentActivity)?.finish()
                        }) { Text(tx("Exit", "বের হোন")) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitConfirmation = false }) {
                            Text(tx("Cancel", "বাতিল"), color = DmColors.secondaryText)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AppearanceScreen(
    modifier: Modifier = Modifier,
    selectedTheme: String,
    appearanceMode: String,
    onThemeSelected: (String) -> Unit,
    onAppearanceModeSelected: (String) -> Unit
) {
    Column(
        modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(tx("Appearance", "থিম ও ডিজাইন"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text(
            tx("Choose a visual style and light or dark mode for Digital Muslim.", "Digital Muslim-এর জন্য আপনার পছন্দের থিম ও লাইট/ডার্ক মোড নির্বাচন করুন।"),
            fontSize = 13.sp,
            color = DmColors.secondaryText
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = DmColors.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tx("Appearance mode", "অ্যাপিয়ারেন্স মোড"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DmColors.onSurface
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        APPEARANCE_LIGHT to tx("Light", "লাইট"),
                        APPEARANCE_DARK to tx("Dark", "ডার্ক"),
                        APPEARANCE_SYSTEM to tx("System", "সিস্টেম")
                    ).forEach { (mode, label) ->
                        val active = appearanceMode == mode
                        Surface(
                            modifier = Modifier.weight(1f).clickable { onAppearanceModeSelected(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) DmColors.primary else DmColors.primaryContainer,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (active) DmColors.primary else DmColors.divider
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    color = if (active) DmColors.onPrimary else DmColors.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Text(
                    tx("Applies to Royal Blue & Silver. Light mode is recommended for daily reading.", "রয়্যাল ব্লু ও সিলভার থিমে প্রযোজ্য। দৈনন্দিন পড়ার জন্য লাইট মোড ডিফল্ট হিসেবে রাখা হয়েছে।"),
                    fontSize = 11.sp,
                    color = DmColors.secondaryText
                )
            }
        }

        Text(
            tx("Color themes", "কালার থিম"),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = DmColors.onSurface
        )

        DmThemeOptions.forEach { baseOption ->
            val option = if (baseOption.id == THEME_ROYAL_BLUE_SILVER) {
                resolveDmPalette(THEME_ROYAL_BLUE_SILVER, appearanceMode, isSystemInDarkTheme())
            } else baseOption
            val selected = selectedTheme == baseOption.id
            val animatedBorder by animateColorAsState(
                targetValue = if (selected) option.primary else option.divider,
                animationSpec = tween(220), label = "theme_border"
            )
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onThemeSelected(baseOption.id) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = option.surface),
                border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, animatedBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 2.dp else 0.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                baseOption.name,
                                color = option.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            if (baseOption.id == THEME_ROYAL_BLUE_SILVER) {
                                Text(
                                    tx("Official brand theme · Default", "অফিশিয়াল ব্র্যান্ড থিম · ডিফল্ট"),
                                    color = option.secondaryText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (selected) Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = option.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(option.primary, option.accent, option.background, option.surface, option.onSurface).forEach { swatch ->
                            Box(
                                Modifier.weight(1f).height(34.dp).background(swatch, RoundedCornerShape(9.dp))
                                    .border(1.dp, option.divider, RoundedCornerShape(9.dp))
                            )
                        }
                    }
                    Text(
                        if (selected) tx("Currently selected", "বর্তমানে নির্বাচিত") else tx("Tap to apply", "প্রয়োগ করতে ট্যাপ করুন"),
                        color = option.secondaryText,
                        fontSize = 11.sp
                    )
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
                        color = DmColors.secondaryText, fontSize = 12.sp)
                }
                androidx.compose.material3.IconButton(
                    onClick = onToggleDayNight,
                    modifier = Modifier.size(44.dp).background(DmColors.primaryContainer, RoundedCornerShape(14.dp))
                        .border(1.dp, DmColors.divider, RoundedCornerShape(14.dp))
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
                border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.accent.copy(alpha = if (DmColors.isDark) 0.25f else 0.40f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tx("YOUR DAILY COMPANION", "দৈনন্দিন ইবাদতের সঙ্গী"), modifier = Modifier.weight(1f),
                            color = DmColors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Icon(painter = painterResource(R.drawable.ic_mosque), contentDescription = null, tint = DmColors.accent, modifier = Modifier.size(22.dp))
                    }
                    Text(tx("Prayer brings structure to your day.", "নামাজ আপনার দিনকে সুশৃঙ্খল করে।"),
                        color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)
                    Text(tx("View today's prayer timetable and settings.", "আজকের নামাজের সময়সূচি ও সেটিংস দেখুন।"),
                        color = Color.White.copy(alpha = .82f), fontSize = 12.sp)
                    OutlinedButton(onClick = { onModule("Prayer Times") },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.accent.copy(alpha = .65f)),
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
                Text(tx("Essentials", "প্রয়োজনীয়"), color = DmColors.secondaryText, fontSize = 11.sp)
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
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DmColors.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column {
                    val lastIndex = modules.lastIndex
                    modules.forEachIndexed { index, module ->
                        ListItem(
                            headlineContent = { Text(moduleLabel(module.title, bn), color = DmColors.onSurface, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text(moduleSubtitle(module.title, bn), color = DmColors.secondaryText, fontSize = 12.sp) },
                            leadingContent = {
                                Box(Modifier.size(38.dp).background(DmColors.primaryContainer, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(module.icon, contentDescription = null, tint = DmColors.primary, modifier = Modifier.size(20.dp))
                                }
                            },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DmColors.secondaryText) },
                            modifier = Modifier.clickable { onModule(module.title) },
                            colors = ListItemDefaults.colors(containerColor = DmColors.surface)
                        )
                        if (index < lastIndex) HorizontalDivider(color = DmColors.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    }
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
            color = DmColors.secondaryText, fontSize = 13.sp)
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
        border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider)) {
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(42.dp).background(DmColors.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Icon(module.icon, contentDescription = null, tint = DmColors.primary, modifier = Modifier.size(23.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(moduleLabel(module.title, bn), modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold, color = DmColors.onSurface, fontSize = 14.sp, maxLines = 1)
                Icon(Icons.Outlined.ArrowForward, contentDescription = null,
                    tint = DmColors.secondaryText, modifier = Modifier.size(15.dp))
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
    Column(modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tx("Support Digital Muslim", "Digital Muslim-কে সহায়তা করুন"), fontSize = 23.sp, fontWeight = FontWeight.SemiBold, color = DmColors.primary, modifier = Modifier.fillMaxWidth())
        Text(tx("If you find this project useful, consider supporting its development. Your contribution will help us improve and expand Digital Muslim.",
            "অ্যাপটি আপনার উপকারে এলে এর উন্নয়নে স্বেচ্ছায় সহায়তা করতে পারেন। আপনার সহযোগিতা Digital Muslim-কে আরও উন্নত করতে সাহায্য করবে।"),
            color = DmColors.onSurface.copy(alpha=.72f), fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.fillMaxWidth())
        Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tx("Creator", "নির্মাতা"), color = DmColors.onSurface.copy(alpha=.58f), fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
                Text("Mufti Rejwan Madini", color = DmColors.primary, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.fillMaxWidth())
                HorizontalDivider(color = DmColors.onSurface.copy(alpha=.10f))
                Text(tx("Scan & Pay with any UPI app", "যেকোনো UPI অ্যাপ দিয়ে স্ক্যান করে পেমেন্ট করুন"), fontWeight = FontWeight.SemiBold, color = DmColors.onSurface)
                if (qrBitmap != null) {
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        androidx.compose.foundation.Image(
                            bitmap = qrBitmap,
                            contentDescription = tx("UPI payment QR code", "UPI পেমেন্ট QR কোড"),
                            modifier = Modifier.size(232.dp).padding(8.dp)
                        )
                    }
                } else {
                    Text(tx("QR code could not be generated on this device.", "এই ডিভাইসে QR কোড তৈরি করা যায়নি।"), color = MaterialTheme.colorScheme.error)
                }
                Text(SUPPORT_UPI_ID, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = DmColors.primary)
                Text(tx("UPI name: REZ", "UPI নাম: REZ"), color = DmColors.onSurface.copy(alpha=.68f), fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(SUPPORT_UPI_ID)); Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show() }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(tx("Copy UPI ID", "UPI ID কপি"))
                    }
                    Button(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(SUPPORT_UPI_URI)))
                        }.onFailure {
                            Toast.makeText(context, noUpiMessage, Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(tx("Pay now", "পেমেন্ট করুন"))
                    }
                }
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = DmColors.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val whatsappErrorMessage = tx("Unable to open WhatsApp", "WhatsApp খোলা যাচ্ছে না")
                val emailErrorMessage = tx("No email app found", "কোনও ইমেল অ্যাপ পাওয়া যায়নি")
                Text(
                    tx("Developer Support", "ডেভেলপার সাপোর্ট"),
                    color = DmColors.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 19.sp
                )
                Text(
                    tx(
                        "Need help, want to report a problem, or have a suggestion? Contact the developer directly.",
                        "সাহায্য প্রয়োজন, কোনও সমস্যা জানাতে চান, অথবা পরামর্শ আছে? সরাসরি ডেভেলপারের সঙ্গে যোগাযোগ করুন।"
                    ),
                    color = DmColors.onSurface.copy(alpha = .70f),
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Chat, contentDescription = null, tint = Color(0xFF25D366))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text(tx("WhatsApp", "হোয়াটসঅ্যাপ"), fontWeight = FontWeight.SemiBold)
                        Text("+91 81015 31164", fontSize = 12.sp, color = DmColors.onSurface.copy(alpha = .62f))
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = null)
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = DmColors.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text(tx("Email Developer", "ডেভেলপারকে ইমেল করুন"), fontWeight = FontWeight.SemiBold)
                        Text("rejwanprofessional@gmail.com", fontSize = 12.sp, color = DmColors.onSurface.copy(alpha = .62f))
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = null)
                }
                Text(
                    tx("Developer: Mufti Rejwan Madini", "ডেভেলপার: মুফতি রেজওয়ান মাদানী"),
                    color = DmColors.onSurface.copy(alpha = .58f),
                    fontSize = 12.sp
                )
            }
        }
        Text(tx("Contributions are voluntary. The app is free to use.", "সহায়তা সম্পূর্ণ স্বেচ্ছামূলক। অ্যাপটি ব্যবহার করতে কোনও অর্থ দিতে হয় না."),
            color = DmColors.onSurface.copy(alpha=.58f), fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        Text("Digital Muslim • 1.1.0", color = DmColors.secondaryText, fontSize = 11.sp, modifier = Modifier.fillMaxWidth())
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

    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tx("Prayer Tracker", "নামাজের হিসাব"), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text(tx("Your prayer records are saved locally on this device.", "আপনার নামাজের হিসাব এই ডিভাইসেই সংরক্ষিত থাকে।"), color = DmColors.secondaryText, fontSize = 13.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = DmColors.surface),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider)
        ) {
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
            Card(
                colors = CardDefaults.cardColors(containerColor = DmColors.surface),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider)
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(prayer, modifier = Modifier.weight(1f), color = DmColors.primary, fontWeight = FontWeight.SemiBold)
                        Text(tx("Prayed", "আদায় হয়েছে"), color = DmColors.secondaryText, fontSize = 12.sp)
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
                        Text(tx("Qaza completed", "কাযা আদায় হয়েছে"), modifier = Modifier.weight(1f), color = DmColors.secondaryText, fontSize = 12.sp)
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
        Text(tx("Today selected: ${checked.values.count { it }} / 5 prayed  •  ${qaza.values.count { it }} qaza completed", "আজকের হিসাব: ৫টির মধ্যে ${checked.values.count { it }} ওয়াক্ত আদায়  •  ${qaza.values.count { it }} ওয়াক্ত কাযা আদায়"),
            color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Card(
            colors = CardDefaults.cardColors(containerColor = DmColors.surface),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider)
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tx("Monthly progress", "মাসিক অগ্রগতি"), color = DmColors.primary, fontWeight = FontWeight.Bold)
                Text("${monthCompleted} prayers marked as prayed • ${monthQaza} qaza marked completed",
                    color = DmColors.onSurface, fontSize = 12.sp)
                Text(tx("Based on records saved in this app. This is a personal tracker, not a religious ruling.", "এই অ্যাপে সংরক্ষিত তথ্যের ভিত্তিতে হিসাব দেখানো হয়। এটি ব্যক্তিগত ট্র্যাকার, শরয়ি ফতোয়া নয়।"),
                    color = DmColors.secondaryText, fontSize = 11.sp)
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
            color = DmColors.secondaryText, fontSize = 13.sp)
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
        Card(
            colors = CardDefaults.cardColors(containerColor = DmColors.surface),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.divider)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx("Calculation summary", "হিসাবের সারাংশ"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(tx("Total entered assets: ${currency.format(gross)}", "মোট সম্পদ: ${currency.format(gross)}"), color = DmColors.onSurface)
                Text(tx("Net zakatable amount: ${currency.format(net)}", "নিট যাকাতযোগ্য সম্পদ: ${currency.format(net)}"), color = DmColors.onSurface)
                Text(if (threshold <= 0.0) tx("Enter a Nisab threshold to check eligibility.", "নিসাবের পরিমাণ লিখে যাকাত প্রযোজ্য কি না যাচাই করুন।")
                    else if (eligible) "The entered amount meets or exceeds the entered Nisab threshold."
                    else "The entered amount is below the entered Nisab threshold.",
                    color = if (eligible) DmColors.success else DmColors.secondaryText, fontWeight = FontWeight.SemiBold)
                HorizontalDivider(color = DmColors.divider)
                Text(tx("Estimated Zakat at 2.5%", "২.৫% হারে আনুমানিক যাকাত"), color = DmColors.secondaryText, fontSize = 12.sp)
                Text(currency.format(zakat), color = DmColors.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Important: This is a basic arithmetic aid, not a fatwa. Asset eligibility, debt deductions, ownership period (hawl), business assets, gold/silver valuation and applicable Nisab can differ by madhhab and circumstances. Confirm the inputs and method with a qualified scholar.",
            color = DmColors.secondaryText, fontSize = 12.sp, lineHeight = 18.sp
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
