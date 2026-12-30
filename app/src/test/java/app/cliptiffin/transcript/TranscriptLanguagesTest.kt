package app.cliptiffin.transcript

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Test

class TranscriptLanguagesTest {
    @Test
    fun `TC-SET-1 the phone's languages first, the others by name, each once`() {
        val offered = TranscriptLanguages.offered(listOf("bn", "iw", "xx", "en", "bn"), Locale.ENGLISH)
        assertThat(offered.take(3)).containsExactly("bn", "he", "en").inOrder()
        assertThat(offered).containsNoDuplicates()
        assertThat(offered).containsExactlyElementsIn(TranscriptLanguages.codes)
        val names = offered.drop(3).map { TranscriptLanguages.nameOf(it, Locale.ENGLISH).lowercase(Locale.ENGLISH) }
        assertThat(names).isInOrder()
    }

    @Test
    fun `TC-SET-1 every language has a name and is one the service answers with`() {
        for (code in TranscriptLanguages.codes) assertThat(TranscriptLanguages.nameOf(code, Locale.ENGLISH).lowercase(Locale.ENGLISH)).isNotEqualTo(code)
        assertThat(TranscriptLanguages.codes).containsAtLeast("en", "bn", "hi", "ar", "yue")
    }
}
