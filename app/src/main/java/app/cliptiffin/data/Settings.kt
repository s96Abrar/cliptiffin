package app.cliptiffin.data

import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.watch.PendingFinish

/** Everything the owner chose, kept in the settings file. TRD section 5. */
data class Settings(
    val qualityYouTube: VideoQuality? = null,                           // null: ask on the first video tap
    val qualityFacebook: VideoQuality? = null,                          // BEST = "Better", DATA_SAVER = "Smaller"
    val wifiOnly: Boolean = true,
    val showInGallery: Boolean = true,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val transcriptLanguage: String? = null,                             // null = Auto, else "en", "bn", …
    val consentedService: ServiceId = ServiceId.NONE,
    val serviceSetupStarted: Boolean = false,                           // left S-12 at step B: "Finish setup"
    val cleanupRule: CleanupRule = CleanupRule.OFF,
    val cleanupEnabledAt: Long = 0,                                     // see §9B
    val cleanupLastRunAt: Long = 0,                                     // shows that the clock jumped, see §9B
    val cleanupOffered: Boolean = false,
    val engineAutoUpdate: Boolean = true,
    val engineCheckedAt: Long = 0,                                      // last check that got an answer
    val engineCheckOk: Boolean = true,
    val pendingFinish: PendingFinish? = null,
    val firstRunDone: Boolean = false,
    val firstSaveDone: Boolean = false,
    val slotHintDone: Boolean = false,
    val notificationsAsked: Boolean = false,
    val notificationHintClosed: Boolean = false,
    val recentSearches: List<String> = emptyList(),                     // newest first, at most 5
)
