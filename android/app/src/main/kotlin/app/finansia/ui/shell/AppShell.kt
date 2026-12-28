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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import app.finansia.core.ledger.MovementFilter
import app.finansia.data.Book
import app.finansia.data.SessionState
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.Tokens
import app.finansia.ui.accounts.AccountsScreen
import app.finansia.ui.analysis.AnalysisScreen
import app.finansia.ui.categories.CategoriesScreen
import app.finansia.ui.categories.CategoryScreen
import app.finansia.ui.chat.ChatScreen
import app.finansia.ui.goals.GoalsScreen
import app.finansia.ui.home.HomeScreen
import app.finansia.ui.imports.ImportScreen
import app.finansia.ui.more.MoreScreen
import app.finansia.ui.movements.MovementEditor
import app.finansia.ui.movements.MovementsScreen
import app.finansia.ui.movements.ReviewScreen
import app.finansia.ui.recurring.RecurringScreen
import app.finansia.ui.statements.StatementScreen
import app.finansia.ui.telegram.TelegramScreen
import java.io.Serializable

enum class Tab(val label: String, @DrawableRes val icon: Int) {
    HOME("Inicio", R.drawable.lucide_house),
    MOVEMENTS("Movimientos", R.drawable.lucide_list),
    REVIEW("Revisar", R.drawable.lucide_list_checks),
    CATEGORIES("Categorías", R.drawable.lucide_tags),
    MORE("Más", R.drawable.lucide_ellipsis),
}

/**
 * What opens over the tabs. Each one goes back to whatever opened it.
 * Serializable so the pages come back when Android restarts the app.
 */
private sealed interface Page : Serializable {
    data class Editor(val movementId: String?) : Page
    data class CategoryDetail(val id: String) : Page
    data object Assistant : Page
    data object Analysis : Page
    data object Accounts : Page
    data object Goals : Page
    data object Recurring : Page
    data object Statement : Page
    data object Telegram : Page
    data object Import : Page
}

