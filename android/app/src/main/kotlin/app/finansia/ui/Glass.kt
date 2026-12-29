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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.R

/**
 * Native versions of the website's controls (`app/components/ui/glass.tsx`). The
 * `Glass` names are from the first design; the surfaces are solid now.
 */

/** One block of settings. Lists go straight on the page, separated by [RowLine]. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Tokens.Surface)
            .padding(padding),
        content = content,
    )
}

@Composable
fun RowLine() = HorizontalDivider(color = Tokens.EdgeSoft)

/** PRIMARY is one per screen. DANGER only opens the question before deleting. */
enum class ButtonKind { PRIMARY, SECONDARY, GHOST, DANGER }

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(10.dp)
    val (fill, edge, ink) = when (kind) {
        ButtonKind.PRIMARY -> Triple(Tokens.Accent, Tokens.Accent, Tokens.OnAccent)
        ButtonKind.SECONDARY -> Triple(Color.Transparent, Tokens.Edge, Tokens.Ink)
        ButtonKind.GHOST -> Triple(Color.Transparent, Color.Transparent, Tokens.Accent)
        ButtonKind.DANGER -> Triple(Color.Transparent, Tokens.ExpenseEdge, Tokens.Expense)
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
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
    val shape = RoundedCornerShape(10.dp)
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = BaseText.copy(color = Tokens.Ink),
        cursorBrush = SolidColor(Tokens.Accent),
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        decorationBox = { field ->
            Box(
                Modifier
                    .clip(shape)
                    .background(Tokens.Surface)
                    .border(BorderStroke(1.dp, if (focused) Tokens.Accent else Tokens.Edge), shape)
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(placeholder, color = Tokens.InkFaint)
                field()
            }
        },
    )
}

/** How something is going, in a word. The word says it; the color only helps to find it. */
@Composable
fun StatusText(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, modifier, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        color = Tokens.Ink,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Shows the rest, or goes to it. As tall as a finger. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        color = Tokens.Accent,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}

/** A line that opens something else. */
@Composable
fun EntryRow(
    @DrawableRes icon: Int,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    opens: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 56.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Tokens.InkMuted)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, color = Tokens.Ink, fontWeight = FontWeight.Medium)
            detail?.let { Text(it, color = Tokens.InkSubtle, fontSize = 14.sp) }
        }
        if (opens) {
            Icon(painterResource(R.drawable.lucide_chevron_right), null, Modifier.size(18.dp), tint = Tokens.InkSubtle)
        }
    }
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
            tint = if (enabled) tint else Tokens.Edge,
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
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Box(
                Modifier
                    .clip(shape)
                    .background(if (chosen) Tokens.Ink else Color.Transparent)
                    .border(BorderStroke(1.dp, if (chosen) Tokens.Ink else Tokens.Edge), shape)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(value) }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (chosen) Tokens.App else Tokens.InkMuted,
                    fontSize = 15.sp,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                )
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
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(BorderStroke(1.dp, Tokens.Edge), shape)
            .padding(4.dp),
    ) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (chosen) Tokens.Ink else Color.Transparent)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(value) }
                    .defaultMinSize(minHeight = 42.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (chosen) Tokens.App else Tokens.InkMuted,
                    fontSize = 15.sp,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A field that opens a list to choose from. Until something is chosen it shows its [label]. */
@Composable
fun <T> GlassSelect(
    label: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val chosen = if (selected == null) null else options.firstOrNull { it.first == selected }?.second
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Tokens.Surface)
                .border(BorderStroke(1.dp, Tokens.Edge), shape)
                .clickable(role = Role.DropdownList) { open = true }
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                chosen ?: label,
                Modifier.weight(1f).padding(end = 8.dp),
                color = if (chosen == null) Tokens.InkFaint else Tokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(painterResource(R.drawable.lucide_chevron_down), null, Modifier.size(18.dp), tint = Tokens.InkSubtle)
        }
        DropdownMenu(open, { open = false }, containerColor = Tokens.AppElevated) {
            options.forEach { (value, name) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            name,
                            color = if (value == selected) Tokens.Accent else Tokens.Ink,
                            fontSize = 16.sp,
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
