package app.cliptiffin

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.engine.DownloadRequest
import app.cliptiffin.engine.EngineFailure
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.engine.LibraryProgram
import app.cliptiffin.engine.YtDlpCommands
import app.cliptiffin.link.LinkParser
import app.cliptiffin.link.ParsedLink
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlin.time.measureTimedValue
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TC-LIVE-5: the real engine on the real sites. Runs only with the argument `live=true`, which only live-spike.yml gives.
 * It writes a report of codes, numbers and host names. Titles, addresses and the engine's own words never leave the phone:
 * scripts/live_report.py refuses every other line, and no message here holds any of them.
 */
@RunWith(AndroidJUnit4::class)
class LiveSpikeTest {

    private val arguments: Bundle = InstrumentationRegistry.getArguments()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container = (context.applicationContext as ClipTiffinApp).container
    private val work = File(context.cacheDir, "live")
    private val report = mutableListOf<String>()

    private fun <T> code(outcome: Outcome<T>, words: (T) -> String): String = when (outcome) {
        is Outcome.Ok -> "OK ${words(outcome.value)}".trim()
        is Outcome.Err -> outcome.error.code.name
    }

    @Test
    fun TC_LIVE_5_the_engine_on_the_real_sites() {
        assumeTrue(arguments.getString("live") == "true")
        val links = InstrumentationRegistry.getInstrumentation().context.assets.open("live-links.txt")
            .use { it.readBytes().decodeToString() }.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(" ") }
        try {
            runTest(timeout = 20.minutes) {
                val before = code(container.engine.version()) { it }       // the first call also updates the engine
                report += "engine $before"
                report += "update " + when (val result = container.engineUpdater.update(force = true)) {
                    is EngineUpdateResult.Updated -> "OK ${result.version}"
                    EngineUpdateResult.UpToDate -> "OK"
                    is EngineUpdateResult.Failed -> result.error.code.name
                }
                for ((name, address, tasks) in links) {
                    val link = (LinkParser.parse(address) as Outcome.Ok).value
                    if ("details" in tasks) details(name, link)
                    if ("captions" in tasks) captions(name, link)
                    if ("download" in tasks) download(name, link)
                }
            }
        } finally {
            work.deleteRecursively()
            val folder = File(checkNotNull(arguments.getString("additionalTestOutputDir")))
            folder.mkdirs()
            File(folder, "live-spike.txt").writeText(report.joinToString("\n", postfix = "\n"))
        }
        assertThat(report.size).isGreaterThan(links.size)
    }

    private suspend fun details(name: String, link: ParsedLink) {
        val (answer, time) = measureTimedValue { container.engine.details(link.canonicalUrl) }
        report += "details $name " + code(answer) { "sizes=${it.sizes.size} seconds=${time.inWholeSeconds}" }
        if (answer is Outcome.Err) signs(name, link)
    }

    private suspend fun captions(name: String, link: ParsedLink) {
        val answer = container.engine.captions(link.canonicalUrl, listOf("en"), File(work, name))
        report += "captions $name " + code(answer) { if (it == null) "found=0" else "found=1 bytes=${it.file.length()}" }
    }

    private suspend fun download(name: String, link: ParsedLink) {
        val request = DownloadRequest(1, link.canonicalUrl, link.platform, DownloadKind.VIDEO, VideoQuality.DATA_SAVER, File(work, name))
        val (answer, time) = measureTimedValue { container.engine.download(request) {} }
        report += "download $name " +
            code(answer) { "video=${it.video?.length() ?: 0} audio=${it.audio?.length() ?: 0} seconds=${time.inWholeSeconds}" }
        hosts(request.copy(workDir = File(work, "$name-hosts").apply { mkdirs() }))
    }

    /** Asks once more and counts fixed phrases in the engine's words, to tell a refused machine from a fault of the app. */
    private suspend fun signs(name: String, link: ParsedLink) {
        val output = try {
            runInterruptible(container.dispatchers.io) {
                LibraryProgram(context).run(YtDlpCommands.details() + "--verbose", link.canonicalUrl)
            }
            report += "signs $name SECOND_TRY_OK"
            return
        } catch (e: EngineFailure) {
            e.output.lowercase()
        }
        report += "signs $name SEEN " + SIGNS.joinToString(" ") { (sign, phrase) -> "$sign=${phrase.findAll(output).count()}" }
    }

    /** Which hosts the engine talks to: it prints its requests, and downloads only the first 10 KB. */
    private suspend fun hosts(request: DownloadRequest) {
        val options = YtDlpCommands.download(request) + listOf("--print-traffic", "--test")
        val output = try {
            runInterruptible(container.dispatchers.io) { LibraryProgram(context).run(options, request.url) }
        } catch (_: EngineFailure) {
            return
        }
        report += Regex("""\\r\\nHost: ([A-Za-z0-9.-]+)""").findAll(output).map { it.groupValues[1].lowercase() }
            // The first part of a media host says where the phone is.
            .map { host -> MEDIA.firstOrNull(host::endsWith)?.let { "*$it" } ?: host }
            .distinct().sorted().map { "host $it" }.filterNot(report::contains)
    }

    private companion object {
        val MEDIA = listOf(".googlevideo.com", ".fbcdn.net")
        val SIGNS = listOf(
            "bot" to "not a bot", "forbidden" to "http error 403", "limited" to "http error 429",
            "certificate" to "certificate.verify.failed", "timeout" to "timed out", "reset" to "connection reset",
            "name" to "name resolution|no address associated", "runtime" to "js runtimes: (?!none)",
            "noruntime" to "js runtimes: none|no supported javascript runtime",
            "challenge" to "challenge solving failed", "player" to "failed to extract any player response", "report" to "please report this issue",
        ).map { (sign, phrase) -> sign to Regex(phrase) }
    }
}
