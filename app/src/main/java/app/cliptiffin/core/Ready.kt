package app.cliptiffin.core

/**
 * Finished parts of the app. A control whose constant is false isn't shown.
 * Phases 5, 6, 7, 8 and 9 switch on one each, and phase 9 then deletes this file.
 */
object Ready {
    /** The engine finds the title of a Facebook video. Until then a missing one is not "on its way". */
    const val ENGINE = false
    const val DOWNLOADS = false
    const val WATCH_AND_SHARE = false
    const val TEXT = false
    const val STORAGE = false
}
