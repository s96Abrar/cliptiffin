package app.cliptiffin.ui.transcript

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.ServiceId
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith

/** TC-TRN-8 and the screen's half of TC-TRN-2. The key is no real one, and the service is a fake. */
@RunWith(AndroidJUnit4::class)
class ServiceViewModelTest {
    private val key = "gsk_not_a_real_key_7Q2x"

    private suspend fun ServiceViewModel.enter() = state.filterIsInstance<ServiceUiState.EnterKey>().first()
    private suspend fun ServiceViewModel.enter(check: KeyCheck) = state.filterIsInstance<ServiceUiState.EnterKey>().first { it.check == check }
    private suspend fun Rig.consent() = settings.settings.first().consentedService

    @Test
    fun `TC-TRN-8 step A, step B, and step B again after leaving and after a restart`() = rigTest { rig ->
        val saved = SavedStateHandle()
        val sheet = rig.serviceSheet(1, saved)
        assertThat(sheet.state.first { it != null }).isEqualTo(ServiceUiState.Explain)
        assertThat(rig.settings.settings.first().serviceSetupStarted).isFalse()
        sheet.setUp()
        assertThat(sheet.enter()).isEqualTo(ServiceUiState.EnterKey(opened = false, clipboardHasText = false, KeyCheck.EMPTY))
        sheet.opened()
        sheet.clipboard(true)
        assertThat(sheet.enter()).isEqualTo(ServiceUiState.EnterKey(opened = true, clipboardHasText = true, KeyCheck.EMPTY))
        assertThat(rig.service.checked).isEqualTo(0)

        assertThat(rig.serviceSheet(1).enter().opened).isFalse()
        assertThat(rig.serviceSheet(1, saved).enter().opened).isTrue()
    }

    @Test
    fun `TC-TRN-8 every answer to the check`() = rigTest { rig ->
        rig.settings.update { it.copy(serviceSetupStarted = true) }
        val sheet = rig.serviceSheet(1)
        sheet.enter()
        for (wrong in listOf("", "sk_other", "gsk_a b", "https://console.groq.com")) {
            sheet.paste(wrong)
            assertThat(sheet.enter().let { it.check to it.ending }).isEqualTo(KeyCheck.WRONG_FORMAT to "")
        }
        assertThat(rig.service.checked).isEqualTo(0)
        val answers = mapOf(
            ErrorCode.SERVICE_KEY_REJECTED to KeyCheck.REJECTED, ErrorCode.OFFLINE to KeyCheck.NOT_REACHED,
            ErrorCode.TRANSCRIBE_FAILED to KeyCheck.NOT_REACHED, ErrorCode.SERVICE_LIMIT to KeyCheck.NOT_REACHED,
        )
        for ((code, check) in answers) {
            rig.service.onCheck = { Outcome.Err(AppError(code)) }
            sheet.paste(key)
            assertWithMessage(code.name).that(sheet.enter().check).isEqualTo(check)
            sheet.agree { error("not agreed") }
        }
        rig.service.onCheck = { Outcome.Ok(Unit) }
        sheet.paste("  $key\n")
        assertThat(sheet.enter().let { it.check to it.ending }).isEqualTo(KeyCheck.WORKS to "7Q2x")
        assertThat(sheet.state.value.toString()).doesNotContain("gsk_")
        assertThat(rig.keys.read()).isNull()
        assertThat(rig.consent()).isEqualTo(ServiceId.NONE)
    }

    @Test
    fun `TC-TRN-2 and TC-TRN-8 only the tap on Agree stores the code, records the yes and asks for this clip`() = rigTest { rig ->
        val (one, two) = rig.clip(1) to rig.clip(2)
        for (clip in listOf(one, two)) {
            rig.jobs.enqueue(clip, JobType.TRANSCRIPT)
            val id = rig.jobs.observe().first().first { it.clipId == clip }.jobId
            rig.db.jobs().start(id, 1)
            rig.db.jobs().fail(id, ErrorCode.SERVICE_KEY_NEEDED, null, null, 1)
        }
        val sheet = rig.serviceSheet(one)
        sheet.state.first { it != null }
        sheet.setUp()
        sheet.agree { error("nothing pasted") }
        sheet.paste(key)
        sheet.enter(KeyCheck.WORKS)
        assertThat(rig.keys.read()).isNull()

        var done = 0
        sheet.agree { done++ }
        sheet.agree { error("a second tap") }
        until { done == 1 }
        assertThat(rig.keys.read()).isEqualTo(key)
        assertThat(rig.settings.settings.first().let { it.consentedService to it.serviceSetupStarted }).isEqualTo(ServiceId.GROQ to false)
        assertThat(rig.jobs.observe().first().associate { it.clipId to it.state }).containsExactly(one, JobState.QUEUED, two, JobState.FAILED)
        assertThat(rig.service.sent).isEmpty()
    }

