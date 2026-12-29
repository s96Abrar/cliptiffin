package app.cliptiffin.testing

import androidx.compose.ui.test.SemanticsNodeInteraction
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage

/**
 * Compares this node with app/src/test/snapshots/[name].png.
 * maxDistance ignores colour differences nobody can see; changeThreshold is the share of pixels
 * that may still differ. Never raise either one to make a test pass.
 */
fun SemanticsNodeInteraction.matchesScreenshot(name: String) {
    captureRoboImage(
        filePath = "$name.png",
        roborazziOptions = RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0.007f),
                changeThreshold = 0.0005f,
            ),
            // Half size keeps the pictures in the repository small. Recorded pictures are scaled, not the look.
            recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
        ),
    )
}
