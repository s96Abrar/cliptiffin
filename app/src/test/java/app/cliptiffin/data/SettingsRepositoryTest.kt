package app.cliptiffin.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.watch.PendingFinish
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.job
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pool = Executors.newFixedThreadPool(8).asCoroutineDispatcher()
    private var scope = CoroutineScope(SupervisorJob() + pool)

    @Before
    fun clean() {
        File(context.filesDir, "datastore").deleteRecursively()
    }

    @After
    fun close() {
        pool.close()
    }

    private fun store(): SettingsRepository {
        scope = CoroutineScope(SupervisorJob() + pool)
        return SettingsRepository(settingsStore(context, scope))
    }

    private suspend fun stopStore() {
        scope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `TC-SET-1 every setting survives a restart`() = runTest(timeout = 60.seconds) {
        val changed = Settings(
            qualityYouTube = VideoQuality.P720, qualityFacebook = VideoQuality.DATA_SAVER, wifiOnly = false,
            showInGallery = false, theme = ThemeChoice.DARK, transcriptLanguage = "bn", consentedService = ServiceId.GROQ,
            serviceSetupStarted = true, cleanupRule = CleanupRule.DAYS_7, cleanupEnabledAt = 12_345, cleanupOffered = true,
            engineAutoUpdate = false, engineCheckedAt = 999, engineCheckOk = false,
            pendingFinish = PendingFinish(clipId = 7, openedAt = 555), firstRunDone = true, firstSaveDone = true,
            slotHintDone = true, notificationsAsked = true, notificationHintClosed = true,
            recentSearches = listOf("one", "two"),
        )
        val first = store()
        first.update { changed }
        assertThat(first.settings.first()).isEqualTo(changed)
        stopStore()

        val second = store()
        assertThat(second.settings.first()).isEqualTo(changed)
        stopStore()
    }

    @Test
    fun `TC-SET-1 two updates at once`() = runTest(timeout = 60.seconds) {
        val repo = store()
        (1..50).map { async(pool) { repo.update { it.copy(cleanupEnabledAt = it.cleanupEnabledAt + 1) } } }.awaitAll()
        assertThat(repo.settings.first().cleanupEnabledAt).isEqualTo(50)
        stopStore()
    }

    @Test
    fun `TC-SET-1 only five recent searches are written and read`() = runTest(timeout = 60.seconds) {
        val seven = (1..7).map { "s$it" }
        store().update { it.copy(recentSearches = seven) }
        stopStore()

        scope = CoroutineScope(SupervisorJob() + pool)
        val raw = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) {
            context.preferencesDataStoreFile("settings")
        }
        val key = stringPreferencesKey("recentSearches")
        assertThat(raw.data.first()[key]).isEqualTo("[\"s1\",\"s2\",\"s3\",\"s4\",\"s5\"]")
        raw.edit { it[key] = seven.joinToString(",", "[", "]") { word -> "\"$word\"" } }
        stopStore()

        assertThat(store().settings.first().recentSearches).containsExactlyElementsIn(seven.take(5)).inOrder()
        stopStore()
    }

    @Test
    fun `TC-SET-2 damaged file gives the defaults and writing works again`() = runTest(timeout = 60.seconds) {
        File(context.preferencesDataStoreFile("settings").path).apply { parentFile!!.mkdirs() }.writeBytes(ByteArray(100) { 0x7F })
        val repo = store()
        assertThat(repo.settings.first()).isEqualTo(Settings())
        repo.update { it.copy(wifiOnly = false) }
        assertThat(repo.settings.first().wifiOnly).isFalse()
        stopStore()
    }

    @Test
    fun `TC-SET-2 an unknown enum name gives only that default`() = runTest(timeout = 60.seconds) {
        val repo = store()
        repo.update { it.copy(wifiOnly = false, theme = ThemeChoice.DARK) }
        stopStore()

        scope = CoroutineScope(SupervisorJob() + pool)
        val raw = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) {
            context.preferencesDataStoreFile("settings")
        }
        raw.edit { it[stringPreferencesKey("theme")] = "NOT_A_THEME" }
        stopStore()

        val reread = store()
        val settings = reread.settings.first()
        assertThat(settings.theme).isEqualTo(ThemeChoice.SYSTEM)
        assertThat(settings.wifiOnly).isFalse()
        stopStore()
    }
}
