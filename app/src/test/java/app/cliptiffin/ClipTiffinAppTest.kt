package app.cliptiffin

import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.SystemClock
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClipTiffinAppTest {

    private val app = ApplicationProvider.getApplicationContext<ClipTiffinApp>()

    @Test
    fun `debug app starts with main thread checks on`() {
        assertThat(app.packageName).isEqualTo("app.cliptiffin.debug")
        assertThat(StrictMode.getThreadPolicy().toString()).isNotEqualTo(StrictMode.ThreadPolicy.LAX.toString())
    }

    @Test
    fun `container holds the real clock and dispatchers`() {
        assertThat(app.container.clock).isEqualTo(SystemClock)
        assertThat(app.container.dispatchers.main).isEqualTo(Dispatchers.Main)
    }

    @Test
    fun `tests run in English and UTC on every computer`() {
        assertThat(Locale.getDefault()).isEqualTo(Locale.US)
        assertThat(TimeZone.getDefault().id).isEqualTo("UTC")
    }
}
