package app.cliptiffin.fakes

import app.cliptiffin.engine.EngineFailure
import app.cliptiffin.engine.EngineProgram
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * An engine whose file holds one line, `engine <version>`. Anything else in the file doesn't start, like a file that was
 * only half written. [answer] plays a download or details call; its last parameter takes output lines.
 */
class FakeEngineProgram(
    override val folder: File,
    private val bundled: String? = "2025.11.12",
    private val beforeStep: () -> Unit = {},
) : EngineProgram {

    class Call(val options: List<String>, val url: String?, val engine: String)

    val calls = CopyOnWriteArrayList<Call>()
    @Volatile var prepared = 0
    @Volatile var forgotten = 0
    @Volatile var prepareFails: EngineFailure? = null
    @Volatile var answer: (Call, (String) -> Unit) -> String = { _, _ -> "{}" }

    /** Engine calls without the `--version` ones. */
    val realCalls get() = calls.filter { it.url != null }

    private val engine = File(folder, "yt-dlp")

    override fun prepare() {
        beforeStep()
        prepared++
        prepareFails?.let { throw it }
        restoreBundled()
    }

    override fun restoreBundled() {
        if (engine.exists()) return
        folder.mkdirs()
        beforeStep()
        engine.writeText("engine")                                       // killed here, half a file stays
        beforeStep()
        engine.writeText(bundled?.let { "engine $it" } ?: "damaged")
    }

    override fun forgetUnpacked() {
        forgotten++
    }

    override fun run(options: List<String>, url: String?, onLine: ((String) -> Unit)?): String {
        beforeStep()
        val version = engine.takeIf { it.exists() }?.readText()?.let(Regex("engine (.+)")::matchEntire)?.groupValues?.get(1)
        val call = Call(options, url, version.orEmpty())
        calls += call
        if (version == null) throw EngineFailure("zipimport.ZipImportError: not a Zip file")
        return if (options == listOf("--version")) "$version\n" else answer(call, onLine ?: {})
    }
}
