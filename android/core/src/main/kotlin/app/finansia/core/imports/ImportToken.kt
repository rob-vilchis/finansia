package app.finansia.core.imports

/**
 * The personal token from Finansia's notifications page. The website copies it
 * as a whole header value ("Bearer fin_…"), so that form is accepted too.
 */
object ImportToken {
    private val SHAPE = Regex("^fin_[A-Za-z0-9_-]{16,124}$")

    fun parse(pasted: String): String? =
        pasted.trim()
            .removePrefix("Authorization:")
            .trim()
            .replace(Regex("^bearer\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .takeIf { SHAPE.matches(it) }

    /** The part that is safe to show; the website shows the same one. */
    fun visiblePrefix(token: String): String = token.take(10)
}
