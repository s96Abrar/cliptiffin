package app.cliptiffin.core

// The names are stored in the database. Renaming one loses data.

enum class Platform { YOUTUBE, FACEBOOK }
enum class MediaKind { VIDEO, AUDIO }
enum class DownloadKind { VIDEO, AUDIO, SPEECH }
enum class VideoQuality { BEST, P720, P480, DATA_SAVER }                // BEST = 1080, DATA_SAVER = 360
enum class JobType { VIDEO, AUDIO, TRANSCRIPT }
enum class JobState { QUEUED, RUNNING, DONE, FAILED, CANCELLED }
enum class JobStage { FETCHING, DOWNLOADING, FINISHING, TRANSCRIBING }
enum class MetaState { PENDING, BASIC, OK, FAILED }                     // BASIC = title and picture, no length yet
enum class WatchState { NOT_WATCHED, WATCHING, WATCHED }
enum class TranscriptSource { CAPTIONS, AUTO_CAPTIONS, SERVICE, IMPORTED }
enum class CleanupRule { OFF, DAYS_7 }
enum class ThemeChoice { SYSTEM, LIGHT, DARK }
enum class ServiceId { NONE, GROQ }
