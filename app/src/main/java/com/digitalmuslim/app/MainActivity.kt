package com.digitalmuslim.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


private data class DmPalette(
    val id: String, val name: String, val primary: Color, val accent: Color,
    val background: Color, val surface: Color, val onSurface: Color, val isGlass: Boolean = false
) {
    fun scheme() = if (id == "midnight" || id == "forest" || isGlass)
        darkColorScheme(primary = accent, secondary = accent, background = background, surface = surface, onSurface = onSurface)
    else lightColorScheme(primary = primary, secondary = accent, background = background, surface = surface, onSurface = onSurface)
}
private val LocalDmPalette = androidx.compose.runtime.staticCompositionLocalOf {
    DmPalette("classic", "Classic Green", Color(0xFF063B35), Color(0xFFC5A45D), Color(0xFFF7F5EF), Color.White, Color(0xFF202522))
}
private val DmColors: DmPalette @Composable get() = LocalDmPalette.current
private val themeOptions = listOf(
    DmPalette("classic", "Classic Green", Color(0xFF063B35), Color(0xFFC5A45D), Color(0xFFF7F5EF), Color.White, Color(0xFF202522)),
    DmPalette("midnight", "Midnight Blue", Color(0xFF4F8BFF), Color(0xFF7CF7FF), Color(0xFF050B2C), Color(0xFF101A48), Color.White),
    DmPalette("forest", "Deep Forest", Color(0xFF65C7A5), Color(0xFFD0B56D), Color(0xFF071F1B), Color(0xFF10352D), Color(0xFFF1F8F4)),
    DmPalette("glass", "Liquid Glass", Color(0xFF8DEBFF), Color(0xFFFF65D9), Color(0xFF101A45), Color(0xAA263B78), Color.White, true),
    DmPalette("light", "Soft Ivory", Color(0xFF315B52), Color(0xFFB28C4A), Color(0xFFFFFBF2), Color.White, Color(0xFF242424)),
    DmPalette("ocean", "Ocean Teal", Color(0xFF007C91), Color(0xFF55DDE0), Color(0xFF061E2A), Color(0xFF103746), Color.White),
    DmPalette("rose", "Neon Rose", Color(0xFFFF6BBA), Color(0xFF8DEBFF), Color(0xFF24102F), Color(0xFF3A1B49), Color.White)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(5, 11, 44)
        window.navigationBarColor = android.graphics.Color.rgb(5, 11, 44)
        setContent { DigitalMuslimApp() }
    }
}

