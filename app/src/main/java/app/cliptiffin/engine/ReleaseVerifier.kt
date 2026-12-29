package app.cliptiffin.engine

import java.math.BigInteger
import java.security.MessageDigest
import java.util.Base64

/**
 * Checks that a yt-dlp release was signed by its makers. Pure Kotlin, no OpenPGP library.
 *
 * It understands exactly one thing: a detached, binary OpenPGP version 4 signature by one RSA key of 4096 bits, as in
 * `SHA2-256SUMS.sig`. Everything else is refused: another kind of packet, key or hash, a missing or an extra byte.
 * The key is part of the code. It has no expiry date, and none is looked at: a new key needs a new version of the app.
 */
object ReleaseVerifier {

    /** An RSA key with the public exponent 65537. [fingerprint] is the OpenPGP one, 20 bytes. */
    internal class SigningKey(val modulus: ByteArray, val fingerprint: ByteArray)

    private const val PACKET_SIGNATURE_2_BYTE_LENGTH = 0x89          // old format, tag 2, as GnuPG writes it
    private const val VERSION = 4
    private const val TYPE_BINARY_FILE = 0x00
    private const val ALGORITHM_RSA = 1
    private const val HASH_SHA256 = 8
    private const val HASH_SHA512 = 10
    private const val SUBPACKET_CREATED = 2
    private const val SUBPACKET_SIGNATURE_EXPIRES = 3
    private const val SUBPACKET_KEY_ID = 16
    private const val SUBPACKET_FINGERPRINT = 33
    private const val CRITICAL = 0x80
    private const val MAX_SIGNATURE = 2_048
    private const val MAX_SUMS = 65_536

    private val EXPONENT = BigInteger.valueOf(65_537)

    /** What PKCS#1 v1.5 puts in front of the digest. RFC 8017, section 9.2, note 1. */
    private val DIGEST_INFO = mapOf(
        HASH_SHA256 to "3031300d060960864801650304020105000420".hexToByteArray(),
        HASH_SHA512 to "3051300d060960864801650304020305000440".hexToByteArray(),
    )

    private val sumsLine = Regex("([0-9a-f]{64}) [ *](\\S+)")

    fun verify(sums: ByteArray, signature: ByteArray): Boolean = verify(sums, signature, YT_DLP_KEY)

    internal fun verify(sums: ByteArray, signature: ByteArray, key: SigningKey): Boolean = try {
        sums.isNotEmpty() && sums.size <= MAX_SUMS && signature.size <= MAX_SIGNATURE && check(sums, signature, key)
    } catch (_: Malformed) {
        false
    }

    private fun check(sums: ByteArray, signature: ByteArray, key: SigningKey): Boolean {
        val file = Reader(signature)
        file.expect(PACKET_SIGNATURE_2_BYTE_LENGTH)
        val packet = Reader(file.bytes(file.number(2)))
        file.end()

        packet.expect(VERSION)
        packet.expect(TYPE_BINARY_FILE)
        packet.expect(ALGORITHM_RSA)
        val hash = packet.number(1)
        val digestInfo = DIGEST_INFO[hash] ?: throw Malformed()
        val hashedLength = packet.number(2)
        val hashed = packet.bytes(hashedLength)
        val unhashed = packet.bytes(packet.number(2))
        val firstTwo = packet.bytes(2)
        val number = packet.bigNumber()
        packet.end()

        checkHashed(hashed, key)
        checkUnhashed(unhashed, key)

        val signedPart = byteArrayOf(VERSION.toByte(), TYPE_BINARY_FILE.toByte(), ALGORITHM_RSA.toByte(), hash.toByte()) +
            bigEndian(hashedLength, 2) + hashed
        val digest = MessageDigest.getInstance(if (hash == HASH_SHA512) "SHA-512" else "SHA-256").run {
            update(sums)
            update(signedPart)
            update(byteArrayOf(VERSION.toByte(), 0xFF.toByte()))
            update(bigEndian(signedPart.size, 4))
            digest()
        }
        if (!firstTwo.contentEquals(digest.copyOf(2))) return false

        val modulus = BigInteger(1, key.modulus)
        if (number.signum() == 0 || number >= modulus) return false
        // The whole block is built and compared. Nothing is parsed out of the signature, so nothing can hide in it.
        return toBlock(number.modPow(EXPONENT, modulus), key.modulus.size)
            .contentEquals(expectedBlock(digestInfo + digest, key.modulus.size))
    }

    /**
     * The signed notes: who signed (must be our key) and when, each once. A signature that expires is refused, because
     * no date is looked at here, and so is an unknown note marked critical.
     */
    private fun checkHashed(area: ByteArray, key: SigningKey) {
        var fingerprints = 0
        var dates = 0
        forEachSubpacket(area) { type, body ->
            when (type) {
                SUBPACKET_FINGERPRINT -> {
                    if (!body.contentEquals(byteArrayOf(VERSION.toByte()) + key.fingerprint)) throw Malformed()
                    fingerprints++
                }
                SUBPACKET_CREATED -> if (body.size == 4) dates++ else throw Malformed()
                SUBPACKET_SIGNATURE_EXPIRES -> throw Malformed()
                else -> if (type and CRITICAL != 0) throw Malformed()
            }
        }
        if (fingerprints != 1 || dates != 1) throw Malformed()
    }

