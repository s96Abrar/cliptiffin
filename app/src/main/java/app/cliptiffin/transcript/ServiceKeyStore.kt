package app.cliptiffin.transcript

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.cliptiffin.core.AppDispatchers
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** A file of its own, so that no export and no screen that reads the settings ever comes near it. */
fun serviceKeyFile(context: Context, scope: CoroutineScope): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    scope = scope,
) { context.preferencesDataStoreFile("service_key") }                   // files/datastore/service_key.preferences_pb

/**
 * The owner's key for the transcript service, sealed (DATA-8). One that can't be opened is as good as none. Never put the
 * answer of [read] into a state, a log, a message or a saved instance; it goes into one request header and nowhere else.
 */
class ServiceKeyStore(private val store: DataStore<Preferences>, private val cipher: KeyCipher, private val dispatchers: AppDispatchers) {

    private val forgotten = MutableStateFlow(0)

    val hasKey: Flow<Boolean> = combine(store.data, forgotten) { saved, _ -> open(saved) != null }.distinctUntilChanged().flowOn(dispatchers.io)

    suspend fun read(): String? = withContext(dispatchers.io) { open(store.data.first()) }

    /** False when this phone can't seal it. Then nothing is stored. */
    suspend fun write(key: String): Boolean = withContext(dispatchers.io) {
        val sealed = try {
            cipher.encrypt(key.encodeToByteArray())
        } catch (_: GeneralSecurityException) {
            return@withContext false
        }
        try {
            store.edit { it[KEY] = sealed }
        } catch (_: IOException) {                                      // a full phone
            return@withContext false
        }
        true
    }

    /** On a full phone the sealed text may stay, but without the key of the Keystore nobody can open it again. */
    suspend fun clear() {
        withContext(dispatchers.io) {
            try {
                store.edit { it.clear() }
            } catch (_: IOException) {
                // Said above.
            } finally {
                cipher.forget()
                forgotten.update { it + 1 }                             // the file may say the same as before
            }
        }
    }

    private fun open(saved: Preferences): String? = saved[KEY]?.let(cipher::decrypt)?.decodeToString()?.takeIf(ServiceKey::looksRight)

    private companion object {
        val KEY = byteArrayPreferencesKey("key")
    }
}

object ServiceKey {
    private val SHAPE = Regex("gsk_[A-Za-z0-9_]{4,196}")

    /** Checked on the phone before anything is sent. [key] is trimmed already. */
    fun looksRight(key: String): Boolean = SHAPE.matches(key)
}
