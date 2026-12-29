package app.cliptiffin.share

import android.content.Intent
import app.cliptiffin.core.Platform
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenOutsideTest {

    @Test
    fun `TC-OPEN-1 the site's own app gets the right link`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        rig.install("com.facebook.katana")
        val youTube = rig.outside.intent(rig.clips.clip(rig.clip(1)).first()!!, atSeconds = 42)!!
        assertThat(youTube.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(youTube.`package`).isEqualTo("com.google.android.youtube")
        assertThat(youTube.dataString).isEqualTo("https://www.youtube.com/watch?v=aaaaaaaaaa1&t=42s")
        assertThat(youTube.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        val facebook = rig.outside.intent(rig.clips.clip(rig.clip(2, Platform.FACEBOOK)).first()!!)!!
        assertThat(facebook.`package`).isEqualTo("com.facebook.katana")
        assertThat(facebook.dataString).isEqualTo("https://www.facebook.com/share/r/abc2/")
        assertThat(rig.outside.app(Platform.YOUTUBE)).isNotNull()
    }

    @Test
    fun `TC-OPEN-2 without the app the browser, without a browser nothing`() = rigTest { rig ->
        val clip = rig.clips.clip(rig.clip(1)).first()!!
        assertThat(rig.outside.intent(clip)).isNull()
        assertThat(rig.outside.app(Platform.YOUTUBE)).isNull()
        rig.install("org.example.browser")
        val intent = rig.outside.intent(clip)!!
        assertThat(intent.`package`).isNull()
        assertThat(intent.hasCategory(Intent.CATEGORY_BROWSABLE)).isTrue()
    }

    @Test
    fun `a link shared without the s is opened with it`() = rigTest { rig ->
        rig.install("org.example.browser")
        val clip = rig.clips.clip(rig.clip(2, Platform.FACEBOOK)).first()!!.copy(originalUrl = "http://www.facebook.com/share/r/abc2/")
        assertThat(rig.outside.intent(clip)!!.dataString).isEqualTo("https://www.facebook.com/share/r/abc2/")
    }

    @Test
    fun `a name or a port in the shared link is not passed on`() = rigTest { rig ->
        rig.install("org.example.browser")
        val clip = rig.clips.clip(rig.clip(2, Platform.FACEBOOK)).first()!!.copy(originalUrl = "https://me:pw@www.facebook.com:8080/share/r/abc2/")
        assertThat(rig.outside.intent(clip)!!.dataString).isEqualTo("https://www.facebook.com/share/r/abc2/")
    }
}
