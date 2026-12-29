package app.cliptiffin.transcript

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.core.DataStore
import java.io.IOException
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.fakes.FakeCipher
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The rules of TC-TRN-7 that need no phone. KeystoreCipherTest does the rest on one. */
class ServiceKeyStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val inline = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val cipher = FakeCipher()
    private val keys by lazy { ServiceKeyStore(PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "key.preferences_pb") }, cipher, inline) }

    @After
    fun stop() = scope.cancel()

    @Test
    fun `TC-TRN-7 saved, replaced, removed`() = runTest {
        assertThat(keys.hasKey.first() to keys.read()).isEqualTo(false to null)
        assertThat(keys.write("gsk_first_one")).isTrue()
        assertThat(keys.write("gsk_second_one")).isTrue()
        assertThat(keys.hasKey.first() to keys.read()).isEqualTo(true to "gsk_second_one")
        keys.clear()
        assertThat(keys.hasKey.first() to keys.read()).isEqualTo(false to null)
        assertThat(cipher.lost).isTrue()
    }

    @Test
    fun `TC-TRN-7 removed on a full phone too`() = runTest {
        var full = false
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "full.preferences_pb") }
        val keys = ServiceKeyStore(
            object : DataStore<Preferences> by store {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = if (full) throw IOException("No space left on device") else store.updateData(transform)
            },
            cipher, inline,
        )
        keys.write("gsk_first_one")
        full = true
        runCatching { keys.clear() }
        // The sealed code is still in the file, but what could open it is gone.
        assertThat(cipher.lost).isTrue()
        assertThat(keys.hasKey.first() to keys.read()).isEqualTo(false to null)
    }

    @Test
    fun `TC-TRN-7 a key that can't be opened, or opens as nonsense, is not set`() = runTest {
        keys.write("gsk_first_one")
        cipher.lost = true
        assertThat(keys.read()).isNull()
        assertThat(keys.hasKey.first()).isFalse()
        keys.write("not a key at all")
        assertThat(keys.read()).isNull()
    }

    @Test
    fun `a phone that can't seal stores nothing and keeps the old one`() = runTest {
        keys.write("gsk_first_one")
        cipher.refuses = true
        assertThat(keys.write("gsk_second_one")).isFalse()
        assertThat(keys.read()).isEqualTo("gsk_first_one")
    }

    @Test
    fun `a full phone stores nothing and says so`() = runTest {
        // A folder where the file should be: nothing can be written there.
        val full = File(folder.newFolder("full"), "key.preferences_pb")
        val store = object : DataStore<Preferences> by PreferenceDataStoreFactory.create(scope = scope, produceFile = { full }) {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("No space left on device")
        }
        assertThat(ServiceKeyStore(store, cipher, inline).write("gsk_first_one")).isFalse()
    }
}
