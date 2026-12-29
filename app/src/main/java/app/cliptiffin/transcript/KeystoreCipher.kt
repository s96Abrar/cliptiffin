package app.cliptiffin.transcript

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM with a key that never leaves Android's Keystore (DATA-8). Sealed bytes: 12 of the nonce, then the text with its tag. */
class KeystoreCipher(private val alias: String = "transcript-service") : KeyCipher {

    override fun encrypt(plain: ByteArray): ByteArray = try {
        seal(plain)
    } catch (_: GeneralSecurityException) {
        again(plain)
    } catch (_: ProviderException) {
        again(plain)
    }

    /** A key that Android has given up is there but can't be used. A new one can. */
    private fun again(plain: ByteArray): ByteArray = try {
        forget()
        seal(plain)
    } catch (e: ProviderException) {
        throw GeneralSecurityException(e)
    }

    override fun decrypt(sealed: ByteArray): ByteArray? = try {
        val key = existing()
        if (key == null || sealed.size <= NONCE_BYTES) {
            null
        } else {
            Cipher.getInstance(KIND).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, NONCE_BYTES)) }
                .doFinal(sealed, NONCE_BYTES, sealed.size - NONCE_BYTES)
        }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null
    }

    override fun forget() {
        try {
            keys().deleteEntry(alias)
        } catch (_: GeneralSecurityException) {
            // Then the next key takes its place.
        } catch (_: ProviderException) {
            // The same.
        }
    }

    private fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(KIND).apply { init(Cipher.ENCRYPT_MODE, existing() ?: made()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun keys(): KeyStore = try {
        KeyStore.getInstance(STORE).apply { load(null) }
    } catch (e: IOException) {
        throw GeneralSecurityException(e)
    }

    private fun existing(): SecretKey? = keys().getKey(alias, null) as? SecretKey

    private fun made(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
    }.generateKey()

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val KIND = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
    }
}
