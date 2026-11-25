package it.franco.canzoniere.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class CanzoniereColors(
    val bgBase: Color,
    val bgSurface: Color,
    val bgGlass: Color,
    val bgHover: Color,
    val borderSubtle: Color,
    val borderGlass: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSubtle: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
)

// Default Dark Zinc Palette ("Anti-AI" Sober, Soft & High-Contrast)
val DarkZincColors = CanzoniereColors(
    bgBase = Color(0xFF09090B),
    bgSurface = Color(0xFF121215),
    bgGlass = Color(0xD9121215),
    bgHover = Color(0xFF1A1A1F),
    borderSubtle = Color(0xFF27272A),
    borderGlass = Color(0x14FFFFFF),
    textPrimary = Color(0xFFFAFAFA),
    textMuted = Color(0xFFA1A1AA),
    accent = Color(0xFF10B981),
    accentSubtle = Color(0x2410B981),
    success = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFEF4444),
)

// Campfire OLED Mode ("Fuoco di Bivacco": #000000 OLED pure + night amber)
val CampfireOledColors = CanzoniereColors(
    bgBase = Color(0xFF000000),
    bgSurface = Color(0xFF0D0904),
    bgGlass = Color(0xE00D0904),
    bgHover = Color(0xFF1A1208),
    borderSubtle = Color(0xFF3A260D),
    borderGlass = Color(0x24FFB74D),
    textPrimary = Color(0xFFFFB74D),
    textMuted = Color(0xFFC48B45),
    accent = Color(0xFFFF8F00),
    accentSubtle = Color(0x29FF8F00),
    success = Color(0xFFFFB74D),
    warning = Color(0xFFFFD54F),
    danger = Color(0xFFF87171),
)

val LocalCanzoniereColors = staticCompositionLocalOf { DarkZincColors }

object CanzoniereThemeTokens {
    val colors: CanzoniereColors
        @Composable
        get() = LocalCanzoniereColors.current
}

val TabularNumberStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum"
)

private val StandardColorScheme = darkColorScheme(
    primary = DarkZincColors.accent,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = DarkZincColors.accentSubtle,
    onPrimaryContainer = DarkZincColors.accent,
    secondary = DarkZincColors.textMuted,
    onSecondary = DarkZincColors.bgBase,
    secondaryContainer = DarkZincColors.bgHover,
    onSecondaryContainer = DarkZincColors.textPrimary,
    background = DarkZincColors.bgBase,
    onBackground = DarkZincColors.textPrimary,
    surface = DarkZincColors.bgSurface,
    onSurface = DarkZincColors.textPrimary,
    surfaceVariant = DarkZincColors.bgSurface,
    onSurfaceVariant = DarkZincColors.textMuted,
    outline = DarkZincColors.borderSubtle,
    error = DarkZincColors.danger,
    onError = DarkZincColors.textPrimary,
)

private val CampfireColorScheme = darkColorScheme(
    primary = CampfireOledColors.accent,
    onPrimary = CampfireOledColors.bgBase,
    primaryContainer = CampfireOledColors.accentSubtle,
    onPrimaryContainer = CampfireOledColors.warning,
    secondary = CampfireOledColors.textPrimary,
    onSecondary = CampfireOledColors.bgBase,
    secondaryContainer = CampfireOledColors.bgHover,
    onSecondaryContainer = CampfireOledColors.textPrimary,
    background = CampfireOledColors.bgBase,
    onBackground = CampfireOledColors.textPrimary,
    surface = CampfireOledColors.bgSurface,
    onSurface = CampfireOledColors.textPrimary,
    surfaceVariant = CampfireOledColors.bgSurface,
    onSurfaceVariant = CampfireOledColors.textMuted,
    outline = CampfireOledColors.borderSubtle,
    error = CampfireOledColors.danger,
    onError = CampfireOledColors.bgBase,
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun CanzoniereTheme(
    campfireMode: Boolean,
    content: @Composable () -> Unit
) {
    val tokens = if (campfireMode) CampfireOledColors else DarkZincColors
    CompositionLocalProvider(LocalCanzoniereColors provides tokens) {
        MaterialTheme(
            colorScheme = if (campfireMode) CampfireColorScheme else StandardColorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