    /** These notes aren't signed, so they prove nothing. GnuPG writes one, the number of the key. Nothing else may be there. */
    private fun checkUnhashed(area: ByteArray, key: SigningKey) {
        val keyId = key.fingerprint.copyOfRange(key.fingerprint.size - 8, key.fingerprint.size)
        var keyIds = 0
        forEachSubpacket(area) { type, body ->
            if (type != SUBPACKET_KEY_ID || !body.contentEquals(keyId) || ++keyIds > 1) throw Malformed()
        }
    }

    /** Subpackets of up to 191 bytes, which is all a signature of a file needs. */
    private inline fun forEachSubpacket(area: ByteArray, use: (type: Int, body: ByteArray) -> Unit) {
        val reader = Reader(area)
        while (reader.hasMore()) {
            val length = reader.number(1)
            if (length !in 1..191) throw Malformed()
            use(reader.number(1), reader.bytes(length - 1))
        }
    }

    /** `00 01 FF … FF 00` and the digest, as long as the key. At least 8 bytes FF is certain with a 4096-bit key. */
    private fun expectedBlock(content: ByteArray, size: Int): ByteArray {
        val block = ByteArray(size) { 0xFF.toByte() }
        block[0] = 0
        block[1] = 1
        block[size - content.size - 1] = 0
        content.copyInto(block, size - content.size)
        return block
    }

    private fun toBlock(number: BigInteger, size: Int): ByteArray {
        val bytes = number.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
        return ByteArray(size).also { bytes.copyInto(it, size - bytes.size) }
    }

    /** The SHA-256 of [fileName] in a sums file, or null when it isn't named exactly once or any line is odd. */
    fun sha256For(sums: ByteArray, fileName: String): String? {
        if (sums.size > MAX_SUMS) return null
        val lines = sums.toString(Charsets.US_ASCII).removeSuffix("\n").split('\n')
        val entries = lines.map { sumsLine.matchEntire(it)?.destructured ?: return null }
        return entries.filter { (_, name) -> name == fileName }.singleOrNull()?.let { (sum, _) -> sum }
    }

    /** Compares the numbers between the dots: `2026.12.12.1` is higher than `2026.12.12`. A part that is no number is 0. */
    fun compareVersions(a: String, b: String): Int {
        val left = a.split('.').map { it.toLongOrNull() ?: 0 }
        val right = b.split('.').map { it.toLongOrNull() ?: 0 }
        for (i in 0 until maxOf(left.size, right.size)) {
            val order = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (order != 0) return order
        }
        return 0
    }

    private class Malformed : Exception()

    /** Reads forward only. Every read past the end is [Malformed]. */
    private class Reader(private val from: ByteArray) {
        private var at = 0

        fun hasMore() = at < from.size

        fun bytes(count: Int): ByteArray {
            if (count > from.size - at) throw Malformed()
            at += count
            return from.copyOfRange(at - count, at)
        }

        fun number(size: Int): Int = bytes(size).fold(0) { sum, byte -> sum shl 8 or (byte.toInt() and 0xFF) }

        fun expect(value: Int) {
            if (number(1) != value) throw Malformed()
        }

        /** A 2-byte length in bits, then the number. The length must be the true one, so there is only one way to write it. */
        fun bigNumber(): BigInteger {
            val bits = number(2)
            return BigInteger(1, bytes((bits + 7) / 8)).also { if (it.bitLength() != bits) throw Malformed() }
        }

        fun end() {
            if (hasMore()) throw Malformed()
        }
    }

    private fun bigEndian(value: Int, size: Int) = ByteArray(size) { (value ushr 8 * (size - 1 - it)).toByte() }

    /**
     * yt-dlp's signing key, from `public.key` in its repository. Made on 2023-02-26, without an expiry date.
     * ReleaseVerifierTest rebuilds the fingerprint from these bytes.
     */
    internal val YT_DLP_KEY = SigningKey(
        modulus = Base64.getDecoder().decode(
            "9Kxfc4xjwLdLYZbeQtXm83HAFV+zW9b/nqkI5PlhGXUxE1QoN1gDOZ4AK5R3Zv32as1IDvqQGKwetBinoO331A3/" +
            "ktFxShGXXkS2HgGqqioUom1WpQ47zgTs7bt1utOxyxE0AKgO8Ez7iLdlqpqS+tDSHMq9uy8apoHTd5jb2doizvmz" +
            "9Jykfwvj4BPR+MrcsA2tdszMej5mQp1Tjjrul2RBZnVMcXUPXxQ6nfS3ASmNiwznEmKNbGmNGFomVh7c1aGbtZDs" +
            "450uRY6v8gRySyJgx+6TcR5u7Pz52rq6ZkBbQxa7pLftpYQ56SlJhq/yP9yB6h/1/vZz6EuLoqkOR6W5QfASvuFn" +
            "6WohIO+S577jj32SDymMl2v9AO0KIzMIDqw/PKM0/lQpCpJCfoo12e4BzY5nAWlHSiu3wyBDmCOty8nOkFpBkE4o" +
            "BX30lF1hwwjvWlzYT93o6hVoBjLQlLK25HCZFrlmO6uQEcv9OR20jNyuA1PXqrZ8ZoldVkPJ17iPSYCUEb4eT05J" +
            "8uS7cas3Jqr1jvU4xwW67NeATxDvX3F8Si/whQW81w0r7wIAK3aqpTKJ3EP8onE5Xy+qsyfBChYqlteEDE3QJ+kr" +
            "rmU6HVwk4iJ8KE+1o47hTyinb3x9Rj+G56nc058y8QkgyBLX8nz7CF/vRiOyZJP82Y0=",
        ),
        fingerprint = "ac0cbbe6848d6a873464af4e57cf65933b5a7581".hexToByteArray(),
    )
}
