package app.finansia.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Native versions of the website's glass components (`app/components/ui/glass.tsx`). */

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Tokens.Surface)
            .border(BorderStroke(1.dp, Tokens.Edge), shape)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .padding(padding),
        content = content,
    )
}

enum class ButtonKind { PRIMARY, SECONDARY, GHOST }

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(12.dp)
    val (fill, edge, ink) = when (kind) {
        ButtonKind.PRIMARY -> Triple(Tokens.AccentSoft, Tokens.AccentBorder, Tokens.AccentText)
        ButtonKind.SECONDARY -> Triple(Tokens.Surface, Tokens.EdgeStrong, Tokens.Ink)
        ButtonKind.GHOST -> Triple(Color.Transparent, Color.Transparent, Tokens.InkMuted)
    }
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(fill)
            .border(BorderStroke(1.dp, edge), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = Tokens.Ink, fontSize = 15.sp),
        cursorBrush = SolidColor(Tokens.Accent),
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        modifier = modifier.fillMaxWidth(),
        decorationBox = { field ->
            Box(
                Modifier
                    .clip(shape)
                    .background(Tokens.SurfaceStrong)
                    .border(BorderStroke(1.dp, Tokens.EdgeStrong), shape)
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(placeholder, color = Tokens.InkFaint, fontSize = 15.sp)
                field()
            }
        },
    )
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.25f)), CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = Tokens.InkSubtle,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.6.sp,
    )
}

/** An icon with a full-size touch target. */
@Composable
fun IconAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Tokens.InkMuted,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = label,
            modifier = Modifier.size(22.dp),
            tint = if (enabled) tint else Tokens.InkFaint.copy(alpha = 0.2f),
        )
    }
}

/** Filters in one row that scrolls when it doesn't fit. */
@Composable
fun <T> Chips(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (chosen) Tokens.AccentSoft else Tokens.Surface)
                    .border(BorderStroke(1.dp, if (chosen) Tokens.AccentBorder else Tokens.Edge), CircleShape)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(value) }
                    .defaultMinSize(minHeight = 40.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (chosen) Tokens.AccentText else Tokens.InkMuted, fontSize = 14.sp)
            }
        }
    }
}

/** One of a few choices, side by side. */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Tokens.Surface)
            .border(BorderStroke(1.dp, Tokens.Edge), shape)
            .padding(4.dp),
    ) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (chosen) Tokens.SurfaceStrong else Color.Transparent)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(value) }
                    .defaultMinSize(minHeight = 42.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (chosen) Tokens.Ink else Tokens.InkSubtle,
                    fontSize = 14.sp,
                    fontWeight = if (chosen) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A field that opens a list to choose from. */
@Composable
fun <T> GlassSelect(
    label: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val chosen = options.firstOrNull { it.first == selected }?.second
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Tokens.SurfaceStrong)
                .border(BorderStroke(1.dp, Tokens.EdgeStrong), shape)
                .clickable(role = Role.DropdownList) { open = true }
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                chosen ?: label,
                color = if (chosen == null) Tokens.InkFaint else Tokens.Ink,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(open, { open = false }, containerColor = Tokens.AppElevated) {
            options.forEach { (value, name) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            name,
                            color = if (value == selected) Tokens.AccentText else Tokens.Ink,
                            fontSize = 15.sp,
                        )
                    },
                    onClick = {
                        onSelect(value)
                        open = false
                    },
                )
            }
        }
    }
}
