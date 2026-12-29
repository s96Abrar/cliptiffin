package app.cliptiffin.transcript

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.ClipTiffinApp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** TC-TRN-7 with the phone's own Keystore, under a name and in a file of the test's own. */
@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ClipTiffinApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val file = File(app.filesDir, "datastore/key_test.preferences_pb")
    private val cipher = KeystoreCipher("key-test")
    private val keys by lazy { ServiceKeyStore(PreferenceDataStoreFactory.create(scope = scope) { file }, cipher, app.container.dispatchers) }

    @After
    fun remove() {
        scope.cancel()
        cipher.forget()
        file.delete()
    }

    private fun assertNowhereOnThePhone(key: String) {
        val words = listOf(key.toByteArray(), key.toByteArray(Charsets.UTF_16LE)).map { String(it, Charsets.ISO_8859_1) }
        // The engine's own files are left out: thousands, unpacked from the APK, and never written by this app.
        listOf(app.filesDir, app.cacheDir, app.noBackupFilesDir, File(app.dataDir, "databases"), File(app.dataDir, "shared_prefs"))
            .flatMap { folder -> folder.walkTopDown().onEnter { it.name != "youtubedl-android" }.filter { it.isFile } }
            .forEach { found ->
                val text = found.readBytes().toString(Charsets.ISO_8859_1)
                for (word in words) assertWithMessage(found.name).that(text.contains(word)).isFalse()
            }
    }

    @Test
    fun TC_TRN_7_saved_read_back_replaced_removed() = runTest {
        assertThat(keys.read()).isNull()
        for (key in listOf("gsk_not_real_one", "gsk_not_real_two")) {
            assertThat(keys.write(key)).isTrue()
            assertThat(keys.read()).isEqualTo(key)
            assertThat(keys.hasKey.first()).isTrue()
            assertThat(file.length()).isGreaterThan(0L)
            assertNowhereOnThePhone(key)
        }
        keys.clear()
        assertThat(keys.read()).isNull()
        assertThat(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias("key-test")).isFalse()
    }

    @Test
    fun TC_TRN_7_the_same_text_is_sealed_differently_and_a_changed_one_is_refused() {
        val plain = "gsk_not_real_one".toByteArray()
        val first = cipher.encrypt(plain)
        assertThat(cipher.encrypt(plain)).isNotEqualTo(first)
        assertThat(cipher.decrypt(first)).isEqualTo(plain)
        assertThat(cipher.decrypt(first.copyOf().also { it[it.lastIndex] = (it[it.lastIndex] + 1).toByte() })).isNull()
        for (nonsense in listOf(ByteArray(0), ByteArray(12), ByteArray(40))) assertThat(cipher.decrypt(nonsense)).isNull()
    }

    @Test
    fun TC_TRN_7_Keystore_lost_reads_as_not_set_and_can_be_set_again() = runTest {
        keys.write("gsk_not_real_one")
        cipher.forget()
        assertThat(keys.read()).isNull()
        assertThat(keys.hasKey.first()).isFalse()
        assertThat(keys.write("gsk_not_real_two")).isTrue()
        assertThat(keys.read()).isEqualTo("gsk_not_real_two")
    }
}
