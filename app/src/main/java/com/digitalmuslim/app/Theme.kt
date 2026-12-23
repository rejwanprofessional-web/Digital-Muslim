package com.digitalmuslim.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Official Digital Muslim — Royal Blue & Silver brand color tokens.
 * Matches the approved Royal Blue & Silver logo identity.
 */
internal object DmBrandColors {
    // Light Mode official palette
    val PrimaryBlue = Color(0xFF0B2D6B)
    val SecondarySilver = Color(0xFFC0C6D4)
    val LightBlue = Color(0xFFE8F0FF)
    val MainBackground = Color(0xFFF7F9FC)
    val CardSurface = Color(0xFFFFFFFF)
    val DarkNavy = Color(0xFF17243A)
    val PrimaryText = Color(0xFF17243A)
    val SecondaryText = Color(0xFF64748B)
    val Divider = Color(0xFFE2E8F0)

    // Semantic status colors
    val Success = Color(0xFF16865B)
    val Warning = Color(0xFFD99A26)
    val Error = Color(0xFFD64545)

    // Dark Mode official palette
    val DarkBackground = Color(0xFF0A1426)
    val DarkCardSurface = Color(0xFF14233D)
    val DarkSurfaceVariant = Color(0xFF1B2D4B)
    val DarkPrimaryBlue = Color(0xFF315FA8)
    val DarkPrimaryContainer = Color(0xFF1C3561)
    val DarkSilver = Color(0xFFC0C6D4)
    val DarkMainText = Color(0xFFF5F7FA)
    val DarkSecondaryText = Color(0xFFA8B4C7)
    val DarkDivider = Color(0xFF293A55)
    val DarkSuccess = Color(0xFF34B382)
    val DarkWarning = Color(0xFFEBB449)
    val DarkError = Color(0xFFEB6B6B)
}

internal const val THEME_ROYAL_BLUE_SILVER = "royal_blue_silver"
internal const val APPEARANCE_LIGHT = "light"
internal const val APPEARANCE_DARK = "dark"
internal const val APPEARANCE_SYSTEM = "system"

/**
 * Centralized semantic design token container for all Digital Muslim themes.
 */
internal data class DmPalette(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurface: Color,
    val secondaryText: Color,
    val divider: Color,
    val success: Color = if (isDark) DmBrandColors.DarkSuccess else DmBrandColors.Success,
    val warning: Color = if (isDark) DmBrandColors.DarkWarning else DmBrandColors.Warning,
    val error: Color = if (isDark) DmBrandColors.DarkError else DmBrandColors.Error,
    val subtitle: String = ""
) {
    fun scheme(): ColorScheme = if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = accent,
            onSecondary = DmBrandColors.DarkBackground,
            secondaryContainer = surfaceVariant,
            onSecondaryContainer = onSurface,
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = secondaryText,
            outline = divider,
            outlineVariant = divider.copy(alpha = 0.72f),
            error = error,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = accent,
            onSecondary = onSurface,
            secondaryContainer = primaryContainer,
            onSecondaryContainer = primary,
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = secondaryText,
            outline = divider,
            outlineVariant = divider.copy(alpha = 0.85f),
            error = error,
            onError = Color.White
        )
    }
}

internal val RoyalBlueSilverLight = DmPalette(
    id = THEME_ROYAL_BLUE_SILVER,
    name = "Royal Blue & Silver",
    isDark = false,
    primary = DmBrandColors.PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = DmBrandColors.LightBlue,
    onPrimaryContainer = DmBrandColors.PrimaryBlue,
    accent = DmBrandColors.SecondarySilver,
    background = DmBrandColors.MainBackground,
    surface = DmBrandColors.CardSurface,
    surfaceVariant = Color(0xFFF0F4FA),
    onSurface = DmBrandColors.PrimaryText,
    secondaryText = DmBrandColors.SecondaryText,
    divider = DmBrandColors.Divider,
    success = DmBrandColors.Success,
    warning = DmBrandColors.Warning,
    error = DmBrandColors.Error,
    subtitle = "Default brand theme"
)

