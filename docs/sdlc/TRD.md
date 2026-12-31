# TRD: ClipTiffin v1

Version: 0.3   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.3
Changelog: 0.3 full schema and signatures; queue rules, engine updates and certificates rewritten; library export and import; preview builds; CI and test seams · 0.2 new name; online transcripts replace on-device speech; watching status; storage cleanup; emulator testing · 0.1 first version

Marks: **[checked]** was verified on 2026-12-28 in the library's source or binary, in an official document, or by running it. **[spike]** must be proven on an emulator or phone before code relies on it.

Where this file and another disagree: this file wins for data, signatures, commands and rules. The design brief wins for looks and words.

## 1. Architecture

**Native Android app with no backend.** Everything stays on the phone, except the sound sent for a transcript after consent.

```mermaid
flowchart LR
  FB[Facebook / YouTube app] -- share text --> SR[ShareReceiverActivity]
  SR --> LP[LinkParser] --> CR[(Room DB)]
  CR --> UI[Compose UI]
  CR --> DW[DetailsWorker]
  DW --> OE[YouTube oEmbed]
  DW --> EN
  UI --> JR[JobRepository] --> QW[QueueWorker] --> RU[JobRunner]
  RU --> EN[YtDlpEngine behind EngineGate]
  RU --> MP[MediaPublisher and MediaJoiner] --> MS[(Gallery or private files)]
  RU --> TS[Groq, after consent]
  EU[EngineUpdater] --> EN
  UI --> SO[ShareOut] --> WA[WhatsApp / Facebook / other]
```

There is no first-party server. Row-level security, WAF, DDoS plan, authorization tests and pinning of own hosts do not apply.

## 2. Stack

### 2.1 Versions
Put these in `gradle/libs.versions.toml`. This exact set was built together on 2026-12-28: debug APK, minified release APK (20.6 MB, arm64), Robolectric, Roborazzi, Room with FTS4, Kover and the device-test APK **[checked]**.

| Part | Version |
|---|---|
| JDK | **21** to run Gradle and all tests; Java and Kotlin bytecode target **17**. Robolectric needs Java 21 for API 36 |
| Gradle / Android Gradle Plugin | 9.6.0 / 9.5.3 |
| Kotlin / KSP | 2.5.0 / 2.3.16 |
| Compose BOM / Material 3 | 2026.12.00 / 1.5.0 |
| core-ktx | 1.20.0 |
| Room | 2.8.5 |
| WorkManager | 2.12.0 |
| Navigation Compose | 2.10.2 |
| Lifecycle / Activity | 2.11.1 / 1.13.1 |
| DataStore Preferences | 1.3.0 |
| Coil 3 (`coil-compose`; no network module) | 3.7.0 |
| OkHttp / mockwebserver3 / okhttp-tls (the last two: tests only) | 5.5.1 |
| kotlinx-serialization-json / coroutines | 1.13.0 / 1.11.0 |
| `io.github.junkfood02.youtubedl-android:library` (never `ffmpeg`, §8.4) | 0.18.1 |
| Robolectric / Roborazzi | 4.18.1 / 1.84.0 |
| Turbine / Truth / JUnit | 1.2.1 / 1.4.5 / 4.13.2 |
| androidx.test core, runner, rules / ext junit | 1.7.0 / 1.3.0 |
| Compose `ui-test-junit4`, `ui-test-junit4-accessibility` | from the BOM |
| Kover | 0.9.11 |

AGP 9 compiles Kotlin itself: do **not** apply `org.jetbrains.kotlin.android`. Apply the Compose compiler, serialization, KSP, Roborazzi and Kover plugins.

**Dependency verification.** `gradle/verification-metadata.xml` holds a SHA-256 for every artifact. `gradle-wrapper.properties` holds `distributionSha256Sum`. A build with a changed hash fails.

### 2.2 Android settings
| Setting | Value | Why |
|---|---|---|
| namespace | `app.cliptiffin` | |
| minSdk / targetSdk | 29 / 36 | MediaStore writing needs no storage permission from 29 |
| compileSdk | `compileSdk { version = release(37) { minorApiLevel = 2 } }` | The libraries demand it **[checked]** |
| ABIs | release and preview `arm64-v8a`; debug adds `x86_64`; `-PsmokeAbi=x86_64` builds preview for `x86_64` only | Size; emulator |
| `packaging.jniLibs.useLegacyPackaging` | `true` | The engine runs its programs from the extracted native library folder |
| R8 | On for release and preview, with resource shrinking. Keep rules for `com.yausername.**`, `com.fasterxml.jackson.**` and the zip fields of Commons Compress; the names of everything that goes into a saved state stay (`app/proguard-rules.pro`); `-dontwarn java.beans.**`, `-dontwarn org.w3c.dom.**` | **[checked]** |

| Build type | Application id | Signed with | Use |
|---|---|---|---|
| `debug` | `app.cliptiffin.debug` | Android's debug key | Development and device tests |
| `preview` | `app.cliptiffin.preview`, name "ClipTiffin Preview" | The committed preview key | Trying the app on a phone. `initWith(release)`, not debuggable |
| `release` | `app.cliptiffin` | The owner's key, outside the repository | Real releases |

`versionCode` = `git rev-list --count HEAD`; `versionName` comes from `version.txt`. Details: `docs/release/release-plan.md`.

### 2.3 Modules and packages
One Gradle module, `:app`. No native code of our own.

```
app/src/main/java/app/cliptiffin/
  ClipTiffinApp.kt          Application; creates AppContainer
  AppContainer.kt           manual dependency injection (ADR-3)
  MainActivity.kt           navigation host
  core/                     Outcome, AppError, Clock, AppDispatchers, NetworkMonitor, enums
  link/                     LinkParser, SharedTitle, TitleCleaner, LinkResolver, OEmbedClient
  watch/                    nextWatchState, shouldAskFinished
  data/db/                  entities, DAOs, ClipTiffinDatabase
  data/                     repositories, Settings, LibraryTransfer
  engine/                   VideoEngine, YtDlpEngine, YtDlpCommands, YtDlpErrorMapper, FormatSizes, Redactor,
                            EngineGate, EngineProgram, EngineDetails, DownloadOutput,
                            EngineReleases, EngineUpdater, ReleaseVerifier, CaBundle
  files/                    MediaJoiner, MediaPublisher, MediaTarget, FileNames, WorkDirs, CleanupPolicy,
                            Cleanup (with CleanupWorker), Documents, StartupRecovery, Thumbnails, AppWiper
  jobs/                     JobRepository, QueueScheduler, QueueWorker, QueueWakeWorker, JobRunner, DetailsWorker, QueueNotifier
  transcript/               CaptionParser, TranscriptExporter, TranscriptImporter, TranscriptJob,
                            GroqTranscriptService, ServiceKeyStore, KeyCipher
  share/                    ShareReceiverActivity, SaveCopiedActivity, ShareOut, OpenOutside
  ui/theme/  ui/components/  ui/nav/  ui/save/  ui/library/  ui/clip/  ui/transcript/
  ui/downloads/  ui/search/  ui/settings/  ui/storage/  ui/firstrun/  ui/shareout/
app/src/test/               JVM tests (JUnit, Robolectric, Roborazzi)
app/src/androidTest/        emulator tests
app/src/main/assets/cacert.pem
app/schemas/                exported Room schema, committed
```

