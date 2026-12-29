package app.cliptiffin.engine

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** TC-SEC-7, the part that needs no engine. */
class AssetCaBundleTest {

    @get:Rule val folder = TemporaryFolder()

    private val asset = File("src/main/assets/cacert.pem")
    private fun target() = File(folder.root, "cert.pem")
    private fun bundle(target: File) = AssetCaBundle(target) { asset.inputStream() }

    @Test
    fun `TC-SEC-7 replaces the library's list, and again when it comes back`() {
        val target = target().apply { writeText("the library's list") }
        val bundle = bundle(target)
        assertThat(bundle.install()).isTrue()
        assertThat(target.readBytes()).isEqualTo(asset.readBytes())
        target.writeText("unpacked a second time")
        assertThat(bundle.install()).isTrue()
        assertThat(target.readBytes()).isEqualTo(asset.readBytes())
        assertThat(folder.root.list()).asList().containsExactly("cert.pem")
    }

    @Test
    fun `TC-SEC-7 a right file is not written again`() {
        val target = target()
        val bundle = bundle(target)
        assertThat(bundle.install()).isTrue()
        target.setLastModified(1_000_000)
        assertThat(bundle.install()).isTrue()
        assertThat(target.lastModified()).isEqualTo(1_000_000)
    }

    @Test
    fun `TC-SEC-7 false when it can't be written or read`() {
        assertThat(bundle(File(folder.root, "no/such/folder/cert.pem")).install()).isFalse()
        val unwritable = target().apply { mkdirs(); File(this, "child").writeText("a folder in its place") }
        assertThat(bundle(unwritable).install()).isFalse()
        assertThat(AssetCaBundle(File(folder.root, "x.pem")) { throw IOException() }.install()).isFalse()
    }

    @Test
    fun `TC-SEC-7 false when what was written isn't the app's list`() {
        var reads = 0
        val bundle = AssetCaBundle(target()) { if (reads++ == 0) asset.inputStream() else "cut short".byteInputStream() }
        assertThat(bundle.install()).isFalse()
    }

    @Test
    fun `TC-SEC-7 the shipped list can be read and does not trust the stolen authority`() {
        val certificates = asset.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificates(it) }
        assertThat(certificates.size).isAtLeast(100)
        val prints = certificates.map { MessageDigest.getInstance("SHA-256").digest(it.encoded).toHexString() }
        assertThat(prints).doesNotContain("86a1ecba089c4a8d3bbe2734c612ba341d813e043cf9e8a862cd5c57a36bbe6b")
        assertThat(certificates.none { "emSign ECC Root CA - G3" in (it as X509Certificate).subjectX500Principal.name }).isTrue()
    }
}
