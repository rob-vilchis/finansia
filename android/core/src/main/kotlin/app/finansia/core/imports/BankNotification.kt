package app.finansia.core.imports

import java.security.MessageDigest

/** One notification from a bank app, as it will be sent to Finansia. */
data class BankNotification(
    /** Visible name of the app that posted it, e.g. "BBVA México". */
    val app: String,
    val title: String,
    val text: String,
    /** When the phone showed it, in epoch milliseconds. */
    val postedAt: Long,
)

object NotificationText {
    /**
     * Picks the fullest text a notification carries. Banks often cut the short
     * text ("Compra por $120.50 en…") and put the whole sentence in the
     * expanded one. Stacked lines hold older messages too, so only the newest
     * is used, and only when there is nothing else.
     */
    fun pick(text: String?, bigText: String?, lines: List<String>): String? =
        listOf(bigText, text, lines.lastOrNull { it.isNotBlank() })
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
}

object MoneyText {
    /**
     * Mirrors MONEY_PATTERN in `lib/services/notificationImport.ts`, a little
     * looser. The server ignores anything without an amount, so checking here
     * too means sign-in codes and chats never leave the phone. If the server's
     * pattern grows, this one has to grow with it.
     */
    private val PATTERN = Regex(
        """\$[\s\u00A0]*\d|\d[\d,]*\.\d{2}\b|\bMXN\b|\bpesos?\b|\bmonto\b|\bimporte\b""",
        RegexOption.IGNORE_CASE,
    )

    fun mentions(title: String, text: String): Boolean = PATTERN.containsMatchIn("$title $text")
}

object NotificationIdentity {
    /** Apps re-post a notification to update it; the server uses the same window. */
    const val REPEAT_WINDOW_MS = 10 * 60 * 1000L

    /** The same content, whenever it was posted. */
    fun fingerprint(packageName: String, title: String, text: String): String =
        sha256("$packageName\u0000${squash(title)}\u0000${squash(text)}")

    /** This exact posting, so reading the shade again never sends it twice. */
    fun postingKey(systemKey: String, postedAt: Long, fingerprint: String): String =
        sha256("$systemKey\u0000$postedAt\u0000$fingerprint")

    private fun squash(value: String) = value.replace(Regex("\\s+"), " ").trim()

    private fun sha256(value: String) =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
