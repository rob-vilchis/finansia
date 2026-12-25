package app.finansia.imports

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps the import token encrypted with a key that never leaves the phone's Keystore. */
class TokenVault(private val prefs: SharedPreferences) {

    fun save(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        prefs.edit()
            .putString(PREF_IV, encode(cipher.iv))
            .putString(PREF_TOKEN, encode(cipher.doFinal(token.toByteArray())))
            .apply()
    }

    /** Null when there is no token, or when the phone lost the key and it has to be pasted again. */
    fun read(): String? {
        val iv = prefs.getString(PREF_IV, null) ?: return null
        val sealed = prefs.getString(PREF_TOKEN, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, decode(iv)))
            String(cipher.doFinal(decode(sealed)))
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    fun clear() {
        prefs.edit().remove(PREF_IV).remove(PREF_TOKEN).apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "finansia_import_token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREF_IV = "token_iv"
        const val PREF_TOKEN = "token_sealed"
    }
}
