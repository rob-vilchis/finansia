package app.finansia.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.finansia.FinansiaApp
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementDraft
import app.finansia.data.Book
import app.finansia.data.SessionState
import app.finansia.data.SyncState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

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
        }
    }

    suspend fun save(id: String?, draft: MovementDraft): String? = books.save(id, draft)

    suspend fun delete(id: String): String? = books.delete(id)

    /** Accepts what the import guessed, unchanged. */
    suspend fun confirm(movement: Movement): String? = books.save(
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

    private companion object {
        val STALE_AFTER: Duration = Duration.ofSeconds(30)
    }
}
