package com.digitalmuslim.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SettingsHubScreen(
    modifier: Modifier = Modifier,
    currentLanguage: String,
    currentThemeLabel: String,
    onOpenLanguage: () -> Unit,
    onNavigate: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val langLabel = when (currentLanguage) {
        "bn" -> "বাংলা (Bengali)"
        "ur" -> "اردو (Urdu)"
        else -> "English"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DmSpacing.ScreenHorizontal, vertical = DmSpacing.ScreenVertical),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Outlined.ArrowBack,
                        contentDescription = tx3("Back", "পেছনে", "واپس"),
                        tint = DmColors.primary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx3("Settings", "সেটিংস", "ترتیبات"),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = DmColors.primary
                )
                Text(
                    text = tx3(
                        "Manage appearance, language, Quran reading, prayer tools, notifications, and backups.",
                        "থিম, ভাষা, কুরআন, নামাজের সময়, নোটিফিকেশন ও ব্যাকআপ সহজে পরিচালনা করুন।",
                        "ظاہری انداز، زبان، قرآن، نماز کے اوقات، اطلاعات اور بیک اپ منظم کریں۔"
                    ),
                    fontSize = 12.sp,
                    color = DmColors.textMuted
                )
            }
        }

        SettingsGroupCard(title = tx3("Appearance & Language", "থিম ও ভাষা", "ظاہری انداز اور زبان")) {
            SettingsRowItem(
                icon = Icons.Outlined.Palette,
                title = tx3("Appearance & Themes", "থিম ও ডিজাইন", "ظاہری انداز اور تھیمز"),
                subtitle = currentThemeLabel,
                onClick = { onNavigate("Appearance") }
            )
            HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
            SettingsRowItem(
                icon = Icons.Outlined.Translate,
                title = tx3("Language & Fonts", "ভাষা ও ফন্ট", "زبان اور فونٹس"),
                subtitle = langLabel,
                onClick = onOpenLanguage
            )
        }

        SettingsGroupCard(title = tx3("Quran & Worship", "কুরআন ও ইবাদত", "قرآن اور عبادت")) {
            SettingsRowItem(
                icon = Icons.Outlined.MenuBook,
                title = tx3("Quran & Reading Preferences", "কুরআন ও পড়ার সেটিংস", "قرآن اور مطالعے کی ترتیبات"),
                subtitle = tx3("IndoPak 15-line, Tajweed, Translation & Tafsir", "১৫-লাইন মুসহাফ, তাজবিদ, অনুবাদ ও তাফসীর", "۱۵ سطری مصحف، تجوید، ترجمہ اور تفسیر"),
                onClick = { onNavigate("Quran") }
            )
            HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
            SettingsRowItem(
                icon = Icons.Outlined.AccessTime,
                title = tx3("Prayer Times & Location", "নামাজের সময় ও অবস্থান", "نماز کے اوقات اور مقام"),
                subtitle = tx3("Calculation method, Hanafi Asr & city", "হিসাব পদ্ধতি, হানাফি আসর ও শহর", "طریقہ حساب، حنفی عصر اور شہر"),
                onClick = { onNavigate("Prayer Times") }
            )
            HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
            SettingsRowItem(
                icon = Icons.Outlined.CheckCircleOutline,
                title = tx3("Prayer Tracker", "নামাজের হিসাব", "نماز ٹریکر"),
                subtitle = tx3("On Time, Qada, Missed & Excused records", "সময়মতো, কাযা, বাকি ও ওজরের হিসাব", "بر وقت، قضا، چھوٹی اور معذور کا ریکارڈ"),
                onClick = { onNavigate("Prayer Tracker") }
            )
            HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
            SettingsRowItem(
                icon = Icons.Outlined.TouchApp,
                title = tx3("Tasbeeh Settings", "তাসবিহ সেটিংস", "تسبیح کی ترتیبات"),
                subtitle = tx3("Wood & glass beads, haptics & 33/66/100 milestones", "কাঠ ও গ্লাস বিড, হ্যাপটিক ও মাইলফলক", "لکڑی و شیشے کے دانے، ہیپٹک اور نشان"),
                onClick = { onNavigate("Tasbih") }
            )
        }

        SettingsGroupCard(title = tx3("System & Data", "সিস্টেম ও ডেটা", "سسٹم اور ڈیٹا")) {
            SettingsRowItem(
                icon = Icons.Outlined.NotificationsActive,
                title = tx3("Notifications", "নোটিফিকেশন ও আযান", "اطلاعات اور اذان"),
                subtitle = tx3("Prayer alerts & reminders", "নামাজের অ্যালার্ট ও রিমাইন্ডার", "نماز کے الرٹس اور یاد دہانیاں"),
                onClick = { onNavigate("Prayer Alerts") }
            )
            HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
            SettingsRowItem(
                icon = Icons.Outlined.CloudUpload,
                title = tx3("Data & Backup", "ডেটা ও ব্যাকআপ", "ڈیٹا اور بیک اپ"),
                subtitle = tx3("Export & restore local app records", "স্থানীয় ডেটা সংরক্ষণ ও পুনরুদ্ধার", "مقامی ریکارڈ محفوظ اور بحال کریں"),
                onClick = { onNavigate("Backup") }
            )
        }

        SettingsGroupCard(title = tx3("Support & About", "সহায়তা ও পরিচিতি", "تعاون اور تعارف")) {
            SettingsRowItem(
                icon = Icons.Outlined.VolunteerActivism,
                title = tx3("Support", "সহায়তা", "تعاون"),
                subtitle = tx3("Support Digital Muslim & contact developer", "সহায়তা ও যোগাযোগ", "تعاون اور رابطہ"),
                onClick = { onNavigate("Support") }
            )
            HorizontalDivider(color = DmColors.borderColor, thickness = 0.6.dp)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DmIconBadge(icon = Icons.Outlined.Info, size = 36.dp, iconSize = 18.dp)
                Column {
                    Text(tx3("Digital Muslim", "ডিজিটাল মুসলিম", "ڈیجیٹل مسلم"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = DmColors.textPrimary)
                    Text("Version 1.4.0 · com.digitalmuslim.app", fontSize = 11.5.sp, color = DmColors.textMuted)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SettingsGroupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DmColors.primary, modifier = Modifier.padding(horizontal = 4.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = DmColors.surface,
            border = BorderStroke(0.7.dp, DmColors.borderColor)
        ) { Column(content = content) }
    }
}

@Composable
private fun SettingsRowItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().dmPressClickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DmIconBadge(icon = icon, size = 36.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = DmColors.textPrimary)
            Text(text = subtitle, fontSize = 11.5.sp, color = DmColors.textMuted)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DmColors.textMuted, modifier = Modifier.size(20.dp))
    }
}
