package app.cliptiffin.transcript

/** Seals the owner's key for the service. KeystoreCipher on a phone, FakeCipher in tests. Both functions may block. */
interface KeyCipher {
    /** Throws GeneralSecurityException when the phone can't do it. */
    fun encrypt(plain: ByteArray): ByteArray

    /** Null when it can't be opened: the Keystore key is lost, or somebody changed the bytes. */
    fun decrypt(sealed: ByteArray): ByteArray?

    /** What was sealed before can't be opened by anybody any more. */
    fun forget()
}
