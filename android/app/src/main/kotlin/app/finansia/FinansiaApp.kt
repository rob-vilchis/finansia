package app.finansia

import android.app.Application
import app.finansia.data.BookStore
import app.finansia.data.ClerkSession
import app.finansia.data.Session
import app.finansia.imports.ImportEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FinansiaApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    /** Shared by the listener, the background jobs and the screens. */
    val imports by lazy { ImportEngine(this, http) }

    /** Tests replace this before opening a screen. */
    var session: Session by LazySession { ClerkSession(this, scope) }

    val books by lazy { BookStore(this, http, BuildConfig.SERVER_URL.toHttpUrl()) { session } }

    override fun onCreate() {
        super.onCreate()
        imports.start()
    }
}

/** Signing in only starts when a screen needs it, so background imports never wait for it. */
private class LazySession(private val create: () -> Session) {
    private var value: Session? = null

    @Synchronized
    operator fun getValue(owner: Any?, property: kotlin.reflect.KProperty<*>): Session =
        value ?: create().also { value = it }

    @Synchronized
    operator fun setValue(owner: Any?, property: kotlin.reflect.KProperty<*>, session: Session) {
        value = session
    }
}
