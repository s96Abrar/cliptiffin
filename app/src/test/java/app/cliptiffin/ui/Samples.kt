package app.cliptiffin.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import coil3.ImageLoader
import coil3.SingletonImageLoader
import java.io.File
import kotlinx.coroutines.Dispatchers

/** Invented clips with drawn pictures. No real video, person or link. */
object Samples {
    /** Pictures load before the first frame, so a screenshot never catches a half-loaded screen. Call in @Before. */
    fun loadPicturesAtOnce() {
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
                .mainCoroutineContext(Dispatchers.Unconfined)
                .interceptorCoroutineContext(Dispatchers.Unconfined)
                .fetcherCoroutineContext(Dispatchers.Unconfined)
                .decoderCoroutineContext(Dispatchers.Unconfined)
                .build(),
        )
    }

    private fun picture(name: String): String {
        val file = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "$name.jpg")
        if (!file.exists()) file.writeBytes(checkNotNull(javaClass.getResource("/pictures/$name.jpg")).readBytes())
        return file.path
    }

    fun slots(video: SlotStatus = SlotStatus.EMPTY, audio: SlotStatus = SlotStatus.EMPTY, text: SlotStatus = SlotStatus.EMPTY, error: ErrorCode? = null) = listOf(
        Slot(JobType.VIDEO, video, error = error.takeIf { video == SlotStatus.FAILED }),
        Slot(JobType.AUDIO, audio, error = error.takeIf { audio == SlotStatus.FAILED }),
        Slot(JobType.TRANSCRIPT, text, error = error.takeIf { text == SlotStatus.FAILED }),
    )

    private fun row(
        id: Long, picture: String?, portrait: Boolean, title: String?, author: String?, seconds: Int?, platform: Platform,
        slots: List<Slot> = slots(), positionMs: Long = 0, state: WatchState = WatchState.NOT_WATCHED, meta: MetaState = MetaState.OK,
    ) = ClipRow(
        id = id, platform = platform, title = title, author = author, durationMs = seconds?.let { it * 1000L },
        thumbPath = picture?.let(::picture), thumbWidth = if (portrait) 360 else 640, thumbHeight = if (portrait) 640 else 360,
        averageColor = 0xFF44596A.toInt(), metaState = meta, savedAt = 0, watchState = state, positionMs = positionMs, slots = slots,
    )

    val biryani get() = row(1, "biryani", true, "One-pot chicken biryani, no oven", "Rina’s Kitchen", 84, Platform.FACEBOOK, slots(SlotStatus.STORED, text = SlotStatus.STORED))
    val ridge get() = row(2, "ridge", false, "Three days walking the ridge trail", "Slow Paths", 572, Platform.YOUTUBE, slots(SlotStatus.WORKING))
    val khichuri get() = row(3, "khichuri", true, "বৃষ্টির দিনের খিচুড়ি", "রিনার রান্নাঘর", 192, Platform.FACEBOOK)
    val redis get() = row(4, "redis", false, "Redis caching patterns you will actually use", "Dev Notes", 1086, Platform.YOUTUBE, slots(SlotStatus.STORED, SlotStatus.STORED, SlotStatus.STORED), 478_000, WatchState.WATCHING)
    val bike get() = row(5, "bike", true, "Fix a slipping bike chain", "Two Wheel Shed", 58, Platform.FACEBOOK, slots(SlotStatus.FAILED, error = ErrorCode.STORAGE_FULL), state = WatchState.WATCHING)
    val wheel get() = row(6, "wheel", false, "Centre clay in ten minutes", "Clay Corner", 600, Platform.YOUTUBE, slots(SlotStatus.STORED), 130_000, WatchState.WATCHING)
    val train get() = row(7, "train", false, "Night train through the hills", "Window Seat", 860, Platform.YOUTUBE, state = WatchState.WATCHING)
    val basil get() = row(8, "basil", true, "Repotting basil the easy way", "Green Corner", 130, Platform.FACEBOOK)
    val pending get() = row(9, null, false, null, null, null, Platform.FACEBOOK, meta = MetaState.PENDING)
    val arabic get() = row(10, "train", false, "رحلة القطار الليلي عبر الجبال", "مقعد النافذة", 3_900, Platform.YOUTUBE)
    val long get() = row(11, "ridge", false, "Donaudampfschifffahrtsgesellschaftskapitänsmütze: everything that nobody ever told you about very long names", "The Association of People With Extremely Long Channel Names", 36_125, Platform.YOUTUBE, slots(SlotStatus.STORED, SlotStatus.STORED, SlotStatus.STORED))

    /** S-09 with a quality chosen for YouTube and the default for Facebook; the engine last checked at the epoch. */
    val settings get() = app.cliptiffin.ui.settings.SettingsUiState(
        app.cliptiffin.data.Settings(qualityYouTube = app.cliptiffin.core.VideoQuality.P720),
        app.cliptiffin.ui.settings.EngineUiState("2026.12.12", 0),
        groqOn = false,
        app.cliptiffin.files.StorageUsage(1_800_000_000, 240_000_000, 21_000_000_000),
    )

    /** S-14: five stored files, one of them protected, one with a Bangla title, all from watched clips. */
    val storedFiles get() = listOf(
        storedFile(1, "Ridge walk in the morning", 412_000_000, MediaKind.VIDEO),
        storedFile(2, "Ridge walk in the morning", 38_000_000, MediaKind.AUDIO, protected = true),
        storedFile(3, "পাহাড়ের পথে সূর্যোদয়", 211_000_000, MediaKind.VIDEO),
        storedFile(4, "Repotting basil the easy way", 96_000_000, MediaKind.VIDEO),
        storedFile(5, "Night train, window seat", 18_000_000, MediaKind.AUDIO),
    )

    private fun storedFile(id: Long, title: String, size: Long, kind: MediaKind, protected: Boolean = false) = app.cliptiffin.data.StoredFileRow(
        mediaId = id, clipId = id, clipTitle = title, platform = Platform.YOUTUBE, savedAt = 0, thumbPath = null, kind = kind,
        sizeBytes = size, isProtected = protected, watchState = WatchState.WATCHED,
    )
}
