package app.cliptiffin.engine

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.IOException

/**
 * The engine as a program that can be started. [LibraryProgram] is the only class that touches the library.
 * All functions block, so they run on the IO dispatcher. On failure they throw [EngineFailure], nothing else.
 */
interface EngineProgram {
    /** Holds the engine file `yt-dlp`. Everything about updates happens in here. */
    val folder: File

    /** Unpacks Python, and the engine that came with the app if there is none. Takes seconds the first time. */
    fun prepare()

    /** Puts the engine that came with the app in place, if there is none. */
    fun restoreBundled()

    /** Deletes what [prepare] unpacked, so that the next start of the app unpacks it again. */
    fun forgetUnpacked()

    /** Runs the engine to its end and returns what it printed. Interrupting the thread stops the program. */
    fun run(options: List<String>, url: String? = null, onLine: ((String) -> Unit)? = null): String
}

/**
 * The engine failed. [output] is its raw text, links included. It is a property and not the message, so that no crash
 * report or log can print it, and there is no cause for the same reason.
 */
class EngineFailure(val output: String, val started: Boolean = true) : Exception()

class LibraryProgram(private val context: Context) : EngineProgram {

    private val base = File(context.noBackupFilesDir, YoutubeDL.baseName)

    override val folder = File(base, YoutubeDL.ytdlpDirName)

    /** The certificates the engine trusts. */
    val certificates = File(base, "packages/python/usr/etc/tls/cert.pem")

    override fun prepare() = translated(started = false) { YoutubeDL.init(context) }

    override fun restoreBundled() = translated(started = false) { YoutubeDL.init_ytdlp(context, folder) }

    override fun forgetUnpacked() {
        File(base, "packages").deleteRecursively()
    }

    override fun run(options: List<String>, url: String?, onLine: ((String) -> Unit)?): String = translated(started = true) {
        val request = YoutubeDLRequest(listOfNotNull(url)).addCommands(options)
        // No process id: calls are stopped by interrupting them, and an id that is left over would block the next call.
        // The library reads the output on a thread of its own, where an exception would close the app.
        YoutubeDL.execute(request, null, false) { _, _, line -> if (onLine != null) runCatching { onLine(line) } }.out
    }
}

/** Whatever goes wrong in the library becomes an [EngineFailure], also when a part of it can't be loaded at all. */
internal fun <T> translated(started: Boolean, block: () -> T): T = try {
    block()
} catch (e: InterruptedException) {
    throw e
} catch (e: Exception) {
    throw EngineFailure(textsOf(e), started && !(e is YoutubeDLException && e.cause is IOException))
} catch (e: LinkageError) {
    // A part of the library that can't be loaded on this phone. The download says so; the app goes on.
    throw EngineFailure(textsOf(e), started = false)
}

private fun textsOf(e: Throwable) = generateSequence(e) { it.cause }.take(5).mapNotNull { it.message }.joinToString("\n")
