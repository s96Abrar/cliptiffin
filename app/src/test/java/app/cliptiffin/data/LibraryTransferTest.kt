package app.cliptiffin.data

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.fixture
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryTransferTest {
    private val expected = Json.parseToJsonElement(fixture("library-import.expected.json")).jsonObject

    private suspend fun Rig.import(text: String): ImportSummary = (transfer.import(text.byteInputStream()) as Outcome.Ok).value
    private suspend fun Rig.export(): String = ByteArrayOutputStream().also { transfer.export(it) }.toString("UTF-8")
    private suspend fun Rig.all(): List<ClipEntity> = db.transfer().page(0, 1_000)
    private fun summary(name: String) = (expected.getValue(name) as JsonObject).let {
        ImportSummary(it.getValue("added").jsonPrimitive.int, it.getValue("updated").jsonPrimitive.int, it.getValue("skipped").jsonPrimitive.int)
    }

    private fun library(vararg clips: String) = """{"format":"cliptiffin-library","version":1,"clips":[${clips.joinToString()}]}"""

    @Test
    fun `TC-LEX-2 the example file, twice`() = rigTest { rig ->
        assertThat(rig.import(fixture("library-import.json"))).isEqualTo(summary("intoEmptyLibrary"))
        val found = rig.all()
        expected.getValue("clips").jsonArray.map { it.jsonObject }.forEachIndexed { index, want ->
            val clip = found[index]
            assertThat(clip.mediaKey).isEqualTo(want.getValue("mediaKey").jsonPrimitive.content)
            assertThat(clip.canonicalUrl).isEqualTo(want.getValue("canonicalUrl").jsonPrimitive.content)
            assertThat(clip.title).isEqualTo(want.getValue("title").jsonPrimitive.contentOrNull)
            assertThat(clip.titleEdited).isEqualTo(want.getValue("titleEdited").jsonPrimitive.boolean)
            assertThat(clip.watchState.name).isEqualTo(want.getValue("watchState").jsonPrimitive.content)
            assertThat(clip.watchedAt).isEqualTo(want.getValue("watchedAt").jsonPrimitive.longOrNull)
            assertThat(clip.needsResolve).isEqualTo(want.getValue("needsResolve").jsonPrimitive.boolean)
            val lines = rig.db.transfer().transcript(clip.id)?.let { rig.db.transfer().segments(it.id) }.orEmpty()
            assertThat(lines).hasSize(want.getValue("segments").jsonPrimitive.int)
        }
        assertThat(found).hasSize(4)
        assertThat(rig.details.calls.get()).isEqualTo(1)
        assertThat(rig.import(fixture("library-import.json"))).isEqualTo(summary("secondTime"))
        assertThat(rig.all()).isEqualTo(found)
        assertThat(rig.details.calls.get()).isEqualTo(1)
    }

    @Test
    fun `TC-LEX-2 bad files write nothing`() = rigTest { rig ->
        val whole = fixture("library-import.json")
        val bad = expected.getValue("badFiles").jsonArray.map { it.jsonObject.getValue("content").jsonPrimitive.content } +
            listOf("", whole.dropLast(3), "$whole x", """{"format":"cliptiffin-library","version":1}""", library().replace("[]", "{}"), """{"clips":[],"format":5,"version":1}""")
        bad.forEach {
            assertWithMessage(it.take(60)).that((rig.transfer.import(it.byteInputStream()) as Outcome.Err).error.code).isEqualTo(ErrorCode.BAD_LIBRARY_FILE)
        }
        assertThat(rig.all()).isEmpty()
        assertThat(rig.context.cacheDir.listFiles().orEmpty().filter { it.name.startsWith("import") }).isEmpty()
    }

    @Test
    fun `TC-LEX-2 too large, too many, too long`() = rigTest { rig ->
        val long = library("""{"link":"https://youtu.be/AAAAAAAAAAA","title":"${"x".repeat(1_000_001)}"}""")
        assertThat(rig.transfer.import(long.byteInputStream())).isInstanceOf(Outcome.Err::class.java)
        assertThat(rig.transfer.import(Endless())).isInstanceOf(Outcome.Err::class.java)
        val many = library(*Array(20_001) { "{}" })
        assertThat(rig.transfer.import(many.byteInputStream())).isInstanceOf(Outcome.Err::class.java)
        assertThat(rig.all()).isEmpty()
    }

    /** Spaces without an end, for the limit of 100 MB. */
    private class Endless : InputStream() {
        override fun read() = ' '.code
        override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { b.fill(' '.code.toByte(), off, off + len) }
    }

    // Android's JsonReader keeps every open bracket and every bare word in memory: a hostile file could use it all up.
    @Test
    fun `TC-LEX-2 nested too deep, a number without end, two lists`() = rigTest { rig ->
        val one = """{"link":"https://youtu.be/dQw4w9WgXcQ"}"""
        val bad = listOf(
            library(one).dropLast(1) + ""","x":${"[".repeat(100)}${"]".repeat(100)}}""",
            library(one).dropLast(1) + ""","x":${"1".repeat(2_000)}}""",
            library(one).dropLast(1) + ""","clips":[$one]}""",
        )
        bad.forEach { assertThat(rig.transfer.import(it.byteInputStream())).isInstanceOf(Outcome.Err::class.java) }
        assertThat(rig.all()).isEmpty()
        assertThat(rig.import(library("""{"link":"https://youtu.be/dQw4w9WgXcQ","title":"${"[{".repeat(200)}"}""")).added).isEqualTo(1)
    }

    @Test
    fun `values of the wrong kind are left out, not believed`() = rigTest { rig ->
        val now = rig.clock.now()
        val done = rig.import(
            library(
                """{"link":"https://youtu.be/AAAAAAAAAAA","title":7,"author":["x"],"durationMs":"long","savedAt":${now + 5_000},"watchState":"WATCHED","watchedAt":1e30,"positionMs":1.5,""" +
                    """"sharedLink":"https://www.facebook.com/reel/1195289147628387","transcript":{"segments":[[5,1,"a"],["x",1,"b"],7,[1,2],[9,10," "]],"source":"?"}}""",
                """"https://youtu.be/BBBBBBBBBBB"""", """{"link":null}""", """{"title":"no link"}""",
            ),
        )
        assertThat(done).isEqualTo(ImportSummary(1, 0, 3))
        val clip = rig.all().single()
        assertThat(clip.title).isNull()
        assertThat(clip.author).isNull()
        assertThat(clip.durationMs).isNull()
        assertThat(clip.savedAt).isEqualTo(now)
        assertThat(clip.watchedAt).isEqualTo(now)
        assertThat(clip.positionMs).isEqualTo(1)
        // The address that is opened later has to be one of the same site.
        assertThat(clip.originalUrl).isEqualTo("https://youtu.be/AAAAAAAAAAA")
        val line = rig.db.transfer().segments(rig.db.transfer().transcript(clip.id)!!.id).single()
        assertThat(Triple(line.startMs, line.endMs, line.text)).isEqualTo(Triple(5L, 5L, "a"))
    }

    @Test
    fun `TC-LEX-1 out of one library, into an empty one`() = rigTest { rig ->
        rig.import(fixture("library-import.json"))
        val id = rig.all().first().id
        rig.file(id, MediaKind.VIDEO)
        val before = rig.all()
        val text = rig.export()
        assertThat(text).doesNotContain("content:")
        assertThat(Json.parseToJsonElement(text).jsonObject.keys).containsExactly("format", "version", "exportedAt", "clips")
        listOf("clip", "clip_fts").forEach { rig.db.openHelper.writableDatabase.execSQL("DELETE FROM $it") }
        assertThat(rig.import(text)).isEqualTo(ImportSummary(4, 0, 0))
        fun ClipEntity.comparable() = copy(id = 0)
        assertThat(rig.all().map { it.comparable() }).isEqualTo(before.map { it.comparable() })
        assertThat(rig.export().substringAfter("clips")).isEqualTo(text.substringAfter("clips"))
    }

    @Test
    fun `TC-LEX-1 more clips than one page, and deleted ones stay out`() = rigTest { rig ->
        val many = library(*Array(250) { """{"link":"https://youtu.be/${"%011d".format(it)}"}""" })
        assertThat(rig.import(many).added).isEqualTo(250)
        rig.clips.delete(listOf(rig.all().first().id))
        assertThat(rig.transfer.export(ByteArrayOutputStream())).isEqualTo(249)
    }

    @Test
    fun `TC-LEX-3 what an existing clip takes from the file`() = rigTest { rig ->
        val saved = rig.clock.now() - 60_000
        val id = rig.clip(1, state = WatchState.WATCHING, title = "Its own title")
        val file = library(
            """{"link":"https://youtu.be/aaaaaaaaaa1","title":"My name","titleEdited":true,"author":"Dev Notes","savedAt":${saved - 5},"watchState":"WATCHED","watchedAt":${saved + 9},""" +
                """"transcript":{"language":"en","source":"CAPTIONS","segments":[[0,1,"Wash the rice"]]}}""",
        )
        assertThat(rig.import(file)).isEqualTo(ImportSummary(0, 1, 0))
        val clip = rig.db.clips().byId(id)!!
        assertThat(clip.title to clip.titleEdited).isEqualTo("My name" to true)
        assertThat(clip.author).isEqualTo("Dev Notes")
        assertThat(clip.savedAt).isEqualTo(saved)
        assertThat(clip.watchState to clip.watchedAt).isEqualTo(WatchState.WATCHED to saved + 9)
        assertThat(rig.import(file)).isEqualTo(ImportSummary(0, 0, 0))

        val back = library("""{"link":"https://youtu.be/aaaaaaaaaa1","title":"Another name","titleEdited":true,"watchState":"NOT_WATCHED","transcript":{"segments":[[0,1,"x"]]}}""")
        assertThat(rig.import(back)).isEqualTo(ImportSummary(0, 0, 0))
        assertThat(rig.db.clips().byId(id)).isEqualTo(clip)
    }

    @Test
    fun `TC-LEX-3 a clip that was just deleted comes back`() = rigTest { rig ->
        val id = rig.clip(1, Platform.FACEBOOK)
        rig.clips.delete(listOf(id))
        assertThat(rig.import(library("""{"link":"https://www.facebook.com/reel/100001"}"""))).isEqualTo(ImportSummary(1, 0, 0))
        assertThat(rig.db.clips().byId(id)!!.deletedAt).isNull()
    }

    @Test(expected = IOException::class)
    fun `an app that stops giving the file isn't a bad file`() = rigTest { rig ->
        rig.transfer.import(object : InputStream() {
            override fun read(): Int = throw IOException()
        })
    }
}
