package app.finansia.core.imports

import java.text.Normalizer

/** Guesses which installed apps are banks or wallets, only to list them first. */
object BankApps {
    private val NAMES = setOf(
        "afirme", "albo", "american express", "amex", "banamex", "banbajio", "bancoppel",
        "banco azteca", "banorte", "banregio", "bbva", "citibanamex", "cuenca", "didi finanzas",
        "hey banco", "hsbc", "inbursa", "invex", "klar", "mercado pago", "mifel", "nu", "nubank",
        "openbank", "paypal", "plata", "plata card", "rappicard", "revolut", "santander",
        "scotiabank", "spin by oxxo", "stori", "uala", "vexi", "wallet", "google wallet",
        "samsung wallet",
    )

    fun looksLikeBank(label: String): Boolean {
        val padded = " ${normalize(label)} "
        return NAMES.any { " $it " in padded }
    }

    private fun normalize(value: String) =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
}
