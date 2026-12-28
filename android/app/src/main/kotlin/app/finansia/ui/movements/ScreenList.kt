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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
import app.finansia.ui.GlassButton
import app.finansia.ui.IconAction
import app.finansia.ui.Tokens
import app.finansia.ui.dayAndTime
import app.finansia.ui.dayTitle
import app.finansia.ui.money
import java.time.LocalDate
import java.time.ZoneId

/** What every screen with the user's data shares: title, pull to refresh, the offline notice and the add button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenList(
    model: BookViewModel,
    title: String,
    overline: String? = null,
    onAdd: (() -> Unit)? = null,
    addLabel: String = "Agregar movimiento",
    onBack: (() -> Unit)? = null,
    onRefresh: () -> Unit = model::refresh,
    state: LazyListState = rememberLazyListState(),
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
                    overline?.let {
                        Text(it, color = Tokens.AccentText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(title, color = Tokens.Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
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
                    .clip(CircleShape)
                    .background(Tokens.Accent)
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.lucide_plus), addLabel, tint = Tokens.App)
            }
        }
    }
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
        MovementType.TRANSFER -> Tokens.AccentText
    }
    val sign = when (movement.type) {
        MovementType.INCOME -> "+"
        MovementType.EXPENSE -> "−"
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
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                movement.description?.takeIf { it.isNotBlank() } ?: "Sin descripción",
                color = Tokens.Ink,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    color = Tokens.InkSubtle,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text("$sign${money(movement.amount.abs())}", color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun EmptyNote(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Tokens.Surface)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, color = Tokens.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(detail, color = Tokens.InkSubtle, fontSize = 14.sp)
    }
}
