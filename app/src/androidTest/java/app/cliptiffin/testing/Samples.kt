package app.cliptiffin.testing

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File

/** Copies a file made by scripts/make-samples.sh. */
fun sample(name: String, to: File): File {
    InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { from -> to.outputStream().use { from.copyTo(it) } }
    return to
}

/** Android's own reader finds the tracks and the length, and can draw a picture from the middle. */
fun assertPlays(address: Uri, hasPicture: Boolean, hasSound: Boolean) {
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(InstrumentationRegistry.getInstrumentation().targetContext, address)
        assertThat(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)).isEqualTo(if (hasSound) "yes" else null)
        assertThat(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)).isEqualTo(if (hasPicture) "yes" else null)
        assertThat(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()).isIn(3_700L..4_300L)
        if (hasPicture) assertWithMessage("a picture at 2 s").that(reader.getFrameAtTime(2_000_000, MediaMetadataRetriever.OPTION_CLOSEST)).isNotNull()
    } finally {
        reader.release()
    }
}
