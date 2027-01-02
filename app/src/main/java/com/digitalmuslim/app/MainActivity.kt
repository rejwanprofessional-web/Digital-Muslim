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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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


private val KalpurushFont = FontFamily(Font(R.font.kalpurush, FontWeight.Normal))
val LocalDmLanguage = androidx.compose.runtime.staticCompositionLocalOf { "bn" }
@Composable fun tx(english: String, bangla: String): String =
    if (LocalDmLanguage.current == "bn") bangla else english

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(247, 249, 252)
        window.navigationBarColor = android.graphics.Color.rgb(247, 249, 252)
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        DmLocationManager.initialize(this)
        setContent { DigitalMuslimApp() }
        PrayerNotificationScheduler.scheduleNext(this)
        WaqtHudWidgetProvider.requestRefresh(this)
    }

    override fun onResume() {
        super.onResume()
        WaqtHudWidgetProvider.requestRefresh(this)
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
    var themeId by remember {
        mutableStateOf(
            prefs.getString("theme_id", THEME_ROYAL_BLUE_SILVER) ?: THEME_ROYAL_BLUE_SILVER
        )
    }
    var appearanceMode by remember {
        mutableStateOf(
            prefs.getString("appearance_mode", APPEARANCE_LIGHT) ?: APPEARANCE_LIGHT
        )
    }
    val systemIsDark = androidx.compose.foundation.isSystemInDarkTheme()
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
    val appFont = when (language) {
        "bn" -> KalpurushFont
        "ur" -> UrduDisplayFont
        else -> FontFamily.Default
    }
    var showLanguageDialog by remember { mutableStateOf(false) }
    val baseTypography = Typography()
    val isUrduApp = language == "ur"
    fun androidx.compose.ui.text.TextStyle.withAppFont(lineHeightBump: Float = 1.48f) =
        if (isUrduApp) copy(
            fontFamily = appFont,
            letterSpacing = 0.sp,
            lineHeight = if (fontSize.isSp) (fontSize.value * lineHeightBump).sp else lineHeight
        ) else copy(fontFamily = appFont)
    val appTypography = baseTypography.copy(
        displayLarge = baseTypography.displayLarge.withAppFont(),
        displayMedium = baseTypography.displayMedium.withAppFont(),
        displaySmall = baseTypography.displaySmall.withAppFont(),
        headlineLarge = baseTypography.headlineLarge.withAppFont(),
        headlineMedium = baseTypography.headlineMedium.withAppFont(),
        headlineSmall = baseTypography.headlineSmall.withAppFont(),
        titleLarge = baseTypography.titleLarge.withAppFont(),
        titleMedium = baseTypography.titleMedium.withAppFont(),
        titleSmall = baseTypography.titleSmall.withAppFont(),
        bodyLarge = baseTypography.bodyLarge.withAppFont(1.62f),
        bodyMedium = baseTypography.bodyMedium.withAppFont(1.62f),
        bodySmall = baseTypography.bodySmall.withAppFont(1.58f),
        labelLarge = baseTypography.labelLarge.withAppFont(1.42f),
        labelMedium = baseTypography.labelMedium.withAppFont(1.42f),
        labelSmall = baseTypography.labelSmall.withAppFont(1.40f)
    )
    val layoutDirection = if (isUrduApp) androidx.compose.ui.unit.LayoutDirection.Rtl
        else androidx.compose.ui.unit.LayoutDirection.Ltr
    MaterialTheme(colorScheme = palette.scheme(), typography = appTypography, shapes = DmShapes) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDmPalette provides palette,
            LocalDmLanguage provides language,
            androidx.compose.ui.platform.LocalLayoutDirection provides layoutDirection
        ) {
            androidx.compose.runtime.SideEffect {
                val activity = context.findComponentActivity()
                val dark = palette.isDark
                val barColor = palette.background.toArgb()
                activity?.window?.statusBarColor = barColor
                activity?.window?.navigationBarColor = barColor
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    activity?.window?.decorView?.systemUiVisibility =
                        if (dark) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                }
            }
            if (showLanguageDialog) {
                LanguageSelectorDialog(
                    selectedCode = language,
                    onSelect = { newLang ->
                        language = newLang
                        prefs.edit().putString("language", newLang).apply()
                        WaqtHudWidgetProvider.requestRefresh(context)
                    },
                    onDismiss = { showLanguageDialog = false }
                )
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
                                        tx3("A calmer companion for worship", "ইবাদতের প্রশান্ত সঙ্গী", "عبادت کا پُرسکون ساتھی"),
                                        fontSize = 11.sp,
                                        color = DmColors.textMuted
                                    )
                                }
                            },
                            actions = {
                                Surface(
                                    onClick = { showLanguageDialog = true },
                                    shape = RoundedCornerShape(50),
                                    color = DmColors.primarySoft,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, DmColors.borderColor),
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        when (language) {
                                            "bn" -> "বাংলা"
                                            "ur" -> "اردو"
                                            else -> "EN"
                                        },
                                        color = DmColors.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = when (language) {
                                            "bn" -> KalpurushFont
                                            "ur" -> UrduDisplayFont
                                            else -> FontFamily.Default
                                        },
                                        fontSize = if (language == "ur") 14.sp else 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    if (selected == "Settings") {
                                        if (navigationStack.size > 1) navigationStack.removeAt(navigationStack.lastIndex)
                                    } else {
                                        navigateTo("Settings")
                                    }
                                }) {
                                    Icon(
                                        Icons.Outlined.Settings,
                                        contentDescription = tx3("Settings", "সেটিংস", "ترتیبات"),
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
                                Triple("Home", Icons.Outlined.Home, tx3("Home", "হোম", "ہوم")),
                                Triple("Worship", Icons.Outlined.AccountBalance, tx3("Ibadat", "ইবাদত", "عبادت")),
                                Triple("Quran", Icons.Outlined.MenuBook, tx3("Quran", "কুরআন", "قرآن")),
                                Triple("Tools", Icons.Outlined.GridView, tx3("Tools", "টুলস", "ٹولز")),
                                Triple("Support", Icons.Outlined.FavoriteBorder, tx3("Support", "সহায়তা", "مدد"))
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
                        (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                            slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 28 })
                            .togetherWith(fadeOut(tween(130)))
                    },
                    label = "screen_transition"
                ) { screen ->
                    saveableStateHolder.SaveableStateProvider(screen) {
                    when (screen) {
                        "Settings" -> SettingsHubScreen(
                            modifier = Modifier.padding(padding),
                            currentLanguage = language,
                            currentThemeLabel = palette.name,
                            onOpenLanguage = { showLanguageDialog = true },
                            onNavigate = { navigateTo(it) },
                            onBack = {
                                if (navigationStack.size > 1) navigationStack.removeAt(navigationStack.lastIndex)
                            }
                        )
                        "Support" -> SupportScreen(Modifier.padding(padding))
                        "Quran" -> QuranScreen(Modifier.padding(padding))
                        "Appearance" -> AppearanceScreen(
                            modifier = Modifier.padding(padding),
                            selectedTheme = themeId,
                            appearanceMode = appearanceMode,
                            onAppearanceModeSelected = { mode ->
                                appearanceMode = mode
                                prefs.edit().putString("appearance_mode", mode).apply()
                            },
                            onThemeSelected = { id ->
                                themeId = id
                                prefs.edit().putString("theme_id", id).apply()
                            }
                        )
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
                    title = { Text(tx3("Exit Digital Muslim?", "Digital Muslim থেকে বের হবেন?", "Digital Muslim سے باہر نکلیں؟")) },
                    text = { Text(tx3("Are you sure you want to close the app?", "আপনি কি নিশ্চিতভাবে অ্যাপটি বন্ধ করতে চান?", "کیا آپ واقعی ایپ بند کرنا چاہتے ہیں؟")) },
                    confirmButton = {
                        TextButton(onClick = {
                            showExitConfirmation = false
                            (context as? ComponentActivity)?.finish()
                        }) { Text(tx3("Exit", "বের হোন", "باہر نکلیں")) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitConfirmation = false }) {
                            Text(tx3("Cancel", "বাতিল", "منسوخ"))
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
    onAppearanceModeSelected: (String) -> Unit,
    onThemeSelected: (String) -> Unit
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DmScreenHeader(
            title = tx3("Appearance", "থিম ও ডিজাইন", "تھیم اور ڈیزائن"),
            subtitle = tx3(
                "Choose a visual style for Digital Muslim. Royal Blue & Silver is the default theme.",
                "Digital Muslim-এর জন্য আপনার পছন্দের থিম নির্বাচন করুন।",
                "Digital Muslim کے لیے اپنا پسندیدہ تھیم منتخب کریں۔ رائل بلیو اور سلور ڈیفالٹ ہے۔"
            )
        )
        if (selectedTheme == THEME_ROYAL_BLUE_SILVER) {
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tx3("Appearance mode", "ডিসপ্লে মোড", "ڈسپلے موڈ"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DmColors.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            Triple(APPEARANCE_LIGHT, tx3("Light", "লাইট", "لائٹ"), Icons.Outlined.WbSunny),
                            Triple(APPEARANCE_DARK, tx3("Dark", "ডার্ক", "ڈارک"), Icons.Outlined.DarkMode),
                            Triple(APPEARANCE_SYSTEM, tx3("System", "সিস্টেম", "سسٹم"), Icons.Outlined.SettingsBrightness)
                        ).forEach { (modeKey, label, icon) ->
                            val active = appearanceMode == modeKey
                            FilterChip(
                                selected = active,
                                onClick = { onAppearanceModeSelected(modeKey) },
                                label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        DmThemeOptions.forEach { option ->
            val selected = selectedTheme == option.id
            val displayOption = if (option.id == THEME_ROYAL_BLUE_SILVER && selected) {
                resolveDmPalette(option.id, appearanceMode, androidx.compose.foundation.isSystemInDarkTheme())
            } else option
            val animatedBorder by animateColorAsState(
                targetValue = if (selected) displayOption.primary else displayOption.divider,
                animationSpec = tween(260), label = "theme_border"
            )
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onThemeSelected(option.id) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = displayOption.surface),
                border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, animatedBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 2.dp else 0.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                option.name,
                                color = displayOption.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            if (option.id == THEME_ROYAL_BLUE_SILVER) {
                                Text(
                                    tx3("Default brand theme", "ডিফল্ট ব্র্যান্ড থিম", "ڈیفالٹ برانڈ تھیم"),
                                    color = displayOption.secondaryText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (selected) Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = displayOption.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(displayOption.primary, displayOption.accent, displayOption.background, displayOption.surface, displayOption.onSurface).forEach { swatch ->
                            Box(
                                Modifier.weight(1f).height(34.dp).background(swatch, RoundedCornerShape(9.dp))
                                    .border(1.dp, displayOption.divider, RoundedCornerShape(9.dp))
                            )
                        }
                    }
                    Text(
                        if (selected) tx3("Currently selected", "বর্তমানে নির্বাচিত", "فی الحال منتخب") else tx3("Tap to apply", "প্রয়োগ করতে ট্যাপ করুন", "لاگو کرنے کے لیے ٹیپ کریں"),
                        color = displayOption.secondaryText,
                        fontSize = 11.sp
                    )
                }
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
    val copiedMessage = tx3("UPI ID copied", "UPI ID কপি হয়েছে", "UPI ID کاپی ہو گئی")
    val noUpiMessage = tx3("No UPI app found", "কোনও UPI অ্যাপ পাওয়া যায়নি", "کوئی UPI ایپ نہیں ملی")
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
            title = tx3(
                "Help Us Make Digital Muslim Better",
                "ডিজিটাল মুসলিমকে আরও উন্নত করতে আপনার সহযোগিতা প্রয়োজন",
                "ڈیجیٹل مسلم کو مزید بہتر بنانے میں ہمارا ساتھ دیں"
            ),
            subtitle = tx3(
                "Digital Muslim is more than a prayer application. Our vision is to build a reliable, accessible and beneficial Islamic digital platform. Your suggestions, volunteer contributions, translation reviews, Islamic research and financial support can help us improve and expand this initiative. Join us in building something beneficial for the Muslim community.",
                "ডিজিটাল মুসলিম শুধু একটি নামাজের অ্যাপ নয়। আমাদের লক্ষ্য হলো একটি নির্ভরযোগ্য, সুন্দর ও উপকারী ইসলামিক ডিজিটাল প্ল্যাটফর্ম তৈরি করা। এই উদ্যোগকে আরও এগিয়ে নিতে আপনার পরামর্শ, স্বেচ্ছাসেবী সহযোগিতা, অনুবাদ যাচাই, ইসলামিক গবেষণা কিংবা আর্থিক সহায়তা গুরুত্বপূর্ণ ভূমিকা রাখতে পারে। আসুন, সম্মিলিত প্রচেষ্টায় এই উদ্যোগকে আরও উন্নত ও মানুষের উপকারে নিয়োজিত করি।",
                "ڈیجیٹل مسلم صرف نماز کے اوقات کی ایک ایپ نہیں ہے۔ ہمارا مقصد ایک قابلِ اعتماد، مفید اور خوبصورت اسلامی ڈیجیٹل پلیٹ فارم بنانا ہے۔ آپ کی تجاویز، رضاکارانہ خدمات، تراجم کی جانچ، اسلامی تحقیق اور مالی تعاون اس کام کو مزید بہتر بنانے میں اہم کردار ادا کر سکتے ہیں۔ آئیے، مل کر اس مفید کوشش کو آگے بڑھائیں۔"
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
                        Text(tx3("Creator", "নির্মাতা", "خالق / ڈویلپر"), color = DmColors.textMuted, fontSize = 11.sp)
                        Text(
                            "Mufti Rejwan Madini",
                            color = DmColors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    }
                    DmStatusPill(
                        text = tx3("Voluntary", "স্বেচ্ছামূলক", "رضاکارانہ"),
                        containerColor = DmColors.primarySoft,
                        contentColor = DmColors.primary
                    )
                }
                HorizontalDivider(color = DmColors.borderColor)
                Text(
                    tx3("Scan & Pay with any UPI app", "যেকোনো UPI অ্যাপ দিয়ে স্ক্যান করে পেমেন্ট করুন", "کسی بھی UPI ایپ سے اسکین اور ادائیگی کریں"),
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
                            contentDescription = tx3("UPI payment QR code", "UPI পেমেন্ট QR কোড", "UPI ادائیگی QR کوڈ"),
                            modifier = Modifier.size(216.dp).padding(10.dp)
                        )
                    }
                } else {
                    Text(
                        tx3("QR code could not be generated on this device.", "এই ডিভাইসে QR কোড তৈরি করা যায়নি।", "اس ڈیوائس پر QR کوڈ تیار نہیں ہو سکا۔"),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(SUPPORT_UPI_ID, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
                    Text(tx3("UPI name: REZ", "UPI নাম: REZ", "UPI نام: REZ"), color = DmColors.textMuted, fontSize = 12.sp)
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
                        Text(tx3("Copy UPI ID", "UPI ID কপি", "UPI ID کاپی کریں"), fontSize = 12.sp)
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
                        Text(tx3("Pay now", "পেমেন্ট করুন", "ابھی ادا کریں"), fontSize = 12.sp)
                    }
                }
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val whatsappErrorMessage = tx3("Unable to open WhatsApp", "WhatsApp খোলা যাচ্ছে না", "WhatsApp نہیں کھل سکا")
                val emailErrorMessage = tx3("No email app found", "কোনও ইমেল অ্যাপ পাওয়া যায়নি", "کوئی ای میل ایپ نہیں ملی")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DmIconBadge(icon = Icons.Outlined.SupportAgent, size = 38.dp, iconSize = 19.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tx3("Developer Support", "ডেভেলপার সাপোর্ট", "ڈویلپر سپورٹ"),
                            color = DmColors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            tx3(
                                "Help, bug reports, or suggestions",
                                "সাহায্য, সমস্যা জানানো বা পরামর্শ",
                                "مدد، مسائل کی اطلاع یا تجاویز"
                            ),
                            color = DmColors.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    tx3(
                        "Need help, want to report a problem, or have a suggestion? Contact the developer directly.",
                        "সাহায্য প্রয়োজন, কোনও সমস্যা জানাতে চান, অথবা পরামর্শ আছে? সরাসরি ডেভেলপারের সঙ্গে যোগাযোগ করুন।",
                        "مدد درکار ہو، کوئی مسئلہ بتانا ہو یا تجویز دینی ہو تو براہِ راست ڈویلپر سے رابطہ کریں۔"
                    ),
                    color = DmColors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = if (LocalDmLanguage.current == "ur") 23.sp else 19.sp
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
                    Icon(
                        painter = painterResource(R.drawable.ic_whatsapp),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text(tx3("WhatsApp", "হোয়াটসঅ্যাপ", "واٹس ایپ"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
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
                        Text(tx3("Email Developer", "ডেভেলপারকে ইমেল করুন", "ڈویلپر کو ای میل کریں"), fontWeight = FontWeight.SemiBold, color = DmColors.textPrimary)
                        Text("rejwanprofessional@gmail.com", fontSize = 12.sp, color = DmColors.textMuted)
                    }
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = DmColors.textMuted, modifier = Modifier.size(18.dp))
                }
                Text(
                    tx3("Developer: Mufti Rejwan Madini", "ডেভেলপার: মুফতি রেজওয়ান মাদানী", "ڈویلپر: مفتی رضوان مدنی"),
                    color = DmColors.textMuted,
                    fontSize = 12.sp
                )
            }
        }
        Text(
            tx3("Contributions are voluntary. The app is free to use.", "সহায়তা সম্পূর্ণ স্বেচ্ছামূলক। অ্যাপটি ব্যবহার করতে কোনও অর্থ দিতে হয় না।", "تعاون مکمل طور پر رضاکارانہ ہے۔ ایپ مفت ہے۔"),
            color = DmColors.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Digital Muslim • 1.2.7",
            color = DmColors.textMuted.copy(alpha = 0.7f),
            fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ModulePlaceholder(title: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(moduleLabelForLanguage(title, LocalDmLanguage.current), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = DmColors.primary)
        Text(
            tx3(
                "This module is not available yet. It will be enabled after its content and calculations are verified.",
                "এই সুবিধাটি এখনও প্রস্তুত নয়। প্রয়োজনীয় তথ্য ও হিসাব যাচাই করার পর এটি চালু করা হবে।",
                "یہ سہولت ابھی دستیاب نہیں ہے۔ مواد اور حساب کی تصدیق کے بعد اسے فعال کیا جائے گا۔"
            ),
            color = DmColors.onSurface.copy(alpha=.72f), fontSize = 14.sp, lineHeight = 21.sp
        )
    }
}

internal enum class PrayerStatus(val storageValue: String) {
    NONE(""),
    ON_TIME("on_time"),
    QADA("qada"),
    MISSED("missed"),
    EXCUSED("excused");

    companion object {
        fun fromPrefs(prefs: android.content.SharedPreferences, dateKey: String, prayer: String): PrayerStatus {
            val saved = prefs.getString("${dateKey}_${prayer}_status", null)
            if (!saved.isNullOrBlank()) {
                entries.firstOrNull { it.storageValue == saved }?.let { return it }
            }
            val legacyOnTime = prefs.getBoolean("${dateKey}_$prayer", false)
            val legacyQada = prefs.getBoolean("${dateKey}_${prayer}_qaza", false)
            return when {
                legacyOnTime -> ON_TIME
                legacyQada -> QADA
                else -> NONE
            }
        }

        fun save(
            prefs: android.content.SharedPreferences,
            dateKey: String,
            prayer: String,
            status: PrayerStatus
        ) {
            prefs.edit().apply {
                if (status == NONE) remove("${dateKey}_${prayer}_status")
                else putString("${dateKey}_${prayer}_status", status.storageValue)
                putBoolean("${dateKey}_$prayer", status == ON_TIME)
                putBoolean("${dateKey}_${prayer}_qaza", status == QADA)
            }.apply()
        }
    }
}

@Composable
private fun PrayerTrackerScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lang = LocalDmLanguage.current
    val prefs = remember { context.getSharedPreferences("prayer_tracker", android.content.Context.MODE_PRIVATE) }
    val prayers = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
    var selectedDate by remember { mutableStateOf(java.util.Calendar.getInstance()) }
    val fmt = remember { java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US) }
    val dateKey = fmt.format(selectedDate.time)
    val dateLocale = when (lang) {
        "bn" -> java.util.Locale("bn", "IN")
        "ur" -> java.util.Locale("ur", "PK")
        else -> java.util.Locale.ENGLISH
    }
    val dateLabel = java.text.SimpleDateFormat("EEE, dd MMM yyyy", dateLocale).format(selectedDate.time)
    val today = java.util.Calendar.getInstance()
    val isTodayOrPast = !selectedDate.after(today)
    var statuses by remember(dateKey) {
        mutableStateOf(prayers.associateWith { PrayerStatus.fromPrefs(prefs, dateKey, it) })
    }
    var note by remember(dateKey) {
        mutableStateOf(prefs.getString("${dateKey}_note", "") ?: "")
    }

    val monthCalendar = (selectedDate.clone() as java.util.Calendar).apply {
        set(java.util.Calendar.DAY_OF_MONTH, 1)
    }
    val monthDays = monthCalendar.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val isCurrentMonth = today.get(java.util.Calendar.MONTH) == selectedDate.get(java.util.Calendar.MONTH) &&
        today.get(java.util.Calendar.YEAR) == selectedDate.get(java.util.Calendar.YEAR)
    val daysToCount = if (isCurrentMonth) today.get(java.util.Calendar.DAY_OF_MONTH) else monthDays

    val monthlyStats = remember(dateKey, statuses) {
        var onTime = 0; var qada = 0; var missed = 0; var excused = 0
        for (day in 1..daysToCount) {
            val cal = (monthCalendar.clone() as java.util.Calendar).apply { set(java.util.Calendar.DAY_OF_MONTH, day) }
            val key = fmt.format(cal.time)
            prayers.forEach { p ->
                when (PrayerStatus.fromPrefs(prefs, key, p)) {
                    PrayerStatus.ON_TIME -> onTime++
                    PrayerStatus.QADA -> qada++
                    PrayerStatus.MISSED -> missed++
                    PrayerStatus.EXCUSED -> excused++
                    PrayerStatus.NONE -> Unit
                }
            }
        }
        intArrayOf(onTime, qada, missed, excused)
    }

    val weeklyStats = remember(dateKey, statuses) {
        var onTime = 0; var qada = 0; var missed = 0; var excused = 0
        for (offset in 0..6) {
            val cal = (selectedDate.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, -offset) }
            val key = fmt.format(cal.time)
            prayers.forEach { p ->
                when (PrayerStatus.fromPrefs(prefs, key, p)) {
                    PrayerStatus.ON_TIME -> onTime++
                    PrayerStatus.QADA -> qada++
                    PrayerStatus.MISSED -> missed++
                    PrayerStatus.EXCUSED -> excused++
                    PrayerStatus.NONE -> Unit
                }
            }
        }
        intArrayOf(onTime, qada, missed, excused)
    }

    val todayOnTime = statuses.values.count { it == PrayerStatus.ON_TIME }
    val todayQada = statuses.values.count { it == PrayerStatus.QADA }
    val todayMissed = statuses.values.count { it == PrayerStatus.MISSED }
    val todayExcused = statuses.values.count { it == PrayerStatus.EXCUSED }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DmScreenHeader(
            title = tx3("Prayer Tracker", "নামাজের হিসাব", "نماز ٹریکر"),
            subtitle = tx3(
                "One clear status per prayer. All records stay private on this device.",
                "প্রতিটি নামাজের জন্য একটিই সঠিক অবস্থা নির্বাচন করুন। তথ্য আপনার ডিভাইসেই সংরক্ষিত থাকে।",
                "ہر نماز کی ایک واضح حالت منتخب کریں۔ تمام ریکارڈ آپ کی ڈیوائس پر محفوظ رہتے ہیں۔"
            )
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
                }) { Text(tx3("‹ Prev", "‹ আগের দিন", "‹ پچھلا دن")) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(dateLabel, color = DmColors.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (dateKey != fmt.format(today.time)) {
                        Text(
                            tx3("Tap for Today", "আজকের দিনে যান", "آج پر جائیں"),
                            fontSize = 10.sp,
                            color = DmColors.primary,
                            modifier = Modifier.clickable { selectedDate = java.util.Calendar.getInstance() }
                        )
                    }
                }
                TextButton(
                    enabled = dateKey < fmt.format(today.time),
                    onClick = {
                        selectedDate = (selectedDate.clone() as java.util.Calendar).apply {
                            add(java.util.Calendar.DAY_OF_MONTH, 1)
                        }
                    }
                ) { Text(tx3("Next ›", "পরের দিন ›", "اگلا دن ›")) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                Triple(tx3("On Time", "সময়মতো", "بر وقت"), todayOnTime, DmBrandColors.Success),
                Triple(tx3("Qada", "কাযা", "قضا"), todayQada, Color(0xFFD97706)),
                Triple(tx3("Missed", "বাকি", "چھوٹی"), todayMissed, Color(0xFFDC2626)),
                Triple(tx3("Excused", "ওজর", "معذور"), todayExcused, DmColors.primary)
            ).forEach { (label, value, color) ->
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = color.copy(alpha = 0.10f),
                    border = androidx.compose.foundation.BorderStroke(0.6.dp, color.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("$value", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
                        Text(label, fontSize = 9.5.sp, color = DmColors.textSecondary, maxLines = 1)
                    }
                }
            }
        }
        prayers.forEach { prayer ->
            val pKey = prayer.lowercase(java.util.Locale.US)
            val pBn = when (pKey) { "fajr" -> "ফজর"; "dhuhr" -> "যোহর"; "asr" -> "আসর"; "maghrib" -> "মাগরিব"; "isha" -> "ইশা"; else -> prayer }
            val current = statuses[prayer] ?: PrayerStatus.NONE
            DmCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            prayerLabelForLanguage(pKey, prayer, pBn, lang),
                            color = DmColors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        val badge = when (current) {
                            PrayerStatus.ON_TIME -> tx3("On Time", "সময়মতো আদায়", "بر وقت ادا") to DmBrandColors.Success
                            PrayerStatus.QADA -> tx3("Qada", "কাযা আদায়", "قضا ادا") to Color(0xFFD97706)
                            PrayerStatus.MISSED -> tx3("Missed", "আদায় হয়নি", "ادا نہیں ہوئی") to Color(0xFFDC2626)
                            PrayerStatus.EXCUSED -> tx3("Excused", "ওজর", "معذور") to DmColors.primary
                            PrayerStatus.NONE -> tx3("Not set", "অচিহ্নিত", "غیر متعین") to DmColors.textMuted
                        }
                        Text(badge.first, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = badge.second)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Triple(PrayerStatus.ON_TIME, tx3("On Time", "সময়মতো", "بر وقت"), DmBrandColors.Success),
                            Triple(PrayerStatus.QADA, tx3("Qada", "কাযা", "قضا"), Color(0xFFD97706)),
                            Triple(PrayerStatus.MISSED, tx3("Missed", "বাকি", "چھوٹی"), Color(0xFFDC2626)),
                            Triple(PrayerStatus.EXCUSED, tx3("Excused", "ওজর", "معذور"), DmColors.primary)
                        ).forEach { (status, label, color) ->
                            val selectedStatus = (current == status)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clickable(enabled = isTodayOrPast) {
                                        val next = if (selectedStatus) PrayerStatus.NONE else status
                                        statuses = statuses.toMutableMap().apply { put(prayer, next) }
                                        PrayerStatus.save(prefs, dateKey, prayer, next)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selectedStatus) color else DmColors.background,
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (selectedStatus) 1.dp else 0.7.dp,
                                    color = if (selectedStatus) color else DmColors.borderColor
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selectedStatus) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selectedStatus) Color.White else DmColors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx3("7-Day Overview", "গত ৭ দিনের সারসংক্ষেপ", "گزشتہ 7 دن کا خلاصہ"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(
                    tx3(
                        "On Time: ${weeklyStats[0]}  •  Qada: ${weeklyStats[1]}  •  Missed: ${weeklyStats[2]}  •  Excused: ${weeklyStats[3]}",
                        "সময়মতো: ${weeklyStats[0]}  •  কাযা: ${weeklyStats[1]}  •  বাকি: ${weeklyStats[2]}  •  ওজর: ${weeklyStats[3]}",
                        "بر وقت: ${weeklyStats[0]}  •  قضا: ${weeklyStats[1]}  •  چھوٹی: ${weeklyStats[2]}  •  معذور: ${weeklyStats[3]}"
                    ),
                    color = DmColors.textSecondary,
                    fontSize = 11.5.sp
                )
                HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
                Text(tx3("Monthly progress", "মাসিক অগ্রগতি", "ماہانہ کارکردگی"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                val trackedTotal = (daysToCount * 5).coerceAtLeast(1)
                LinearProgressIndicator(
                    progress = { (monthlyStats[0].toFloat() / trackedTotal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = DmBrandColors.Success,
                    trackColor = DmColors.primary.copy(alpha = 0.12f)
                )
                Text(
                    tx3(
                        "On Time: ${monthlyStats[0]}  •  Qada: ${monthlyStats[1]}  •  Missed: ${monthlyStats[2]}  •  Excused: ${monthlyStats[3]}",
                        "সময়মতো: ${monthlyStats[0]}  •  কাযা: ${monthlyStats[1]}  •  বাকি: ${monthlyStats[2]}  •  ওজর: ${monthlyStats[3]}",
                        "بر وقت: ${monthlyStats[0]}  •  قضا: ${monthlyStats[1]}  •  چھوٹی: ${monthlyStats[2]}  •  معذور: ${monthlyStats[3]}"
                    ),
                    color = DmColors.textSecondary,
                    fontSize = 11.5.sp
                )
                Text(
                    tx3(
                        "Based on records saved in this app. This is a personal tracker, not a religious ruling.",
                        "এই অ্যাপে সংরক্ষিত তথ্যের ভিত্তিতে হিসাব দেখানো হয়। এটি ব্যক্তিগত ট্র্যাকার, শরয়ি ফতোয়া নয়।",
                        "یہ اس ایپ میں محفوظ ریکارڈ پر مبنی ذاتی ٹریکر ہے، شرعی فتویٰ نہیں۔"
                    ),
                    color = DmColors.textMuted,
                    fontSize = 10.5.sp
                )
            }
        }
        Text(tx3("Personal note", "ব্যক্তিগত নোট", "ذاتی نوٹ"), color = DmColors.primary, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it
                prefs.edit().putString("${dateKey}_note", it).apply()
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(tx3("Add a note for this date", "এই তারিখের জন্য নোট লিখুন", "اس تاریخ کے لیے نوٹ لکھیں")) },
            minLines = 2,
            maxLines = 4
        )
        TextButton(
            enabled = isTodayOrPast,
            onClick = {
                statuses = prayers.associateWith { PrayerStatus.NONE }
                prayers.forEach { PrayerStatus.save(prefs, dateKey, it, PrayerStatus.NONE) }
            }
        ) { Text(tx3("Reset this date's prayer records", "এই দিনের নামাজের হিসাব মুছুন", "اس تاریخ کا نماز ریکارڈ صاف کریں")) }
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
        modifier
            .fillMaxSize()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DmScreenHeader(
            title = tx3("Zakat Calculator", "যাকাতের হিসাব", "زکوٰۃ کیلکولیٹر"),
            subtitle = tx3(
                "Enter the current values of your zakatable assets and eligible liabilities. All values are in INR.",
                "যাকাতযোগ্য সম্পদ ও প্রযোজ্য দায়ের বর্তমান মূল্য লিখুন। সব হিসাব ভারতীয় রুপিতে।",
                "اپنے قابلِ زکوٰۃ اثاثوں اور قرض کی موجودہ مالیت درج کریں۔ تمام رقم INR میں ہے۔"
            )
        )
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
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tx3("Assets", "সম্পদ", "اثاثے"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                amountField(tx3("Cash in hand", "নগদ অর্থ", "نقد رقم"), cash) { cash = it }
                amountField(tx3("Bank balances", "ব্যাংকে জমা অর্থ", "بینک بیلنس"), bank) { bank = it }
                amountField(tx3("Gold value", "স্বর্ণের বর্তমান মূল্য", "سونے کی مالیت"), gold) { gold = it }
                amountField(tx3("Silver value", "রুপার বর্তমান মূল্য", "چاندی کی مالیت"), silver) { silver = it }
                amountField(tx3("Business stock / trade inventory", "ব্যবসার পণ্য ও মজুত", "تجارتی مال"), business) { business = it }
                amountField(tx3("Eligible investments", "যাকাতযোগ্য বিনিয়োগ", "قابلِ زکوٰۃ سرمایہ کاری"), investments) { investments = it }
                amountField(tx3("Money owed to you (receivables)", "আপনার পাওনা অর্থ", "آپ کے قابلِ وصول قرض"), receivables) { receivables = it }
            }
        }
        DmCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tx3("Deductions and Nisab", "বাদ ও নিসাব", "منہائی اور نصاب"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                amountField(tx3("Eligible short-term liabilities", "বাদযোগ্য স্বল্পমেয়াদি দায়", "واجب الادا قرض"), liabilities) { liabilities = it }
                amountField(tx3("Nisab threshold in INR (enter current value)", "নিসাবের পরিমাণ (বর্তমান রুপিতে)", "نصاب کی حد (موجودہ INR مالیت)"), nisab) { nisab = it }
            }
        }
        DmCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = DmColors.accent.copy(alpha = 0.36f)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tx3("Calculation summary", "হিসাবের সারাংশ", "حساب کا خلاصہ"), color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(tx3("Total entered assets: ${currency.format(gross)}", "মোট সম্পদ: ${currency.format(gross)}", "کل درج شدہ اثاثے: ${currency.format(gross)}"), color = DmColors.textPrimary)
                Text(tx3("Net zakatable amount: ${currency.format(net)}", "নিট যাকাতযোগ্য সম্পদ: ${currency.format(net)}", "خالص قابلِ زکوٰۃ رقم: ${currency.format(net)}"), color = DmColors.textPrimary)
                Text(
                    if (threshold <= 0.0) tx3("Enter a Nisab threshold to check eligibility.", "নিসাবের পরিমাণ লিখে যাকাত প্রযোজ্য কি না যাচাই করুন।", "اہلیت جانچنے کے لیے نصاب کی رقم درج کریں۔")
                    else if (eligible) tx3("The entered amount meets or exceeds the entered Nisab threshold.", "প্রদত্ত সম্পদ নিসাবের সমান বা বেশি।", "درج شدہ رقم نصاب کے برابر یا زیادہ ہے۔")
                    else tx3("The entered amount is below the entered Nisab threshold.", "প্রদত্ত সম্পদ নিসাবের নিচে।", "درج شدہ رقم نصاب سے کم ہے۔"),
                    color = if (eligible) DmColors.statusSuccess else DmColors.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                HorizontalDivider(color = DmColors.borderColor)
                Text(tx3("Estimated Zakat at 2.5%", "২.৫% হারে আনুমানিক যাকাত", "2.5٪ کے حساب سے متوقع زکوٰۃ"), color = DmColors.textMuted, fontSize = 12.sp)
                Text(currency.format(zakat), color = DmColors.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            tx3(
                "Important: This is a basic arithmetic aid, not a fatwa. Asset eligibility, debt deductions, ownership period (hawl), business assets, gold/silver valuation and applicable Nisab can differ by madhhab and circumstances. Confirm the inputs and method with a qualified scholar.",
                "গুরুত্বপূর্ণ: এটি সাধারণ হিসাবের সহায়ক, ফতোয়া নয়। সম্পদ, ঋণ বাদ, বর্ষপূর্তি (হাউল), ব্যবসার পণ্য ও নিসাবের বিধান মাযহাব ও পরিস্থিতি ভেদে ভিন্ন হতে পারে। নির্ভরযোগ্য আলেমের সাথে যাচাই করুন।",
                "اہم: یہ صرف حسابی مدد ہے، فتویٰ نہیں۔ اثاثوں، قرض، حولانِ حول اور نصاب کے احکام حالات کے مطابق مختلف ہو سکتے ہیں۔ کسی مستند عالم سے تصدیق کریں۔"
            ),
            color = DmColors.textMuted, fontSize = 12.sp, lineHeight = 18.sp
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
