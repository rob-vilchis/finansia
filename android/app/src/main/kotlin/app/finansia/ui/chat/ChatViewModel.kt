package app.finansia.ui.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.finansia.FinansiaApp
import app.finansia.core.api.ChatMessage
import app.finansia.data.SessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val answering: Boolean = false,
    val error: String? = null,
)

/** The conversation lives as long as the app is open, like on the website. */
class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FinansiaApp
    private var asking: Job? = null

    /** Counts conversations, so an answer to one that was cleared doesn't show up in the next. */
    @Volatile private var conversationId = 0

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state

    init {
        // The next person to sign in must not see it.
        viewModelScope.launch { app.session.state.collect { if (it is SessionState.SignedOut) clear() } }
    }

    fun ask(text: String) {
        if (text.isBlank() || _state.value.answering) return
        val conversation = _state.value.messages + ChatMessage.question(text.trim())
        val id = conversationId
        _state.value = ChatState(conversation, answering = true)
        asking = viewModelScope.launch {
            val error = app.books.ask(conversation) { answer ->
                if (id == conversationId) _state.update { it.copy(messages = conversation + answer) }
            }
            _state.update { it.copy(answering = false, error = error) }
            // It can add, change or delete anything the other screens show.
            if (_state.value.messages.last().usedTools) app.books.refresh()
        }
    }

    fun clear() {
        conversationId++
        asking?.cancel()
        _state.value = ChatState()
    }
}
