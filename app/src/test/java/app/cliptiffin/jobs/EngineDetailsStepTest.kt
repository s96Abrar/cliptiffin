package app.cliptiffin.jobs

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.engine.ClipDetails
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeVideoEngine
import app.cliptiffin.fakes.RecordingScheduler
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val ADDRESS = "https://www.youtube.com/watch?v=AAAAAAAAAAA"

@RunWith(AndroidJUnit4::class)
class EngineDetailsStepTest {

    private lateinit var db: ClipTiffinDatabase
    private lateinit var clips: ClipRepository
    private val clock = FakeClock()
    private val scheduler = RecordingScheduler()
    private val engine = FakeVideoEngine()
    private val pictures = mutableListOf<Pair<Long, String>>()

    private val details = ClipDetails(
        "AAAAAAAAAAA", "A title", "A channel", null, 61_000, "https://i.ytimg.com/vi/AAAAAAAAAAA/x.jpg", isLive = false,
        sizes = mapOf(VideoQuality.P720 to 7_000_000L),
    )

    @Before
    fun start() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ClipTiffinDatabase::class.java).build()
        clips = ClipRepository(db, scheduler, clock)
    }

    @After fun stop() = db.close()

    private fun step() = EngineDetailsStep(engine, clips) { id, address -> pictures += id to address }

    private suspend fun saved(): Long = (clips.save(ADDRESS) as SaveResult.Saved).clipId
    private suspend fun view(id: Long) = checkNotNull(clips.clip(id).first())

    @Test
    fun `TC-META-1 the engine fills in length, sizes and picture`() = runTest {
        val id = saved()
        engine.onDetails = { Outcome.Ok(details) }
        assertThat(step().run(id, ADDRESS)).isTrue()
        val clip = view(id)
        assertThat(clip.row.metaState).isEqualTo(MetaState.OK)
        assertThat(clip.row.title).isEqualTo("A title")
        assertThat(clip.row.author).isEqualTo("A channel")
        assertThat(clip.row.durationMs).isEqualTo(61_000)
        assertThat(clip.sizes).containsExactly(VideoQuality.P720, 7_000_000L)
        assertThat(pictures).containsExactly(id to "https://i.ytimg.com/vi/AAAAAAAAAAA/x.jpg")
        assertThat(engine.urls).containsExactly(ADDRESS)
    }

    @Test
    fun `TC-META-1 no picture in the answer keeps the first one`() = runTest {
        val id = saved()
        engine.onDetails = { Outcome.Ok(details.copy(thumbnailUrl = null)) }
        assertThat(step().run(id, ADDRESS)).isTrue()
        assertThat(pictures).isEmpty()
    }

    @Test
    fun `TC-META-7 three tries in a row, then only after an hour, or at once when asked`() = runTest {
        val id = saved()
        engine.onDetails = { FakeVideoEngine.failed(ErrorCode.EXTRACTOR_OUTDATED) }
        for (state in listOf(MetaState.PENDING, MetaState.PENDING, MetaState.FAILED)) {
            assertThat(step().run(id, ADDRESS)).isFalse()
            assertThat(view(id).row.metaState).isEqualTo(state)
        }
        assertThat(view(id).metaError).isEqualTo(ErrorCode.EXTRACTOR_OUTDATED)

        scheduler.calls.set(0)
        clock.time += 3_599_999
        clips.retryDetails()
        assertThat(scheduler.calls.get()).isEqualTo(0)
        clock.time += 1
        clips.retryDetails()
        assertThat(scheduler.calls.get()).isEqualTo(1)
        assertThat(view(id).row.metaState).isEqualTo(MetaState.PENDING)

        repeat(3) { step().run(id, ADDRESS) }
        clips.retryDetails(atOnce = true)                                // a new engine, or pulled down
        assertThat(scheduler.calls.get()).isEqualTo(2)
        engine.onDetails = { Outcome.Ok(details) }
        assertThat(step().run(id, ADDRESS)).isTrue()
        assertThat(view(id).metaError).isNull()
    }

    @Test
    fun `TC-RES-4 needs a sign-in, then Check again`() = runTest {
        val id = saved()
        engine.onDetails = { FakeVideoEngine.failed(ErrorCode.LOGIN_REQUIRED) }
        assertThat(step().run(id, ADDRESS)).isFalse()
        assertThat(view(id).row.metaState).isEqualTo(MetaState.FAILED)
        scheduler.calls.set(0)
        clips.retryDetails(atOnce = true)
        assertThat(scheduler.calls.get()).isEqualTo(0)                         // never by itself
        clips.retryDetails(id)
        assertThat(scheduler.calls.get()).isEqualTo(1)
        engine.onDetails = { Outcome.Ok(details) }
        assertThat(step().run(id, ADDRESS)).isTrue()
        assertThat(view(id).row.metaState).isEqualTo(MetaState.OK)
        assertThat(view(id).metaError).isNull()
    }

    @Test
    fun `a live video keeps its title and is asked for again later`() = runTest {
        val id = saved()
        engine.onDetails = { Outcome.Ok(details.copy(isLive = true, durationMs = null, sizes = emptyMap())) }
        assertThat(step().run(id, ADDRESS)).isFalse()
        assertThat(view(id).row.title).isEqualTo("A title")
        assertThat(view(id).metaError).isEqualTo(ErrorCode.LIVE_NOT_SUPPORTED)
        clock.time += 3_600_000
        clips.retryDetails()
        assertThat(view(id).row.metaState).isEqualTo(MetaState.BASIC)
    }

    @Test
    fun `TC-META-4 a clip deleted meanwhile stays deleted`() = runTest {
        val id = saved()
        engine.onDetails = { clips.delete(listOf(id)); Outcome.Ok(details) }
        step().run(id, ADDRESS)
        assertThat(checkNotNull(db.clips().byId(id)).deletedAt).isNotNull()
    }
}
