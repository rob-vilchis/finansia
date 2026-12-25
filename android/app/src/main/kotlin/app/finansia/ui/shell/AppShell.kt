package app.finansia.ui.shell

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finansia.R
import app.finansia.core.api.Movement
import app.finansia.core.ledger.MovementFilter
import app.finansia.data.Book
import app.finansia.data.SessionState
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.Tokens
import app.finansia.ui.home.HomeScreen
import app.finansia.ui.imports.ImportScreen
import app.finansia.ui.movements.MovementEditor
import app.finansia.ui.movements.MovementsScreen
import app.finansia.ui.movements.ReviewScreen

enum class Tab(val label: String, @DrawableRes val icon: Int) {
    HOME("Inicio", R.drawable.lucide_house),
    MOVEMENTS("Movimientos", R.drawable.lucide_circle_dollar_sign),
    REVIEW("Revisar", R.drawable.lucide_list_checks),
    IMPORT("Notificaciones", R.drawable.lucide_bell_ring),
}

/** What the editor is open on. */
private sealed interface Editing {
    data object New : Editing
    data class Existing(val movement: Movement) : Editing
}

@Composable
fun AppShell(model: BookViewModel = viewModel()) {
    val book by model.book.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var filter by remember { mutableStateOf(MovementFilter()) }
    var editing by remember { mutableStateOf<Editing?>(null) }

    LifecycleResumeEffect(Unit) {
        model.onResume()
        onPauseOrDispose { }
    }

    val open = book
    val target = editing
    if (open != null && target != null) {
        BackHandler { editing = null }
        MovementEditor(
            model = model,
            book = open,
            movement = (target as? Editing.Existing)?.movement,
            onClose = { editing = null },
        )
        return
    }

    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }

    Column(Modifier.fillMaxSize().background(Tokens.App)) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.IMPORT -> ImportScreen()
                Tab.HOME -> SignedIn(model, book, onImport = { tab = Tab.IMPORT }) {
                    HomeScreen(
                        model = model,
                        book = it,
                        onReview = { tab = Tab.REVIEW },
                        onCategory = { name ->
                            filter = MovementFilter(category = name)
                            tab = Tab.MOVEMENTS
                        },
                        onMovement = { movement -> editing = Editing.Existing(movement) },
                        onAdd = { editing = Editing.New },
                    )
                }
                Tab.MOVEMENTS -> SignedIn(model, book, onImport = { tab = Tab.IMPORT }) {
                    MovementsScreen(
                        model = model,
                        book = it,
                        filter = filter,
                        onFilter = { next -> filter = next },
                        onMovement = { movement -> editing = Editing.Existing(movement) },
                        onAdd = { editing = Editing.New },
                    )
                }
                Tab.REVIEW -> SignedIn(model, book, onImport = { tab = Tab.IMPORT }) {
                    ReviewScreen(model, it, onMovement = { movement -> editing = Editing.Existing(movement) })
                }
            }
        }
        BottomBar(tab, toReview = book?.toReview?.size ?: 0, onSelect = { tab = it })
    }
}

@Composable
private fun BottomBar(selected: Tab, toReview: Int, onSelect: (Tab) -> Unit) {
    Column(Modifier.background(Tokens.AppSecondary)) {
        HorizontalDivider(color = Tokens.EdgeSoft)
        Row(Modifier.navigationBarsPadding().fillMaxWidth().height(64.dp)) {
            Tab.entries.forEach { tab ->
                val color = if (tab == selected) Tokens.AccentText else Tokens.InkSubtle
                Column(
                    Modifier
                        .weight(1f)
                        .height(64.dp)
                        .selectable(tab == selected, role = Role.Tab) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Box {
                        Icon(painterResource(tab.icon), null, Modifier.size(22.dp), tint = color)
                        if (tab == Tab.REVIEW && toReview > 0) {
                            Text(
                                if (toReview > 99) "99+" else "$toReview",
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 14.dp, y = (-6).dp)
                                    .clip(CircleShape)
                                    .background(Tokens.Accent)
                                    .padding(horizontal = 5.dp),
                                color = Tokens.App,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(tab.label, color = color, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Shows the saved book whenever there is one, even offline or while the session renews. */
@Composable
private fun SignedIn(
    model: BookViewModel,
    book: Book?,
    onImport: () -> Unit,
    content: @Composable (Book) -> Unit,
) {
    val session by model.sessionState.collectAsStateWithLifecycle()
    val sync by model.sync.collectAsStateWithLifecycle()
    val error by model.signInError.collectAsStateWithLifecycle()
    val signingIn by model.signingIn.collectAsStateWithLifecycle()

    if (book != null) {
        content(book)
        return
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(PaddingValues(horizontal = 32.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when {
            session is SessionState.SignedOut -> {
                Text("finansia", color = Tokens.Ink, fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Entra con la misma cuenta que usas en la web.",
                    color = Tokens.InkMuted,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                GlassButton(
                    if (signingIn) "Abriendo…" else "Entrar",
                    model::signIn,
                    Modifier.fillMaxWidth(),
                    enabled = !signingIn,
                )
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = Tokens.Expense, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    "Solo importar notificaciones",
                    onImport,
                    Modifier.fillMaxWidth(),
                    ButtonKind.GHOST,
                )
            }
            sync.error != null -> {
                Text(
                    "No pude cargar tus datos.\n${sync.error}",
                    color = Tokens.InkMuted,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                GlassButton("Reintentar", model::refresh)
            }
            else -> CircularProgressIndicator(color = Tokens.Accent)
        }
    }
}
