package app.cliptiffin.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.WatchState
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    // Changing an entity changes this number. Then stop and ask: CLAUDE.md rule 3.
    private val hash = "064eb3d3431ab3c2c621a0a237a5ec0c"

    @Test fun `TC-MIG-1 version 1 is frozen and opens with its data`() = runTest {
        val schema = Json.parseToJsonElement(File("schemas/app.cliptiffin.data.db.ClipTiffinDatabase/1.json").readText()).jsonObject.getValue("database").jsonObject
        fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
        assertThat(schema.text("identityHash")).isEqualTo(hash)
        val entities = schema.getValue("entities").jsonArray.map { it.jsonObject }
        assertThat(entities.map { it.text("tableName") }).containsExactly("clip", "media_file", "job", "transcript", "transcript_segment", "clip_fts", "file_trash")

        val file = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            for (entity in entities) {
                old.execSQL(entity.text("createSql").replace("\${TABLE_NAME}", entity.text("tableName")))
                entity["indices"]?.jsonArray?.forEach { old.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", entity.text("tableName"))) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO clip (media_key, platform, canonical_url, original_url, needs_resolve, saved_at) VALUES ('yt:a', 'YOUTUBE', 'c', 'o', 0, 5)")
            old.version = 1
        }
        val db = ClipTiffinDatabase.open(ApplicationProvider.getApplicationContext(), "old.db")
        with(db.clips().byKey("yt:a")!!) {
            assertThat(listOf(metaState, watchState, titleEdited, positionMs, deletedAt)).containsExactly(MetaState.PENDING, WatchState.NOT_WATCHED, false, 0L, null).inOrder()
        }
        assertThat(db.openHelper.writableDatabase.query("PRAGMA journal_mode").use { it.moveToFirst(); it.getString(0) }).isEqualTo("wal")
        assertThat(db.openHelper.writableDatabase.query("PRAGMA foreign_keys").use { it.moveToFirst(); it.getInt(0) }).isEqualTo(1)
        db.close()
    }

    @Test fun `TC-SRCH-2 token characters equal the fixture`() {
        val escaped = File("../docs/testing/fixtures/fts-tokenchars.txt").readText()
        val decoded = Regex("\\\\u([0-9A-F]{4})").findAll(escaped)
            .map { it.groupValues[1].toInt(16).toChar() }.joinToString("")
        assertThat(decoded.length).isEqualTo(226)
        assertThat(FTS_TOKENCHARS).isEqualTo("tokenchars=" + decoded)
        assertThat(FTS_TOKENCHARS.length).isEqualTo(237)
    }
}
