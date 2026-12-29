package app.cliptiffin

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EngineAtStartTest {

    /** The first thing the engine does is make this folder. */
    @Test
    fun `opening the app doesn't touch the engine`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ActivityScenario.launch(MainActivity::class.java).use {
            assertThat(File(context.noBackupFilesDir, "youtubedl-android").exists()).isFalse()
        }
    }
}
