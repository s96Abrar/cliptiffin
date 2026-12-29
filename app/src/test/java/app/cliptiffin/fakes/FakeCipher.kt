package app.cliptiffin.fakes

import app.cliptiffin.transcript.KeyCipher
import java.security.GeneralSecurityException
import kotlin.experimental.xor

/** Not a real one: it only makes the text unreadable. [lost]: the Keystore key is gone. [refuses]: the phone can't seal. */
class FakeCipher : KeyCipher {
    var lost = false
    var refuses = false

    override fun encrypt(plain: ByteArray): ByteArray {
        if (refuses) throw GeneralSecurityException()
        lost = false
        return turned(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray? = if (lost) null else turned(sealed)

    override fun forget() {
        lost = true
    }

    private fun turned(bytes: ByteArray) = ByteArray(bytes.size) { bytes[it] xor 0x5A }
}
