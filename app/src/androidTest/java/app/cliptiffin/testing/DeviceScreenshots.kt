package app.cliptiffin.testing

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Saves a picture for people to look at; nothing is compared. The Android plugin copies it to
 * app/build/outputs/connected_android_test_additional_output, and CI uploads it as ui-screens.
 * Does nothing when the test isn't started by Gradle.
 */
fun SemanticsNodeInteraction.saveDeviceScreenshot(name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { file ->
        captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, file)
    }
}