@Composable
fun AppShell(model: BookViewModel = viewModel()) {
    val book by model.book.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var filter by remember { mutableStateOf(MovementFilter()) }
    val pages = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) {
        mutableStateListOf<Page>()
    }
    // Keeps scroll positions and typed text while another page is on top.
    val saved = rememberSaveableStateHolder()

    LifecycleResumeEffect(Unit) {
        model.onResume()
        onPauseOrDispose { }
    }

    fun open(page: Page) {
        pages += page
    }

    /** Names the page, so asking twice doesn't also close the one under it. */
    fun close(page: Page) {
        if (pages.lastOrNull() != page) return
        saved.removeState(pages.lastIndex)
        pages.removeAt(pages.lastIndex)
    }

    fun showMovements(next: MovementFilter) {
        while (pages.isNotEmpty()) close(pages.last())
        filter = next
        tab = Tab.MOVEMENTS
    }

    fun openCategory(name: String) {
        book?.categories?.firstOrNull { it.name == name }?.let { open(Page.CategoryDetail(it.id)) }
    }

    BackHandler(enabled = pages.isNotEmpty() || tab != Tab.HOME) {
        pages.lastOrNull()?.let(::close) ?: run { tab = Tab.HOME }
    }

    val page = pages.lastOrNull()
    val data = book
    Box(Modifier.fillMaxSize().background(Tokens.App)) {
        if (page != null && (data != null || page is Page.Import)) {
            val back = { close(page) }
            // Without the bottom bar, nothing else keeps clear of Android's own buttons.
            Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                saved.SaveableStateProvider(pages.lastIndex) {
                    if (page is Page.Import) {
                        ImportScreen(onBack = back)
                    } else if (data != null) {
                        BookPage(
                            page = page,
                            model = model,
                            book = data,
                            onOpen = ::open,
                            onCategory = ::openCategory,
                            onAccount = { showMovements(MovementFilter(account = it)) },
                            onBack = back,
                        )
                    }
                }
            }
            return@Box
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                saved.SaveableStateProvider(tab) {
                    if (tab == Tab.MORE) {
                        MoreScreen(
                            model,
                            hasBook = data != null,
                            onSignOut = {
                                tab = Tab.HOME
                                model.signOut()
                            },
                            onAssistant = { open(Page.Assistant) },
                            onAnalysis = { open(Page.Analysis) },
                            onAccounts = { open(Page.Accounts) },
                            onGoals = { open(Page.Goals) },
                            onRecurring = { open(Page.Recurring) },
                            onStatement = { open(Page.Statement) },
                            onTelegram = { open(Page.Telegram) },
                            onImport = { open(Page.Import) },
                        )
                    } else {
                        SignedIn(model, data, onImport = { open(Page.Import) }) { current ->
                            when (tab) {
                                Tab.HOME -> HomeScreen(
                                    model = model,
                                    book = current,
                                    onAssistant = { open(Page.Assistant) },
                                    onReview = { tab = Tab.REVIEW },
                                    onAccounts = { open(Page.Accounts) },
                                    onGoals = { open(Page.Goals) },
                                    onCategory = ::openCategory,
                                    onMovement = { open(Page.Editor(it.id)) },
                                    onAdd = { open(Page.Editor(null)) },
                                )
                                Tab.MOVEMENTS -> MovementsScreen(
                                    model = model,
                                    book = current,
                                    filter = filter,
                                    onFilter = { filter = it },
                                    onMovement = { open(Page.Editor(it.id)) },
                                    onAdd = { open(Page.Editor(null)) },
                                )
                                Tab.REVIEW -> ReviewScreen(model, current, onMovement = { open(Page.Editor(it.id)) })
                                Tab.CATEGORIES ->
                                    CategoriesScreen(model, current, onCategory = { open(Page.CategoryDetail(it)) })
                                Tab.MORE -> Unit
                            }
                        }
                    }
                }
            }
            BottomBar(tab, toReview = data?.toReview?.size ?: 0, onSelect = { tab = it })
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, toReview: Int, onSelect: (Tab) -> Unit) {
    Column(Modifier.background(Tokens.AppSecondary)) {
        Row(Modifier.navigationBarsPadding().fillMaxWidth().height(72.dp)) {
            Tab.entries.forEach { tab ->
                val chosen = tab == selected
                Column(
                    Modifier
                        .weight(1f)
                        .height(72.dp)
                        .selectable(chosen, role = Role.Tab) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (chosen) Tokens.SurfaceStrong else Color.Transparent)
                            .padding(horizontal = 17.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            painterResource(tab.icon),
                            null,
                            Modifier.size(22.dp),
                            tint = if (chosen) Tokens.Accent else Tokens.InkMuted,
                        )
                        if (tab == Tab.REVIEW && toReview > 0) {
                            Text(
                                if (toReview > 99) "99+" else "$toReview",
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 14.dp, y = (-6).dp)
                                    .clip(CircleShape)
                                    .background(Tokens.Accent)
                                    .padding(horizontal = 5.dp),
                                color = Tokens.OnAccent,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(
                        tab.label,
                        color = if (chosen) Tokens.Ink else Tokens.InkMuted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The pages that need the user's data. */
@Composable
private fun BookPage(
    page: Page,
    model: BookViewModel,
    book: Book,
    onOpen: (Page) -> Unit,
    onCategory: (String) -> Unit,
    onAccount: (String) -> Unit,
    onBack: () -> Unit,
) {
    when (page) {
        is Page.Editor -> {
            // Kept while it's open: a refresh must not pull it from under the form.
            val movement = remember(page) { book.all.firstOrNull { it.id == page.movementId } }
            if (movement != null || page.movementId == null) {
                MovementEditor(model, book, movement, onClose = onBack)
            } else {
                LaunchedEffect(page) { onBack() }
            }
        }
        is Page.CategoryDetail -> {
            val category = book.categories.firstOrNull { it.id == page.id }
            if (category != null) {
                CategoryScreen(model, book, category, { onOpen(Page.Editor(it.id)) }, onBack)
            } else {
                // Merged or deleted: there is nothing left to show.
                LaunchedEffect(page) { onBack() }
            }
        }
        is Page.Assistant -> ChatScreen(onBack)
        is Page.Analysis -> AnalysisScreen(model, book, onCategory, onBack)
        is Page.Accounts -> AccountsScreen(model, book, onAccount, onBack)
        is Page.Goals -> GoalsScreen(model, book, onBack)
        is Page.Recurring -> RecurringScreen(model, book, onBack)
        is Page.Telegram -> TelegramScreen(model, onBack)
        is Page.Statement -> StatementScreen(model, book, onBack)
        is Page.Import -> Unit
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
