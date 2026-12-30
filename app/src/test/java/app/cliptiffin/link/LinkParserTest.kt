package app.cliptiffin.link

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class LinkParserTest {
    private val rows = Json.parseToJsonElement(fixture("url-cases.json")).jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun row(name: String) = rows.single { it.text("name") == name }

    @Test
    fun `TC-LNK-1 every row of url-cases`() {
        assertThat(rows).hasSize(40)
        for (row in rows) {
            val name = row.text("name")
            val result = LinkParser.parse(row.text("input"))
            if (row["error"] != null) {
                assertWithMessage(name).that((result as? Outcome.Err)?.error?.code?.name).isEqualTo(row.text("error"))
                continue
            }
            val link = (result as? Outcome.Ok)?.value ?: error("$name: no link found")
            assertWithMessage(name).that(link.platform.name).isEqualTo(row.text("platform"))
            assertWithMessage(name).that(link.mediaKey).isEqualTo(row.text("mediaKey"))
            assertWithMessage(name).that(link.canonicalUrl).isEqualTo(row.text("canonicalUrl"))
            assertWithMessage(name).that(link.needsResolve).isEqualTo(row.getValue("needsResolve").jsonPrimitive.content.toBoolean())
        }
    }

    @Test
    fun `TC-SEC-1 lookalike hosts`() {
        for (name in listOf("lookalike host", "userinfo trick", "suffix trick")) {
            val result = LinkParser.parse(row(name).text("input"))
            assertWithMessage(name).that((result as Outcome.Err).error.code).isEqualTo(ErrorCode.UNSUPPORTED_SITE)
        }
    }

    @Test
    fun `TC-SEC-1 lookalike Facebook hosts`() {
        for (address in listOf("https://facebook.com.evil.com/reel/123", "https://evilfacebook.com/reel/123")) {
            val result = LinkParser.parse(address)
            assertWithMessage(address).that((result as Outcome.Err).error.code).isEqualTo(ErrorCode.UNSUPPORTED_SITE)
        }
    }

    @Test
    fun `TC-LNK-1 any space ends a link`() {
        for (space in listOf("\u00A0", "\u2028", "\u3000")) {
            val link = (LinkParser.parse("https://youtu.be/dQw4w9WgXcQ${space}next") as Outcome.Ok).value
            assertThat(link.mediaKey).isEqualTo("yt:dQw4w9WgXcQ")
        }
    }

    @Test
    fun `TC-LNK-1 a link inside a link`() {
        val result = LinkParser.parse("https://www.facebook.com/l.php?u=https://youtu.be/dQw4w9WgXcQ")
        assertThat((result as Outcome.Err).error.code).isEqualTo(ErrorCode.NOT_A_VIDEO)
    }

    @Test
    fun `TC-LNK-1 original address is the link found after trimming`() {
        val link = (LinkParser.parse("Look (https://youtu.be/dQw4w9WgXcQ).") as Outcome.Ok).value
        assertThat(link.originalUrl).isEqualTo("https://youtu.be/dQw4w9WgXcQ")
        assertThat(link.platform).isEqualTo(Platform.YOUTUBE)
    }

    @Test
    fun `TC-LNK-1 marks and unseen characters after a link`() {
        for (mark in listOf("\u0964", "\u0965", "\u060C", "\u061B", "\u061F", "\u06D4", "\u200B", "\u200E", "\u2060", "\uFEFF", "\u0964\u200B.")) {
            for (link in listOf("https://youtu.be/dQw4w9WgXcQ", "https://www.facebook.com/share/r/1AbCdEf")) {
                val found = LinkParser.parse("$link$mark next") as? Outcome.Ok ?: error("not found before ${mark.map { it.code.toString(16) }}")
                assertThat(found.value.originalUrl).isEqualTo(link)
            }
        }
    }

    @Test
    fun `TC-SEC-1 no name, password or port is kept`() {
        for (start in listOf("https://name:secret@www.facebook.com:8443", "https://name@www.facebook.com", "https://www.facebook.com:443")) {
            val link = (LinkParser.parse("$start/share/r/1AbCdEf/?a=%20b") as Outcome.Ok).value
            assertThat(link.originalUrl).isEqualTo("https://www.facebook.com/share/r/1AbCdEf/?a=%20b")
        }
    }

    @Test(timeout = 2000)
    fun `TC-LNK-2 a megabyte of anything`() {
        val random = java.util.Random(4)
        val alphabet = "https://youtu.be/ facebook.com.w?=&\n\"'()ক"
        val text = buildString { repeat(1_000_000) { append(alphabet[random.nextInt(alphabet.length)]) } }
        for (input in listOf(text, "https://".repeat(100_000), "www.".repeat(100_000))) {
            assertThat(LinkParser.parse(input)).isNotNull()
        }
    }
}