private data class AppModule(val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DigitalMuslimApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val themePrefs = remember { context.getSharedPreferences("appearance", android.content.Context.MODE_PRIVATE) }
    var themeId by remember { mutableStateOf(themePrefs.getString("theme_id", "classic") ?: "classic") }
    val palette = themeOptions.firstOrNull { it.id == themeId } ?: themeOptions.first()
    var selected by remember { mutableStateOf("Home") }
    val modules = listOf(
        AppModule("Prayer Times", "Daily salah schedule", Icons.Default.Schedule),
        AppModule("Prayer Tracker", "Record your salah", Icons.Default.CheckCircle),
        AppModule("Quran", "Read and continue", Icons.Default.MenuBook),
        AppModule("Hadith", "Browse collections", Icons.Default.AutoStories),
        AppModule("Duas & Adhkar", "Daily remembrance", Icons.Default.VolunteerActivism),
        AppModule("Tasbih", "Digital counter", Icons.Default.Fingerprint),
        AppModule("Qibla", "Direction finder", Icons.Default.Explore),
        AppModule("Weather", "Local conditions", Icons.Default.Cloud),
        AppModule("Ramadan", "Fasting planner", Icons.Default.NightsStay),
        AppModule("Zakat", "Wealth calculator", Icons.Default.Calculate),
        AppModule("Hijri Calendar", "Islamic dates", Icons.Default.CalendarMonth),
        AppModule("Backup", "Export and restore", Icons.Default.Backup)
    )

    MaterialTheme(colorScheme = palette.scheme()) {
      androidx.compose.runtime.CompositionLocalProvider(LocalDmPalette provides palette) {
        Scaffold(
            containerColor = DmColors.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Digital Muslim", fontWeight = FontWeight.Bold, color = DmColors.primary)
                            Text("A companion for everyday worship", fontSize = 11.sp, color = Color.Gray)
                        }
                    },
                    actions = {
                        IconButton(onClick = { selected = "Appearance" }) {
                            Icon(Icons.Default.Palette, contentDescription = "Appearance", tint = DmColors.primary)
                        }
                        IconButton(onClick = { selected = "Support" }) {
                            Icon(Icons.Default.FavoriteBorder, contentDescription = "Support")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DmColors.background)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = DmColors.surface) {
                    listOf("Home", "Tools", "Support").forEach { item ->
                        NavigationBarItem(
                            selected = selected == item,
                            onClick = { selected = item },
                            icon = {
                                Icon(
                                    when (item) {
                                        "Home" -> Icons.Default.Home
                                        "Tools" -> Icons.Default.GridView
                                        else -> Icons.Default.Favorite
                                    },
                                    contentDescription = item
                                )
                            },
                            label = { Text(item) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selected) {
                "Support" -> SupportScreen(Modifier.padding(padding))
                "Appearance" -> AppearanceScreen(
                    modifier = Modifier.padding(padding),
                    selectedTheme = themeId,
                    onThemeSelected = { id ->
                        themeId = id
                        themePrefs.edit().putString("theme_id", id).apply()
                    }
                )
                "Tools" -> ModuleGrid(modules, Modifier.padding(padding), onModule = { selected = it })
                "Prayer Tracker" -> PrayerTrackerScreen(Modifier.padding(padding))
                "Tasbih" -> TasbihScreen(Modifier.padding(padding))
                "Zakat" -> ZakatCalculatorScreen(Modifier.padding(padding))
                "Prayer Times" -> PrayerTimesScreen(Modifier.padding(padding))
                "Qibla" -> QiblaScreen(Modifier.padding(padding))
                "Weather" -> WeatherScreen(Modifier.padding(padding))
                "Ramadan" -> RamadanScreen(Modifier.padding(padding))
                "Hijri Calendar" -> HijriCalendarScreen(Modifier.padding(padding))
                "Backup" -> BackupScreen(Modifier.padding(padding))
                "Quran", "Hadith", "Duas & Adhkar" -> VerifiedContentInfoScreen(selected, Modifier.padding(padding))
                else -> if (modules.any { it.title == selected }) {
                    ModulePlaceholder(selected, Modifier.padding(padding))
                } else {
                    HomeScreen(modules, Modifier.padding(padding), onModule = { selected = it })
                }
            }
        }
      }
    }
}

@Composable
private fun AppearanceScreen(
    modifier: Modifier = Modifier,
    selectedTheme: String,
    onThemeSelected: (String) -> Unit
) {
    Column(modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Appearance", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text("Choose how Digital Muslim looks. Your choice is saved on this device.",
            fontSize = 13.sp, color = DmColors.onSurface.copy(alpha = .72f))
        themeOptions.forEach { option ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onThemeSelected(option.id) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = option.surface)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).background(option.background, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(25.dp).background(option.primary, RoundedCornerShape(8.dp)))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(option.name, color = option.onSurface, fontWeight = FontWeight.SemiBold)
                        Text(when(option.id) {
                            "glass" -> "Translucent, layered glass-inspired surfaces"
                            "midnight" -> "Y2K navy, electric blue and cyber cyan"
                            "forest" -> "Deep green with muted gold accents"
                            "light" -> "Soft ivory and understated green"
                            "ocean" -> "Deep ocean blue with bright teal highlights"
                            "rose" -> "Dark plum with neon pink and cyan"
                            else -> "Original green and gold appearance"
                        }, color = option.onSurface.copy(alpha = .68f), fontSize = 11.sp)
                    }
                    RadioButton(selected = selectedTheme == option.id, onClick = { onThemeSelected(option.id) })
                }
            }
        }
        if (selectedTheme == "glass") Text(
            "Liquid Glass is an Android-friendly glass-inspired treatment. Its appearance can vary by device and Android version.",
            color = DmColors.onSurface.copy(alpha = .7f), fontSize = 11.sp)
    }
}

@Composable
private fun HomeScreen(modules: List<AppModule>, modifier: Modifier = Modifier, onModule: (String) -> Unit) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = if (DmColors.isGlass) Color(0xAA17285D) else DmColors.primary),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("ASSALAMU ALAIKUM", color = DmColors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Make every day more mindful.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Your Islamic tools, thoughtfully organised.", color = Color.White.copy(alpha = .82f), fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Explore", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(modules.take(6)) { module ->
                ModuleCard(module) { onModule(module.title) }
            }
        }
    }
}

