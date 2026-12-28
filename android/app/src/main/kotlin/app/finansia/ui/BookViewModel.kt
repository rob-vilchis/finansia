package app.finansia.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.finansia.FinansiaApp
import app.finansia.core.api.FinansiaApi
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementDraft
import app.finansia.core.api.StatementUpload
import app.finansia.data.Answer
import app.finansia.data.Book
import app.finansia.data.SessionState
import app.finansia.data.SyncState
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface StatementState {
    val isBusy get() = this is Sending || this is Reading

    data object Idle : StatementState
    data object Sending : StatementState
    data object Reading : StatementState

    /** The API doesn't say what a statement brought, so this counts what is new in the book. */
    data class Done(val added: Int) : StatementState
    data class Failed(val message: String) : StatementState
}

/** The signed-in part of the app: one copy of the user's book shared by every screen. */
class BookViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FinansiaApp
    private val session = app.session
    private val books = app.books

    val sessionState: StateFlow<SessionState> = session.state
    val book: StateFlow<Book?> = books.book
    val sync: StateFlow<SyncState> = books.sync

    private val _signInError = MutableStateFlow<String?>(null)
    val signInError: StateFlow<String?> = _signInError

    private val _signingIn = MutableStateFlow(false)
    val signingIn: StateFlow<Boolean> = _signingIn

    private val _statement = MutableStateFlow<StatementState>(StatementState.Idle)
    val statement: StateFlow<StatementState> = _statement

    init {
        viewModelScope.launch {
            books.openFromDisk()
            session.state.collect { if (it is SessionState.SignedIn) books.refresh() }
        }
    }

    /** Coming back to the app shows what the bank import added meanwhile. */
    fun onResume() {
        val last = book.value?.updatedAt ?: return
        if (Duration.between(last, Instant.now()) > STALE_AFTER) refresh()
    }

    fun refresh() {
        viewModelScope.launch { books.refresh() }
    }

    fun signIn() {
        if (_signingIn.value) return
        _signingIn.value = true
        _signInError.value = null
        viewModelScope.launch {
            _signInError.value = session.signIn()
            _signingIn.value = false
            if (session.state.value is SessionState.SignedIn) books.refresh()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            session.signOut()
            books.clear()
            _statement.value = StatementState.Idle
        }
    }

    /** For the screens whose data isn't kept on the phone. */
    suspend fun <T> get(request: FinansiaApi.() -> T): Answer<T> = books.get(request)

    /** Every change answers null when it worked, or what to tell the user. */
    suspend fun change(request: FinansiaApi.() -> Unit): String? = books.change(request)

    suspend fun save(id: String?, draft: MovementDraft): String? =
        change { if (id == null) create(draft) else update(id, draft) }

    suspend fun delete(id: String): String? = change { delete(id) }

    /** Accepts what the import guessed, unchanged. */
    suspend fun confirm(movement: Movement): String? = save(
        movement.id,
        MovementDraft(
            description = movement.description.orEmpty(),
            amount = movement.amount,
            date = movement.date,
            type = movement.type,
            categoryName = movement.categoryName,
            sourceAccountId = movement.sourceAccountId,
            targetAccountId = movement.targetAccountId,
        ),
    )

    fun upload(statement: StatementUpload) {
        if (_statement.value.isBusy) return
        val before = book.value?.all?.size ?: 0
        _statement.value = StatementState.Sending
        viewModelScope.launch {
            val problem = books.upload(statement)
            if (problem != null) _statement.value = StatementState.Failed(problem) else follow(before)
        }
    }

    /** Picks up a statement that was still being read when the app closed. */
    fun checkStatements() {
        if (_statement.value.isBusy) return
        viewModelScope.launch {
            val before = book.value?.all?.size ?: 0
            if ((books.statementsInProgress() ?: 0) > 0 && !_statement.value.isBusy) follow(before)
        }
    }

    private suspend fun follow(before: Int) {
        _statement.value = StatementState.Reading
        // The server gives up on a statement after ten minutes.
        repeat(130) {
            delay(5_000)
            if (books.statementsInProgress() == 0) {
                books.refresh()
                _statement.value = StatementState.Done(((book.value?.all?.size ?: before) - before).coerceAtLeast(0))
                return
            }
        }
        _statement.value = StatementState.Failed("No supe si terminó. Revisa Movimientos en un rato.")
    }

    private companion object {
        val STALE_AFTER: Duration = Duration.ofSeconds(30)
    }
}
