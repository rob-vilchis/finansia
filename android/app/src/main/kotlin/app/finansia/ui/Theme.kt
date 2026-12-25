package app.finansia.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The website's design tokens (`app/globals.css`), converted from oklch.
 * Change them there first, then here.
 */
object Tokens {
    val App = Color(0xFF0A0E12)
    val AppSecondary = Color(0xFF101419)
    val AppElevated = Color(0xFF12161C)

    val Surface = Color.White.copy(alpha = 0.06f)
    val SurfaceStrong = Color.White.copy(alpha = 0.10f)

    val Edge = Color.White.copy(alpha = 0.10f)
    val EdgeStrong = Color.White.copy(alpha = 0.18f)
    val EdgeSoft = Color.White.copy(alpha = 0.06f)

    val Ink = Color.White
    val InkMuted = Color.White.copy(alpha = 0.70f)
    // The website uses 40%; small text on a phone outdoors needs a bit more.
    val InkSubtle = Color.White.copy(alpha = 0.55f)
    val InkFaint = Color.White.copy(alpha = 0.40f)

    val Accent = Color(0xFF00D4F1)
    val AccentText = Color(0xFF44E7EF)
    val AccentSoft = Accent.copy(alpha = 0.18f)
    val AccentBorder = Accent.copy(alpha = 0.30f)

    val Income = Color(0xFF37D880)
    val IncomeSoft = Income.copy(alpha = 0.15f)
    val Expense = Color(0xFFFF5E74)
    val ExpenseSoft = Expense.copy(alpha = 0.15f)
    val Warn = Color(0xFFFFB700)
    val WarnSoft = Warn.copy(alpha = 0.15f)
}

private val Scheme = darkColorScheme(
    primary = Tokens.Accent,
    onPrimary = Tokens.App,
    background = Tokens.App,
    onBackground = Tokens.Ink,
    surface = Tokens.App,
    onSurface = Tokens.Ink,
    surfaceVariant = Tokens.AppElevated,
    onSurfaceVariant = Tokens.InkMuted,
    outline = Tokens.EdgeStrong,
    error = Tokens.Expense,
)

@Composable
fun FinansiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