Rules
- `ui` never touches a DAO, a file or the engine.
- Pure Kotlin, no `android.*` import: `core` (except NetworkMonitor's implementation), `watch`, `LinkParser`, `SharedTitle`, `TitleCleaner`, `YtDlpCommands`, `YtDlpErrorMapper`, `FormatSizes`, `Redactor`, `ReleaseVerifier`, `FileNames`, `CleanupPolicy`, `CaptionParser`, `TranscriptExporter`, `TranscriptImporter`.
- Workers get their objects from `(applicationContext as ClipTiffinApp).container`.
- `ClipTiffinApp` is WorkManager's `Configuration.Provider` for one reason: an `initializationExceptionHandler`. WorkManager writes to its own database at every start; on a full phone that fails, and without a listener it ends the app a second after it opened. Its own initializer is taken out of the manifest, and `ClipTiffinApp.onCreate` asks for the instance instead, so planned work comes back after a force stop as before.
- **A full phone never ends the app.** Work in the app's scope is covered by `whenNotStored` (`core/PhoneFull.kt`). Work started in a `viewModelScope` that writes needs `launch(appScope.failures)`. Noting that a file was played or a clip opened is skipped when it can't be stored; the other app still opens.

## 3. Data model

Room database `cliptiffin.db`, `exportSchema = true`, version 1. All times are epoch milliseconds. Enums are stored by name.

**Version 1 is complete.** It holds everything phases 3 to 10 need. Changing an entity needs the owner's agreement, a new version, a migration and TC-MIG-1. This code was compiled and run with Room 2.8.5 **[checked]**.

### 3.1 Entities (`data/db/`)
```kotlin
@Entity(
    tableName = "clip",
    indices = [Index("media_key", unique = true), Index("deleted_at", "watch_state", "saved_at"), Index("meta_state")],
)
data class ClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "media_key") val mediaKey: String,                 // yt:… , fb:… , or fbshare:… until resolved
    val platform: Platform,
    @ColumnInfo(name = "canonical_url") val canonicalUrl: String,         // the only address the engine may receive
    @ColumnInfo(name = "original_url") val originalUrl: String,           // as shared; opens Facebook
    @ColumnInfo(name = "needs_resolve") val needsResolve: Boolean,
    val title: String? = null,                                            // cleaned site title, or the owner's own
    @ColumnInfo(name = "title_edited", defaultValue = "0") val titleEdited: Boolean = false,
    @ColumnInfo(name = "shared_title") val sharedTitle: String? = null,   // words that came with the link; shown until title exists
    val author: String? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    @ColumnInfo(name = "thumb_path") val thumbPath: String? = null,       // relative to filesDir
    @ColumnInfo(name = "thumb_width") val thumbWidth: Int? = null,
    @ColumnInfo(name = "thumb_height") val thumbHeight: Int? = null,
    @ColumnInfo(name = "average_color") val averageColor: Int? = null,    // ARGB, from the thumbnail scaled to 1×1
    @ColumnInfo(name = "sizes_json") val sizesJson: String? = null,       // {"P720":12345678,…}; known sizes only
    @ColumnInfo(name = "meta_state", defaultValue = "PENDING") val metaState: MetaState = MetaState.PENDING,
    @ColumnInfo(name = "meta_error") val metaError: ErrorCode? = null,
    @ColumnInfo(name = "meta_attempts", defaultValue = "0") val metaAttempts: Int = 0,
    @ColumnInfo(name = "meta_checked_at") val metaCheckedAt: Long? = null,
    @ColumnInfo(name = "saved_at") val savedAt: Long,                     // updated when shared again
    @ColumnInfo(name = "watch_state", defaultValue = "NOT_WATCHED") val watchState: WatchState = WatchState.NOT_WATCHED,
    @ColumnInfo(name = "watched_at") val watchedAt: Long? = null,         // set with WATCHED, null otherwise
    @ColumnInfo(name = "last_opened_at") val lastOpenedAt: Long? = null,  // orders the Continue row
    @ColumnInfo(name = "position_ms", defaultValue = "0") val positionMs: Long = 0,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,         // hidden, Undo still possible
)

@Entity(
    tableName = "media_file",
    foreignKeys = [ForeignKey(ClipEntity::class, ["id"], ["clip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("clip_id", "kind", unique = true), Index("deleted_at")],
)
data class MediaFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    val kind: MediaKind,
    val uri: String,                                                      // content://… or file:// inside filesDir/media
    @ColumnInfo(name = "in_gallery") val inGallery: Boolean,
    val mime: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    val height: Int? = null,                                              // the shorter side in pixels; null for audio
    @ColumnInfo(name = "is_protected", defaultValue = "0") val isProtected: Boolean = false,  // clean-up skips it
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,         // hidden, Undo still possible
)

@Entity(
    tableName = "job",
    foreignKeys = [ForeignKey(ClipEntity::class, ["id"], ["clip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("clip_id", "type", unique = true), Index("state", "created_at")],
)
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    val type: JobType,
    val state: JobState,
    val quality: VideoQuality? = null,                                    // VIDEO only
    val stage: JobStage? = null,                                          // RUNNING only
    @ColumnInfo(defaultValue = "0") val attempts: Int = 0,                // starts that ended in an AUTO error
    @ColumnInfo(defaultValue = "0") val interruptions: Int = 0,           // times the process died while RUNNING
    @ColumnInfo(name = "engine_retried", defaultValue = "0") val engineRetried: Boolean = false,
    @ColumnInfo(name = "needs_media", defaultValue = "1") val needsMedia: Boolean = true, // false: captions only, any network
    @ColumnInfo(name = "allow_metered", defaultValue = "0") val allowMetered: Boolean = false, // "Use mobile data" for this item
    @ColumnInfo(name = "then_share", defaultValue = "0") val thenShare: Boolean = false, // offer Share when done
    @ColumnInfo(name = "not_before", defaultValue = "0") val notBefore: Long = 0,        // wait after a failure
    @ColumnInfo(name = "retry_at") val retryAt: Long? = null,             // shown as "Try again after …"
    @ColumnInfo(name = "error_code") val errorCode: ErrorCode? = null,
    @ColumnInfo(name = "bytes_needed") val bytesNeeded: Long? = null,     // STORAGE_FULL only
    @ColumnInfo(name = "output_uri") val outputUri: String? = null,       // unfinished output, saved before the first byte
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "transcript",
    foreignKeys = [ForeignKey(ClipEntity::class, ["id"], ["clip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("clip_id", unique = true)],
)
data class TranscriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    val language: String? = null,
    val source: TranscriptSource,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "transcript_segment",
    foreignKeys = [ForeignKey(TranscriptEntity::class, ["id"], ["transcript_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("transcript_id", "idx", unique = true)],
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "transcript_id") val transcriptId: Long,
    val idx: Int,                                                         // 0, 1, 2 …
    @ColumnInfo(name = "start_ms") val startMs: Long,                     // -1 when the time is unknown
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,                                                     // never contains a line break
)

@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = [FTS_TOKENCHARS])
@Entity(tableName = "clip_fts")
data class ClipFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,              // = clip.id
    val title: String,
    val author: String,
    val body: String,                                                     // segment texts in idx order, joined with \n
)

@Entity(tableName = "file_trash")
data class TrashEntity(
    @PrimaryKey val uri: String,                                          // file still to be deleted from the phone
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Database(
    entities = [ClipEntity::class, MediaFileEntity::class, JobEntity::class, TranscriptEntity::class,
        SegmentEntity::class, ClipFtsEntity::class, TrashEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ClipTiffinDatabase : RoomDatabase()
```

`FTS_TOKENCHARS` is a `const val` equal to `"tokenchars="` followed by the one line in `docs/testing/fixtures/fts-tokenchars.txt`: 224 vowel signs and marks of the Indian scripts, plus the two joiners. Without it, Bangla words are cut at every vowel sign **[checked]**. Arabic vowel marks and the stretching line are taken out of the index and of the typed words instead (`searchable`), because most people type without them; the transcript and the title keep them.

### 3.2 Rules for the tables
| ID | Table | Rules |
|---|---|---|
| DATA-1 | `clip` | Every query that shows clips has `deleted_at IS NULL`. Shown title: `title`, else `shared_title`, else the fallback in design brief S-01 |
| DATA-2 | `media_file` | One row per clip and kind. Every query that shows files has `deleted_at IS NULL`. A new download of the same kind replaces the row; the old uri goes to `file_trash` in the same transaction |
| DATA-3 | `job` | **One row per clip and type.** Asking again reuses the row: state `QUEUED`, all counters and errors cleared, new `created_at`. If the state is `QUEUED` or `RUNNING`, nothing changes and the answer is `AlreadyActive`. If the quality differs from last time, the work folder is emptied first: `JobRunner` writes the quality into a file `quality` in the folder and compares it when the job starts. Progress is never stored |
| DATA-4, 5 | `transcript`, `transcript_segment` | One transcript per clip. Replacing deletes the old rows in the same transaction. Line breaks inside a segment become spaces |
| DATA-6 | `clip_fts` | Written by the repositories in the same transaction as the clip or transcript, not by triggers. `title` holds the shown title or `""`. `author` or `""`. All three columns, and every search, use one spelling: Unicode NFC, without U+200C and U+200D. Keyboards write য় as one character or as two, and one would not find the other **[checked]**. A deleted clip's row is removed when the clip is purged |
| DATA-7 | Settings | DataStore, §3.4 |
| DATA-8 | Transcript key | Own DataStore file `service_key.preferences_pb`, sealed with an Android Keystore AES-GCM key |
| DATA-9 | `file_trash` | Files that must still be deleted from the phone after their clip, or the row pointing at them, is gone (a deleted clip, a file replaced by a new download, an unfinished output). A single removed file isn't put here: it keeps its row until the file is gone (§3.3). Filled in the same transaction that removes the row; a row leaves when its file is gone. `StartupRecovery` empties it, so a crash can't leave a forgotten video in the gallery. Besides addresses it holds two short names, which `PrivateTarget.delete` understands: `thumbs/<clipId>.jpg` (in `filesDir`) and `export/<clipId>` (in `cacheDir`) |

### 3.3 Saving, deleting and undoing
- **Save.** One transaction: insert the clip if `media_key` is new. If it exists, set `saved_at = now` and return `AlreadySaved`. If the existing row has `deleted_at` set, clear it, set `saved_at = now`, keep its files and transcript, and return `Saved`.
- **Delete a clip.** Set `deleted_at = now`, after cancelling its active jobs. Undo clears it. `purgeDeleted(now)` runs 10 s later and at start. In one transaction: select clips with `deleted_at <= now - 10_000`, put their file uris, unfinished outputs, picture and export folder in `file_trash`, delete their `clip_fts` rows, then delete the clips **with the same condition**. Only after the transaction are files deleted.
- **Remove a file.** Set `media_file.deleted_at = now`; Undo clears it and counts as a use, so clean-up doesn't take the file again at once. `purgeRemoved(now)` runs 10 s later and at start: **first the file, then its row.** A file that can't be deleted gets its row back in the list and is named in the answer, so nothing on the phone is forgotten and nothing is claimed that isn't true. The clip, its status and its transcript stay. On a phone so full that not even `deleted_at` can be written, `removeAtOnce` deletes the file straight away, without Undo.
- **Rename.** `rename(id, "text")` sets `title` and `title_edited = 1`. Fetched details then never change the title. `rename(id, null)` sets `title_edited = 0`, `title = NULL`, `meta_state = PENDING`, so the site's title is fetched again.
- **Merge** (a Facebook link resolves to a clip that exists already). Keep the clip with the smaller id. Copy the newer `saved_at`; take `shared_title` and an edited title where it has none; clear its `deleted_at`. Move the other clip's files, jobs and transcript. Where both have one of the same kind, keep the older clip's and send the other file to `file_trash`. Two exceptions, so that nothing the owner did is lost: a hidden file gives way to one that is there, and a job that has ended gives way to one that is waiting or running, unless the older clip already had that file or transcript before the merge. Keep the further watching status with its `watched_at`, and the later `last_opened_at`. Delete the other clip. All in one transaction. A clip that is itself deleted is never resolved or merged.

### 3.4 Settings
DataStore file `settings.preferences_pb`. Type and defaults: `data class Settings` in §5. A damaged file gives the defaults. Key names equal the property names. `recentSearches` is a JSON list. `pendingFinish` is stored as two keys, `pendingFinishClipId` and `openedOutsideAt`.

### 3.5 Files
| What | Where | Removed by |
|---|---|---|
| Work in progress | `cacheDir/work/<jobId>/` | The end of the job, whatever it is. **A folder exists only for a `QUEUED` or `RUNNING` job**; `removeLeftovers` runs after every change to the queue and at start |
| Finished, gallery on | MediaStore `Movies/ClipTiffin`, `Music/ClipTiffin` | Remove file, delete clip, clean-up |
| Finished, gallery off | `filesDir/media/` | Same |
| Thumbnails | `filesDir/thumbs/<clipId>-<hash>.jpg` (a new picture gets a new name, so the screen never shows the old one) | Purge of the clip; files without a clip at start |
| Text files made for sharing | `cacheDir/export/<clipId>/` | Purge of the clip; older than a day at start |
| Engine | `noBackupFilesDir/youtubedl-android/` | Delete everything |

**Android backup and device transfer are off**: `android:allowBackup="false"`, and `dataExtractionRules` that exclude everything under both `cloud-backup` and `device-transfer`. The library moves only through the owner's own export (§9C).

## 4. Network contract

The app talks to these hosts only. Every address is HTTPS. `usesCleartextTraffic="false"`.

| ID | Who asks | Hosts | When | What is sent |
|---|---|---|---|---|
| NET-1 | App (OkHttp) | `www.youtube.com/oembed` only, `i.ytimg.com` | Details and picture of a YouTube clip | The clip's link |
| NET-2 | App (OkHttp) | `www.facebook.com`, `m.facebook.com`, `web.facebook.com`, `facebook.com`, `fb.watch`, `*.fbcdn.net` (pictures) | Resolving a share link; picture | The link |
| NET-3 | Engine | `*.youtube.com`, `*.googlevideo.com`, `*.ytimg.com`, `youtubei.googleapis.com`, `*.facebook.com`, `*.fbcdn.net` | Details, download, captions | The clip's canonical link |
| NET-4 | App (OkHttp) | `api.github.com`, `github.com`, `release-assets.githubusercontent.com`, `objects.githubusercontent.com` | Engine update | Nothing personal |
| NET-5 | App (OkHttp) | `api.groq.com` | Key check after the owner taps Paste; transcript after consent | The key, in the `Authorization` header only; the sound of that clip, always named `audio.m4a`; the language |

Every host sees the phone's IP address. The engine's list is confirmed in SP-1 (step P5.8), which must also look for `www.google.com`: the engine tried it once in the lab, probably because YouTube sends unusual traffic there; adding a host needs the owner's agreement and a change here. `config/allowed-hosts.txt` repeats this list for TC-SEC-5.

The engine is a separate program. It ignores Android's proxy, trust store and cleartext setting **[checked]**. That is why it gets its own certificates (§8.3), and why TC-SEC-5 captures packets instead of using a proxy.

## 5. Core contracts

Implement these exactly: names, parameters, types. Tests are written against them. All of it was compiled together **[checked]**. Functions of a `class` or `object` are shown without a body; the phase that owns the package writes it. A constructor parameter may be a `private val`. Private helpers are free.

```kotlin
// core/Outcome.kt, core/AppError.kt
sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Err(val error: AppError) : Outcome<Nothing>
}
data class AppError(
    val code: ErrorCode,
    val detail: String? = null,       // redacted text for "Copy details"; never stored
    val retryAtMs: Long? = null,      // when "Try again" becomes useful
    val bytesNeeded: Long? = null,    // STORAGE_FULL: how much more space is needed
)
enum class RetryPolicy { AUTO, LATER, AFTER_FIX, UPDATE_ENGINE, MANUAL, NEVER }

enum class ErrorCode(val retry: RetryPolicy) {
    NO_LINK(RetryPolicy.NEVER), UNSUPPORTED_SITE(RetryPolicy.NEVER), NOT_A_VIDEO(RetryPolicy.NEVER),
    OFFLINE(RetryPolicy.AUTO), LOGIN_REQUIRED(RetryPolicy.NEVER), PRIVATE_OR_REMOVED(RetryPolicy.NEVER),
    AGE_RESTRICTED(RetryPolicy.NEVER), GEO_BLOCKED(RetryPolicy.NEVER), BOT_CHECK(RetryPolicy.LATER),
    RATE_LIMITED(RetryPolicy.LATER), LIVE_NOT_SUPPORTED(RetryPolicy.LATER),
    FORMAT_UNAVAILABLE(RetryPolicy.UPDATE_ENGINE), EXTRACTOR_OUTDATED(RetryPolicy.UPDATE_ENGINE),
    ENGINE_NOT_READY(RetryPolicy.MANUAL), STORAGE_FULL(RetryPolicy.AFTER_FIX), MERGE_FAILED(RetryPolicy.MANUAL),
    SERVICE_KEY_NEEDED(RetryPolicy.AFTER_FIX), SERVICE_KEY_REJECTED(RetryPolicy.AFTER_FIX),
    SERVICE_LIMIT(RetryPolicy.LATER), TOO_LONG(RetryPolicy.NEVER), NO_SPEECH(RetryPolicy.NEVER),
    TRANSCRIBE_FAILED(RetryPolicy.MANUAL), BAD_FILE(RetryPolicy.NEVER), BAD_LIBRARY_FILE(RetryPolicy.NEVER),
    DELETE_FAILED(RetryPolicy.MANUAL), CANCELLED(RetryPolicy.MANUAL), UNKNOWN(RetryPolicy.MANUAL)
}

// core/Clock.kt, core/AppDispatchers.kt, core/NetworkMonitor.kt
interface Clock { fun now(): Long }                                     // epoch milliseconds
class AppDispatchers(val main: CoroutineDispatcher, val io: CoroutineDispatcher, val default: CoroutineDispatcher)
enum class NetworkState { OFFLINE, METERED, UNMETERED }
interface NetworkMonitor { val state: StateFlow<NetworkState> }

// core/Types.kt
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
```
```kotlin
// link/ : pure Kotlin, except LinkResolver and OEmbedClient, which use OkHttp
data class ParsedLink(
    val platform: Platform, val mediaKey: String, val canonicalUrl: String,
    val originalUrl: String, val needsResolve: Boolean,
)
object LinkParser { fun parse(sharedText: String): Outcome<ParsedLink> }
object SharedTitle { fun from(subject: String?, sharedText: String): String? }
object TitleCleaner { fun clean(platform: Platform, title: String?, author: String?, description: String?): String? }
class LinkResolver(client: OkHttpClient, dispatchers: AppDispatchers) {
    suspend fun resolve(link: ParsedLink): Outcome<ParsedLink>
}
data class BasicDetails(val title: String?, val author: String?, val thumbnailUrl: String?)
class OEmbedClient(client: OkHttpClient, dispatchers: AppDispatchers) {
    suspend fun fetch(canonicalUrl: String): Outcome<BasicDetails>      // YouTube only
}
```
```kotlin
// engine/VideoEngine.kt
interface VideoEngine {
    suspend fun details(url: String): Outcome<ClipDetails>
    suspend fun download(req: DownloadRequest, onProgress: (EngineProgress) -> Unit): Outcome<DownloadedMedia>
    suspend fun captions(url: String, languages: List<String>, workDir: File): Outcome<CaptionFile?>
    suspend fun version(): Outcome<String>                              // what `--version` prints, never a stored value
}
data class ClipDetails(
    val id: String, val title: String?, val author: String?, val description: String?, val durationMs: Long?,
    val thumbnailUrl: String?, val isLive: Boolean, val sizes: Map<VideoQuality, Long>,   // only known sizes
)
data class DownloadRequest(
    val jobId: Long, val url: String, val platform: Platform, val kind: DownloadKind,
    val quality: VideoQuality?, val workDir: File,
)
data class DownloadedMedia(val video: File?, val audio: File?)          // raw files, not joined
data class EngineProgress(val percent: Int?, val stage: JobStage)       // null = not known yet
data class CaptionFile(val file: File, val language: String, val automatic: Boolean)

// engine/YtDlpCommands.kt, YtDlpErrorMapper.kt, FormatSizes.kt, Redactor.kt : pure Kotlin
object YtDlpCommands {
    fun details(): List<String>
    fun download(req: DownloadRequest): List<String>
    fun captions(pass: CaptionPass, languages: List<String>, workDir: File): List<String>
}
enum class CaptionPass { HUMAN, AUTOMATIC, HUMAN_ANY }                 // tried in this order, see §8.2
object YtDlpErrorMapper { fun map(stderr: String): ErrorCode }
data class FormatInfo(val id: String, val ext: String, val vcodec: String?, val acodec: String?,
                      val width: Int?, val height: Int?, val bytes: Long?, val channels: Int? = null)
object FormatSizes { fun estimate(platform: Platform, formats: List<FormatInfo>): Map<VideoQuality, Long> }
object Redactor { fun redact(text: String): String }

// engine/EngineProgram.kt: the only file that touches the library. All functions block; on failure they throw EngineFailure
interface EngineProgram {
    val folder: File                                                    // holds the engine file yt-dlp
    fun prepare()
    fun restoreBundled()
    fun forgetUnpacked()
    fun run(options: List<String>, url: String? = null, onLine: ((String) -> Unit)? = null): String
}

// engine/EngineGate.kt, EngineUpdater.kt, ReleaseVerifier.kt, CaBundle.kt
class EngineGate {
    suspend fun <T> details(block: suspend () -> T): T                  // one details or captions call at a time
    suspend fun <T> download(block: suspend () -> T): T                 // one download at a time
    suspend fun <T> exclusive(block: suspend () -> T): T                // takes both, download first
    suspend fun <T> exclusiveOrSkip(block: suspend () -> T): T?         // null when either is busy
}
data class EngineStatus(val version: String?, val lastCheckedAt: Long?, val lastCheckOk: Boolean, val updating: Boolean)
sealed interface EngineUpdateResult {
    data class Updated(val version: String) : EngineUpdateResult
    data object UpToDate : EngineUpdateResult
    data class Failed(val error: AppError) : EngineUpdateResult         // the engine before it is still in use
}
interface EngineUpdater {
    val status: StateFlow<EngineStatus>
    suspend fun ensureReady(): Outcome<Unit>                            // before every engine call
    suspend fun update(force: Boolean): EngineUpdateResult              // force: "Check now", or a site broke
}
object ReleaseVerifier {
    fun verify(sums: ByteArray, signature: ByteArray): Boolean
    fun sha256For(sums: ByteArray, fileName: String): String?
    fun compareVersions(a: String, b: String): Int
}
interface CaBundle { fun install(): Boolean }                           // false: the engine must not run
```
```kotlin
// files/
data class JoinedMedia(val durationMs: Long, val height: Int?, val hasAudio: Boolean)   // height = shorter side
interface MediaJoiner {
    /** Copies samples without re-encoding. [out] is open for reading and writing. */
    suspend fun join(video: File?, audio: File?, out: FileDescriptor): Outcome<JoinedMedia>
    suspend fun sound(from: FileDescriptor, out: FileDescriptor): Outcome<JoinedMedia>   // the sound of a stored file, for a transcript
}
interface MediaTarget {                                                 // GalleryTarget, PrivateTarget, FakeTarget
    suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String   // returns the uri
    suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T
    suspend fun <T> read(uri: String, block: suspend (FileDescriptor) -> T): T?          // null when it is gone
    suspend fun finish(uri: String): Long                               // makes it visible, returns the size in bytes
    suspend fun delete(uri: String): Boolean                            // true also when it is already gone
    suspend fun exists(uri: String): Boolean
    suspend fun pendingUris(): List<String>
    suspend fun allUris(): List<String>                                 // finished ones, of this installation; for "Delete everything"
}
data class StoredMedia(val uri: String, val mime: String, val sizeBytes: Long, val height: Int?, val durationMs: Long?)
class MediaPublisher(db: ClipTiffinDatabase, joiner: MediaJoiner, gallery: MediaTarget, private: MediaTarget, freeSpace: FreeSpace, clock: Clock) {
    /** `CANCELLED` when the job was cancelled meanwhile. */
    suspend fun publish(jobId: Long, clipId: Long, kind: MediaKind, media: DownloadedMedia, inGallery: Boolean): Outcome<StoredMedia>
}
object FileNames { fun forMedia(title: String?, siteId: String, extension: String): String }   // siteId "": no brackets, for a text
class WorkDirs(root: File) {
    fun dirFor(jobId: Long): File
    fun clear(jobId: Long)
    fun bytesOf(jobId: Long): Long                                      // what a stopped download has already
    fun jobIds(): Set<Long>
    fun clearOrphans(activeJobIds: Set<Long>, olderThan: Long)
}
interface FreeSpace { fun bytes(): Long }
data class StorageUsage(val videoBytes: Long, val audioBytes: Long, val freeBytes: Long)
data class StoredFile(
    val mediaId: Long, val clipId: Long, val sizeBytes: Long, val isProtected: Boolean, val lastUsedAt: Long,
    val watchState: WatchState, val watchedAt: Long?, val hasActiveJob: Boolean,
)
object CleanupPolicy {
    /** Automatic rule. [enabledAt]: files watched before it are left alone; 0 means no such limit. */
    fun removable(files: List<StoredFile>, rule: CleanupRule, enabledAt: Long, now: Long): List<StoredFile>
    /** The button "Remove files from watched clips". */
    fun removableByHand(files: List<StoredFile>): List<StoredFile>
    /** False: the clock went back, or more than 3 days passed since the last daily run. That run removes nothing. */
    fun clockIsSteady(lastRunAt: Long, now: Long): Boolean
}
class Cleanup(media: MediaRepository, settings: SettingsRepository, clock: Clock, daily: DailyCleanup) {
    suspend fun alreadyQualify(): List<StoredFile>                      // when the switch is turned on: ask first if there are any
    suspend fun switchOn(alsoOlder: Boolean)
    suspend fun switchOff()
    suspend fun run()                                                   // CleanupWorker, once a day
}
interface DailyCleanup { fun start(); fun stop() }                      // WorkManagerCleanup
sealed interface Written<out T> { data class Complete<T>(val value: T); data object NotAtAll; data object Partly }
/** Export and "Save as": a document that couldn't be written completely is deleted again; `Partly` when that is impossible. */
suspend fun <T : Any> ContentResolver.writeDocument(to: Uri, write: suspend (OutputStream) -> T): Written<T>
class StartupRecovery(
    db: ClipTiffinDatabase, clips: ClipRepository, media: MediaRepository, workDirs: WorkDirs, gallery: MediaTarget,
    private: MediaTarget, filesDir: File, cacheDir: File, dispatchers: AppDispatchers, clock: Clock,
) {
    suspend fun run()                                                   // only while holding the queue mutex
}
```
```kotlin
// jobs/
data class DownloadItem(
    val jobId: Long, val clipId: Long, val clipTitle: String, val thumbPath: String?, val platform: Platform, val type: JobType,
    val state: JobState, val stage: JobStage?, val quality: VideoQuality?,
    val waitingForWifi: Boolean,                                        // QUEUED and only allowed on Wi-Fi. Show it only with wifiOnly on mobile data
    val error: AppError?, val updatedAt: Long,
)
sealed interface EnqueueResult {
    data class Added(val jobId: Long) : EnqueueResult
    data class AlreadyActive(val jobId: Long) : EnqueueResult
}
fun interface JobCanceller { fun cancel(jobId: Long) }                  // JobRunner; a stand-in until phase 6 and in tests
class JobRepository(db: ClipTiffinDatabase, scheduler: QueueScheduler, runner: JobCanceller, clock: Clock) {
    fun observe(): Flow<List<DownloadItem>>
    suspend fun enqueue(clipId: Long, type: JobType, quality: VideoQuality? = null, thenShare: Boolean = false): EnqueueResult
    suspend fun enqueueAll(clipIds: List<Long>, type: JobType): Int     // returns how many were added
    suspend fun cancel(jobId: Long)
    suspend fun retry(jobId: Long)
    suspend fun useMobileData(jobId: Long)
    suspend fun requeueOutdated(): Int                                  // after a new engine is installed
    suspend fun cancelAll()
}
fun interface QueueScheduler { suspend fun schedule() }                     // the only code that enqueues queue work
class DownloadQueue(works: QueueWorks, network: NetworkMonitor, runner: JobRunner, recovery: suspend () -> Unit) : QueueScheduler, JobCanceller, QueueStopper {
    suspend fun work(onDue: () -> Unit)                                 // QueueWorker; holds the queue's lock
    suspend fun appInFront()                                            // cancelled when the app leaves the screen
    suspend fun <T> whileStopped(block: suspend () -> T): T             // QueueStopper, for "Delete everything": stops the run, waits up to 15 s
    suspend fun removeLeftovers()
}
interface QueueWorks { suspend fun schedule(); suspend fun askLater() } // WorkManagerQueue: the only code that enqueues queue work
class JobRunner(
    db: ClipTiffinDatabase, clips: ClipRepository, media: MediaRepository, moved: MovedClips, engine: VideoEngine,
    resolver: LinkResolver, updater: EngineUpdater, publisher: MediaPublisher, transcripts: TranscriptJob, workDirs: WorkDirs, network: NetworkMonitor,
    settings: SettingsRepository, freeSpace: FreeSpace, dispatchers: AppDispatchers, clock: Clock,
    onEnded: suspend (JobEnd) -> Unit,                                  // DownloadNews
) : JobCanceller {
    val progress: StateFlow<Map<Long, EngineProgress>>                  // in memory only
    val details: StateFlow<Map<Long, String>>                           // for "Copy details": redacted, in memory only
    suspend fun hasDue(): Boolean
    suspend fun runEligible()                                           // loops until no job may run now
    suspend fun removeLeftovers()                                       // work folders of jobs that ended
    override fun cancel(jobId: Long)                                    // cancels that job's coroutine, not the worker
}
fun Flow<Map<Long, EngineProgress>>.slowJobs(): Flow<Set<Long>>         // nothing new for 20 s
interface QueueNotifier {                                               // AndroidQueueNotifier
    fun foregroundInfo(running: DownloadItem?, percent: Int?, waiting: Int): ForegroundInfo
    fun progress(running: DownloadItem?, percent: Int?, waiting: Int)
    fun clearProgress()
    fun finished(clipId: Long, title: String?, type: JobType, offerShare: Boolean)
    fun failed(clipId: Long, title: String?, platform: Platform, error: AppError)
}
```
```kotlin
// transcript/ : the four objects are pure Kotlin
data class Segment(val startMs: Long, val endMs: Long, val text: String)
object CaptionParser { fun parse(content: String, extension: String, automatic: Boolean): List<Segment> }
object TranscriptExporter {
    fun toTxt(segments: List<Segment>, withTimes: Boolean): String
    fun toSrt(segments: List<Segment>): String
}
object TranscriptImporter {
    fun read(input: InputStream, fileName: String?): Outcome<List<Segment>>   // blocks; stops at 2 MB
    fun parse(content: String, fileName: String?): Outcome<List<Segment>>
}
object Highlights {                                                     // ranges of whole letters, compared as the index compares
    fun ofWords(text: String, typed: String): List<IntRange>            // S-08
    fun ofPart(text: String, typed: String): List<IntRange>             // "Find in this text"
    fun around(hit: SearchHit, typed: String): Marked                   // what S-08 shows of the text
}
data class ServiceTranscript(val language: String?, val segments: List<Segment>)
interface TranscriptService {
    suspend fun checkKey(key: String): Outcome<Unit>
    suspend fun transcribe(audio: File, language: String?): Outcome<ServiceTranscript>
}
class GroqTranscriptService(client: OkHttpClient, keys: ServiceKeyStore, dispatchers: AppDispatchers, clock: Clock, answerMs: Long = 120_000) : TranscriptService
interface KeyCipher {                                                   // KeystoreCipher on a phone, FakeCipher in tests
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray?                          // null when the Keystore key is lost
    fun forget()                                                        // deletes the Keystore key
}
class ServiceKeyStore(store: DataStore<Preferences>, cipher: KeyCipher, dispatchers: AppDispatchers) {
    val hasKey: Flow<Boolean>                                           // true only for one that can be opened
    suspend fun read(): String?
    suspend fun write(key: String): Boolean                             // false: this phone can't seal it, nothing stored
    suspend fun clear()
}
class TranscriptJob(
    db: ClipTiffinDatabase, engine: VideoEngine, service: TranscriptService, joiner: MediaJoiner, media: MediaRepository,
    transcripts: TranscriptRepository, settings: SettingsRepository, keys: ServiceKeyStore, network: NetworkMonitor,
    freeSpace: FreeSpace, dispatchers: AppDispatchers, clock: Clock, phoneLanguages: () -> List<String>,
) {
    suspend fun run(job: JobEntity, clip: ClipEntity, workDir: File, onProgress: (EngineProgress) -> Unit): TranscriptOutcome
}
sealed interface TranscriptOutcome {
    data object Stored : TranscriptOutcome                              // the text is there and the job DONE, in one transaction
    data object NeedsMediaNetwork : TranscriptOutcome                   // no captions; the sound waits for Wi-Fi
    data class Failed(val error: AppError) : TranscriptOutcome
}
```
```kotlin
// watch/WatchRules.kt : pure Kotlin
enum class WatchEvent { OPENED_OUTSIDE, FINISHED, SET_NOT_WATCHED, SET_WATCHING, SET_WATCHED }
fun nextWatchState(current: WatchState, event: WatchEvent): WatchState
data class PendingFinish(val clipId: Long, val openedAt: Long)
fun shouldAskFinished(pending: PendingFinish?, now: Long): Boolean

// data/
sealed interface SaveResult {
    data class Saved(val clipId: Long) : SaveResult                     // also when a deleted clip came back
    data class AlreadySaved(val clipId: Long, val watchState: WatchState) : SaveResult
    data class Rejected(val code: ErrorCode) : SaveResult
}
enum class LibraryTab { NOT_WATCHED, WATCHING, WATCHED, ALL }
enum class LibrarySort { NEWEST, OLDEST, SHORTEST }
data class LibraryFilter(
    val tab: LibraryTab = LibraryTab.NOT_WATCHED, val platform: Platform? = null, val stored: Set<JobType> = emptySet(),
    val nothingStored: Boolean = false, val underThreeMinutes: Boolean = false, val sort: LibrarySort = LibrarySort.NEWEST,
)                                                                       // stored and nothingStored: a clip that fits any chosen one is shown
enum class SlotStatus { EMPTY, QUEUED, WORKING, STORED, FAILED }
data class Slot(val type: JobType, val status: SlotStatus, val jobId: Long? = null, val error: ErrorCode? = null, val sizeBytes: Long? = null)
data class ClipRow(
    val id: Long, val platform: Platform, val title: String?, val author: String?, val durationMs: Long?,
    val thumbPath: String?, val thumbWidth: Int?, val thumbHeight: Int?, val averageColor: Int?, val metaState: MetaState,
    val savedAt: Long, val watchState: WatchState, val positionMs: Long, val slots: List<Slot>,   // video, audio, text
)
data class ClipView(
    val row: ClipRow, val canonicalUrl: String, val originalUrl: String, val metaError: ErrorCode?,
    val sizes: Map<VideoQuality, Long>, val video: MediaFileEntity?, val audio: MediaFileEntity?, val hasTranscript: Boolean,
)
class ClipRepository(db: ClipTiffinDatabase, scheduler: DetailsScheduler, clock: Clock) {
    fun library(filter: LibraryFilter): Flow<List<ClipRow>>
    fun continueRow(): Flow<List<ClipRow>>                              // up to 5 Watching clips, last opened first
    fun counts(): Flow<Map<LibraryTab, Int>>
    fun clip(id: Long): Flow<ClipView?>                                 // null once deleted
    suspend fun save(sharedText: String, subject: String? = null): SaveResult
    suspend fun rename(id: Long, title: String?)                        // null or blank: back to the site's title
    suspend fun applyResolved(id: Long, link: ParsedLink): Long         // returns the id of the clip that remains
    suspend fun applyBasic(id: Long, details: BasicDetails)
    suspend fun applyDetails(id: Long, details: ClipDetails)
    suspend fun applyThumbnail(id: Long, path: String, width: Int, height: Int, averageColor: Int)
    suspend fun applyDetailsError(id: Long, code: ErrorCode)
    suspend fun retryDetails(id: Long? = null, atOnce: Boolean = false) // null: every clip that may be retried; atOnce: without the hour of §7.6
    suspend fun watch(ids: List<Long>, event: WatchEvent): Map<Long, WatchState>   // previous states, for Undo
    suspend fun restoreWatch(previous: Map<Long, WatchState>)
    suspend fun lastOpened(id: Long): Long?
    suspend fun restoreLastOpened(id: Long, at: Long?)              // a start that failed puts it back
    suspend fun delete(ids: List<Long>)                                 // with their files, also from the gallery
    suspend fun undoDelete(ids: List<Long>)
    suspend fun purgeDeleted(now: Long)
}
interface DetailsScheduler { fun schedule() }
class MediaRepository(db: ClipTiffinDatabase, gallery: MediaTarget, private: MediaTarget, freeSpace: FreeSpace, clock: Clock) {
    fun usage(): Flow<StorageUsage>
    fun files(): Flow<List<StoredFileRow>>                              // largest first
    suspend fun cleanupCandidates(): List<StoredFile>
    suspend fun setProtected(mediaId: Long, value: Boolean)
    suspend fun remove(mediaIds: List<Long>): Long                      // hides them, returns bytes; Undo possible
    suspend fun remove(choose: (List<StoredFile>) -> List<StoredFile>): Removed   // chooses inside the transaction
    suspend fun undoRemove(mediaIds: List<Long>)
    suspend fun purgeRemoved(now: Long): List<Long>                     // rows whose file couldn't be deleted; they are shown again
    suspend fun removeForGood(choose: (List<StoredFile>) -> List<StoredFile>): List<Long>   // the daily clean-up; the same answer
    suspend fun removeAtOnce(mediaIds: List<Long>): List<Long>          // a full phone; the same answer
    suspend fun deleteAll(): List<String>                               // every file of the app; uris that are still there
    suspend fun emptyTrash(): List<String>                              // uris that could not be deleted
    suspend fun <T> read(file: MediaFileEntity, block: suspend (FileDescriptor) -> T): T?
    suspend fun touch(mediaId: Long)                                    // on every play and share
    suspend fun dropMissing(clipId: Long)                               // the file was deleted in the gallery
}
data class Removed(val mediaIds: List<Long>, val bytes: Long, val canUndo: Boolean = true)
class DeletedClips(clips: ClipRepository, media: MediaRepository, clock: Clock, scope: CoroutineScope, tell: () -> Unit, afterwards: suspend () -> Unit) {
    val notRemoved: StateFlow<Set<Long>>                                // files that couldn't be deleted; S-14 shows DELETE_FAILED. [tell] when no screen watches
    suspend fun remove(undoMs: Long, choose: (List<StoredFile>) -> List<StoredFile>): Removed   // S-14 and S-03
    fun removeAfter(undoMs: Long)
    fun tryAgain()
}
data class StoredFileRow(
    val mediaId: Long, val clipId: Long, val clipTitle: String?, val platform: Platform, val savedAt: Long, val thumbPath: String?,
    val kind: MediaKind, val sizeBytes: Long, val isProtected: Boolean, val watchState: WatchState, val hasActiveJob: Boolean = false,
)
class TranscriptRepository(db: ClipTiffinDatabase, clock: Clock) {
    fun transcript(clipId: Long): Flow<TranscriptView?>
    suspend fun replace(clipId: Long, language: String?, source: TranscriptSource, segments: List<Segment>)
    suspend fun remove(clipId: Long)
    fun bytes(): Flow<Long>                                             // about what all texts take, worked out from their length; for S-14
}
data class TranscriptView(val language: String?, val source: TranscriptSource, val segments: List<Segment>)
class SearchRepository(db: ClipTiffinDatabase) {
    suspend fun search(text: String): List<SearchHit>                   // at most 100, best first
}
enum class FoundIn { TITLE, AUTHOR, TEXT }
data class SearchHit(val row: ClipRow, val foundIn: FoundIn, val segmentIndex: Int?, val lines: List<Segment>)   // up to 3 lines around it
class LibraryTransfer(db: ClipTiffinDatabase, details: DetailsScheduler, clock: Clock) {
    suspend fun export(out: OutputStream): Int                          // number of clips written
    suspend fun import(input: InputStream): Outcome<ImportSummary>
}
data class ImportSummary(val added: Int, val updated: Int, val skipped: Int)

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
    val cleanupLastRunAt: Long = 0,                                     // see §9B, "The clock"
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
class SettingsRepository(store: DataStore<Preferences>) {
    val settings: Flow<Settings>
    suspend fun update(change: (Settings) -> Settings)
}
```
```kotlin
// share/ShareOut.kt
enum class ShareKind { LINK, VIDEO, AUDIO, TEXT }
data class ShareTarget(val packageName: String, val label: String)      // WhatsApp, WhatsApp Business, Facebook, if installed
const val LARGE_VIDEO_BYTES = 100_000_000L                              // unverified placeholder, see TC-LIVE-3
class ShareOut(context: Context, media: MediaRepository, transcripts: TranscriptRepository, dispatchers: AppDispatchers) {
    fun targets(kind: ShareKind): List<ShareTarget>                      // asks Android: not on the main thread
    suspend fun icon(target: ShareTarget, size: Int): Bitmap?
    suspend fun intent(clip: ClipView, kind: ShareKind, target: ShareTarget?): Outcome<Intent>   // null target: system menu
}
class OpenOutside(context: Context) {
    fun intent(clip: ClipView, atSeconds: Int? = null): Intent?         // null when nothing can open the link
}
class AppWiper(queue: QueueStopper, jobs: JobRepository, media: MediaRepository, keys: ServiceKeyStore, forgetPlans: () -> Unit, clearData: () -> Boolean) {
    /** Order: §11.2. */
    suspend fun deleteEverything(evenIfFilesRemain: Boolean): WipeResult
}
sealed interface WipeResult { data class FilesRemain(val uris: List<String>); data object Closing; data object Refused }
```
```kotlin
// ui/<screen>/ : one state type per screen. ViewModels expose StateFlow<…UiState>.
sealed interface LibraryUiState {
    data object Loading : LibraryUiState
    data class Ready(
        val filter: LibraryFilter, val counts: Map<LibraryTab, Int>, val continueRow: List<ClipRow>, val rows: List<ClipRow>,
        val empty: LibraryEmpty?, val finishCard: ClipRow?, val selected: Set<Long>, val refreshing: Boolean,
    ) : LibraryUiState
}
enum class LibraryEmpty { FIRST_USE, ALL_WATCHED, NO_WATCHING, NO_WATCHED, NO_MATCH }   // NO_MATCH: a filter is set
sealed interface SaveUiState {
    data object Saving : SaveUiState
    data class Done(val clip: ClipRow, val alreadySaved: Boolean, val firstEver: Boolean, val offline: Boolean) : SaveUiState
    data class Rejected(val code: ErrorCode) : SaveUiState
}
sealed interface ClipUiState {
    data object Loading : ClipUiState
    data object Gone : ClipUiState
    data class Ready(
        val clip: ClipView, val askFinished: Boolean, val showSlotHint: Boolean, val offline: Boolean,
        val slow: Boolean, val finishSetup: Boolean,
    ) : ClipUiState
}
sealed interface TranscriptUiState {
    data object Loading : TranscriptUiState
    data object Gone : TranscriptUiState                                // the clip was deleted: leave
    data object Missing : TranscriptUiState
    data class Ready(
        val row: ClipRow, val transcript: TranscriptView, val hasTimes: Boolean, val showTimes: Boolean, val query: String,
        val matches: List<Int>, val currentMatch: Int,                  // numbers of lines; a place in that list, or -1
        val linesOpen: Boolean, val startLine: Int,                     // linesOpen: a tap opens YouTube at that second (S-04)
    ) : TranscriptUiState
}
enum class DownloadGroup { NOW, NEXT, NEEDS_YOU, DONE_TODAY }
fun downloadGroup(item: DownloadItem, startOfToday: Long): DownloadGroup?   // null: not shown. Rule in §7.9
data class DownloadsUiState(
    val now: List<DownloadItem>, val next: List<DownloadItem>, val needsYou: List<DownloadItem>, val doneToday: List<DownloadItem>,
    val showNotificationHint: Boolean,
)
data class SearchUiState(val query: String, val recent: List<String>, val searching: Boolean, val hits: List<SearchHit>?, val hitsFor: String)
data class StorageUiState(
    val usage: StorageUsage, val files: List<StoredFileRow>, val rule: CleanupRule, val watchedCount: Int, val watchedBytes: Long,
    val failed: ErrorCode?,
)
data class SettingsUiState(val settings: Settings, val engine: EngineStatus, val hasKey: Boolean, val usage: StorageUsage)
data class ShareUiState(
    val clip: ClipView, val kind: ShareKind, val targets: List<ShareTarget>, val missing: Boolean,
    val bytes: Long? = null, val large: Boolean = false,                // the chosen file; large: show share_large
)
sealed interface ServiceUiState {
    data object Explain : ServiceUiState
    data object Done : ServiceUiState                                   // close the sheet
    data class EnterKey(val opened: Boolean, val clipboardHasText: Boolean, val check: KeyCheck, val ending: String) : ServiceUiState   // ending: the last 4 characters
}
enum class AddTextProblem { EMPTY, BAD_FILE }
data class AddTextUiState(val reading: Boolean, val problem: AddTextProblem?, val askReplace: Boolean)
enum class KeyCheck { EMPTY, WRONG_FORMAT, CHECKING, WORKS, REJECTED, NOT_REACHED }
```

**Meaning of `RetryPolicy`**
| Policy | The app retries by itself | The screen offers |
|---|---|---|
| AUTO | Yes, §7.4 | Try now |
| LATER | No | Try again, enabled at `retryAtMs` (default: one hour later) |
| AFTER_FIX | No | The fix (free space, add key), then it is queued again |
| UPDATE_ENGINE | One update and one retry per job. `EXTRACTOR_OUTDATED` is also queued again when a new engine is installed | The actions in the brief: "Check now" or "Choose quality" |
| MANUAL | No | Try again |
| NEVER | No | No retry of the download. `LOGIN_REQUIRED` also offers "Check again", which repeats resolving and details only |

**Test doubles** (in `app/src/test/.../fakes/`, shared with `androidTest`): `FakeClock`, `FakeNetwork`, `FakeVideoEngine`, `FakeTranscriptService`, `FakeMediaJoiner`, `FakeMediaTarget`, `FakeFreeSpace`, `FakeCipher`, `FakeEngineUpdater`, `RecordingScheduler`. Each implements the interface above with a public list of calls and a settable answer.

**Reaching a test server.** Production code has no exception for `localhost` or plain HTTP. Tests pass an `OkHttpClient` with one added interceptor, `RouteToMockServer`. It rewrites the address to the MockWebServer **after** production code has checked it, and records the original address.

## 6. Links

### 6.1 LinkParser
Ground truth: `url-cases.json`, 40 cases.

1. Find links in the text: `http(s)://…`, or a supported host without a scheme. Drop trailing `. , ; : ! ? ) ] } ' " ’ ”`, the Bengali and Arabic marks `। ॥ ، ؛ ؟ ۔` and zero-width characters. A name, password or port in the address is dropped before it is stored.
2. Parse with `java.net.URI` and compare the **parsed host**, never a substring. Accept `youtube.com` and `facebook.com`, each with optional `www.`, `m.`, `music.` or `web.`; `youtu.be`; `fb.watch`.
3. YouTube id: 11 characters of `[A-Za-z0-9_-]`, from `youtu.be/ID`, `watch?v=`, `/shorts/`, `/live/`, `/embed/`. Playlist and time parameters are dropped.
4. Facebook id: digits only, from `/reel/ID`, `/watch?v=ID`, `/<page>/videos/[slug/]ID`.
5. `facebook.com/share/[r/|v/]TOKEN` and `fb.watch/TOKEN` → `needsResolve = true`. TOKEN is `[A-Za-z0-9_-]+`; anything else is `NOT_A_VIDEO`.
6. The first supported video link wins. Otherwise return the most specific error: `NOT_A_VIDEO` over `UNSUPPORTED_SITE` over `NO_LINK`.
7. Input longer than 10,000 characters is cut first.

yt-dlp's Facebook extractor does not recognise `share/` or `fb.watch` links **[checked]**, so step 5 is needed.

### 6.2 LinkResolver
Ground truth: `redirect-cases.json`, 19 cases.

- Follow redirects by hand (`followRedirects(false)`, `followSslRedirects(false)`): at most 5 requests, 10 s each, HTTPS only. Send no cookies. Read no response body: cancel the call before closing the response, because closing alone reads on for up to 100 ms **[checked]**. Only port 443 and no user name in an address.
- Before each request, the host must be one of the five Facebook hosts in NET-2 (not `fbcdn.net`). Any other host is never contacted.
- For each `Location`, in this order: another host or not HTTPS → `UNKNOWN`. A path whose first part is `login` or `login.php` → parse the `next` parameter with `LinkParser`; a video there is the answer, otherwise `LOGIN_REQUIRED`. A link that `LinkParser` accepts with `needsResolve = false` → the answer. Otherwise follow it.
- `LOGIN_REQUIRED` comes **only** from a real sign-in address. A normal page, a server error, a missing `Location` or a sixth request is `UNKNOWN`. Status 429 is `RATE_LIMITED`. No connection or a timeout is `OFFLINE`.
- `UNKNOWN`, `RATE_LIMITED` and `OFFLINE` are tried again (§7.6). The clip stays saved whatever happens and opens by `original_url`.
- **[spike SP-2]** Whether Facebook gives a phone a redirect without signing in is not proven. If it doesn't, the clip shows `LOGIN_REQUIRED`. There is no other fallback.

### 6.3 Titles
**`TitleCleaner`.** Ground truth: `title-cases.json`, 10 cases. For Facebook only: split on ` | `; drop the first part if it is only counts of views, reactions, comments or shares; drop the last part if it equals the author; join the rest. If nothing is left, or it is `Facebook video #…`, use the first non-empty line of the description, else null. YouTube titles are only trimmed; blank gives null.

**`SharedTitle`.** Ground truth: `shared-text-cases.json`, 10 cases. Look at the subject first, then the text. Remove all links. Take the first line that has a letter, digit or symbol. Collapse spaces, drop trailing brackets, quotes, dashes and `, . : |`, cut to 80 code points. None → null.

### 6.4 YouTube details without the engine
`GET https://www.youtube.com/oembed?format=json&url=<canonical_url, percent-encoded>`; no key **[checked]**. Read `title` and `author_name`; ignore the rest. The picture is `https://i.ytimg.com/vi/<id>/hq720.jpg`, which not every clip has, else `…/mqdefault.jpg` **[picture addresses not checked]**. Timeout 10 s. Any other answer than 200 with JSON is ignored: the engine asks next. Facebook has no such address without a key.

### 6.5 Thumbnails
`files/Thumbnails` downloads with OkHttp: HTTPS only, host `i.ytimg.com` or ending in `.fbcdn.net` or `.ytimg.com`, no redirects to other hosts, at most 5 MB. Decode, scale so the longer side is at most 1,280 px, save as JPEG quality 85, and store width, height and the colour of the picture scaled to 1×1. When engine details arrive, their picture replaces the first one; if that fails, the first one stays. Coil only ever loads local files.

## 7. Queue and background work

### 7.1 Who starts work
- One download at a time, for the whole app.
- `QueueScheduler.schedule()` is the only code that enqueues queue work. It is called after every change to a job, after the Wi-Fi setting changes, and at app start.
- It looks at the `QUEUED` jobs and enqueues with `ExistingWorkPolicy.APPEND_OR_REPLACE`, unless work of that name is still waiting to start:

| Unique work | Constraint | When |
|---|---|---|
| `queue` | `CONNECTED` | At least one due job may run on any network |
| `queue-wifi` | `UNMETERED` | At least one due job must wait for Wi-Fi |
| `queue-wake` | none, initial delay until the earliest `not_before` | Any job pauses after a failure, also when others wait for Wi-Fi. This worker only calls `schedule()`; policy `REPLACE` |

- **Why two names:** in one chain, a text job that may use mobile data would wait behind a video that waits for Wi-Fi.
- **Why append:** with `KEEP`, a job added while the worker is ending would be forgotten **[checked]**. An extra run that finds nothing returns at once.
- **Backoff is linear, 10 s.** WorkManager also backs off work that Android stopped, by default exponentially up to 5 hours **[checked]**.
- A job **may run on any network** when Wi-Fi only is off, or `allow_metered = 1`, or `needs_media = 0`. So looking for captions never waits for Wi-Fi; video, sound and sending sound do.

### 7.2 `QueueWorker.doWork`, in this order
1. Wait up to 10 s for the app's own view of the network; WorkManager can be quicker.
2. `tryLock` on the queue's lock in `DownloadQueue`. Taken → `Result.success()`: the other run takes every job. **3 to 5 run inside it.**
3. `StartupRecovery.run()`, once per process. Before looking for work: after a crash the job is `RUNNING`, so nothing would be due.
4. No due job → no notification; a new look in a minute if anything waits.
5. Else `JobRunner.runEligible()`, and beside it the notification: `setForeground` with type `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC`, then an update at most once a second. Catch `IllegalStateException` and carry on as ordinary work, but let `CancellationException` through: it is a subclass.
6. Unlock, **then** `schedule()`, also when cancelled. Return `Result.success()`. **Never `Result.failure()`**: it would fail the runs appended behind it. Never `Result.retry()`: it would hold up other jobs. No exception leaves the worker; WorkManager would log it.

**Limits of Android [checked in WorkManager's source]**
- From Android 12 the foreground is refused to an app that isn't on the screen. After a refused try WorkManager still takes the work for a foreground one and ignores Android's request to stop. So the worker asks only while the app is on the screen, and waits for that; until then it is ordinary work with ten minutes at a time.
- For the same reason `runEligible` waits out a pause of up to 120 s itself: a new worker might not get the foreground again.
- `dataSync` work is limited to 6 hours a day from Android 15. WorkManager then stops the worker. Every stop by Android puts the running job back to `QUEUED` with its work folder.

The manifest must add the type to WorkManager's own service. Without it the first download crashes the app **[checked]**:
```xml
<service android:name="androidx.work.impl.foreground.SystemForegroundService"
         android:foregroundServiceType="dataSync" tools:node="merge" />
```

### 7.3 `runEligible`: the loop
```sql
SELECT * FROM job WHERE state = 'QUEUED'
  AND (not_before <= :now OR not_before > :now + 120000)               -- the second: the clock was set back
  AND (:unmetered OR NOT :wifiOnly OR allow_metered = 1 OR needs_media = 0)
ORDER BY created_at, id LIMIT 1
```
For each job:
1. `UPDATE job SET state='RUNNING' WHERE id=? AND state='QUEUED'`. No row changed → take the next.
2. If the clip has `needs_resolve = 1`, resolve it now. Failed → the job ends with that code. **The engine never sees an unresolved link.**
3. Run it in its own coroutine. If the network no longer fits the rule above, cancel that coroutine and set the job back to `QUEUED`.
4. Write the result with `… WHERE id=? AND state='RUNNING'`. No row changed means it was cancelled: delete what was made.

```mermaid
stateDiagram-v2
  [*] --> QUEUED
  QUEUED --> RUNNING
  RUNNING --> DONE
  RUNNING --> FAILED
  RUNNING --> QUEUED: stopped, no Wi-Fi, or automatic retry
  QUEUED --> CANCELLED
  RUNNING --> CANCELLED
  FAILED --> QUEUED: Try again, or EXTRACTOR_OUTDATED and a new engine
  CANCELLED --> QUEUED: Try again
  DONE --> QUEUED: asked again
```

### 7.4 Retries: the only rule
- An `AUTO` error: **1 first try and 3 retries, 4 in total**. `attempts` counts tries that ended in an `AUTO` error. After error 1, 2 and 3, set `QUEUED` with `not_before = now + 30 s, 60 s, 120 s`. After error 4: `FAILED`.
- Other jobs run during the wait. An `OFFLINE` answer while the phone has no network is an orderly stop, not an error.
- An `UPDATE_ENGINE` error: if `engine_retried = 0`, set it to 1, run `EngineUpdater.update(force = true)` when the owner allows automatic updates, and try once more. Then `FAILED`.
- **Waiting for an engine update.** This is not a state of its own: the job stays `FAILED` with `error_code = EXTRACTOR_OUTDATED`. When a new engine version is installed, by the daily check or by "Check now", `requeueOutdated()` sets exactly these jobs back to `QUEUED` with all counters cleared. The screens show them as waiting (§7.9). `FORMAT_UNAVAILABLE` is not re-queued: the owner chooses another quality.
- `BOT_CHECK` and `RATE_LIMITED` set `retry_at = now + 1 hour`. `SERVICE_LIMIT` uses the service's `Retry-After`, else one hour.
- An orderly stop (network lost, Android stops the worker, cancel) counts as nothing. A job found `RUNNING` at start was cut off by a crash: `interruptions + 1`, back to `QUEUED`. At 5: `FAILED` with `UNKNOWN`.
- Try again and asking again clear all counters.

### 7.5 Cancelling
- `JobRepository.cancel(id)`: `UPDATE … SET state='CANCELLED' WHERE id=? AND state IN ('QUEUED','RUNNING')`, then `JobRunner.cancel(id)`, which cancels that job's coroutine and not the worker.
- Every engine call is `runInterruptible(dispatchers.io) { YoutubeDL.execute(request, null, false, callback) }`. No process id: one that is left over blocks the next call. The library destroys its process when its thread is interrupted **[checked]**. Do not use `destroyProcessById`: it can miss the child process **[checked]**.
- Joining and copying call `ensureActive()` for every sample or 256 KB. OkHttp calls are cancelled with the coroutine.
- Clean-up runs in `withContext(NonCancellable)`.
- After cancellation, any engine exception means "cancelled", never a mapped error.

### 7.6 Details
- One unique work named `details`, `APPEND_OR_REPLACE`, constraint `CONNECTED`, no notification. It handles clips **one by one**, newest first, each at most once per run.
- For a clip in `PENDING` or `BASIC`, stop at the first failure: (1) resolve if needed, (2) for YouTube in `PENDING`: oEmbed, picture, state `BASIC`, (3) engine details, picture, state `OK`.
- Until phase 5 there is no engine: step 3 is skipped and nothing is counted as failed.
- After an error worth another try, the unique work `details-again` runs after 60 s (`REPLACE`), so a new clip never waits behind it. One lock keeps to one run at a time.
- An error with policy `AUTO` or `UPDATE_ENGINE`, or `UNKNOWN`: `meta_attempts + 1`; at 3, `FAILED`. Any other error: `FAILED` at once. `meta_error` holds the code.
- A live video keeps its title and picture and gets `LIVE_NOT_SUPPORTED`, so it is asked for again later.
- `retryDetails()` sets clips back to `PENDING` (or `BASIC` if they have the site's title) with `meta_attempts = 0`. It runs when the app comes to the front while online, for `FAILED` clips whose policy is not `NEVER` and whose `meta_checked_at` is over an hour old; on pull-to-refresh and after an engine update, without the hour (`atOnce = true`); and for one clip from "Check again", whatever its code.
- Details never overwrite an edited title, and never bring back a deleted clip: every update has `WHERE id=? AND deleted_at IS NULL`.

### 7.7 Progress
Percent lives in `JobRunner.progress`, in memory. Only the component that shows it reads it. The database gets state and stage changes only, so a running download never redraws the library. With two files, the video counts 0 to 90 and the sound 90 to 100. It never goes backwards. Update it at most twice a second.

### 7.8 `StartupRecovery`
Runs once per process, inside the queue mutex, on IO. Never in `Application.onCreate`. When no queue work is due, `ClipTiffinApp` starts it 5 s after the first screen is shown.
1. In one transaction: every `output_uri`, whatever the job's state, goes to `file_trash` and is cleared; jobs in `RUNNING` go back as in §7.4.
2. `purgeDeleted`, `purgeRemoved`, then empty `file_trash`. Both wait as long as Undo really shows, which Android's "time to take action" can make longer than 10 s.
3. Delete all pending rows of this app; after step 1 none belongs to a job (`QUERY_ARG_MATCH_PENDING` from API 30, `MediaStore.setIncludePending` on API 29).
4. Clear old work folders, exports and thumbnails as in §3.5. The folder of a transcript job that was `RUNNING` goes at once: it can hold the sound of the clip.

### 7.9 Groups on the Downloads screen
`downloadGroup` is a pure function and the only place that decides this:

| Job | Group |
|---|---|
| `RUNNING` | Now |
| `QUEUED` | Next |
| `FAILED` with `EXTRACTOR_OUTDATED` | **Next**, "waiting for an update", with "Check now" |
| `FAILED` with any other code | Needs you |
| `DONE`, `updated_at` today | Done today |
| `DONE` earlier, `CANCELLED` | not shown |

Such a job never sends a "needs you" notification either.

## 8. Download engine

### 8.1 What was found in youtubedl-android 0.18.1 [checked]
- Contains Python 3.12 and QuickJS 2025-04-26 and passes `--js-runtimes quickjs:<path>` itself. That meets yt-dlp's minimums.
- Contains yt-dlp **2025.11.12**. It must be updated before the first real use.
- Its Python uses its own certificate file from **9 September 2025**. That file still trusts `emSign ECC Root CA - G3`, whose keys were stolen (GHSA-6q48-6c7w-9gw2). Android's trust store is not used.
- Its own updater checks no signature and no hash, and deletes the old engine before writing the new one. **Never call `updateYoutubeDL`.** `YoutubeDL.version()` returns a stored text, not the real version: don't use it either.
- `YoutubeDLException.message` is the whole error output, with links in it.
- Licence GPL-3.0.

### 8.2 Commands
`YtDlpCommands` returns lists of options; tests compare whole lists. `YtDlpEngine` passes them with `request.addCommands(list)` on `YoutubeDLRequest(url)`. The url is always `clip.canonical_url`, never an unresolved link. Titles and shared text never go on a command line.

Common, always first:
`--ignore-config --no-playlist --newline --no-mtime --socket-timeout 20 -R 3 --use-extractors youtube,facebook,facebook:reel`

`<work>` is the job's work folder. `H` is 1080 for BEST, 720, 480, and 360 for DATA_SAVER.

| Task | Options after the common ones |
|---|---|
| Details | `--dump-single-json --skip-download` |
| YouTube video | `-f bv[vcodec^=avc1][ext=mp4],<A> -S res:H --match-filters !is_live --continue -o <work>/media.%(format_id)s.%(ext)s` |
| Facebook video, BEST and P720 | `-f hd/sd/b[ext=mp4] --match-filters !is_live --continue -o <work>/media.%(format_id)s.%(ext)s` |
| Facebook video, P480 and DATA_SAVER | `-f sd/hd/b[ext=mp4]`, rest the same |
| Audio | `-f <A>/sd/hd/b[ext=mp4] --match-filters !is_live --continue -o <work>/audio.%(format_id)s.%(ext)s` |
| Sound for a transcript | `-f <A>/sd/hd/b[ext=mp4] --match-filters !is_live --continue -o <work>/speech.%(format_id)s.%(ext)s` |
| Captions, HUMAN | `--skip-download --write-subs --sub-langs <L> --sub-format json3/vtt/srt/best -o <work>/subs` |
| Captions, AUTOMATIC | `--skip-download --write-auto-subs --sub-langs .*-orig,<L> --sub-format json3/vtt/srt/best --extractor-args youtube:skip=translated_subs -o <work>/subs` |
| Captions, HUMAN_ANY | As HUMAN with `--sub-langs all,-live_chat` |

- **`res` is the shorter side.** `-S res:H` takes the largest H.264 picture not above H, else the smallest above it. Checked with `formats-*.info.json` in yt-dlp 2025.11.12 and 2026.12.12 **[checked]**. A plain `height<=720` would give 360p for a Short.
- `<A>` is `ba[ext=m4a][acodec^=mp4a][audio_channels<=?2]`: AAC in stereo. Without the last two conditions yt-dlp takes surround sound where a film has it, three times as big or in a format that many phones can't play **[checked]**.
- `!is_live` stops a download that would never end. yt-dlp then ends without an error and prints `does not pass filter` → `LIVE_NOT_SUPPORTED` **[checked]**.
- YouTube gives **two files**. One is H.264 and one is AAC, so they play on every phone and in WhatsApp. That is why BEST is 1080.
- Facebook reports no heights **[checked]**; it has only `hd` and `sd`. The app offers "Better" (BEST) and "Smaller" (DATA_SAVER).
- `--use-extractors` stops yt-dlp from opening any other site. A share link then fails at once **[checked]**.
- `<L>` is each wanted language as `xx.*`, joined with commas. Wanted: the chosen language; on Auto, the phone's language, then `en`.
- `captions()` tries HUMAN, AUTOMATIC, HUMAN_ANY and stops at the first file. `automatic` is true only for the second. With several files, prefer the wanted order, then `*-orig`, then the first by name. YouTube often answers the second language with 429 after giving the first **[checked]**: a file that arrived before an error is used.
- **After a VIDEO download:** no video file in the work folder → `FORMAT_UNAVAILABLE`, never success. A missing sound file is allowed only if the clip has none; for YouTube one more details call finds that out.
- `FormatSizes.estimate` applies the same rules to the details JSON and adds the sizes (`filesize`, else `filesize_approx`). Ground truth: `format-cases.json`, 16 cases. An unknown size is left out of the map.
- Read JSON with kotlinx.serialization and `ignoreUnknownKeys = true`. Don't use the library's `getInfo`.

### 8.3 Starting, certificates and updates
**`EngineGate`** has a details lock and a download lock. Details and captions take the first, downloads the second, an update takes both, always the download lock first: it may wait an hour for a download, and details go on meanwhile. So at most two engine processes run, and none during an update.

**`ensureReady()`** is called before every engine call:
1. Once per process, inside `exclusive`: delete `yt-dlp.new`. If `yt-dlp` is missing and `yt-dlp.prev` exists, rename it back. If `yt-dlp` is still missing, create the empty file `yt-dlp.unverified` first. Call `YoutubeDL.init()`. This unpacks files and can take many seconds.
2. `CaBundle.install()` after `init()` **and before every engine call**: if the file isn't ours, overwrite `packages/python/usr/etc/tls/cert.pem` in the engine folder with `assets/cacert.pem`, then compare its SHA-256 with the asset's. Not equal → `ENGINE_NOT_READY`; the engine doesn't run.
3. If `yt-dlp.unverified` exists, run `--version`. It works (and is not lower than the version written in the mark, if `yt-dlp.prev` exists) → `requeueOutdated()` and `retryDetails(atOnce = true)`, then delete the mark. It fails → restore `yt-dlp.prev`; if there is none, delete `yt-dlp` and call `YoutubeDL.init_ytdlp()`. Still failing → delete the unpacked `packages` folder, so that the next start of the app unpacks it again, and `ENGINE_NOT_READY`.
4. Never checked before and "Update automatically" is on → `update(force = true)`. It fails → carry on with the engine that came with the app.
5. Last answer over 24 h ago and "Update automatically" is on → `update(force = false)` through `exclusiveOrSkip`. If the engine is busy, skip it this time. After a check without an answer, wait an hour before the next. A clock that was set back counts as due.

**`update(force)`**
1. `GET https://api.github.com/repos/yt-dlp/yt-dlp/releases?per_page=10`. Ignore drafts and pre-releases. `force = false` takes the newest release that is **at least 3 days old**; `force = true` takes the newest. Newest means the highest version. If GitHub answers 403 or 429 (60 questions an hour for each address, and a mobile network shares one), `force = true` reads the version from where `https://github.com/yt-dlp/yt-dlp/releases/latest` sends on to. A forced answer "nothing newer" holds for 5 minutes, so ten downloads that fail together ask once.
2. Not higher than the running version → `UpToDate`. A lower version is never installed. Compare the numbers between the dots.
3. Download `SHA2-256SUMS` and `SHA2-256SUMS.sig` (at most 64 KB each) and check them with `ReleaseVerifier.verify`. Only then download `yt-dlp` (at most 20 MB) to `yt-dlp.new` in the engine's folder and sync it. Addresses are built from the version, never taken from the answer. Redirects are followed by hand, to the hosts of NET-4 only.
4. Read the file back and compare its SHA-256 with its line in the sums. Anything wrong or missing → `Failed`, the old engine stays.
5. Inside `exclusive`: create `yt-dlp.unverified` and write the version now in use into it; rename `yt-dlp` to `yt-dlp.prev`; rename `yt-dlp.new` to `yt-dlp`; run `--version`. It must print the release's name. If not, rename `yt-dlp.prev` back and return `Failed`. A new version → `requeueOutdated()` and `retryDetails(atOnce = true)`. Delete the mark last.
6. Save `engineCheckedAt` when there was an answer: a new version, nothing newer, or a release that was refused. No connection or a busy GitHub is no answer.

There is no button to go back to an older engine: going back happens by itself.

**`ReleaseVerifier`: the exact signature check.** It was run on the real files of release 2026.12.12 and matched **[checked]**. No library is needed.
- Key: the constant `YT_DLP_KEY` in `ReleaseVerifier.kt`, the modulus (512 bytes) of the 4096-bit RSA key with fingerprint `AC0C BBE6 848D 6A87 3464 AF4E 57CF 6593 3B5A 7581`; exponent 65537. Taken from yt-dlp's `public.key`. A unit test rebuilds the fingerprint.
- The `.sig` file is one binary OpenPGP signature packet (tag 2). Body: version `4`, type `0x00`, algorithm `1` (RSA), hash `10` (SHA-512) or `8` (SHA-256), 2-byte length *n* and *n* bytes of hashed subpackets, 2-byte length and bytes of unhashed subpackets, 2 check bytes, then the signature number (2-byte bit length and bytes). The hashed subpackets hold exactly one fingerprint (type 33, must be this key) and one time (type 2); an expiry (type 3) or an unknown one marked critical → false. The unhashed ones hold nothing but the key number (type 16, must be this key). Anything else, or bytes left over → false.
- **No expiry.** The key has no end date. The app trusts this one key and looks at no date, so a wrong clock on the phone can't stop updates. When yt-dlp changes its key, updates stop with `Failed` and the old engine stays, until an app release brings the new key.
- Digest = hash of: the sums file, then the packet body from the version byte to the end of the hashed subpackets (`6 + n` bytes), then `0x04 0xFF`, then `6 + n` as 4 bytes.
- The first two digest bytes must equal the check bytes. Then PKCS#1 v1.5 with `BigInteger.modPow`: signature^65537 mod modulus must equal `00 01 FF…FF 00 <DigestInfo> <digest>`, compared as whole 512-byte arrays.

**Limit.** This stops tampering on the way and swapped files. It does not stop someone who takes over yt-dlp's own build. The 3-day wait and the "Update automatically" switch are the only help there. Accepted (ADR-13).

**`cacert.pem`** is Mozilla's list, taken from the `certifi` project's `cacert.pem`, unchanged. `scripts/check_cacert.py` fails if `emSign ECC Root CA - G3` is in it, or, for a release, if the file is over 90 days old. Its date and SHA-256 are in `config/cacert-date.txt`.

### 8.4 No ffmpeg (ADR-12)
`MediaJoiner` uses `MediaExtractor` and `MediaMuxer` to copy one picture track and one sound track, or sound only, into an MP4 container without re-encoding. It takes the picture from `video`, and the sound from `audio` if given, else from `video`.

Rules
- Write samples by time: always the track that is behind.
- Buffer size from `MediaExtractor.getSampleSize()`, never a guess.
- Copy the rotation with `setOrientationHint`. Pass on only the key-frame flag.
- `height` in the result is the shorter side after rotation.
- If a written track is more than 1 s **and** more than 2 % shorter than its source says → `MERGE_FAILED`.
- Any muxer exception with less than 50 MB free → `STORAGE_FULL`, otherwise `MERGE_FAILED`.

Why not the library's ffmpeg **[checked]**: parts of it are aligned to 4 KB, so it may not start on phones with 16 KB pages, and it adds about 36 MB.

**[spike SP-1, step P6.1]** proves joining on an emulator, including a 16 KB-page image and writing straight into a MediaStore item. If only the last part fails: join in the work folder, delete the sources, then copy. If joining fails altogether: stop and ask.

### 8.5 Errors
`YtDlpErrorMapper.map(stderr)` uses the first matching rule. Lines starting with `WARNING` are ignored, except in rule 0. Ground truth: `error-cases.json`, 33 cases.

| # | Lower-case text contains (regex) | Code |
|---|---|---|
| 0 | warning `n challenge solving failed` **and** error `requested format` | EXTRACTOR_OUTDATED |
| 0 | warning `http error 429` **and** a row below gives PRIVATE_OR_REMOVED | RATE_LIMITED |
| 1 | `no space left on device`, `errno 28` | STORAGE_FULL |
| 2 | `cannot link executable`, `ffmpeg exited`, `ffmpeg is not installed`, `postprocessing:` | MERGE_FAILED |
| 3 | `not a bot`, `captcha challenge` | BOT_CHECK |
| 3a | `rate-limited` (YouTube's text also says "this content isn't available") | RATE_LIMITED |
| 4 | `confirm your age`, `age-restricted` | AGE_RESTRICTED |
| 5 | `not made this video available in your country`, `not available (in\|from) your (country\|location\|region)`, `geo.?restrict` | GEO_BLOCKED |
| 6 | `live event will begin`, `premieres in`, `live stream recording is not available` | LIVE_NOT_SUPPORTED |
| 7 | `private video`, `video is private`, `video unavailable`, `has been removed`, `facebook said:`, `content isn.t available`, `no longer available` | PRIVATE_OR_REMOVED |
| 8 | `registered users`, `without being logged-in`, `login required`, `log in to`, `requires authentication`, `members-only` | LOGIN_REQUIRED |
| 9 | `http error 429`, `too many requests` | RATE_LIMITED |
| 10 | `no address associated`, `name resolution`, `timed out`, `network is unreachable`, `no route to host`, `connection (reset\|refused\|aborted)`, `closed connection without response`, `[0-9]+ bytes read`, `errno (7\|101\|104\|110\|111\|113)\b` | OFFLINE |
| 11 | `http error 403`, `please report this issue`, `confirm you are on the latest version` | EXTRACTOR_OUTDATED |
| 12 | `requested format is not available` | FORMAT_UNAVAILABLE |
| 13 | `zipimport`, `can't find '__main__'`, `bad magic number` | EXTRACTOR_OUTDATED |
| 14 | anything else | UNKNOWN |

- `is_live = true`, or an announced live video, in the details → `LIVE_NOT_SUPPORTED`, before any download.
- `YtDlpEngine` catches `YoutubeDLException` and returns an `AppError`. The exception is **never** rethrown, set as a cause or logged, in any build.
- `AppError.detail` is the last 2,000 characters **after** `Redactor.redact`, so that a link cut in two can't stay: every web address, 11-character YouTube id after `[youtube]`, number of 8 or more digits, and file path becomes `<…>`. It stays in memory.
- "Copy details" copies: app version, engine version, Android version, error code and `detail`.

### 8.6 Publishing files
1. **Space.** Before the download, free space must be at least 2 × the expected size, or 300 MB if unknown. What the work folder holds already is taken off (the sources and the finished file exist together). Too little → `STORAGE_FULL` with `bytesNeeded` = what is missing.
2. **Name.** `FileNames.forMedia`: replace `\ / : * ? " < > |` and control characters with a space, collapse spaces, trim dots and spaces at the ends, cut the title to at most **160 UTF-8 bytes** on a code-point boundary, add ` [<site id>]` and the extension. Empty title → `Clip`. (80 Bangla letters are 240 bytes; the file system allows 255 for the whole name **[checked]**.)
3. **Order.** (a) `createPending`, (b) save its uri in `job.output_uri`, (c) join straight into it, (d) `finish`, (e) one transaction: `job` to `DONE` `WHERE state='RUNNING'`, clear `output_uri`, replace the `media_file` row, (f) delete the work folder, empty the trash. If step (e) changes no row, delete the new file. If any step fails, delete the new file and clear `output_uri`.
4. After a crash at any point there is one finished file and one row, or none (§7.8).

## 9. Transcripts

### 9.1 `TranscriptJob`
0. The clip has a text already → done, nothing is asked or replaced.
1. Unless `needs_media` is 1 already: ask for captions. Languages: the one chosen in Settings alone; on Auto the first three of the phone, then `en`; the engine then takes any other human-made ones (§8.2). A caption file over 16 MB, or one without a line, counts as none. Found → store with its language and `CAPTIONS` or `AUTO_CAPTIONS`, done. An error of the site is that error; it doesn't count as "none".
2. None, and the clip is over 20 minutes → `TOO_LONG`. No key, or `consentedService` is not `GROQ` → `SERVICE_KEY_NEEDED`. Nothing has been sent.
3. Set `needs_media = 1`. If the current network doesn't fit §7.1 → `NeedsMediaNetwork`; the job goes back to `QUEUED`.
4. Sound: from the stored audio, else from the stored video, else download it. It needs 100 MB of free space. `MediaJoiner` writes the sound track to `<work>/speech.m4a`. Over 24,000,000 bytes → `TOO_LONG`; it is never split. Where the site gave no length, a sound of more than 20:01 → `TOO_LONG` too. A sound that can't be read → `TRANSCRIBE_FAILED`.
5. Ask again whether the key and the consent are there, send it, and store the text and `DONE` in one transaction. A job that was cancelled meanwhile stores nothing; a text the owner added meanwhile stays. The temporary sound is deleted whatever happens: here, when the job is cancelled, and by §7.8 after the app was killed. Once all of the sound has gone out, the service leaves an empty file `sent` in the job's folder, which §7.8 keeps. A job that finds it (killed, stopped by Android, or without its network while it waited) ends with `TRANSCRIBE_FAILED` and sends nothing: only the owner asks again.

`UPDATE_ENGINE` errors get the one update and one retry of §7.4. While it runs, the job follows the Wi-Fi rule as soon as `needs_media` is 1.

Paste or import works at any time. If a transcript exists, ask before replacing it.

### 9.2 CaptionParser
- **json3:** join each event's `segs`; skip empty ones; an end time never passes the next start.
- **vtt, srt:** strip tags, decode entities, join lines with a space.
- **Repeated lines.** YouTube's automatic vtt repeats the previous line in each new cue. When a cue starts within 50 ms of the last kept cue's end, drop its leading lines that also appeared in the previous cue. A cue left empty is skipped but still becomes "the previous cue". Use this rule **only** when `automatic = true` or the file has inline word times such as `<00:00:00.480><c>`. Never for imports: a chorus or "stir well" said twice is real.
- **Limits,** also for imports: 50,000 lines; a line of more than 2,000 characters is cut at a space, or between two whole letters. Every step is linear in the size of the file.
- Corrupt input gives an empty list, never an exception. An empty list counts as "no captions".

### 9.3 GroqTranscriptService
Address, model and file types **[checked]** in Groq's official client.

- Key check: `GET https://api.groq.com/openai/v1/models`. Sent only after the owner taps Paste. Before any request: trim the key; it must start with `gsk_` and contain only `[A-Za-z0-9_]`; otherwise it is refused on the phone.
- Transcript: `POST https://api.groq.com/openai/v1/audio/transcriptions`, multipart, header `Authorization: Bearer <key>`. Exactly these parts: `file` (file name **always** `audio.m4a`, type `audio/mp4`), `model=whisper-large-v3-turbo`, `response_format=verbose_json`, `timestamp_granularities[]=segment`, and `language` unless Auto. The clip's title, id and link are never sent.
- Read `language` and `segments[].start`, `.end` (seconds), `.text`. Ignore unknown fields.
- Connect 15 s, 30 s without a byte getting out, 120 s without an answer, whole call 10 minutes: 24 MB take longer than two minutes on a slow line. The key check: 30 s. Never repeat a request of which a byte got out; once more when the connection could not be opened. Redirects are not followed, no cookies, no cache, no kept connection.
- The language of an answer is a name such as `English`; the app stores its code.

| Answer | Code |
|---|---|
| 401, 403 | SERVICE_KEY_REJECTED |
| 413 | TOO_LONG |
| 429 | SERVICE_LIMIT, `retryAtMs` from `Retry-After` (seconds or a date), else one hour |
| 5xx, or an answer that isn't the expected JSON | TRANSCRIBE_FAILED |
| Redirect, 400, 404, or an answer over 8 MB | TRANSCRIBE_FAILED |
| No connection, or cut off before everything was sent | OFFLINE |
| Everything was sent and no answer came | TRANSCRIBE_FAILED: the service may have counted it, so the app doesn't repeat it by itself |
| No segments, or only empty text | NO_SPEECH |

**Consent.** `consentedService` becomes `GROQ` when the owner taps **Agree and get text** (or **Agree and turn on** in Settings) under the consent text of design brief S-12. The key is stored at the same moment, not before. Turning Groq off removes the key and sets it to `NONE`. A second service would need its own consent.

**[spike SP-3]** settles the real limits and the quality in the owner's languages. It runs only on the owner's own computer or phone.

### 9.4 TranscriptImporter
`.srt` and `.vtt` go through `CaptionParser` with `automatic = false`. Plain text: one segment per non-empty line. A leading `[mm:ss]`, `m:ss` or `h:mm:ss` becomes its time, also when it stands on its own line above the text. Otherwise times are −1 and the reader hides them. Ground truth: `import-cases.json`. Limit 2 MB, UTF-8 with or without a byte-order mark. Control characters, anything else, or no text → `BAD_FILE`; the old transcript stays.

### 9.5 Export and search
- `toSrt` numbers from 1 and separates with a blank line. Unknown times are written as one second per line from 0. `toTxt` puts `[m:ss] ` or `[h:mm:ss] ` before each line when times are wanted and known.
- **Search query:** split the typed text on spaces; remove `"` and `*` from each word; skip empty words; write each as `"word*"`, with the star **inside** the quotes; join with spaces. `"word"*` finds nothing **[checked]**.
- **Speed:** find and order the clips with `matchinfo(clip_fts, 'b')`, which reads only the index, and ask for `offsets` only for the best 100. `offsets` for every hit took 220 ms with 1,000 clips where this takes 11 ms **[checked]**. Write `CROSS JOIN clip`, or SQLite may search once for every clip.
- **Matching line:** from `offsets(clip_fts)` take the first hit in column 2 (`body`) and count the `\n` bytes before its **byte** offset in `body` as UTF-8. That number is the segment's `idx`.
- Order: hits in the title, then the author, then the text; newest first in each.

## 9A. Watching status

| From | Event | To |
|---|---|---|
| Not watched | Opened in the phone's player, or in YouTube or Facebook | Watching |
| Not watched, Watching | **Watched** on the Finished card | Watched |
| Any | Set by hand | As chosen |
| Watched | Opened again | Watched, no change |

`watched_at` is set when the state becomes `WATCHED` and cleared when it leaves it. Saving a clip again never changes its status.

An app that doesn't start changes nothing: status, `last_opened_at` and `pendingFinish` are put back.

**Finished card.** Other apps don't tell how far you watched, so the app asks.
- When a link or a stored file is opened in another app, save `pendingFinish(clipId, now)`, except for a Watched clip. A new one replaces the old one.
- `shouldAskFinished`: true when 20 s to 7 days have passed since `openedAt`. There is no rule about the clip's length.
- Checked whenever the app comes to the front, also after its process was killed. The card is shown on S-01 and S-03 (design brief).
- **Watched** → state `WATCHED`, snackbar with Undo. **Not yet** → stays Watching. Both clear `pendingFinish`. Deleting the clip or setting its status by hand clears it too.

### 9A.1 Playing a stored file
- There is no player in the app. `share/OpenFile` builds `ACTION_VIEW` with the file's content address (gallery items by their own, private ones through the FileProvider) and its MIME type, read permission for that one address, never write, `FLAG_ACTIVITY_NEW_TASK`. No extras, no chooser of our own (Android's question has "Always"), no app named.
- `watch/PlayFile`: the video, or else the audio; `FinishedPrompt.opening`, then `startSafely`. It worked: `last_used_at` is set. It didn't: everything is put back and `play_no_app` is said. The file is gone: it is forgotten, `file_gone` with "Get it again" (the same kind).
- `clip.position_ms` is no longer written. The column stays, with its place in export and merging.

## 9B. Storage clean-up
- `CleanupPolicy.removable` picks files where **all** of these hold: the rule is on; the clip is `WATCHED`; `enabledAt <= watched_at <= now - 7 days`; the file is not Protected; `last_used_at` is 7 days ago or more; the clip has no active job. A play, a share, Protect being switched, Undo and a new download all count as a use. So a file that another app plays or sends at this moment is never touched, whatever that app does with it, and one that is still used every week stays.
- `removableByHand`, for the button: `WATCHED`, not Protected, no active job.
- **Protect** is a mark on a file (`media_file.is_protected`). Only the owner sets it: S-14 for one file, S-03 for all stored files of the clip. A new download of the same kind keeps the mark. Automatic and bulk clean-up skip Protected files. Removing one by hand asks first.
- `CleanupWorker`: unique periodic work `cleanup`, once a day, enqueued only while the rule is on. **Off by default.** After the first stored clip becomes Watched, the app offers it once (`cleanupOffered`).
- **Turning it on** when files already qualify asks once. "Remove them too" sets `cleanupEnabledAt = 0`. "Only from now on" sets it to now. If none qualify, set it to now without asking.
- **The clock.** A time in the future (`watched_at` or `last_used_at`) protects the file. When the clock went back, or over 3 days passed since the last daily run, that run only notes the time and removes nothing: a phone whose clock jumped a year ahead gets a day to be put right. A phone that was switched off for a week loses nothing by it either; the next day's run works.
- The files are chosen and hidden in one transaction, so a job or a Protect that comes a moment earlier is seen. Then each file is deleted, then its row. Stopped half-way, the next run goes on with the hidden rows.
- Removing a file never removes the link, picture, transcript or status.
- A file that is already gone counts as removed. One that can't be deleted keeps its row and comes back in the list; the rest go on. S-14 shows `DELETE_FAILED` with "Try again" while such a file is listed. After removing by hand, a message says it when S-14 isn't open. The daily run says nothing: it tries again the next day.
- **Removing on a full phone** works, without Undo (§3.3). It is how the owner makes space.

## 9C. Library export and import
One JSON file through the system file picker. Suggested name `cliptiffin-library-<yyyy-mm-dd>.json`. Written and read as a stream. 

```json
{"format":"cliptiffin-library","version":1,"exportedAt":1766900000000,"clips":[
 {"link":"https://www.youtube.com/watch?v=…","sharedLink":"https://youtu.be/…","title":"…","titleEdited":false,"sharedTitle":null,
  "author":"…","durationMs":60000,"savedAt":0,"watchState":"WATCHED","watchedAt":0,"positionMs":0,
  "transcript":{"language":"en","source":"CAPTIONS","segments":[[0,1500,"…"]]}}]}
```

- Not in the file: videos, sound, pictures, settings, the transcript key. The screen says so.
- **Import trusts nothing.** `link` goes through `LinkParser`; key, platform and canonical address come from its answer, never from the file. `sharedLink` goes through it too and must be of the same site; else `link` is used. A clip whose link is refused is skipped and counted. Unknown fields are ignored; bad values become their defaults.
- Clip not in the library → added with `meta_state = PENDING`, so its picture is fetched. Its title is kept until better details come; an edited title stays.
- Clip deleted a moment ago, with Undo still open → it comes back and counts as added.
- Clip already there → nothing is removed. It takes the newer `savedAt`; the further status (Watched over Watching over Not watched) with its `watchedAt`; and author, edited title and transcript only where this phone has none. It counts as updated only if something changed.
- Written in transactions of 200 clips. Importing the same file twice changes nothing the second time.
- Not JSON, another `format`, a higher `version`, over 100 MB, over 20,000 clips or a single text over 1 MB → `BAD_LIBRARY_FILE`. The whole file is checked before anything is written, so a bad file changes nothing.
- Ground truth: `library-import.json` and `library-import.expected.json`.

## 10. Sharing in and out

**In.** `ShareReceiverActivity`: exported, translucent, `ACTION_SEND` with `text/plain`, own task (`taskAffinity=""`, `excludeFromRecents`). It reads only `EXTRA_TEXT` and `EXTRA_SUBJECT`, each cut to 10,000 characters, and ignores everything else.

**Launcher shortcut "Save copied link".** A static shortcut that opens `SaveCopiedActivity`, which is **not** exported. It reads the clipboard once, after its window has focus, then behaves like a share. The clipboard is read nowhere else without a tap on Paste.

**Out.** `ACTION_SEND` with `FLAG_GRANT_READ_URI_PERMISSION` and `ClipData` set.

| Item | Type | Content |
|---|---|---|
| Link (first, and the default) | `text/plain` | Title, newline, `canonical_url`. Never `original_url`: it can carry marks that say who shared it. An unresolved Facebook link is already without them in `canonical_url` |
| Video, audio | `video/mp4`, `audio/mp4` | MediaStore link, or FileProvider when the gallery is off. The size is shown before sending |
| Transcript | `text/plain` | Text; above 50,000 characters a `.txt` file instead |
| Transcript file | `text/plain`, `application/x-subrip` | FileProvider, `cacheDir/export/<clipId>/` |

- For a video over `LARGE_VIDEO_BYTES` = 100,000,000 bytes, S-11 adds the hint `share_large`. **This number is an unverified placeholder.** It is one constant in `ShareOut`; the owner checks the real limit in TC-LIVE-3.
- A kind that isn't stored: "Get video, then share" starts a job with `then_share = 1`. When it is done, a snackbar in the app or a notification offers **Share**. Asked for while the job is already on its way: `then_share` is set on that job, and `JobRunner` reads it again at the end.
- A finished notification has **Play** and **Share**; Share stands first when it was asked for. Both go through `.FromNotification`, a second name of `MainActivity` that is not exported. `MainActivity` itself is exported, so there an intent can open a clip but never play or share it.
- `<queries>` lists `com.whatsapp`, `com.whatsapp.w4b`, `com.facebook.katana`, `com.google.android.youtube`, and `ACTION_VIEW` with `https`. A chosen app that has disappeared → system menu.

**Open outside.** `ACTION_VIEW` on `canonical_url` (`original_url` for Facebook), with the platform's app as package if installed, otherwise without. YouTube lines in a transcript add `&t=<seconds>s`. Nothing can open it → offer Copy link.

## 11. Security and privacy

### 11.1 Exact manifest allow-list
`config/manifest-allowlist.json` holds this list. `scripts/check_manifest.py` compares it with the **merged release manifest** on every pull request. One entry more or less fails.

| Exported component | Protected by |
|---|---|
| `app.cliptiffin.MainActivity`, `app.cliptiffin.share.ShareReceiverActivity` | nothing; they are the ways in |
| `androidx.work.impl.background.systemjob.SystemJobService` | `BIND_JOB_SERVICE` |
| `androidx.work.impl.diagnostics.DiagnosticsReceiver`, `androidx.profileinstaller.ProfileInstallReceiver` | `DUMP` |

Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

An entry joins the file with the step that needs it: `ShareReceiverActivity` in P4.1, `POST_NOTIFICATIONS` in P6.5. All others are there from P1.4.

Also checked: the intent filters of everything exported (key `filters` in the file), `allowBackup="false"`, `dataExtractionRules` present and shutting out everything, `usesCleartextTraffic="false"`, not debuggable, `SystemForegroundService` has type `dataSync`.

### 11.2 Rules
- All `PendingIntent`s are immutable. FileProvider (`<applicationId>.files`, not exported) shows only `filesDir/media` and `cacheDir/export`.
- `POST_NOTIFICATIONS` is asked at the first download, after the job is queued. No storage permission.
- No build logs links, titles, transcript text, the key or raw engine output. Workers catch their own exceptions, so WorkManager never logs one.
- The transcript key is typed in by the owner. It is never in the repository, a log, an export, CI, a test or a crash message.
- **Delete everything,** in this order. (1) The queue is closed and the running download or transcript stopped; up to 15 s are given to its program, then the wipe goes on, because the app ends anyway. (2) `cancelAll()`, and half-downloaded files go. (3) Every file is deleted, one by one, first the file and then its row: those of the library, `file_trash`, and whatever else this installation has in its own gallery folders, finished or not. (4) If some are left: say how many and offer "Try again" or "Delete the rest"; nothing else was deleted yet. (5) The Keystore key, then planned work and notifications. (6) `ActivityManager.clearApplicationUserData()`, which removes all private storage without a list to maintain, and closes the app. If Android refuses, the owner is told where to do it by hand.
  - **Killed on the way:** the library lists what is left, and the owner taps again. It doesn't go on by itself: nothing is deleted without a tap.
  - **What stays is said before** (`dlg_wipe_stays`): files saved with "Save as" or an export, and gallery files of an earlier installation, which Android no longer counts as this app's.
- Fixtures, spike results and CI output never contain keys, private links, real media addresses or raw engine output. A captured details file keeps only the fields `ClipDetails` and `FormatInfo` read, and every web address becomes `https://example.invalid/…`.

### 11.3 Forbidden patterns
`scripts/check_forbidden.py` fails the build when code matches. Test code is included unless the table says otherwise.

| Pattern | Where it is allowed | Why |
|---|---|---|
| `Color(0x`, `fontSize =`, `.sp`, `RoundedCornerShape(` | `ui/theme` | Tokens only |
| `Text("` and `contentDescription = "` with a literal | `app/src/test` | Texts live in `strings.xml` |
| `System.currentTimeMillis`, `Instant.now` | the one `Clock` implementation | Tests need a fake clock |
| `Dispatchers.IO`, `Dispatchers.Default`, `GlobalScope`, `runBlocking` | `AppContainer` | Injected dispatchers |
| `Thread.sleep` | nowhere | Flaky tests |
| `updateYoutubeDL`, `destroyProcessById`, `getInfo(` | nowhere | §7.5, §8.1 |
| `usesCleartextTraffic="true"`, `localhost`, `127.0.0.1`, `http://` | `app/src/test`, `app/src/androidTest`, XML namespaces | No exceptions in production |
| `Log.`, `println(`, `printStackTrace` | `app/src/test`, `app/src/androidTest` | Nothing personal in logs |
| `contains("youtube`, `contains("facebook` | nowhere | Compare parsed hosts |
| In the whole repository: `gsk_[A-Za-z0-9]{20,}`, `googlevideo\.com/[A-Za-z0-9]`, `fbcdn\.net/[A-Za-z0-9]`, `BEGIN [A-Z ]*PRIVATE KEY` | nowhere | TC-SEC-9 |

## 12. Build, CI and release

### 12.1 Repository scripts and settings
`./gradlew check` runs: lint, JVM tests, `verifyRoborazziDebug`, `koverVerifyDebug`, and the Python checks for forbidden patterns, fixtures, the certificate file and the licences (`checkLicences`: every library in the release build and in the Python bundle has its entry in `config/licences.json`; `updateLicences` writes the list for the app and the table in `licences.md`). Plain `testDebugUnitTest` does **not** compare screenshots.

- `gradle.properties`: `org.gradle.configuration-cache=true`, `org.gradle.caching=true`.
- `app/src/test/resources/robolectric.properties`: `sdk=36`, `qualifiers=w412dp-h915dp-xxhdpi`. Tests set locale `en-US`, time zone `UTC`, `FakeClock`.
- `docs/testing` is a resource folder of the JVM tests, so a test reads a fixture as `/fixtures/<name>`. Nothing is copied.
- Robolectric would download its Android runtime by itself, unchecked. Gradle fetches it instead (`robolectricRuntime`), so its hash is verified and the Gradle cache holds it.
- Kover: at least 90 % of lines in `core`, `link`, `watch`, `transcript` parsers, and the pure engine and clean-up classes named in §2.3. Nothing else has a target.

### 12.2 Workflows
| File | Starts | Jobs |
|---|---|---|
| `ci.yml` | every pull request, and pushes to main | `check`, `release-build`; on main also `device`; in parallel |
| `device-extra.yml` | nightly on main, and by hand | Emulator tests on API 29 (there also TC-SEC-5) and on a 16 KB-page image; from phase 10 an update over the last version and a rehearsed release with a throwaway key |
| `preview-apk.yml` | by hand | Preview APK in a zip |
| `live-spike.yml` | by hand, from phase 5 | Real sites, public test links only |
| `release.yml` | new number in `version.txt` on `main`, or by hand | Signed release, **after the owner's approval** |

| Job | What must be green |
|---|---|
| `check` | `./gradlew check` |
| `release-build` | `assembleRelease` without any secret; APK ≤ 35 MB; manifest allow-list |
| `device` | `connectedDebugAndroidTest` on API 36 `x86_64`; the number of tests run is at least the number in `config/min-device-tests.txt`; screenshots of the UI walk uploaded as `ui-screens`; from phase 4 also: the minified `x86_64` preview app passes `scripts/smoke.py`: in flight mode, and from phase 10 also online with every packet of the app blocked |

Emulator set-up: `ubuntu-latest`, KVM rule enabled, `reactivecircus/android-emulator-runner`, cached snapshot, animations off, 30-minute limit, one automatic retry for **starting the emulator** only, never for tests. Cache: Gradle, which also holds Robolectric's Android files. A new push cancels the old run.

### 12.3 Pipeline rules
- Every action is pinned to a full 40-character commit. `scripts/check_workflows.py` fails otherwise.
- `permissions: contents: read` at the top of every file. Only the publishing job of `release.yml` gets more.
- `pull_request` only, never `pull_request_target`. `ci.yml`, `device-extra.yml`, `preview-apk.yml` and `live-spike.yml` use no secrets.
- Runs by hand print no links and no raw engine output.
- `release.yml` has three jobs: *verify* checks the version and changelog and waits for green required checks; *build* makes an unsigned APK without secrets and without a restored cache; *sign* runs in the protected environment `release`, waits for the owner's approval, and uses only `apksigner` and `gh`. No Gradle there and no third-party action.
- Dependabot opens security fixes and action updates only. The owner reviews each. Nothing is merged automatically.

## 13. Budgets
| Item | Budget | Checked by |
|---|---|---|
| Share tap → saved | ≤ 1 s | TC-PERF-1 |
| Cold start, release build | ≤ 1.5 s on a mid-range phone | TC-PERF-2 |
| Search in 1,000 clips with transcripts | ≤ 200 ms | TC-PERF-3 |
| Library scroll, 1,000 clips | no more than 5 % slow frames | TC-PERF-3 |
| Database writes caused by progress | 0 | TC-JOB-2 |
| arm64 APK | ≤ 35 MB | `release-build` |

Times measured on an emulator are reported, not used to block a merge.

## 14. Decision log
| ID | Decision | Alternatives | Trade-off accepted |
|---|---|---|---|
| ADR-1 | Native Kotlin and Compose | Vue + Capacitor, Flutter | New language for the owner. Share target, long downloads and embedded Python need native code anyway |
| ADR-2 | No backend | Python server running yt-dlp | A server costs money, is one address for sites to block, and makes the owner the one downloading for others |
| ADR-3 | Manual dependency injection | Hilt | A little hand wiring; fewer plugins to break |
| ADR-4 | youtubedl-android behind `VideoEngine` | NewPipe Extractor (no Facebook), own build | Tied to a library last released in Nov 2025; replaceable |
| ADR-5 | GPL-3.0 | – | Required by ADR-4 when the app is given to others |
| ADR-6 | GitHub Releases, not Play | Play, F-Droid | Installing from outside Play must be allowed |
| ADR-7 | One download at a time | Parallel | Slower for many; simpler, and gentler on rate limits |
| ADR-8 | WorkManager for all versions | User-initiated jobs on Android 14+ | Android prefers the latter for downloads the user starts; two code paths are not worth it in v1 |
| ADR-9 | Captions first, then Groq with the owner's free key, then paste or import | Speech model on the phone; Supadata | The sound of some clips leaves the phone, and a free allowance can shrink |
| ADR-10 | No sign-in for private posts | Stored cookies | Some Facebook posts can't be downloaded |
| ADR-11 | Files visible in the gallery by default | Hidden | Matches "download"; can be switched off |
| ADR-12 | Join media with Android's own tools | Bundled ffmpeg | H.264 up to 1080p only, no embedded tags; 36 MB smaller and no 16 KB problem |
| ADR-13 | Own engine updater with signature check and automatic rollback; no button to go back | The library's updater; Bouncy Castle | A small RSA check to maintain. It does not protect against a takeover of yt-dlp's build |
| ADR-14 | Android backup off; own export and import | Backup of database and settings | The owner must export before changing phones. In return nothing goes to a third party silently, and no repair code is needed |
| ADR-15 | Preview app next to the release app | Test builds signed with the permanent key | The library moves with export and import. In return no secret is needed until the first release |
| ADR-16 | No baseline profile in v1 | A second module with benchmark tools | Reconsider only if cold start misses its budget |
| ADR-17 | Two queue names, always appended, one lock | One name, replaced when the network rule changes | An empty extra run now and then |

## 15. Open questions
- Which phone will the app live on? It must be 64-bit with Android 10 or later.
- Which languages should SP-3 test?
