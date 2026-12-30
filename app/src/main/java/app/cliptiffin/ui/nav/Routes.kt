package app.cliptiffin.ui.nav

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.cliptiffin.R
import app.cliptiffin.share.ShareKind
import kotlinx.serialization.Serializable

/** The three places in the navigation bar. */
enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, @param:DrawableRes val selectedIcon: Int) {
    LIBRARY(R.string.nav_library, R.drawable.ic_video_library, R.drawable.ic_video_library_filled),
    DOWNLOADS(R.string.nav_downloads, R.drawable.ic_download, R.drawable.ic_download),
    SETTINGS(R.string.nav_settings, R.drawable.ic_settings, R.drawable.ic_settings_filled),
}

/** Full screens. [Home] holds the three tabs and the bar; everything else is pushed on top, without the bar. */
@Serializable
sealed interface Route {
    @Serializable data object Home : Route
    @Serializable data class Clip(val clipId: Long) : Route
    /** [line], counted from 0: where the text begins, from a search result. */
    @Serializable data class Transcript(val clipId: Long, val line: Int? = null) : Route
    @Serializable data object Search : Route
    @Serializable data object Storage : Route
    @Serializable data object Licences : Route
    /** One part of the licences, by its name. */
    @Serializable data class Licence(val name: String) : Route
    @Serializable data object FirstRun : Route
}

/** Sheets over the current screen. Only one is open at a time. */
@Serializable
sealed interface Sheet {
    @Serializable data object AddLink : Sheet
    @Serializable data object Filter : Sheet
    @Serializable data class Rename(val clipId: Long) : Sheet
    @Serializable data class Quality(val clipId: Long) : Sheet
    /** [first]: what is chosen when it opens; the link when null. */
    @Serializable data class Share(val clipId: Long, val first: ShareKind? = null) : Sheet
    /** Without a clip it was opened from Settings. */
    @Serializable data class TextHelp(val clipId: Long? = null) : Sheet
    @Serializable data class AddText(val clipId: Long) : Sheet
}
