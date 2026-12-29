package app.cliptiffin.link

import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.google.common.truth.Truth.assertThat

class SharedTitleTest {
    private val rows = Json.parseToJsonElement(fixture("shared-text-cases.json")).jsonArray.map { it.jsonObject }

    private fun JsonObject.maybe(key: String) = getValue(key).jsonPrimitive.contentOrNull

    @Test
    fun `TC-LNK-3 every row of shared-text-cases`() {
        assertThat(rows).hasSize(10)
        for (row in rows) {
            val name = row.getValue("name").jsonPrimitive.content
            val actual = SharedTitle.from(row.maybe("subject"), row.getValue("text").jsonPrimitive.content)
            assertWithMessage(name).that(actual).isEqualTo(row.maybe("expected"))
        }
    }
}
