package app.cliptiffin.engine

import app.cliptiffin.fakes.TestSigner
import app.cliptiffin.fakes.TestSigner.Companion.note
import app.cliptiffin.fakes.TestSigner.Companion.number
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.security.MessageDigest
import java.util.Random
import org.junit.Test

/** TC-ENG-9. The real files are from yt-dlp's releases, unchanged; gpg calls all of them good. */
class ReleaseVerifierTest {

    private val releases = listOf("2023.03.04", "2024.08.06", "2025.11.12", "2026.12.12")

    private fun file(name: String) = checkNotNull(javaClass.getResource("/fixtures/engine-releases/$name")) { name }.readBytes()

    private fun flipped(bytes: ByteArray, bit: Int) =
        bytes.copyOf().also { it[bit / 8] = (it[bit / 8].toInt() xor (1 shl bit % 8)).toByte() }

    // ---- The real key and real releases ----

    @Test
    fun `TC-ENG-9 the key in the app has the fingerprint of TRD 8_3`() {
        val key = ReleaseVerifier.YT_DLP_KEY
        assertThat(key.modulus).hasLength(512)
        // RFC 4880, section 12.2: SHA-1 of 0x99, the length and the public key packet.
        val packet = byteArrayOf(4) + number(1_677_455_406, 4) + byteArrayOf(1) +
            TestSigner.withBitLength(key.modulus) + number(17, 2) + byteArrayOf(1, 0, 1)
        val fingerprint = MessageDigest.getInstance("SHA-1").digest(byteArrayOf(0x99.toByte()) + number(packet.size, 2) + packet)
        assertThat(fingerprint.toHexString()).isEqualTo("ac0cbbe6848d6a873464af4e57cf65933b5a7581")
        assertThat(key.fingerprint).isEqualTo(fingerprint)
    }

    @Test
    fun `TC-ENG-9 four real releases are good`() {
        for (release in releases) {
            assertWithMessage(release).that(ReleaseVerifier.verify(file("$release.sums"), file("$release.sig"))).isTrue()
        }
        assertThat(ReleaseVerifier.sha256For(file("2026.12.12.sums"), "yt-dlp"))
            .isEqualTo("64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf")
    }

    @Test
    fun `TC-ENG-9 a signature of another release is false`() {
        for (sums in releases) for (signature in releases - sums) {
            assertThat(ReleaseVerifier.verify(file("$sums.sums"), file("$signature.sig"))).isFalse()
        }
    }

    /** All 566 bytes, all 8 bits. The unsigned notes hold only our key's number, so nothing in the file is free to change. */
    @Test
    fun `TC-ENG-9 every single changed bit of a real signature is false`() {
        val sums = file("2026.12.12.sums")
        val signature = file("2026.12.12.sig")
        val accepted = (0 until signature.size * 8).filter { ReleaseVerifier.verify(sums, flipped(signature, it)) }
        assertThat(accepted).isEmpty()
    }

    @Test
    fun `TC-ENG-9 changed sums are false`() {
        val sums = file("2026.12.12.sums")
        val signature = file("2026.12.12.sig")
        for (bit in 0 until sums.size * 8 step 37) {
            assertWithMessage("bit $bit").that(ReleaseVerifier.verify(flipped(sums, bit), signature)).isFalse()
        }
        assertThat(ReleaseVerifier.verify(sums + '\n'.code.toByte(), signature)).isFalse()
        assertThat(ReleaseVerifier.verify(sums.copyOf(sums.size - 1), signature)).isFalse()
        assertThat(ReleaseVerifier.verify(ByteArray(0), signature)).isFalse()
        assertThat(ReleaseVerifier.verify(sums.decodeToString().replace("\n", "\r\n").encodeToByteArray(), signature)).isFalse()
    }

    @Test
    fun `TC-ENG-9 cut short, too long, doubled or something else is false`() {
        val sums = file("2026.12.12.sums")
        val signature = file("2026.12.12.sig")
        for (length in signature.indices) assertThat(ReleaseVerifier.verify(sums, signature.copyOf(length))).isFalse()
        assertThat(ReleaseVerifier.verify(sums, signature + 0)).isFalse()
        assertThat(ReleaseVerifier.verify(sums, signature + signature)).isFalse()
        assertThat(ReleaseVerifier.verify(sums, file("2025.11.12.sig") + signature)).isFalse()
        assertThat(ReleaseVerifier.verify(sums, byteArrayOf(0) + signature)).isFalse()
        val armoured = "-----BEGIN PGP SIGNATURE-----\n\n" + java.util.Base64.getMimeEncoder().encodeToString(signature)
        assertThat(ReleaseVerifier.verify(sums, armoured.encodeToByteArray())).isFalse()
        assertThat(ReleaseVerifier.verify(sums, "<html>Not Found</html>".encodeToByteArray())).isFalse()
        assertThat(ReleaseVerifier.verify(ByteArray(70_000), signature)).isFalse()
        assertThat(ReleaseVerifier.verify(sums, ByteArray(100_000))).isFalse()
    }