internal val RoyalBlueSilverDark = DmPalette(
    id = THEME_ROYAL_BLUE_SILVER,
    name = "Royal Blue & Silver (Dark)",
    isDark = true,
    primary = DmBrandColors.DarkPrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = DmBrandColors.DarkPrimaryContainer,
    onPrimaryContainer = DmBrandColors.DarkMainText,
    accent = DmBrandColors.DarkSilver,
    background = DmBrandColors.DarkBackground,
    surface = DmBrandColors.DarkCardSurface,
    surfaceVariant = DmBrandColors.DarkSurfaceVariant,
    onSurface = DmBrandColors.DarkMainText,
    secondaryText = DmBrandColors.DarkSecondaryText,
    divider = DmBrandColors.DarkDivider,
    success = DmBrandColors.DarkSuccess,
    warning = DmBrandColors.DarkWarning,
    error = DmBrandColors.DarkError,
    subtitle = "Default brand theme"
)

internal val DmThemeOptions = listOf(
    RoyalBlueSilverLight,
    DmPalette(
        id = "light",
        name = "Ivory Emerald",
        isDark = false,
        primary = Color(0xFF145B46),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE3F0EA),
        onPrimaryContainer = Color(0xFF0E3F30),
        accent = Color(0xFFC5A46D),
        background = Color(0xFFF5F2E9),
        surface = Color(0xFFFFFEFA),
        surfaceVariant = Color(0xFFECE8DC),
        onSurface = Color(0xFF202C26),
        secondaryText = Color(0xFF56655D),
        divider = Color(0xFFDDD8C8)
    ),
    DmPalette(
        id = "dark",
        name = "Forest Night",
        isDark = true,
        primary = Color(0xFFB7CDBF),
        onPrimary = Color(0xFF101C18),
        primaryContainer = Color(0xFF22372F),
        onPrimaryContainer = Color(0xFFEAF1EC),
        accent = Color(0xFFC5A46D),
        background = Color(0xFF101C18),
        surface = Color(0xFF1A2923),
        surfaceVariant = Color(0xFF22332C),
        onSurface = Color(0xFFEAF1EC),
        secondaryText = Color(0xFFA7B8AE),
        divider = Color(0xFF2D4139)
    ),
    DmPalette(
        id = "ocean",
        name = "Coastal Blue",
        isDark = false,
        primary = Color(0xFF245B78),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE0EEF5),
        onPrimaryContainer = Color(0xFF163B4F),
        accent = Color(0xFFC6A878),
        background = Color(0xFFF0F5F7),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE6EEF2),
        onSurface = Color(0xFF1D303A),
        secondaryText = Color(0xFF556B77),
        divider = Color(0xFFD5E1E7)
    ),
    DmPalette(
        id = "rose",
        name = "Terracotta",
        isDark = false,
        primary = Color(0xFF895044),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFF3E4DC),
        onPrimaryContainer = Color(0xFF5C3229),
        accent = Color(0xFFD3AD79),
        background = Color(0xFFF7F0E9),
        surface = Color(0xFFFFFCF8),
        surfaceVariant = Color(0xFFEEE4D9),
        onSurface = Color(0xFF382B27),
        secondaryText = Color(0xFF6E5C56),
        divider = Color(0xFFE2D6CA)
    ),
    DmPalette(
        id = "amoled",
        name = "Pure AMOLED",
        isDark = true,
        primary = Color(0xFFB7D9C8),
        onPrimary = Color(0xFF0A1410),
        primaryContainer = Color(0xFF1B2B23),
        onPrimaryContainer = Color(0xFFF0F4F1),
        accent = Color(0xFFCEB47C),
        background = Color(0xFF000000),
        surface = Color(0xFF111714),
        surfaceVariant = Color(0xFF1A221E),
        onSurface = Color(0xFFF0F4F1),
        secondaryText = Color(0xFF9EABA3),
        divider = Color(0xFF26302B)
    )
)

internal fun resolveDmPalette(
    themeId: String,
    appearanceMode: String,
    systemIsDark: Boolean
): DmPalette {
    val useDark = when (appearanceMode) {
        APPEARANCE_DARK -> true
        APPEARANCE_SYSTEM -> systemIsDark
        else -> false
    }
    return when (themeId) {
        THEME_ROYAL_BLUE_SILVER -> if (useDark) RoyalBlueSilverDark else RoyalBlueSilverLight
        else -> DmThemeOptions.firstOrNull { it.id == themeId } ?: RoyalBlueSilverLight
    }
}

internal val DmShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

internal val LocalDmPalette = staticCompositionLocalOf { RoyalBlueSilverLight }
internal val DmColors: DmPalette @Composable get() = LocalDmPalette.current
