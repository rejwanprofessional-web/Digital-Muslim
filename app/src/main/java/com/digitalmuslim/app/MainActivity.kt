package com.digitalmuslim.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DeepGreen = Color(0xFF063B35)
private val SoftGold = Color(0xFFC5A45D)
private val Page = Color(0xFFF7F5EF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DigitalMuslimApp() }
    }
}

private data class AppModule(val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DigitalMuslimApp() {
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

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = DeepGreen,
            secondary = SoftGold,
            background = Page,
            surface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Page,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Digital Muslim", fontWeight = FontWeight.Bold, color = DeepGreen)
                            Text("A companion for everyday worship", fontSize = 11.sp, color = Color.Gray)
                        }
                    },
                    actions = {
                        IconButton(onClick = { selected = "Support" }) {
                            Icon(Icons.Default.FavoriteBorder, contentDescription = "Support")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Page)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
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
                "Tools" -> ModuleGrid(modules, Modifier.padding(padding))
                else -> HomeScreen(modules, Modifier.padding(padding), onModule = { selected = "Tools" })
            }
        }
    }
}

@Composable
private fun HomeScreen(modules: List<AppModule>, modifier: Modifier = Modifier, onModule: (String) -> Unit) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = DeepGreen),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("ASSALAMU ALAIKUM", color = SoftGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Make every day more mindful.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Your Islamic tools, thoughtfully organised.", color = Color.White.copy(alpha = .82f), fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Explore", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = DeepGreen)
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
private fun ModuleGrid(modules: List<AppModule>, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(modules) { module -> ModuleCard(module) {
            Toast.makeText(context, "${module.title} will be added in a later development stage.", Toast.LENGTH_SHORT).show()
        } }
    }
}

@Composable
private fun ModuleCard(module: AppModule, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().height(116.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Center) {
            Icon(module.icon, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(9.dp))
            Text(module.title, fontWeight = FontWeight.SemiBold, color = DeepGreen, fontSize = 14.sp)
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
        Text("Support Digital Muslim", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = DeepGreen)
        Text(
            "If you find this project useful, consider supporting its development. Your contribution will help us improve and expand Digital Muslim.",
            color = Color.DarkGray, fontSize = 14.sp, lineHeight = 21.sp
        )
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Creator", color = Color.Gray, fontSize = 12.sp)
                Text("Mufti Rejwan Madini", color = DeepGreen, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(16.dp))
                Text("UPI ID", color = Color.Gray, fontSize = 12.sp)
                Text(upiId, color = DeepGreen, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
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