@Composable
private fun ModuleGrid(modules: List<AppModule>, modifier: Modifier = Modifier, onModule: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(modules) { module ->
            ModuleCard(module) { onModule(module.title) }
        }
    }
}

@Composable
private fun ModuleCard(module: AppModule, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().height(116.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = DmColors.surface),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Center) {
            Icon(module.icon, contentDescription = null, tint = DmColors.primary, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(9.dp))
            Text(module.title, fontWeight = FontWeight.SemiBold, color = DmColors.primary, fontSize = 14.sp)
            Text(module.subtitle, color = Color.Gray, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SupportScreen(modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val upiId = "8101531164@axisbank"
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Support Digital Muslim", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text(
            "If you find this project useful, consider supporting its development. Your contribution will help us improve and expand Digital Muslim.",
            color = Color.DarkGray, fontSize = 14.sp, lineHeight = 21.sp
        )
        Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Creator", color = Color.Gray, fontSize = 12.sp)
                Text("Mufti Rejwan Madini", color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(16.dp))
                Text("UPI ID", color = Color.Gray, fontSize = 12.sp)
                Text(upiId, color = DmColors.primary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(upiId))
                        Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Copy UPI ID")
                }
                Button(
                    onClick = {
                        val uri = android.net.Uri.parse("upi://pay?pa=$upiId&pn=REZ&tn=Support%20Digital%20Muslim&cu=INR")
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
                        else Toast.makeText(context, "No UPI app found on this device", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.VolunteerActivism, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Support via UPI")
                }
            }
        }
        Text("Contributions are voluntary. No payment is required to use the app.", color = Color.Gray, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text("Digital Muslim • Version 0.1.0", color = Color.Gray, fontSize = 11.sp)
    }
}


