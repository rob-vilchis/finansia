package app.finansia.core.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportRulesTest {
    @Test fun `prefers the expanded text over the cut one`() {
        assertEquals(
            "Compra por $120.50 en OXXO CENTRO, terminación 1234",
            NotificationText.pick("Compra por $120.50 en…", "Compra por $120.50 en OXXO CENTRO, terminación 1234", emptyList()),
        )
        assertEquals("Hola", NotificationText.pick(" Hola ", null, listOf("viejo", "nuevo")))
        assertEquals("nuevo", NotificationText.pick(null, " ", listOf("viejo", "nuevo", "")))
        assertNull(NotificationText.pick(" ", null, emptyList()))
    }

    @Test fun `only text about money leaves the phone`() {
        for (text in listOf("Compra por $120.50 en OXXO", "Cargo de $ 1,200", "Retiro 500 pesos", "350.00 en Uber", "Recibiste 80 mxn", "Monto: 45")) {
            assertTrue(text, MoneyText.mentions("BBVA", text))
        }
        for (text in listOf("Tu código es 482913", "¿Comemos a las 2:30?", "Nuevo inicio de sesión", "Promoción: 3 meses sin intereses")) {
            assertFalse(text, MoneyText.mentions("BBVA", text))
        }
        assertTrue(MoneyText.mentions("Compra por $99.00", "en Cinépolis"))
    }

    @Test fun `reads a token however it was copied`() {
        val token = "fin_abcDEF_123-456xyzABCDEFGHIJKLMNO"
        assertEquals(token, ImportToken.parse(token))
        assertEquals(token, ImportToken.parse("  Bearer $token\n"))
        assertEquals(token, ImportToken.parse("Authorization: bearer $token"))
        assertNull(ImportToken.parse("fin_corto"))
        assertNull(ImportToken.parse("otro_abcdefghijklmnopqrstuvwxyz"))
        assertNull(ImportToken.parse("$token extra"))
        assertEquals("fin_abcDEF", ImportToken.visiblePrefix(token))
    }

    @Test fun `the same content matches across spacing but not across apps`() {
        val a = NotificationIdentity.fingerprint("com.bank", "Compra", "Pagaste  $10\nen Oxxo")
        assertEquals(a, NotificationIdentity.fingerprint("com.bank", " Compra ", "Pagaste $10 en Oxxo"))
        assertNotEquals(a, NotificationIdentity.fingerprint("com.other", "Compra", "Pagaste $10 en Oxxo"))
        assertNotEquals(
            NotificationIdentity.postingKey("k", 1, a),
            NotificationIdentity.postingKey("k", 2, a),
        )
    }

    @Test fun `lists banks first without catching lookalikes`() {
        for (name in listOf("BBVA México", "Nu", "Mercado Pago", "Ualá: tarjeta", "Santander Móvil", "hey, banco", "Klar", "Google Wallet")) {
            assertTrue(name, BankApps.looksLikeBank(name))
        }
        for (name in listOf("Número", "Menu", "YouTube", "Platanitos", "Notas")) {
            assertFalse(name, BankApps.looksLikeBank(name))
        }
    }
}
