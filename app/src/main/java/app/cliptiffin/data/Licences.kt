package app.cliptiffin.data

import android.content.res.AssetManager
import app.cliptiffin.core.AppDispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One thing inside the app that somebody else made. [texts] are the names of its licence texts. */
@Serializable
data class LicencePart(
    val name: String, val version: String? = null, val licence: String, val texts: List<String>, val url: String, val note: String? = null,
)

/**
 * The licences of everything in the app (TC-SET-6). `scripts/licences.py` writes the list from what is really shipped, and
 * fails when something has no entry or an entry has no text, so nothing can be missing here.
 */
class Licences(private val assets: AssetManager, private val dispatchers: AppDispatchers) {
    suspend fun parts(): List<LicencePart> = withContext(dispatchers.io) { Json.decodeFromString(read("parts.json")) }

    /** The licence texts of a part, in order, as lines: a long one is shown as a list and not as one enormous text. */
    suspend fun lines(part: LicencePart): List<String> = withContext(dispatchers.io) {
        part.texts.flatMapIndexed { index, name -> (if (index > 0) listOf("", "") else emptyList()) + read("$name.txt").trimEnd().lines() }
    }

    private fun read(name: String): String = assets.open("licences/$name").use { it.readBytes().decodeToString() }
}