@Composable
private fun ModulePlaceholder(title: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text("This module is listed in the app plan but is not implemented yet. It will be enabled only after its data and calculations are verified.", color = Color.DarkGray, fontSize = 14.sp, lineHeight = 21.sp)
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
        Text("Prayer Tracker", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text("Your prayer records are saved locally on this device.", color = Color.Gray, fontSize = 13.sp)
        Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(14.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = {
                    selectedDate = (selectedDate.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_MONTH, -1)
                    }
                }) { Text("‹ Previous") }
                Text(dateLabel, color = DmColors.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                TextButton(
                    enabled = !selectedDate.after(today),
                    onClick = {
                        selectedDate = (selectedDate.clone() as java.util.Calendar).apply {
                            add(java.util.Calendar.DAY_OF_MONTH, 1)
                        }
                    }
                ) { Text("Next ›") }
            }
        }
        prayers.forEach { prayer ->
            Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(prayer, modifier = Modifier.weight(1f), color = DmColors.primary, fontWeight = FontWeight.SemiBold)
                        Text("Prayed", color = Color.Gray, fontSize = 12.sp)
                        Checkbox(
                            checked = checked[prayer] == true,
                            enabled = isTodayOrPast,
                            onCheckedChange = { value ->
                                checked = checked.toMutableMap().apply { put(prayer, value) }
                                prefs.edit().putBoolean("${dateKey}_$prayer", value).apply()
                            }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Qaza completed", modifier = Modifier.weight(1f), color = Color.Gray, fontSize = 12.sp)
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
        Text("Today selected: ${checked.values.count { it }} / 5 prayed  •  ${qaza.values.count { it }} qaza completed",
            color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Monthly progress", color = DmColors.primary, fontWeight = FontWeight.Bold)
                Text("${monthCompleted} prayers marked as prayed • ${monthQaza} qaza marked completed",
                    color = Color.DarkGray, fontSize = 12.sp)
                Text("Based on records saved in this app. This is a personal tracker, not a religious ruling.",
                    color = Color.Gray, fontSize = 11.sp)
            }
        }
        Text("Personal note", color = DmColors.primary, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it
                prefs.edit().putString("${dateKey}_note", it).apply()
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Add a note for this date") },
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
        ) { Text("Reset this date's prayer records") }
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
        Text("Zakat Calculator", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text("Enter the current values of your zakatable assets and eligible liabilities. All values are in INR.",
            color = Color.Gray, fontSize = 13.sp)
        Text("Assets", color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
        amountField("Cash in hand", cash) { cash = it }
        amountField("Bank balances", bank) { bank = it }
        amountField("Gold value", gold) { gold = it }
        amountField("Silver value", silver) { silver = it }
        amountField("Business stock / trade inventory", business) { business = it }
        amountField("Eligible investments", investments) { investments = it }
        amountField("Money owed to you (receivables)", receivables) { receivables = it }
        Text("Deductions and Nisab", color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        amountField("Eligible short-term liabilities", liabilities) { liabilities = it }
        amountField("Nisab threshold in INR (enter current value)", nisab) { nisab = it }
        Card(colors = CardDefaults.cardColors(containerColor = DmColors.surface), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Calculation summary", color = DmColors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Total entered assets: ${currency.format(gross)}")
                Text("Net zakatable amount: ${currency.format(net)}")
                Text(if (threshold <= 0.0) "Enter a Nisab threshold to check eligibility."
                    else if (eligible) "The entered amount meets or exceeds the entered Nisab threshold."
                    else "The entered amount is below the entered Nisab threshold.",
                    color = if (eligible) DmColors.primary else Color.DarkGray, fontWeight = FontWeight.SemiBold)
                Divider()
                Text("Estimated Zakat at 2.5%", color = Color.Gray, fontSize = 12.sp)
                Text(currency.format(zakat), color = DmColors.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Important: This is a basic arithmetic aid, not a fatwa. Asset eligibility, debt deductions, ownership period (hawl), business assets, gold/silver valuation and applicable Nisab can differ by madhhab and circumstances. Confirm the inputs and method with a qualified scholar.",
            color = Color.Gray, fontSize = 12.sp, lineHeight = 18.sp
        )
    }
}

@Composable
private fun TasbihScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("tasbih", android.content.Context.MODE_PRIVATE) }
    val dhikrOptions = listOf("SubhanAllah", "Alhamdulillah", "Allahu Akbar", "Astaghfirullah", "Salawat")
    var dhikr by remember { mutableStateOf(prefs.getString("selected_dhikr", "SubhanAllah") ?: "SubhanAllah") }
    var count by remember(dhikr) { mutableIntStateOf(prefs.getInt("count_$dhikr", 0)) }
    var target by remember { mutableIntStateOf(prefs.getInt("target", 33)) }
    var showReset by remember { mutableStateOf(false) }
    val progress = (count.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    Column(
        modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Digital Tasbih", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
        Text("Select a dhikr", color = DmColors.onSurface.copy(alpha = .7f), fontSize = 13.sp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dhikrOptions.chunked(3).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                    group.forEach { item ->
                        FilterChip(
                            selected = dhikr == item,
                            onClick = {
                                dhikr = item
                                prefs.edit().putString("selected_dhikr", item).apply()
                            },
                            label = { Text(item, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DmColors.surface),
            shape = RoundedCornerShape(26.dp),
            border = if (DmColors.isGlass) androidx.compose.foundation.BorderStroke(1.dp, DmColors.accent.copy(alpha = .5f)) else null
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(dhikr, color = DmColors.accent, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(236.dp)) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 9.dp,
                        color = DmColors.accent,
                        trackColor = DmColors.primary.copy(alpha = .15f)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), fontSize = 56.sp, fontWeight = FontWeight.Bold, color = DmColors.primary)
                        Text("OF $target", fontSize = 12.sp, color = DmColors.onSurface.copy(alpha = .65f))
                    }
                }
                Button(
                    onClick = {
                        count += 1
                        prefs.edit().putInt("count_$dhikr", count).putInt("count", count).apply()
                        if (count == target) Toast.makeText(context, "Target completed", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("COUNT", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(33, 100, 200).forEach { value ->
                        FilterChip(
                            selected = target == value,
                            onClick = {
                                target = value
                                prefs.edit().putInt("target", value).apply()
                            },
                            label = { Text(value.toString()) }
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { showReset = true }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Reset this dhikr")
            }
            OutlinedButton(onClick = {
                count = 0
                prefs.edit().putInt("count_$dhikr", 0).putInt("count", 0).apply()
            }, modifier = Modifier.weight(1f)) { Text("Start over") }
        }
        Text("Each dhikr has its own saved count. All records remain on this device.",
            color = DmColors.onSurface.copy(alpha = .65f), fontSize = 12.sp)
    }
    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text("Reset $dhikr?") },
            text = { Text("The saved count for this dhikr will be set to zero.") },
            confirmButton = {
                TextButton(onClick = {
                    count = 0
                    prefs.edit().putInt("count_$dhikr", 0).putInt("count", 0).apply()
                    showReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } }
        )
    }
}
