package app.cliptiffin.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import app.cliptiffin.core.Platform
import app.cliptiffin.data.ClipView

/** Finds the app that shows a clip on its own site. TRD section 10. */
class OpenOutside(context: Context) {
    private val packages: PackageManager = context.packageManager

    /** Null when nothing on the phone can open the link. */
    fun intent(clip: ClipView, atSeconds: Int? = null): Intent? {
        val address = when (clip.row.platform) {
            // Facebook's own app understands the link it handed out better than the tidied one.
            Platform.FACEBOOK -> clip.originalUrl
            Platform.YOUTUBE -> if (atSeconds == null) clip.canonicalUrl else "${clip.canonicalUrl}&t=${atSeconds}s"
        }.toUri().let {
            // LinkParser also takes a link shared without the s, or with a name or a port before the path.
            it.buildUpon().scheme("https").encodedAuthority(it.host).build()
        }
        val anyone = Intent(Intent.ACTION_VIEW, address).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val own = Intent(anyone).setPackage(appOf(clip.row.platform))
        return listOf(own, anyone).firstOrNull { packages.resolveActivity(it, 0) != null }
    }

    /** Opens the site's app at its start page, for the first run. Null when it isn't installed. */
    fun app(platform: Platform): Intent? = packages.getLaunchIntentForPackage(appOf(platform))

    private fun appOf(platform: Platform) = when (platform) {
        Platform.YOUTUBE -> "com.google.android.youtube"
        Platform.FACEBOOK -> "com.facebook.katana"
    }
}

/** False when the app has gone since it was looked up, or doesn't let others start it. */
fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
