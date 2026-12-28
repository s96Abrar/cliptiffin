package app.cliptiffin.testing

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FixturesTest {

    @Test
    fun `tests can read the shared fixtures`() {
        assertThat(fixture("captions-corrupt.vtt")).startsWith("WEBVTT")
    }
}
