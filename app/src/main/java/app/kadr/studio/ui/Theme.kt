package app.kadr.studio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object KadrColors {
    val CanvasBg = Color(0xFF080D16)
    val TopBarBg = Color(0xFF0B1220)
    val StepperBg = Color(0xFF0D1626)
    val CardSurface = Color(0xFF101B2D)
    val CardBorder = Color(0xFF1E2E46)
    val Gold = Color(0xFFE5A93C)
    val GoldSoft = Color(0xFFF6D58E)
    val Teal = Color(0xFF267B84)
    val Emerald = Color(0xFF10B981)
    val TextPrimary = Color(0xFFEAEAE6)
    val TextMuted = Color(0xFF94A3B8)
    val ErrorRed = Color(0xFFF87171)
    val ErrorBg = Color(0xFF3F1317)
}

private val KadrColorScheme = darkColorScheme(
    primary = KadrColors.Gold,
    onPrimary = KadrColors.CanvasBg,
    secondary = KadrColors.Teal,
    onSecondary = Color.White,
    background = KadrColors.CanvasBg,
    onBackground = KadrColors.TextPrimary,
    surface = KadrColors.CardSurface,
    onSurface = KadrColors.TextPrimary,
    surfaceVariant = KadrColors.StepperBg,
    outline = KadrColors.CardBorder
)

@Composable
fun KadrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KadrColorScheme,
        content = content
    )
}
