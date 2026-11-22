package it.franco.canzoniere.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Acoustic Forest & Warm Wood Palette (Standard Mode)
val ForestGreen = Color(0xFF1B4332)
val ForestGreenLight = Color(0xFF2D6A4F)
val WarmWood = Color(0xFFD97706)
val WarmCream = Color(0xFFFDFBF7)
val SurfaceCardLight = Color(0xFFF3EFE6)
val TextPrimaryLight = Color(0xFF1B1B18)
val ChordBlueLight = Color(0xFFB45309)

// Campfire OLED Mode ("Fuoco di Bivacco": #000000 OLED pure + night amber)
val CampfireBlack = Color(0xFF000000)
val CampfireSurface = Color(0xFF100C06)
val CampfireSurfaceVariant = Color(0xFF1C140A)
val CampfireAmberText = Color(0xFFFFB74D)
val CampfireAmberMuted = Color(0xFFC48B45)
val CampfireChordGold = Color(0xFFFF8F00)
val CampfireChordHighlight = Color(0xFFFFD54F)

private val StandardColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F3DC),
    onPrimaryContainer = Color(0xFF081C15),
    secondary = WarmWood,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    background = WarmCream,
    onBackground = TextPrimaryLight,
    surface = WarmCream,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceCardLight,
    onSurfaceVariant = Color(0xFF57534E),
    outline = Color(0xFFD6D3CD)
)

private val CampfireColorScheme = darkColorScheme(
    primary = CampfireChordGold,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF2B1B05),
    onPrimaryContainer = CampfireChordHighlight,
    secondary = CampfireAmberText,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF231607),
    onSecondaryContainer = CampfireAmberText,
    background = CampfireBlack,
    onBackground = CampfireAmberText,
    surface = CampfireBlack,
    onSurface = CampfireAmberText,
    surfaceVariant = CampfireSurfaceVariant,
    onSurfaceVariant = CampfireAmberMuted,
    outline = Color(0xFF422C10)
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun CanzoniereTheme(
    campfireMode: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (campfireMode) CampfireColorScheme else StandardColorScheme,
        typography = AppTypography,
        content = content
    )
}