    /** Never an exception, whatever arrives. */
    @Test(timeout = 20_000)
    fun `TC-ENG-9 rubbish is false`() {
        val sums = file("2026.12.12.sums")
        val signature = file("2026.12.12.sig")
        val random = Random(5)
        repeat(20_000) {
            val bytes = ByteArray(random.nextInt(700)).also(random::nextBytes)
            assertThat(ReleaseVerifier.verify(sums, bytes)).isFalse()
        }
        repeat(20_000) {
            val bent = signature.copyOf()
            repeat(1 + random.nextInt(4)) { bent[random.nextInt(60)] = random.nextInt(256).toByte() }
            if (!bent.contentEquals(signature)) assertThat(ReleaseVerifier.verify(sums, bent)).isFalse()
        }
    }

    // ---- A key made here, so that every part can be bent and still be signed ----

    private val signer = TestSigner()
    private val content = "the sums".encodeToByteArray()
    private fun accepts(signature: ByteArray, key: ReleaseVerifier.SigningKey = signer.key) =
        ReleaseVerifier.verify(content, signature, key)

    @Test
    fun `TC-ENG-9 what GnuPG may write is good`() {
        assertThat(accepts(signer.sign(content))).isTrue()
        assertWithMessage("SHA-256").that(accepts(signer.sign(content, hash = 8))).isTrue()
        assertWithMessage("notes in another order").that(accepts(signer.sign(content, hashed = signer.dateNote + signer.fingerprintNote))).isTrue()
        assertWithMessage("no unsigned notes").that(accepts(signer.sign(content, unhashed = ByteArray(0)))).isTrue()
        val remark = note(20, ByteArray(30))
        assertWithMessage("an unknown note").that(accepts(signer.sign(content, hashed = signer.fingerprintNote + signer.dateNote + remark))).isTrue()
        // A number with leading zero bits is written shorter. One in 256 signatures has a whole zero byte.
        assertThat((1..600).map { "sums $it".encodeToByteArray() }.all { ReleaseVerifier.verify(it, signer.sign(it), signer.key) }).isTrue()
    }

    @Test
    fun `TC-ENG-9 another key is false`() {
        val other = TestSigner()
        assertThat(ReleaseVerifier.verify(content, signer.sign(content))).isFalse()
        assertThat(accepts(signer.sign(content), other.key)).isFalse()
        // Our key's name on somebody else's signature.
        val forged = other.sign(content, hashed = signer.fingerprintNote + signer.dateNote, unhashed = signer.keyIdNote)
        assertThat(accepts(forged)).isFalse()
        // Our key, but the signature names another one.
        assertThat(accepts(signer.sign(content, hashed = other.fingerprintNote + signer.dateNote))).isFalse()
        assertThat(accepts(signer.sign(content, unhashed = other.keyIdNote))).isFalse()
    }

    @Test
    fun `TC-ENG-9 correctly signed but of another kind is false`() {
        val cases = mapOf(
            "version 3" to signer.sign(content, version = 3),
            "version 6" to signer.sign(content, version = 6),
            "a text signature" to signer.sign(content, type = 1),
            "a certificate" to signer.sign(content, type = 0x13),
            "RSA for signing only" to signer.sign(content, algorithm = 3),
            "DSA" to signer.sign(content, algorithm = 17),
            "EdDSA" to signer.sign(content, algorithm = 22),
            "SHA-1" to signer.sign(content, hash = 2),
            "SHA-384" to signer.sign(content, hash = 9),
            "hash 0" to signer.sign(content, hash = 0),
            "another packet" to signer.sign(content, header = 0x8D),
            "new packet format" to signer.sign(content, header = 0xC2),
            "a length of 4 bytes" to signer.sign(content, header = 0x8A),
        )
        for ((name, signature) in cases) assertWithMessage(name).that(accepts(signature)).isFalse()
    }

    @Test
    fun `TC-ENG-9 odd notes are false`() {
        val good = signer.fingerprintNote + signer.dateNote
        val hashed = mapOf(
            "none" to ByteArray(0),
            "no fingerprint" to signer.dateNote,
            "no date" to signer.fingerprintNote,
            "two fingerprints" to good + signer.fingerprintNote,
            "two dates" to good + signer.dateNote,
            "a short date" to signer.fingerprintNote + note(2, ByteArray(3)),
            "it expires" to good + note(3, ByteArray(4)),
            "unknown and critical" to good + note(20 or 0x80, ByteArray(4)),
            "fingerprint of a version 5 key" to note(33, byteArrayOf(5) + signer.key.fingerprint) + signer.dateNote,
            "length 0" to good + 0,
            "longer than the area" to good + byteArrayOf(9, 20, 1),
            "a length of two bytes" to good + byteArrayOf(192.toByte(), 0, 20) + ByteArray(191),
        )
        for ((name, notes) in hashed) assertWithMessage(name).that(accepts(signer.sign(content, hashed = notes))).isFalse()
        for (notes in listOf(byteArrayOf(0), byteArrayOf(9, 16, 1), note(20, ByteArray(2)), signer.keyIdNote + signer.keyIdNote)) {
            assertThat(accepts(signer.sign(content, unhashed = notes))).isFalse()
        }
    }

