package app.finansia.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.finansia.R

/**
 * The website's design tokens (`app/globals.css`), converted from oklch.
 * Change them there first, then here.
 *
 * Color has a job: cyan is what you can press, what is selected and what is
 * left; green is income; rose is overspending, errors and deleting. A normal
 * expense is plain ink. Every text color keeps 4.5:1 on every surface.
 */
object Tokens {
    val App = Color(0xFF0A0E12)
    val AppSecondary = Color(0xFF101419)
    val AppElevated = Color(0xFF12161C)

    val Surface = Color(0xFF161A1F)
    val SurfaceStrong = Color(0xFF1F2329)

    val Edge = Color(0xFF383E45)
    val EdgeStrong = Color(0xFF595E66)
    val EdgeSoft = Color(0xFF21262C)

    val Ink = Color.White
    val InkMuted = Color(0xFFB8BBBE)
    val InkSubtle = Color(0xFFA2A5A8)
    val InkFaint = Color(0xFF95989D)

    val Accent = Color(0xFF00D4F1)
    val OnAccent = App

    val Income = Color(0xFF37D880)
    val Expense = Color(0xFFFF5E74)
    val ExpenseEdge = Color(0xFF672F37)
    val Warn = Color(0xFFFFB700)
}

/** One family for everything, like the website. SIL Open Font License, in `res/raw/chivo_license.txt`. */
val Chivo = FontFamily(
    Font(R.font.chivo_regular, FontWeight.Normal),
    Font(R.font.chivo_medium, FontWeight.Medium),
    Font(R.font.chivo_semibold, FontWeight.SemiBold),
    Font(R.font.chivo_bold, FontWeight.Bold),
)

/** What a text starts from. Figures share one width, so amounts line up. */
val BaseText = TextStyle(
    fontFamily = Chivo,
    fontSize = 16.sp,
    lineHeight = 1.4.em,
    fontFeatureSettings = "tnum",
)

private val Scheme = darkColorScheme(
    primary = Tokens.Accent,
    onPrimary = Tokens.OnAccent,
    // Android's own date and time pickers mark the chosen part with these.
    primaryContainer = Tokens.Accent,
    onPrimaryContainer = Tokens.OnAccent,
    secondaryContainer = Tokens.SurfaceStrong,
    onSecondaryContainer = Tokens.Ink,
    tertiaryContainer = Tokens.SurfaceStrong,
    onTertiaryContainer = Tokens.Ink,
    background = Tokens.App,
    onBackground = Tokens.Ink,
    surface = Tokens.App,
    onSurface = Tokens.Ink,
    surfaceVariant = Tokens.AppElevated,
    onSurfaceVariant = Tokens.InkMuted,
    surfaceContainer = Tokens.AppElevated,
    surfaceContainerHigh = Tokens.AppElevated,
    surfaceContainerHighest = Tokens.SurfaceStrong,
    outline = Tokens.EdgeStrong,
    outlineVariant = Tokens.Edge,
    error = Tokens.Expense,
)

private val Type = Typography().run {
    fun TextStyle.chivo() = copy(fontFamily = Chivo, letterSpacing = 0.sp)
    copy(
        displayLarge = displayLarge.chivo(),
        displayMedium = displayMedium.chivo(),
        displaySmall = displaySmall.chivo(),
        headlineLarge = headlineLarge.chivo(),
        headlineMedium = headlineMedium.chivo(),
        headlineSmall = headlineSmall.chivo(),
        titleLarge = titleLarge.chivo(),
        titleMedium = titleMedium.chivo(),
        titleSmall = titleSmall.chivo(),
        bodyLarge = BaseText,
        bodyMedium = bodyMedium.chivo(),
        bodySmall = bodySmall.chivo(),
        labelLarge = labelLarge.chivo(),
        labelMedium = labelMedium.chivo(),
        labelSmall = labelSmall.chivo(),
    )
}

@Composable
fun FinansiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}
