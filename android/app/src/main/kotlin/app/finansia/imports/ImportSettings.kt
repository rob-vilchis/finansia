package app.finansia.imports

import android.content.Context
import app.finansia.core.imports.ImportToken

/** What the user chose for the notification import. */
class ImportSettings(context: Context) {
    private val prefs = context.getSharedPreferences("imports", Context.MODE_PRIVATE)
    private val vault = TokenVault(prefs)

    val token: String? get() = vault.read()

    /** The visible start of the token, to compare with the website. */
    val tokenPrefix: String? get() = prefs.getString(PREF_TOKEN_PREFIX, null)

    /** Finansia answered that the token no longer works. */
    var tokenRejected: Boolean
        get() = prefs.getBoolean(PREF_TOKEN_REJECTED, false)
        set(value) = prefs.edit().putBoolean(PREF_TOKEN_REJECTED, value).apply()

    val watchedPackages: Set<String>
        get() = prefs.getStringSet(PREF_WATCHED, emptySet()).orEmpty().toSet()

    /**
     * Notifications older than this were on screen before the import was set
     * up, so MacroDroid or the user may have recorded them already.
     */
    val importSince: Long get() = prefs.getLong(PREF_SINCE, Long.MAX_VALUE)

    fun saveToken(token: String) {
        vault.save(token)
        prefs.edit()
            .putString(PREF_TOKEN_PREFIX, ImportToken.visiblePrefix(token))
            .putBoolean(PREF_TOKEN_REJECTED, false)
            .apply()
        markStart()
    }

    fun forgetToken() {
        vault.clear()
        prefs.edit().remove(PREF_TOKEN_PREFIX).remove(PREF_TOKEN_REJECTED).apply()
    }

    fun setWatched(packageName: String, watched: Boolean) {
        val next = if (watched) watchedPackages + packageName else watchedPackages - packageName
        prefs.edit().putStringSet(PREF_WATCHED, next).apply()
        if (watched) markStart()
    }

    private fun markStart() {
        if (!prefs.contains(PREF_SINCE) && tokenPrefix != null && watchedPackages.isNotEmpty()) {
            prefs.edit().putLong(PREF_SINCE, System.currentTimeMillis()).apply()
        }
    }

    private companion object {
        const val PREF_TOKEN_PREFIX = "token_prefix"
        const val PREF_TOKEN_REJECTED = "token_rejected"
        const val PREF_WATCHED = "watched_packages"
        const val PREF_SINCE = "import_since"
    }
}