    @Test
    fun `TC-ENG-9 odd numbers and endings are false`() {
        val cases = mapOf(
            "wrong check bytes" to signer.sign(content, checkBytes = { byteArrayOf(it[1], it[0]) }),
            "another tail" to signer.sign(content, tail = { byteArrayOf(4, 0xFF.toByte()) + number(it + 1, 4) }),
            "no tail" to signer.sign(content, tail = { ByteArray(0) }),
            "a leading zero byte" to signer.sign(content, asNumber = { number(it.size * 8 + 8, 2) + 0 + it }),
            "a length that says too much" to signer.sign(content, asNumber = { number(it.size * 8, 2) + it.also { b -> b[0] = 0x01 } }),
            "zero" to signer.sign(content, asNumber = { number(0, 2) }),
            "one" to signer.sign(content, asNumber = { number(1, 2) + 1 }),
            "the modulus" to signer.sign(content, asNumber = { TestSigner.withBitLength(signer.key.modulus) }),
            "all ones" to signer.sign(content, asNumber = { number(2048, 2) + ByteArray(256) { -1 } }),
            "a byte after the number" to signer.sign(content, afterNumber = byteArrayOf(0)),
            "a byte after the packet" to signer.sign(content, afterPacket = byteArrayOf(0)),
            "a second packet" to signer.sign(content, afterPacket = signer.sign(content)),
        )
        for ((name, signature) in cases) assertWithMessage(name).that(accepts(signature)).isFalse()
    }

    /** The padding is compared as a whole. With exponent 3, a lazy check of it is what forgers use. */
    @Test
    fun `TC-ENG-9 a block with other padding is false`() {
        val good = signer.sign(content)
        assertThat(accepts(good)).isTrue()
        // Raising to another power gives a valid number of the right size, but another block.
        assertThat(accepts(signer.sign(content, asNumber = { TestSigner.withBitLength(it.reversedArray()) }))).isFalse()
        assertThat(accepts(signer.signRaw(content, signer.block(content, fill = 0x00)))).isFalse()
        assertThat(accepts(signer.signRaw(content, signer.block(content, start = 2)))).isFalse()
        assertThat(accepts(signer.signRaw(content, signer.block(content, rubbishAtEnd = 40)))).isFalse()
        assertThat(accepts(signer.signRaw(content, signer.block(content)))).isTrue()
    }

    // ---- The sums file and versions ----

    @Test
    fun `TC-ENG-9 a line of the sums file`() {
        val a = "a".repeat(64)
        val b = "b".repeat(64)
        fun find(text: String) = ReleaseVerifier.sha256For(text.encodeToByteArray(), "yt-dlp")
        assertThat(find("$a  yt-dlp\n$b  yt-dlp.exe\n")).isEqualTo(a)
        assertThat(find("$a *yt-dlp")).isEqualTo(a)
        assertWithMessage("not there").that(find("$a  yt-dlp.exe\n")).isNull()
        assertWithMessage("twice").that(find("$a  yt-dlp\n$b  yt-dlp\n")).isNull()
        assertWithMessage("a path").that(find("$a  x/yt-dlp\n")).isNull()
        assertWithMessage("a short hash").that(find("${a.drop(1)}  yt-dlp\n")).isNull()
        assertWithMessage("capitals").that(find("${a.uppercase()}  yt-dlp\n")).isNull()
        assertWithMessage("an odd line").that(find("$a  yt-dlp\nhello\n")).isNull()
        assertWithMessage("empty").that(find("")).isNull()
    }

    @Test
    fun `TC-ENG-8 versions compare by their numbers`() {
        val rising = listOf("2025.11.12", "2026.1.2", "2026.02.01", "2026.9.30", "2026.10.1", "2026.12.12", "2026.12.12.1", "2026.12.12.10", "2027.1.1")
        for (i in rising.indices) for (j in rising.indices) {
            assertWithMessage("${rising[i]} ${rising[j]}").that(Integer.signum(ReleaseVerifier.compareVersions(rising[i], rising[j])))
                .isEqualTo(Integer.signum(i.compareTo(j)))
        }
        assertThat(ReleaseVerifier.compareVersions("2026.02.01", "2026.2.1")).isEqualTo(0)
        assertThat(ReleaseVerifier.compareVersions("", "2026.2.1")).isLessThan(0)
    }
}
