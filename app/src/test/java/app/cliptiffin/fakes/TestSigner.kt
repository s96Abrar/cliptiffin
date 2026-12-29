package app.cliptiffin.fakes

import app.cliptiffin.engine.ReleaseVerifier.SigningKey
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey

/** Makes OpenPGP signatures as GnuPG does for yt-dlp. Every part can be bent, to see that the verifier notices. */
internal class TestSigner(bits: Int = 2048) {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(bits) }.generateKeyPair()
    private val modulus = (pair.public as RSAPublicKey).modulus.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
    val key = SigningKey(modulus, ByteArray(20).also(SecureRandom()::nextBytes))

    val fingerprintNote = note(33, byteArrayOf(4) + key.fingerprint)
    val dateNote = note(2, byteArrayOf(0x6b, 0x1d, 0xe3.toByte(), 0xba.toByte()))
    val keyIdNote = note(16, key.fingerprint.copyOfRange(12, 20))

    @Suppress("LongParameterList")
    fun sign(
        content: ByteArray,
        version: Int = 4,
        type: Int = 0,
        algorithm: Int = 1,
        hash: Int = 10,
        hashed: ByteArray = fingerprintNote + dateNote,
        unhashed: ByteArray = keyIdNote,
        header: Int = 0x89,
        afterNumber: ByteArray = ByteArray(0),
        afterPacket: ByteArray = ByteArray(0),
        tail: (Int) -> ByteArray = { byteArrayOf(4, 0xFF.toByte()) + number(it, 4) },
        checkBytes: (ByteArray) -> ByteArray = { it.copyOf(2) },
        asNumber: (ByteArray) -> ByteArray = ::withBitLength,
    ): ByteArray {
        val signedPart = byteArrayOf(version.toByte(), type.toByte(), algorithm.toByte(), hash.toByte()) + number(hashed.size, 2) + hashed
        val covered = content + signedPart + tail(signedPart.size)
        val name = mapOf(8 to "SHA256", 9 to "SHA384", 10 to "SHA512", 2 to "SHA1")[hash] ?: "SHA512"
        val digest = MessageDigest.getInstance(name.replace("SHA", "SHA-")).digest(covered)
        val rsa = Signature.getInstance("${name}withRSA").run {
            initSign(pair.private as PrivateKey)
            update(covered)
            sign()
        }
        val body = signedPart + number(unhashed.size, 2) + unhashed + checkBytes(digest) + asNumber(rsa) + afterNumber
        return byteArrayOf(header.toByte()) + number(body.size, 2) + body + afterPacket
    }

    /** What a right signature holds after the RSA step, or something close to it. */
    fun block(content: ByteArray, fill: Int = 0xFF, start: Int = 1, rubbishAtEnd: Int = 0): ByteArray {
        val signedPart = byteArrayOf(4, 0, 1, 10) + number((fingerprintNote + dateNote).size, 2) + fingerprintNote + dateNote
        val digest = MessageDigest.getInstance("SHA-512")
            .digest(content + signedPart + byteArrayOf(4, 0xFF.toByte()) + number(signedPart.size, 4))
        val end = "3051300d060960864801650304020305000440".hexToByteArray() + digest + ByteArray(rubbishAtEnd)
        val padding = ByteArray(modulus.size - end.size - 3) { fill.toByte() }
        return byteArrayOf(0, start.toByte()) + padding + 0 + end
    }

    /** Signs exactly [block], as only the owner of the key can. */
    fun signRaw(content: ByteArray, block: ByteArray): ByteArray = sign(
        content,
        asNumber = {
            val d = (pair.private as RSAPrivateKey).privateExponent
            withBitLength(BigInteger(1, block).modPow(d, BigInteger(1, modulus)).toByteArray())
        },
    )

    companion object {
        fun note(type: Int, body: ByteArray) = byteArrayOf((body.size + 1).toByte(), type.toByte()) + body
        fun number(value: Int, size: Int) = ByteArray(size) { (value ushr 8 * (size - 1 - it)).toByte() }
        fun withBitLength(big: ByteArray): ByteArray {
            val number = BigInteger(1, big)
            val bytes = number.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
            return ByteArrayOutputStream().apply { write(number(number.bitLength(), 2)); write(bytes) }.toByteArray()
        }
    }
}
