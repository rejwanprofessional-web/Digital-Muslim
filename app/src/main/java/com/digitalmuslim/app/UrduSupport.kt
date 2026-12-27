package com.digitalmuslim.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Primary Urdu font: Jameel Noori Nastaleeq Kasheeda (embedded TrueType).
 * Notice: letterSpacing must remain 0.sp so Nastaleeq ligatures never break.
 */
internal val UrduDisplayFont: FontFamily = FontFamily(
    Font(R.font.jameel_noori_nastaleeq_kasheeda, FontWeight.Normal)
)

internal val UrduKalpurushFont: FontFamily = FontFamily(
    Font(R.font.kalpurush, FontWeight.Normal)
)

@Composable
internal fun tx3(english: String, bangla: String, urdu: String): String =
    when (LocalDmLanguage.current) {
        "bn" -> bangla
        "ur" -> urdu
        else -> english
    }

internal fun prayerLabelForLanguage(
    key: String,
    labelEn: String,
    labelBn: String,
    language: String
): String = when (language) {
    "bn" -> labelBn
    "ur" -> when (key.lowercase()) {
        "fajr" -> "فجر"
        "sunrise" -> "طلوعِ آفتاب"
        "zawal" -> "زوال"
        "dhuhr" -> "ظہر"
        "asr" -> "عصر"
        "maghrib" -> "مغرب"
        "isha" -> "عشاء"
        else -> labelEn
    }
    else -> labelEn
}

internal fun moduleLabelForLanguage(title: String, language: String): String = when (language) {
    "bn" -> moduleLabel(title, true)
    "ur" -> when (title) {
        "Prayer Times" -> "اوقاتِ نماز"
        "Prayer Tracker" -> "نماز ٹریکر"
        "Tasbih" -> "تسبیح"
        "Qibla" -> "قبلہ"
        "Weather" -> "موسم"
        "Zakat" -> "زکوٰۃ"
        "Hijri Calendar" -> "ہجری کیلنڈر"
        "Prayer Alerts" -> "نماز الرٹس"
        "Backup" -> "بیک اپ"
        else -> title
    }
    else -> title
}

internal data class AppLanguageOption(
    val code: String,
    val nativeLabel: String,
    val subtitle: String,
    val fontFamily: FontFamily,
    val isRtl: Boolean
)

internal val DmLanguageOptions = listOf(
    AppLanguageOption(
        code = "en",
        nativeLabel = "English",
        subtitle = "Default language",
        fontFamily = FontFamily.Default,
        isRtl = false
    ),
    AppLanguageOption(
        code = "bn",
        nativeLabel = "বাংলা",
        subtitle = "Bengali · Kalpurush",
        fontFamily = UrduKalpurushFont,
        isRtl = false
    ),
    AppLanguageOption(
        code = "ur",
        nativeLabel = "اردو",
        subtitle = "Urdu · Jameel Noori Nastaleeq Kasheeda",
        fontFamily = UrduDisplayFont,
        isRtl = true
    )
)

@Composable
internal fun LanguageSelectorDialog(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tx3("Select Language", "ভাষা নির্বাচন করুন", "زبان منتخب کریں"),
                fontWeight = FontWeight.Bold,
                color = DmColors.primary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DmLanguageOptions.forEach { option ->
                    val selected = selectedCode == option.code
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(option.code)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) DmColors.primarySoft else DmColors.surfaceSubtle,
                        border = BorderStroke(
                            width = if (selected) 1.4.dp else 0.8.dp,
                            color = if (selected) DmColors.primary else DmColors.borderColor
                        )
                    ) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (option.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) DmColors.primary else DmColors.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.nativeLabel,
                                        fontFamily = option.fontFamily,
                                        fontSize = if (option.code == "ur") 20.sp else 15.sp,
                                        lineHeight = if (option.code == "ur") 30.sp else 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) DmColors.primary else DmColors.textPrimary
                                    )
                                    Text(
                                        text = option.subtitle,
                                        fontFamily = FontFamily.Default,
                                        fontSize = 11.sp,
                                        color = DmColors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tx3("Close", "বন্ধ করুন", "بند کریں"))
            }
        }
    )
}
