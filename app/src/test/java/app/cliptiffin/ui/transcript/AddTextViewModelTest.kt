package app.cliptiffin.ui.transcript

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.SearchRepository
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.transcript.Segment
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class AddTextViewModelTest {
    private val picked = Uri.parse("content://files/1")
    private fun Rig.file(content: InputStream) = shadowOf(context.contentResolver).registerInputStream(picked, content)
    private suspend fun Rig.text(clip: Long) = transcripts.transcript(clip).first()?.segments?.map { it.text }

    @Test
    fun `TC-IMP-3 a pasted text is stored, and one that is there only after a question`() = rigTest { rig ->
        val clip = rig.clip(1)
        val sheet = rig.addText(clip)
        var closed = 0
        sheet.save { closed++ }
        assertThat(sheet.state.value.problem).isEqualTo(AddTextProblem.EMPTY)
        sheet.paste("0:05 first words\nsecond")
        assertThat(sheet.state.value.problem).isNull()
        sheet.save { closed++ }
        until { closed == 1 && rig.text(clip) != null }
        val view = rig.transcripts.transcript(clip).first()!!
        assertThat(view.source).isEqualTo(TranscriptSource.IMPORTED)
        assertThat(view.segments.map { it.startMs to it.text }).containsExactly(5_000L to "first words", -1L to "second").inOrder()

        val again = rig.addText(clip)
        again.paste("other")
        again.save { closed++ }
        assertThat(again.state.first { !it.reading }.askReplace).isTrue()
        again.answerReplace(false) { closed++ }
        assertThat(rig.text(clip)).containsExactly("first words", "second")
        again.save { closed++ }
        again.state.first { it.askReplace }
        again.answerReplace(true) { closed++ }
        until { closed == 2 && rig.text(clip) == listOf("other") }
        val search = SearchRepository(rig.db)
        assertThat(search.search("first")).isEmpty()
        assertThat(search.search("other")).hasSize(1)
    }

    @Test
    fun `TC-IMP-2 too large, unreadable or broken files, and the old text stays`() = rigTest { rig ->
        val clip = rig.clip(1)
        rig.transcripts.replace(clip, "en", TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "old")))
        val broken = object : InputStream() { override fun read(): Int = throw java.io.IOException("private words") }
        for (content in listOf(ByteArrayInputStream(ByteArray(2_000_001) { 'a'.code.toByte() }), broken, ByteArrayInputStream(ByteArray(10)), ByteArrayInputStream(ByteArray(0)))) {
            rig.file(content)
            val sheet = rig.addText(clip)
            sheet.pick(picked, "a.srt") { error("not saved") }
            assertThat(sheet.state.first { !it.reading }).isEqualTo(AddTextUiState(problem = AddTextProblem.BAD_FILE))
        }
        val gone = rig.addText(clip)
        gone.pick(Uri.parse("content://nobody/2"), null) { error("not saved") }
        assertThat(gone.state.first { !it.reading }.problem).isEqualTo(AddTextProblem.BAD_FILE)
        assertThat(rig.text(clip)).containsExactly("old")
    }

    @Test
    fun `a text for the clipboard that is too large isn't cut in silence`() = rigTest { rig ->
        val sheet = rig.addText(rig.clip(1))
        sheet.paste("x".repeat(AddTextViewModel.MOST_TYPED + 1))
        assertThat(sheet.state.value.problem).isEqualTo(AddTextProblem.BAD_FILE)
        assertThat(sheet.field.text.toString()).isEmpty()
    }

    @Test
    fun `what the queue still tries for this clip ends with it`() = rigTest { rig ->
        val (waits, failed) = rig.clip(1) to rig.clip(2)
        rig.jobs.enqueue(waits, JobType.TRANSCRIPT)
        rig.jobs.enqueue(failed, JobType.TRANSCRIPT)
        rig.jobs.enqueue(waits, JobType.VIDEO)
        val id = rig.jobs.observe().first().first { it.clipId == failed }.jobId
        rig.db.jobs().start(id, 1)
        rig.db.jobs().fail(id, ErrorCode.NO_SPEECH, null, null, 1)
        rig.file(ByteArrayInputStream("1\n00:00:01,000 --> 00:00:02,000\nHello".toByteArray()))
        for (clip in listOf(waits, failed)) {
            val sheet = rig.addText(clip)
            if (clip == waits) sheet.pick(picked, "a.srt") { } else { sheet.paste("mine"); sheet.save { } }
        }
        until {
            rig.jobs.observe().first().filter { it.state == JobState.QUEUED || it.state == JobState.RUNNING || it.state == JobState.FAILED }.map { it.type } == listOf(JobType.VIDEO)
        }
        assertThat(rig.text(waits)).containsExactly("Hello")
    }
}
