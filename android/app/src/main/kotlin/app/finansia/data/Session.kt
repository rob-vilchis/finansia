package app.finansia.data

import android.content.Context
import app.finansia.BuildConfig
import com.clerk.api.Clerk
import com.clerk.api.auth.HostedAuthMode
import com.clerk.api.network.serialization.ClerkResult
import com.clerk.api.network.serialization.errorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class SignedIn(val email: String?) : SessionState
}

/** Who is using the app. An interface so tests can sign in without a real account. */
interface Session {
    val state: StateFlow<SessionState>

    /** Null when it worked, or what to tell the user. */
    suspend fun signIn(): String?
    suspend fun signOut()

    /**
     * A fresh session token for the API; Clerk renews it because it lasts a
     * minute. Null when the session is over.
     */
    @Throws(IOException::class)
    suspend fun token(): String?
}

/** The same Clerk account as the website, through Finansia's own sign-in page in the browser. */
class ClerkSession(context: Context, scope: CoroutineScope) : Session {
    init {
        Clerk.initialize(context, BuildConfig.CLERK_PUBLISHABLE_KEY)
    }

    override val state: StateFlow<SessionState> =
        combine(Clerk.isInitialized, Clerk.userFlow, Clerk.initializationError) { ready, user, error ->
            when {
                user != null -> SessionState.SignedIn(user.primaryEmailAddress?.emailAddress)
                ready || error != null -> SessionState.SignedOut
                else -> SessionState.Loading
            }
        }.stateIn(scope, SharingStarted.Eagerly, SessionState.Loading)

    override suspend fun signIn(): String? {
        // Without a connection at launch Clerk gives up; this tries again.
        if (!Clerk.isInitialized.value) Clerk.reinitialize()
        return when (val result = Clerk.auth.startHostedAuth(HostedAuthMode.SIGN_IN)) {
            is ClerkResult.Success -> null
            is ClerkResult.Failure -> result.errorMessage
        }
    }

    override suspend fun signOut() {
        Clerk.auth.signOut()
    }

    override suspend fun token(): String? =
        when (val result = Clerk.auth.getToken()) {
            is ClerkResult.Success -> result.value
            is ClerkResult.Failure -> {
                val answered = result.errorType != ClerkResult.Failure.ErrorType.UNKNOWN
                // Clerk answered, and it doesn't know this session any more.
                if (answered && (result.code ?: 0) < 500) {
                    null
                } else {
                    throw IOException("Clerk is out of reach", result.throwable)
                }
            }
        }
}
