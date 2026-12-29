package app.finansia.ui.movements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finansia.R
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementType
import app.finansia.core.ledger.Ledger
import app.finansia.data.SessionState
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.CategorySwatch
import app.finansia.ui.GlassButton
import app.finansia.ui.IconAction
import app.finansia.ui.RowLine
import app.finansia.ui.Tokens
import app.finansia.ui.dayAndTime
import app.finansia.ui.dayTitle
import app.finansia.ui.money
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/** What every screen with the user's data shares: title, pull to refresh, the offline notice and the add button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenList(
    model: BookViewModel,
    title: String,
    subtitle: String? = null,
    onAdd: (() -> Unit)? = null,
    addLabel: String = "Agregar movimiento",
    onBack: (() -> Unit)? = null,
    onRefresh: () -> Unit = model::refresh,
    state: LazyListState = rememberLazyListState(),
    header: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val sync by model.sync.collectAsStateWithLifecycle()
    val session by model.sessionState.collectAsStateWithLifecycle()
    val book by model.book.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(sync.syncing, onRefresh, Modifier.fillMaxSize().statusBarsPadding()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = state,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "title") {
                    onBack?.let { IconAction(R.drawable.lucide_arrow_left, "Volver", it, Modifier.offset(x = (-13).dp)) }
                    if (header != null) {
                        header()
                    } else {
                        ScreenTitle(title)
                        subtitle?.let { Text(it, color = Tokens.InkMuted) }
                    }
                }
                sync.error?.let { error ->
                    item(key = "offline") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$error. Ves tus datos del ${book?.updatedAt?.let { dayAndTime(it) }}.",
                                Modifier.weight(1f).padding(end = 8.dp),
                                color = Tokens.Warn,
                                fontSize = 14.sp,
                            )
                            if (session is SessionState.SignedOut) {
                                GlassButton("Entrar", model::signIn, kind = ButtonKind.SECONDARY)
                            }
                        }
                    }
                }
                content()
            }
        }
        if (onAdd != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Tokens.Accent)
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.lucide_plus), addLabel, tint = Tokens.OnAccent)
            }
        }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.semantics { heading() },
        color = Tokens.Ink,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun MovementRow(
    movement: Movement,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDay: Boolean = false,
) {
    val color: Color = when (movement.type) {
        MovementType.INCOME -> Tokens.Income
        MovementType.EXPENSE -> Tokens.Ink
        MovementType.TRANSFER -> Tokens.InkMuted
    }
    val sign = when (movement.type) {
        MovementType.INCOME -> "+"
        MovementType.EXPENSE -> if (movement.amount.signum() < 0) "+" else "−"
        MovementType.TRANSFER -> ""
    }
    val account = when (movement.type) {
        MovementType.TRANSFER ->
            listOfNotNull(movement.sourceAccountName, movement.targetAccountName).joinToString(" → ")
        MovementType.INCOME -> movement.targetAccountName
        MovementType.EXPENSE -> movement.sourceAccountName
    }
    val detail = listOfNotNull(
        if (showDay) dayTitle(Ledger.dayOf(movement, zone), LocalDate.now(zone)) else null,
        movement.categoryName?.trim(),
        account?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                movement.description?.takeIf { it.isNotBlank() } ?: "Sin descripción",
                color = Tokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    movement.categoryName?.let { CategorySwatch(it, Modifier.padding(end = 7.dp), 9.dp) }
                    Text(
                        detail,
                        color = Tokens.InkSubtle,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Text("$sign${money(movement.amount.abs())}", color = color, fontWeight = FontWeight.Medium)
    }
}

/** Movements one under another, with a line between them. */
@Composable
fun MovementRows(
    movements: List<Movement>,
    zone: ZoneId,
    onMovement: (Movement) -> Unit,
    showDay: Boolean = false,
) {
    Column {
        movements.forEachIndexed { index, movement ->
            if (index > 0) RowLine()
            MovementRow(movement, zone, onClick = { onMovement(movement) }, showDay = showDay)
        }
    }
}

/** A day, and its movements under it. Pass [spent] only when [movements] are all of that day's. */
@Composable
fun DayMovements(
    day: LocalDate,
    today: LocalDate,
    movements: List<Movement>,
    zone: ZoneId,
    onMovement: (Movement) -> Unit,
    spent: BigDecimal = BigDecimal.ZERO,
) {
    Column(Modifier.padding(top = 14.dp)) {
        Row(Modifier.padding(bottom = 8.dp)) {
            Text(
                dayTitle(day, today),
                Modifier.weight(1f).alignByBaseline().padding(end = 12.dp).semantics { heading() },
                color = Tokens.Ink,
                fontWeight = FontWeight.SemiBold,
            )
            if (spent.signum() > 0) {
                Text("Gastaste ${money(spent)}", Modifier.alignByBaseline(), color = Tokens.InkSubtle, fontSize = 14.sp)
            }
        }
        HorizontalDivider(color = Tokens.Edge)
        MovementRows(movements, zone, onMovement)
    }
}

/** Nothing here yet, and what to do about it. */
@Composable
fun EmptyNote(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Tokens.Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = Tokens.InkMuted)
    }
}
