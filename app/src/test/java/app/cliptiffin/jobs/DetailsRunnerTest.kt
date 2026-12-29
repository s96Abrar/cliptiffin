package app.cliptiffin.jobs

import android.graphics.Bitmap
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.engine.CaptionFile
import app.cliptiffin.engine.ClipDetails
import app.cliptiffin.engine.DownloadRequest
import app.cliptiffin.engine.DownloadedMedia
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.VideoEngine
import app.cliptiffin.fakes.RouteToMockServer
import app.cliptiffin.files.Thumbnails
import app.cliptiffin.link.LinkResolver
import app.cliptiffin.link.OEmbedClient
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.test.TestScope
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DetailsRunnerTest {

    /** The sites, as far as this test needs them. [title] null: oEmbed says 404. */
    private class Sites(private val server: MockWebServer) : Dispatcher() {
        var title: String? = "How to soak rice"
        var picture: ByteArray? = png()
        var location: String? = "https://www.facebook.com/reel/1195289147628387/"
        var during: () -> Unit = {}
        var whileResolving: () -> Unit = {}
        val route = RouteToMockServer(server)
        val client = OkHttpClient.Builder().addInterceptor(route).build()

        override fun dispatch(request: RecordedRequest): MockResponse {
            val asked = request.headers["X-Asked"].orEmpty()
            return when {
                "/oembed" in asked -> title?.let { MockResponse(body = """{"title":"$it","author_name":"Dev Notes"}""") } ?: MockResponse(code = 404)
                "/vi/" in asked -> {
                    during()
                    picture?.let { MockResponse.Builder().body(Buffer().write(it)).build() } ?: MockResponse(code = 404)
                }
                else -> {
                    whileResolving()
                    location?.let { MockResponse(code = 302, headers = headersOf("Location", it)) } ?: MockResponse(code = 200)
                }
            }
        }

        private fun png() = ByteArrayOutputStream().also {
            Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
    }

    /** Only answers for details; nothing else may be asked here. */
    private class FakeEngine(val answer: Outcome<ClipDetails>) : VideoEngine {
        val asked = mutableListOf<String>()
        override suspend fun details(url: String): Outcome<ClipDetails> = answer.also { asked += url }
        override suspend fun download(req: DownloadRequest, onProgress: (EngineProgress) -> Unit): Outcome<DownloadedMedia> = error("not here")
        override suspend fun captions(url: String, languages: List<String>, workDir: File): Outcome<CaptionFile?> = error("not here")
        override suspend fun version(): Outcome<String> = error("not here")
    }

    private fun sitesTest(test: suspend TestScope.(Rig, Sites) -> Unit) = rigTest { rig ->
        MockWebServer().use { server ->
            val sites = Sites(server)
            server.dispatcher = sites
            server.start()
            test(rig, sites)
        }
    }

    private fun Rig.runner(sites: Sites, engine: VideoEngine? = null) = DetailsRunner(
        clips, db.clips(), LinkResolver(sites.client, dispatchers), OEmbedClient(sites.client, dispatchers), Thumbnails(context, sites.client, dispatchers), moved, engine,
    )

    private suspend fun Rig.saved(link: String, subject: String? = null): Long = (clips.save(link, subject) as SaveResult.Saved).clipId
    private suspend fun Rig.entity(id: Long): ClipEntity = db.clips().byId(id)!!
    private fun Rig.thumbs() = File(context.filesDir, "thumbs").list().orEmpty().toList()

    @Test
    fun `TC-META-1 YouTube without the engine`() = sitesTest { rig, sites ->
        val id = rig.saved("https://youtu.be/dQw4w9WgXcQ")
        assertThat(rig.runner(sites).run()).isFalse()
        val clip = rig.entity(id)
        assertThat(clip.title).isEqualTo("How to soak rice")
        assertThat(clip.author).isEqualTo("Dev Notes")
        assertThat(clip.metaState).isEqualTo(MetaState.BASIC)
        assertThat(clip.thumbWidth to clip.thumbHeight).isEqualTo(320 to 180)
        assertThat(rig.thumbs()).containsExactly(clip.thumbPath!!.removePrefix("thumbs/"))
        assertThat(sites.route.asked.map { it.host }).containsExactly("www.youtube.com", "i.ytimg.com").inOrder()
    }

    @Test
    fun `TC-META-1 then the engine's answer`() = sitesTest { rig, sites ->
        val id = rig.saved("https://youtu.be/dQw4w9WgXcQ")
        val engine = FakeEngine(Outcome.Ok(details(title = "How to soak rice", durationMs = 213_000)))
        rig.runner(sites, engine).run()
        assertThat(rig.entity(id).metaState).isEqualTo(MetaState.OK)
        assertThat(rig.entity(id).durationMs).isEqualTo(213_000)
        assertThat(engine.asked).containsExactly("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
    }

    @Test
    fun `TC-META-2 no title, no length`() = sitesTest { rig, sites ->
        sites.title = null
        val id = rig.saved("https://youtu.be/dQw4w9WgXcQ", "Soak rice first")
        rig.runner(sites, FakeEngine(Outcome.Ok(details(title = null, durationMs = null)))).run()
        val clip = rig.entity(id)
        assertThat(clip.title).isNull()
        assertThat(clip.sharedTitle).isEqualTo("Soak rice first")
        assertThat(clip.durationMs).isNull()
    }

    @Test
    fun `TC-META-3 without a picture the details stay`() = sitesTest { rig, sites ->
        sites.picture = null
        val id = rig.saved("https://youtu.be/dQw4w9WgXcQ")
        rig.runner(sites).run()
        assertThat(rig.entity(id).title).isEqualTo("How to soak rice")
        assertThat(rig.entity(id).thumbPath).isNull()
    }

    @Test
    fun `TC-META-4 deleted while the picture loads`() = sitesTest { rig, sites ->
        val id = rig.saved("https://youtu.be/dQw4w9WgXcQ")
        // On the server's thread, in the middle of the run.
        sites.during = { rig.db.openHelper.writableDatabase.execSQL("DELETE FROM clip WHERE id = $id") }
        rig.runner(sites).run()
        assertThat(rig.db.clips().byId(id)).isNull()
        assertThat(rig.thumbs()).isEmpty()
    }

    // The engine only ever gets the address of a clip whose real address is known (rule 6).
    @Test
    fun `deleted while its real address is looked up, nothing more is asked for it`() = sitesTest { rig, sites ->
        val id = rig.saved("https://www.facebook.com/share/r/1AbCdEfGhI/")
        sites.whileResolving = { rig.db.openHelper.writableDatabase.execSQL("UPDATE clip SET deleted_at = 1 WHERE id = $id") }
        val engine = FakeEngine(Outcome.Err(AppError(ErrorCode.UNKNOWN)))
        rig.runner(sites, engine).run()
        assertThat(engine.asked).isEmpty()
    }

    @Test
    fun `a Facebook share link gets its real address, and nothing more without the engine`() = sitesTest { rig, sites ->
        val id = rig.saved("https://www.facebook.com/share/r/1AbCdEfGhI/")
        assertThat(rig.runner(sites).run()).isFalse()
        val clip = rig.entity(id)
        assertThat(clip.mediaKey).isEqualTo("fb:1195289147628387")
        assertThat(clip.needsResolve).isFalse()
        assertThat(clip.originalUrl).isEqualTo("https://www.facebook.com/share/r/1AbCdEfGhI/")
        assertThat(clip.metaState).isEqualTo(MetaState.PENDING)
        assertThat(sites.route.asked.map { it.host }.toSet()).containsExactly("www.facebook.com")
    }

    @Test
    fun `a share link of a clip that is there already joins it`() = sitesTest { rig, sites ->
        val old = rig.saved("https://www.facebook.com/reel/1195289147628387")
        val new = rig.saved("https://www.facebook.com/share/r/1AbCdEfGhI/")
        rig.runner(sites).run()
        assertThat(rig.db.clips().byId(new)).isNull()
        assertThat(rig.moved.current(new)).isEqualTo(old)
    }

    @Test
    fun `TC-RES-3 a link that can't be resolved is tried three times and kept`() = sitesTest { rig, sites ->
        sites.location = null
        val id = rig.saved("https://www.facebook.com/share/r/1AbCdEfGhI/")
        val runner = rig.runner(sites)
        assertThat(runner.run()).isTrue()
        assertThat(runner.run()).isTrue()
        runner.run()
        assertThat(rig.entity(id).metaState).isEqualTo(MetaState.FAILED)
        val asked = sites.route.asked.size
        runner.run()
        assertThat(sites.route.asked).hasSize(asked)

        rig.install("com.facebook.katana")
        assertThat(rig.finished.open(id)!!.dataString).isEqualTo("https://www.facebook.com/share/r/1AbCdEfGhI/")
        // The next start of the app, a day later
        rig.clock.advanceBy(86_400_001)
        rig.clips.retryDetails()
        sites.location = "https://www.facebook.com/reel/1195289147628387/"
        runner.run()
        assertThat(rig.entity(id).mediaKey).isEqualTo("fb:1195289147628387")
    }

    @Test
    fun `without an answer it waits and says try again`() = sitesTest { rig, sites ->
        val id = rig.saved("https://youtu.be/dQw4w9WgXcQ")
        rig.saved("https://www.facebook.com/reel/1195289147628387")
        val engine = FakeEngine(Outcome.Err(AppError(ErrorCode.LOGIN_REQUIRED)))
        assertThat(rig.runner(sites, engine).run()).isFalse()
        assertThat(rig.entity(id).metaError).isEqualTo(ErrorCode.LOGIN_REQUIRED)
        // Each clip once per run, the newest first
        assertThat(engine.asked).containsExactly("https://www.facebook.com/reel/1195289147628387", "https://www.youtube.com/watch?v=dQw4w9WgXcQ").inOrder()
    }

    private fun details(title: String?, durationMs: Long?) =
        ClipDetails("id", title, author = null, description = null, durationMs = durationMs, thumbnailUrl = null, isLive = false, sizes = emptyMap())
}
