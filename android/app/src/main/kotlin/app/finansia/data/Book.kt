package app.finansia.data

import android.content.Context
import android.util.AtomicFile
import app.finansia.core.api.Account
import app.finansia.core.api.ApiException
import app.finansia.core.api.Category
import app.finansia.core.api.ChatMessage
import app.finansia.core.api.FinansiaApi
import app.finansia.core.api.FinansiaApi.Feed
import app.finansia.core.api.Goal
import app.finansia.core.api.Movement
import app.finansia.core.api.StatementUpload
import app.finansia.core.api.Tip
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

/** Everything Finansia knows about the user's money, as of [updatedAt]. */
data class Book(
    val movements: List<Movement>,
    val toReview: List<Movement>,
    val accounts: List<Account>,
    val categories: List<Category>,
    val goals: List<Goal>,
    val tips: List<Tip>,
    val updatedAt: Instant,
) {
    /** For totals: a purchase counts even before it is reviewed. */
    val all: List<Movement> by lazy { movements + toReview }
}

/** For what isn't kept on the phone. */
sealed interface Answer<out T> {
    data class Ready<T>(val value: T) : Answer<T>
    data class Failed(val message: String) : Answer<Nothing>
}

data class SyncState(val syncing: Boolean = false, val error: String? = null)

/**
 * Keeps the last answers from the API on disk, so the app opens right away and
 * without a connection, and refreshes them behind the screens.
 */
class BookStore(
    context: Context,
    private val http: OkHttpClient,
    serverUrl: HttpUrl,
    private val session: () -> Session,
) {
    private val dir = File(context.filesDir, "book").apply { mkdirs() }
    private val refreshing = Mutex()
    private var api = apiFor(serverUrl)

    private val _book = MutableStateFlow<Book?>(null)
    val book: StateFlow<Book?> = _book

    private val _sync = MutableStateFlow(SyncState())
    val sync: StateFlow<SyncState> = _sync

    private fun apiFor(url: HttpUrl) = FinansiaApi(url, http) { runBlocking { session().token() } }

    suspend fun openFromDisk() = withContext(Dispatchers.IO) {
        if (_book.value != null) return@withContext
        try {
            val saved = Feed.entries.associateWith { file(it).readFully().decodeToString() }
            _book.value = parse(saved, Instant.ofEpochMilli(file(Feed.MOVEMENTS).baseFile.lastModified()))
        } catch (e: IOException) {
            // First run: nothing saved yet.
        } catch (e: ApiException) {
            // Saved by an older version in a shape this one can't read.
        }
    }

    suspend fun refresh() {
        if (!refreshing.tryLock()) return
        try {
            _sync.value = SyncState(syncing = true)
            load()
            _sync.value = SyncState()
        } catch (e: ApiException) {
            _sync.value = SyncState(error = e.message)
        } finally {
            refreshing.unlock()
        }
    }

    /** Null when it worked, or what went wrong. Reads everything back after a change. */
    suspend fun change(request: FinansiaApi.() -> Unit): String? {
        try {
            withContext(Dispatchers.IO) { api.request() }
        } catch (e: ApiException) {
            return when (e) {
                is ApiException.Offline -> "Sin conexión. No se guardó nada."
                else -> e.message
            }
        }
        // The change is in; if reading it back fails, the next refresh shows it.
        refreshing.withLock {
            try {
                load()
                _sync.value = SyncState()
            } catch (e: ApiException) {
                _sync.value = SyncState(error = e.message)
            }
        }
        return null
    }

    /** Asks for something that isn't in the [Book]. */
    suspend fun <T> get(request: FinansiaApi.() -> T): Answer<T> = try {
        Answer.Ready(withContext(Dispatchers.IO) { api.request() })
    } catch (e: ApiException) {
        // The app can be newer than the server.
        val missing = e is ApiException.Server && e.code == 404
        Answer.Failed(if (missing) "Esta parte todavía no está en el servidor de Finansia." else "${e.message}.")
    }

    /** Null when the assistant finished, or what went wrong. [onUpdate] gets the answer as it is written. */
    suspend fun ask(conversation: List<ChatMessage>, onUpdate: (ChatMessage) -> Unit): String? = try {
        withContext(Dispatchers.IO) { api.ask(conversation, onUpdate) }
        null
    } catch (e: ApiException) {
        "${e.message}."
    }

    /** Sends a statement; the server reads it after answering. Null when it got there. */
    suspend fun upload(statement: StatementUpload): String? = try {
        withContext(Dispatchers.IO) { api.upload(statement) }
        null
    } catch (e: ApiException) {
        if (e is ApiException.Offline) "Sin conexión. No se envió nada." else e.message
    }

    /** Null when the server can't be asked right now. */
    suspend fun statementsInProgress(): Int? = try {
        withContext(Dispatchers.IO) { api.statementsInProgress() }
    } catch (e: ApiException) {
        null
    }

    fun clear() {
        Feed.entries.forEach { file(it).delete() }
        _book.value = null
        _sync.value = SyncState()
    }

    private suspend fun load() = withContext(Dispatchers.IO) {
        val answers = coroutineScope {
            Feed.entries.map { feed -> async { feed to api.fetch(feed) } }.awaitAll().toMap()
        }
        val fresh = parse(answers, Instant.now())
        answers.forEach { (feed, raw) -> file(feed).write(raw) }
        _book.value = fresh
    }

    private fun parse(raw: Map<Feed, String>, updatedAt: Instant) = Book(
        movements = FinansiaApi.movements(raw.getValue(Feed.MOVEMENTS)),
        toReview = FinansiaApi.movements(raw.getValue(Feed.TO_REVIEW)),
        accounts = FinansiaApi.accounts(raw.getValue(Feed.ACCOUNTS)),
        categories = FinansiaApi.categories(raw.getValue(Feed.CATEGORIES)),
        goals = FinansiaApi.goals(raw.getValue(Feed.GOALS)),
        tips = FinansiaApi.tips(raw.getValue(Feed.TIPS)),
        updatedAt = updatedAt,
    )

    private fun file(feed: Feed) = AtomicFile(File(dir, "${feed.name.lowercase()}.json"))

    private fun AtomicFile.write(text: String) {
        val out = startWrite()
        try {
            out.write(text.toByteArray())
            finishWrite(out)
        } catch (e: IOException) {
            failWrite(out)
        }
    }

    /** Tests point this at a fake Finansia. */
    internal fun useServer(url: HttpUrl) {
        api = apiFor(url)
    }
}
