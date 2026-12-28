package app.finansia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import java.util.Locale

// The website's `lib/categoryColors.ts`: a category has one color everywhere, so
// change both together. Cyan, green and rose are left out because they already
// mean something else.
private val Known = linkedMapOf(
    "vivienda" to Color(0xFFA78BFA),
    "alimentacion" to Color(0xFFF59E0B),
    "restaurantes" to Color(0xFF2DD4BF),
    "transporte" to Color(0xFFFB923C),
    "servicios" to Color(0xFF6366F1),
    "ropa" to Color(0xFFE879F9),
    "salud" to Color(0xFF38BDF8),
    "ocio" to Color(0xFFCBD5E1),
    "educacion" to Color(0xFFFACC15),
    "familia" to Color(0xFFF9A8D4),
    "telefonia" to Color(0xFF94A3B8),
    "higiene" to Color(0xFFC4B5FD),
)
private val Palette = Known.values.toList()
private val None = Color(0xFF7B828C)
private val Accents = Regex("[\\u0300-\\u036f]")

fun categoryColor(name: String?): Color {
    val key = Normalizer.normalize(name.orEmpty().trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Accents, "")
    if (key.isEmpty() || key == "otros" || key == "sin categoria") return None
    Known[key]?.let { return it }
    return Palette[key.fold(0) { hash, char -> (hash * 31 + char.code) % 997 } % Palette.size]
}

/** Always next to the category's name: the color alone says nothing. */
@Composable
fun CategorySwatch(name: String?, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(3.dp)).background(categoryColor(name)))
}
