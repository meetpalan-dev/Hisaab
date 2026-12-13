package com.palan.hisaab.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Hisaab palette — ink + gold, matches the हिसाब wordmark.
// Each surface tier is a step lighter than the last, so stacked cards/sheets/rows
// read as distinct tonal layers instead of identical dark rectangles.
val Ink = Color(0xFF0F1117)                 // background — darkest
val InkSurface = Color(0xFF15171F)          // surface
val InkSurfaceContainerLow = Color(0xFF191C25)
val InkSurfaceContainer = Color(0xFF1E212B)
val InkSurfaceContainerHigh = Color(0xFF262A36)
val InkSurfaceContainerHighest = Color(0xFF2F3341)
val InkSurfaceVariant = Color(0xFF232733)   // kept for any remaining callers
val InkSurfaceElevated = InkSurfaceContainerHigh // kept for any remaining callers
val Gold = Color(0xFFDFA859)
val GoldSoft = Color(0xFFE8BC7A)
val Cream = Color(0xFFF0EADE)
val GreenReceived = Color(0xFF3DBE7A)
val RedSpent = Color(0xFFE0604F)
/** A split share I owe back to whoever paid — owed like a spend, but distinct from an ordinary red expense and never green. */
val SplitPayBack = Color(0xFFE59A2F)
val MutedText = Color(0xFF9AA0AE)
val Outline = Color(0xFF3A3F4D)

private val HisaabDarkColors = darkColorScheme(
    primary = Gold,
    onPrimary = Ink,
    primaryContainer = Color(0xFF4A3413),
    onPrimaryContainer = GoldSoft,
    secondary = GoldSoft,
    onSecondary = Ink,
    background = Ink,
    onBackground = Cream,
    surface = InkSurface,
    onSurface = Cream,
    surfaceVariant = InkSurfaceContainer,
    onSurfaceVariant = MutedText,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = InkSurfaceContainerLow,
    surfaceContainer = InkSurfaceContainer,
    surfaceContainerHigh = InkSurfaceContainerHigh,
    surfaceContainerHighest = InkSurfaceContainerHighest,
    outline = Outline,
    outlineVariant = Color(0xFF2A2E39),
    error = RedSpent,
    onError = Ink,
)

private val HisaabLightColors = lightColorScheme(
    primary = Color(0xFF8A5A20),
    onPrimary = Color.White,
    background = Cream,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    // Cream-family surface tiers, so cards, menus and dialogs sit well on the cream background
    // instead of falling back to the stock lavender-grey ones.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F3E8),
    surfaceContainer = Color(0xFFF3ECDD),
    surfaceContainerHigh = Color(0xFFEDE4D1),
    surfaceContainerHighest = Color(0xFFE6DBC5),
)

@Composable
fun HisaabTheme(
    useMaterialYou: Boolean = false,
    themeMode: com.palan.hisaab.data.ThemeMode = com.palan.hisaab.data.ThemeMode.DARK,
    accentColor: com.palan.hisaab.data.AccentColor = com.palan.hisaab.data.AccentColor.GOLD,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    // Material You always follows the system light/dark setting (dynamic color reacts to the
    // whole device appearance); otherwise the explicit Light/Dark/Follow System choice applies.
    val darkTheme = when {
        useMaterialYou -> isSystemInDarkTheme()
        themeMode == com.palan.hisaab.data.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        themeMode == com.palan.hisaab.data.ThemeMode.LIGHT -> false
        else -> true
    }
    val colors = when {
        useMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> applyAccent(HisaabDarkColors, accentColor)
        else -> applyAccent(HisaabLightColors, accentColor)
    }
    MaterialTheme(
        // No accent tint on raised surfaces: menus and dialogs otherwise pick up a muddy brown/rose cast that doesn't match the cards.
        colorScheme = colors.copy(surfaceTint = Color.Transparent),
        // Rounder corners for pop-up menus and text fields, matching the 14dp cards and buttons.
        shapes = androidx.compose.material3.Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
        ),
        typography = MaterialTheme.typography.copy(
            headlineMedium = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            titleLarge = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        ),
        content = content
    )
}

/** Swaps just the primary/secondary hue while keeping the rest of the (dark or light) tonal palette — accent color is a small personalization touch, not a full re-theme. GOLD is a no-op since it's already the base palette's own accent. */
private fun applyAccent(base: androidx.compose.material3.ColorScheme, accent: com.palan.hisaab.data.AccentColor): androidx.compose.material3.ColorScheme {
    val hue = when (accent) {
        com.palan.hisaab.data.AccentColor.GOLD -> return base
        com.palan.hisaab.data.AccentColor.BLUE -> Color(0xFF5B8DEF)
        com.palan.hisaab.data.AccentColor.GREEN -> GreenReceived
        com.palan.hisaab.data.AccentColor.ROSE -> Color(0xFFE0708A)
    }
    return base.copy(primary = hue, secondary = hue)
}

val BalanceTextStyle = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold)

// Consistent spacing scale used across the redesigned screens.
object Spacing {
    val tight = 8.dp
    val internal = 12.dp
    val normal = 16.dp
    val section = 24.dp
}
