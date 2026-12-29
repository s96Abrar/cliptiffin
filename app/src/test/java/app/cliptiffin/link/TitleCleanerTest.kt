package app.cliptiffin.link

import app.cliptiffin.core.Platform
import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class TitleCleanerTest {
    private val rows = Json.parseToJsonElement(fixture("title-cases.json")).jsonArray.map { it.jsonObject }

    private fun JsonObject.maybe(key: String) = getValue(key).jsonPrimitive.contentOrNull

    @Test
    fun `TC-META-5 every row of title-cases`() {
        assertThat(rows).hasSize(10)
        for ((index, row) in rows.withIndex()) {
            val platform = Platform.valueOf(row.getValue("platform").jsonPrimitive.content)
            val actual = TitleCleaner.clean(platform, row.maybe("title"), row.maybe("author"), row.maybe("description"))
            assertWithMessage("row ${index + 1}").that(actual).isEqualTo(row.maybe("expected"))
        }
    }
}
