package app.finansia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.ledger.CategoryTotal
import app.finansia.core.ledger.Ledger
import java.math.BigDecimal

/** One series needs one color: the accent, a step darker so it reads on this surface. */
val ChartSpending = Color(0xFF12A5BC)

/** Lengths compare across ten categories; the slices of a pie don't. [of] adds each one's percentage. */
@Composable
fun SpendingBars(rows: List<CategoryTotal>, onCategory: (String) -> Unit, of: BigDecimal? = null) {
    val largest = rows.firstOrNull()?.total ?: return
    rows.forEach { row ->
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = row.name != Ledger.NO_CATEGORY) { onCategory(row.name) }
                .padding(vertical = 7.dp),
        ) {
            Row {
                Text(
                    row.name.trim(),
                    Modifier.weight(1f).padding(end = 12.dp),
                    color = Tokens.InkMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(money(row.total), color = Tokens.Ink, fontSize = 14.sp)
                if (of != null && of.signum() > 0) {
                    Text(
                        percent(row.total.toFloat() / of.toFloat()),
                        Modifier.padding(start = 8.dp),
                        color = Tokens.InkSubtle,
                        fontSize = 14.sp,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            val share = if (largest.signum() > 0) row.total.toFloat() / largest.toFloat() else 0f
            Box(
                Modifier
                    .fillMaxWidth(share.coerceIn(0.01f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(ChartSpending),
            )
        }
    }
}

/** How much of a limit or a target is reached. */
@Composable
fun Meter(share: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Tokens.SurfaceStrong)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(color))
    }
}

@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier, color: Color = Tokens.Ink) {
    Column(modifier) {
        Text(label, color = Tokens.InkSubtle, fontSize = 13.sp, maxLines = 1)
        Text(value, color = color, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
