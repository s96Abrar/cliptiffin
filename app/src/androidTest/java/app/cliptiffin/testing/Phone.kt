package app.cliptiffin.testing

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.Settings
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.watch.WatchEvent
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.rules.ExternalResource

/** Before every test: an empty library, no first run, and background work that is queued but never runs (rule 15). */
class CleanApp : ExternalResource() {
    val app: ClipTiffinApp = ApplicationProvider.getApplicationContext()

    override fun before() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
        val database = app.container.database.openHelper.writableDatabase
        listOf("clip", "clip_fts", "file_trash").forEach { database.execSQL("DELETE FROM $it") }
    }

    /** Updating the engine stays off: Settings asks for its version, and no test of the screens should fetch a new one for that. */
    suspend fun firstRun(done: Boolean) = app.container.settingsRepository.update { Settings(firstRunDone = done, engineAutoUpdate = false) }

    /** Six invented clips with drawn pictures; two are being watched. */
    suspend fun fill(): List<Long> {
        val clips = app.container.clipRepository
        return names.mapIndexed { index, (title, author, tall) ->
            val link = if (tall) "https://www.facebook.com/reel/10000$index" else "https://www.youtube.com/watch?v=aaaaaaaaaa$index"
            val id = (clips.save(link) as SaveResult.Saved).clipId
            clips.applyBasic(id, BasicDetails(title, author, null))
            val (width, height) = if (tall) 540 to 960 else 960 to 540
            val color = Color.HSVToColor(floatArrayOf(index * 57f, 0.55f, 0.6f))
            clips.applyThumbnail(id, draw(app, "walk-$index", width, height, color), width, height, color)
            if (index in 1..2) clips.watch(listOf(id), WatchEvent.SET_WATCHING)
            id
        }
    }

    private fun draw(context: Context, name: String, width: Int, height: Int, color: Int): String {
        val file = File(context.filesDir, "thumbs/$name.jpg").apply { parentFile?.mkdirs() }
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture).apply { drawColor(color) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE; alpha = 90 }
        listOf(0.45f, 0.3f, 0.15f).forEach { canvas.drawCircle(width / 2f, height * 0.6f, minOf(width, height) * it, paint) }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return "thumbs/$name.jpg"
    }

    private companion object {
        val names = listOf(
            Triple("One-pot chicken biryani, no oven", "Rina’s Kitchen", true), Triple("Redis caching patterns you will use", "Dev Notes", false),
            Triple("Fix a slipping bike chain", "Two Wheel Shed", true), Triple("Three days walking the ridge trail", "Slow Paths", false),
            Triple("বৃষ্টির দিনের খিচুড়ি", "রিনার রান্নাঘর", true), Triple("Night train through the hills", "Window Seat", false),
        )
    }
}

fun ComposeTestRule.wait(what: SemanticsMatcher) = waitOrShow { onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

fun ComposeTestRule.waitGone(what: SemanticsMatcher) = waitOrShow { onAllNodes(what).fetchSemanticsNodes().isEmpty() }

/** Fails like any other wait, but leaves a picture of what stood there instead. */
private fun ComposeTestRule.waitOrShow(condition: () -> Boolean) = try {
    waitUntil(15_000, condition)
} catch (late: ComposeTimeoutException) {
    savePhoneScreenshot("waited-in-vain-${SystemClock.elapsedRealtime()}")
    throw late
}

/** Leaves a sheet with a text field: the phone's Back closes an open keyboard first and the sheet only then. */
fun ComposeTestRule.goBackPastKeyboard(what: SemanticsMatcher) {
    goBack()
    val closed = runCatching { waitUntil(3_000) { onAllNodes(what).fetchSemanticsNodes().isEmpty() } }.isSuccess
    if (!closed) goBack()
    waitGone(what)
}

/** The app draws behind the phone's status bar, so each screen has to keep its buttons clear of it. Pictures on the computer have no such bar. */
fun ComposeTestRule.assertBelowClock(what: SemanticsMatcher) {
    val node = onNode(what).fetchSemanticsNode()
    val insets = checkNotNull(ViewCompat.getRootWindowInsets((node.root as ViewRootForTest).view))
    val clock = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
    assertThat(clock).isGreaterThan(0)
    assertThat(node.boundsInWindow.top).isAtLeast(clock.toFloat())
}

/** Behind the clock there is one colour: nothing of a list that scrolled up there can be read through it. */
fun ComposeTestRule.assertNothingBehindClock() {
    val node = onRoot().fetchSemanticsNode()
    val insets = checkNotNull(ViewCompat.getRootWindowInsets((node.root as ViewRootForTest).view))
    val clock = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
    assertThat(clock).isGreaterThan(0)
    // The app's own picture, without the clock that Android draws over it.
    val pixels = onRoot().captureToImage().toPixelMap()
    val colours = buildSet { for (y in 0 until clock) for (x in 0 until pixels.width step 3) add(pixels[x, y]) }
    assertThat(colours).hasSize(1)
}

/** Every fourth pixel of a line through the bar at the bottom, between its symbols and its upper edge, as Android drew it. */
fun ComposeTestRule.navigationBarPixels(): List<Int> {
    val item = onNode(hasText("Library") and isSelectable()).fetchSemanticsNode().boundsInRoot
    val pixels = onRoot().captureToImage().toPixelMap()
    val line = (item.top + 3).toInt()
    return (pixels.width / 8 until pixels.width * 7 / 8 step 4).map { pixels[it, line].toArgb() }
}

/** The whole screen with every window on it, also other apps', for ui-screens. */
fun savePhoneScreenshot(name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    SystemClock.sleep(700) // Compose knows a screen before the phone has drawn it
    val picture = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** A measurement to read, next to the pictures. */
fun savePhoneText(name: String, text: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    File(folder).mkdirs()
    File(folder, "$name.txt").writeText(text)
}

/** The phone's own Back. */
fun goBack() {
    InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
}

/** Taps something in another app's window, such as the file picker's Save. [matches] gets text, description and id. */
fun tapInOtherApp(what: String, matches: (AccessibilityNodeInfo) -> Boolean) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val end = SystemClock.elapsedRealtime() + 20_000
    while (SystemClock.elapsedRealtime() < end) {
        val found = automation.rootInActiveWindow?.let { find(it, matches) }
        val target = generateSequence(found) { it.parent }.firstOrNull { it.isClickable }
        if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
        if (found != null && target == null) {
            // Android 10's file picker listens for touches and calls nothing in its list clickable.
            val place = Rect().also(found::getBoundsInScreen)
            automation.executeShellCommand("input tap ${place.centerX()} ${place.centerY()}").close()
            return
        }
        SystemClock.sleep(200)
    }
    savePhoneScreenshot("not-found-in-other-app")
    error("Not found in the other app: $what. It shows: ${automation.rootInActiveWindow?.let(::texts)}")
}

private fun texts(node: AccessibilityNodeInfo): List<CharSequence> =
    listOfNotNull(node.text) + (0 until node.childCount).flatMap { node.getChild(it)?.let(::texts).orEmpty() }

private fun find(node: AccessibilityNodeInfo, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
    if (matches(node)) return node
    return (0 until node.childCount).firstNotNullOfOrNull { index -> node.getChild(index)?.let { find(it, matches) } }
}