    @Test
    fun `from Settings nothing is asked for`() = rigTest { rig ->
        val sheet = rig.serviceSheet(null)
        sheet.state.first { it != null }
        sheet.setUp()
        sheet.paste(key)
        sheet.enter(KeyCheck.WORKS)
        var done = false
        sheet.agree { done = true }
        until { done }
        assertThat(rig.consent()).isEqualTo(ServiceId.GROQ)
        assertThat(rig.jobs.observe().first()).isEmpty()
    }

    @Test
    fun `the last paste counts, whatever the first one answers later`() = rigTest { rig ->
        rig.settings.update { it.copy(serviceSetupStarted = true) }
        val sheet = rig.serviceSheet(1)
        sheet.enter()
        val slow = CompletableDeferred<Outcome<Unit>>()
        rig.service.onCheck = { slow.await() }
        sheet.paste(key)
        assertThat(sheet.enter().check).isEqualTo(KeyCheck.CHECKING)
        sheet.agree { error("not checked yet") }
        sheet.paste("nonsense")
        slow.complete(Outcome.Ok(Unit))
        assertThat(sheet.enter().check).isEqualTo(KeyCheck.WRONG_FORMAT)
        sheet.agree { error("not a code") }
        assertThat(rig.keys.read()).isNull()
    }

    @Test
    fun `a phone that can't seal the code says so, and nothing is agreed`() = rigTest { rig ->
        rig.cipher.refuses = true
        val sheet = rig.serviceSheet(rig.clip(1))
        sheet.state.first { it != null }
        sheet.setUp()
        sheet.paste(key)
        sheet.enter(KeyCheck.WORKS)
        sheet.agree { error("not stored") }
        sheet.enter(KeyCheck.EMPTY)
        assertThat(rig.consent()).isEqualTo(ServiceId.NONE)
        assertThat(rig.jobs.observe().first()).isEmpty()
    }

    @Test
    fun `the saved state of the sheet never has the code`() = rigTest { rig ->
        val saved = SavedStateHandle()
        val sheet = rig.serviceSheet(1, saved)
        sheet.state.first { it != null }
        sheet.setUp()
        sheet.opened()
        sheet.paste(key)
        sheet.enter(KeyCheck.WORKS)
        assertThat(saved.keys().associateWith { saved.get<Any>(it) }.toString()).doesNotContain("gsk_")
    }

    @Test
    fun `set up meanwhile for another clip, so a tap on this box simply asks again`() = rigTest { rig ->
        val clip = rig.clip(1)
        val page = rig.clipPage(clip)
        page.state.first { it is app.cliptiffin.ui.clip.ClipUiState.Ready }
        var help = 0
        page.getTextHelp { help++ }
        until { help == 1 }
        rig.keys.write(key)
        rig.settings.update { it.copy(consentedService = ServiceId.GROQ) }
        page.getTextHelp { error("no help needed") }
        until { rig.jobs.observe().first().size == 1 }
        assertThat(rig.jobs.observe().first().single().type).isEqualTo(JobType.TRANSCRIPT)
        // Refused: a new one has to be pasted, so step B.
        val id = rig.jobs.observe().first().single().jobId
        rig.db.jobs().start(id, 1)
        rig.db.jobs().fail(id, ErrorCode.SERVICE_KEY_REJECTED, null, null, 1)
        page.state.first { (it as? app.cliptiffin.ui.clip.ClipUiState.Ready)?.jobs?.values?.singleOrNull()?.error != null }
        page.getTextHelp { help++ }
        until { help == 2 }
        assertThat(rig.serviceSheet(clip).enter().check).isEqualTo(KeyCheck.EMPTY)
    }
}
