package app.cliptiffin.engine

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest

interface CaBundle { fun install(): Boolean }                           // false: the engine must not run

/**
 * Puts the app's own list of certificate authorities where the engine looks for one. The library brings a list from
 * September 2025 that trusts a stolen authority, and unpacks it again now and then. So this runs before every engine call;
 * when the file is right, that is one read of 200 KB.
 */
class AssetCaBundle(private val target: File, private val open: () -> InputStream) : CaBundle {

    private val wanted: ByteArray by lazy { open().use(::sha256) }

    @Synchronized
    override fun install(): Boolean = try {
        if (!isInstalled()) write()
        isInstalled()
    } catch (_: Exception) {
        false
    }

    private fun isInstalled() = target.isFile && target.inputStream().use(::sha256).contentEquals(wanted)

    private fun write() {
        val fresh = File(target.path + ".new")
        FileOutputStream(fresh).use { out ->
            open().use { it.copyTo(out) }
            out.fd.sync()
        }
        Files.move(fresh.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun sha256(input: InputStream): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16_384)
        DigestInputStream(input, digest).use { while (it.read(buffer) >= 0) Unit }
        return digest.digest()
    }
}
