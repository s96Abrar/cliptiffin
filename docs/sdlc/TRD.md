# TRD: ClipTiffin v1

Version: 0.2   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: PRD 0.2   Changelog: 0.2 new name; online transcripts replace on-device speech; watching status; storage cleanup; emulator testing · 0.1 first version

Facts marked **[checked]** were verified on 2026-12-28 by inspecting the actual library binaries, yt-dlp source or official docs. Facts marked **[spike]** must be proven on a device before code relies on them.

## 1. Architecture

App shape: **native Android app with no backend.** Everything stays on the phone, except sound sent for a transcript after consent.

```mermaid
flowchart LR
  FB[Facebook / YouTube app] -- share text --> SR[ShareReceiverActivity]
  SR --> LP[LinkParser] --> CR[(Room DB)]
  CR --> UI[Compose UI]
  CR --> MW[MetadataWorker]
  UI --> JR[JobRepository] --> QW[QueueWorker]
  QW --> VE[VideoEngine: yt-dlp + QuickJS + MediaJoiner]
  QW --> TR[TranscriptService: Groq, after consent]
  MW --> VE
  VE --> MS[(MediaStore files)]
  TR --> CR
  VE --> CR
  UI --> SO[ShareOut] --> WA[WhatsApp / Facebook / other]
```

Skill phases that need a server (row-level security, WAF, DDoS plan, authorization harness, pinning of own hosts) are **n/a: there is no first-party server.**

## 2. Stack

### 2.1 Versions
Put these in `gradle/libs.versions.toml`. Source column says where each number was read.

| Part | Version | Source |
|---|---|---|
| JDK | 17 | AGP docs **[checked]** |
| Gradle / Android Gradle Plugin | 9.6.0 / 9.5.3 | AGP docs **[checked]** |
| Kotlin / KSP | 2.5.0 / 2.3.16 | Maven Central **[checked]** |
| Compose BOM / Material 3 | 2026.12.00 / 1.5.0 | developer.android.com **[checked]** |
| Room | 2.8.5 | same |
| WorkManager | 2.12.0 | same |
| Navigation Compose | 2.10.2 (maintenance mode, stable) | same |
| Lifecycle / Activity | 2.11.1 / 1.13.1 | same |
| DataStore Preferences | 1.3.0 | same |
| Media3 | 1.11.2 | same |
| Coil 3 | 3.7.0 | Maven Central **[checked]** |
| OkHttp / mockwebserver3 | 5.5.1 | same |
| kotlinx-serialization-json / coroutines | 1.13.0 / 1.11.0 | same |
| youtubedl-android `library` (not `ffmpeg`, §8.4) | 0.18.1, group `io.github.junkfood02.youtubedl-android` | same |
| Robolectric / Roborazzi | 4.18.1 / 1.84.0 | Maven Central **[checked]** |
| Turbine / Truth / JUnit | 1.2.1 / 1.4.5 / 4.13.2 | same |

Every version above was confirmed to exist in its repository on 2026-12-28. The *combination* has not been built yet. IP-01 proves it. **If it does not resolve, use the set Google ships in Now in Android** [checked]: AGP 9.3.2, Gradle 9.7.1, Kotlin 2.3.0, KSP 2.3.4, Room 2.8.3, Robolectric 4.16, Roborazzi 1.56.0. Do not mix by trial and error.

AGP 9 compiles Kotlin itself: do **not** apply `org.jetbrains.kotlin.android`. Do apply the Compose compiler, serialization and KSP plugins.

### 2.2 Android settings
| Setting | Value | Why |
|---|---|---|
| applicationId / namespace | `app.cliptiffin` | |
| minSdk | 29 | MediaStore writing with no storage permission; the wrapper needs ≥ 24 |
| targetSdk / compileSdk | 36 / 36 (raise compileSdk to 37 only if a dependency demands it) | |
| ABIs | release `arm64-v8a`; debug adds `x86_64` | Size; emulator |
| `jniLibs.useLegacyPackaging` | `true` | The wrapper runs its binaries from the extracted native library folder |
| R8 | Enabled for release, keep rules for `com.yausername.**` and Jackson | |

### 2.3 Modules and packages
One Gradle module, `:app`. No native code of our own.

```
app/src/main/java/app/cliptiffin/
  ClipTiffinApp.kt            Application; creates AppContainer
  AppContainer.kt           manual dependency injection (ADR-3)
  core/                     AppError, Outcome, Dispatchers, Clock
  link/                     LinkParser, LinkResolver
  data/db/                  entities, DAOs, ClipTiffinDatabase, migrations
  data/                     ClipRepository, TranscriptRepository, SettingsRepository
  files/                    MediaPublisher, WorkDirs, StorageStats, CleanupPolicy, CleanupWorker
  engine/                   VideoEngine, YtDlpEngine, YtDlpCommands, YtDlpErrorMapper, EngineUpdater, MediaJoiner
  jobs/                     JobRepository, QueueWorker, JobRunner, MetadataWorker, QueueNotifier
  transcript/               CaptionParser, TranscriptExporter, TranscriptImporter, TranscriptService, GroqTranscriptService, ServiceKeyStore
  share/                    ShareReceiverActivity, ShareOut
  ui/theme/  ui/components/  ui/library/  ui/clip/  ui/transcript/
  ui/downloads/  ui/player/  ui/search/  ui/settings/  ui/storage/  ui/firstrun/
```

Rules: `ui` never touches a DAO, the engine or a file. `link`, `YtDlpCommands`, `YtDlpErrorMapper`, `CaptionParser` and `TranscriptExporter` are pure Kotlin with no Android imports.

## 3. Data model

Room database `cliptiffin.db`, schema export on, version 1. Timestamps are epoch milliseconds. All of it is the phone owner's data; none leaves the phone.

**DATA-1 `clip`**

| Column | Type | Notes |
|---|---|---|
| id | INTEGER PK auto | |
| media_key | TEXT UNIQUE | `yt:…`, `fb:…`, or `fbshare:…` until resolved |
| platform | TEXT | `YOUTUBE`, `FACEBOOK` |
| canonical_url | TEXT | The only URL ever given to the engine |
| original_url | TEXT | As shared, used by "Open in Facebook" |
| needs_resolve | INTEGER | 1 for `fbshare:` |
| title, author | TEXT NULL | |
| duration_ms | INTEGER NULL | |
| thumb_path | TEXT NULL | File in app storage |
| meta_state | TEXT | `PENDING`, `OK`, `FAILED` |
| meta_error | TEXT NULL | ErrorCode |
| saved_at | INTEGER | Sort key; updated when shared again |
| watch_state | TEXT default `NOT_WATCHED` | `NOT_WATCHED`, `WATCHING`, `WATCHED` |
| watched_at | INTEGER NULL | Set with `WATCHED`, cleared otherwise |
| position_ms | INTEGER default 0 | Playback resume |
| deleted_at | INTEGER NULL | Set during Undo; purged by `purgeDeleted()` |

**DATA-2 `media_file`**: id, clip_id FK cascade, kind (`VIDEO`,`AUDIO`), uri, mime, size_bytes, height NULL, keep INTEGER default 0, last_used_at, created_at. UNIQUE(clip_id, kind).

**DATA-3 `job`**: id, clip_id FK cascade, type (`VIDEO`,`AUDIO`,`TRANSCRIPT`), state (`QUEUED`,`RUNNING`,`DONE`,`FAILED`,`CANCELLED`), quality NULL, progress INTEGER (0–100, −1 unknown), stage NULL (`FETCHING`,`DOWNLOADING`,`FINISHING`,`TRANSCRIBING`), attempts, error_code NULL, created_at, updated_at. Index (state, created_at).

**DATA-4 `transcript`**: id, clip_id FK cascade UNIQUE, language NULL, source (`CAPTIONS`,`AUTO_CAPTIONS`,`SERVICE`,`IMPORTED`), created_at.

**DATA-5 `transcript_segment`**: id, transcript_id FK cascade, idx, start_ms, end_ms, text. Index (transcript_id, idx).

**DATA-6 `clip_fts`**: FTS4, `tokenize=unicode61`, columns title, author, body; rowid = clip.id. Written by the repository in the same transaction as the clip or transcript change (not by triggers).

**DATA-7 settings** (DataStore): videoQuality `P720`, wifiOnly `true`, showInGallery `true`, theme `SYSTEM`, dynamicColor `false`, transcriptLanguage `AUTO`, serviceConsent `false`, cleanupRule `OFF`, firstRunDone `false`, engineCheckedAt `0`.

**Files**

| What | Where | Removed by |
|---|---|---|
| Work in progress | `cacheDir/work/<jobId>/` | Job end; leftovers at app start |
| Finished, gallery on | MediaStore `Movies/ClipTiffin`, `Music/ClipTiffin` | Remove file, Delete clip |
| Finished, gallery off | `filesDir/media/` | same |
| Thumbnails | `filesDir/thumbs/<clipId>.jpg` | Delete clip |
| Transcript key | DataStore, encrypted with an Android Keystore AES-GCM key | Settings |

Android Auto Backup: include the database and settings; exclude thumbs, media, engine, cache and the transcript key.

## 4. Network contract

No first-party API. The app talks to these hosts only.

| ID | Host | When | Sent | Checks |
|---|---|---|---|---|
| NET-1 | youtube.com, googlevideo.com, ytimg.com and others the engine needs | Details, download, captions | The clip's link; the site sees your IP | HTTPS; engine only |
| NET-2 | facebook.com, fb.watch, fbcdn.net | Resolve, details, download | Same | Resolver: see §6.2 |
| NET-3 | api.github.com, github.com, objects/release-assets.githubusercontent.com | Engine update | Nothing personal | HTTPS |
| NET-4 | api.groq.com | Transcript without captions, after consent | The sound of that clip, the language, your key | HTTPS; key only in the header |

## 5. Core contracts

Implement these signatures exactly; tests are written against them.

```kotlin
// core
sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Err(val error: AppError) : Outcome<Nothing>
}
data class AppError(val code: ErrorCode, val detail: String? = null)
enum class RetryPolicy { AUTO, LATER, AFTER_FIX, UPDATE_ENGINE, MANUAL, NEVER }

enum class ErrorCode(val retry: RetryPolicy) {
    NO_LINK(NEVER), UNSUPPORTED_SITE(NEVER), NOT_A_VIDEO(NEVER),
    OFFLINE(AUTO), LOGIN_REQUIRED(NEVER), PRIVATE_OR_REMOVED(NEVER), AGE_RESTRICTED(NEVER),
    GEO_BLOCKED(NEVER), BOT_CHECK(LATER), RATE_LIMITED(LATER), LIVE_NOT_SUPPORTED(LATER),
    FORMAT_UNAVAILABLE(UPDATE_ENGINE), EXTRACTOR_OUTDATED(UPDATE_ENGINE),
    STORAGE_FULL(AFTER_FIX), MERGE_FAILED(MANUAL),
    SERVICE_KEY_NEEDED(AFTER_FIX), SERVICE_KEY_REJECTED(AFTER_FIX), SERVICE_LIMIT(LATER),
    TOO_LONG(NEVER), NO_SPEECH(NEVER), TRANSCRIBE_FAILED(MANUAL), BAD_FILE(NEVER),
    CANCELLED(MANUAL), UNKNOWN(MANUAL)
}

// link
data class ParsedLink(val platform: Platform, val mediaKey: String, val canonicalUrl: String,
                      val originalUrl: String, val needsResolve: Boolean)
object LinkParser { fun parse(sharedText: String): Outcome<ParsedLink> }
class LinkResolver(client: OkHttpClient) { suspend fun resolve(link: ParsedLink): Outcome<ParsedLink> }

// engine
interface VideoEngine {
    suspend fun details(url: String): Outcome<ClipDetails>
    suspend fun download(req: DownloadRequest, onProgress: (EngineProgress) -> Unit): Outcome<File>
    suspend fun captions(url: String, languages: List<String>, workDir: File): Outcome<CaptionFile?>
    suspend fun version(): String
}
data class ClipDetails(val id: String, val title: String?, val author: String?, val durationMs: Long?,
                       val thumbnailUrl: String?, val isLive: Boolean)
data class DownloadRequest(val jobId: Long, val url: String, val kind: MediaKind,
                           val quality: VideoQuality, val workDir: File)
data class EngineProgress(val percent: Int, val stage: JobStage)
data class CaptionFile(val file: File, val language: String, val automatic: Boolean)

// transcript
data class Segment(val startMs: Long, val endMs: Long, val text: String)
object CaptionParser { fun parse(content: String, extension: String): List<Segment> }
object TranscriptExporter { fun toTxt(s: List<Segment>, withTimes: Boolean): String
                            fun toSrt(s: List<Segment>): String }
object TranscriptImporter { fun parse(content: String, fileName: String?): Outcome<List<Segment>> }
interface TranscriptService {
    suspend fun transcribe(audio: File, language: String?): Outcome<ServiceTranscript>
}
data class ServiceTranscript(val language: String?, val segments: List<Segment>)

// watching and cleanup: pure functions
enum class WatchEvent { OPENED_IN_APP, OPENED_OUTSIDE, FINISHED, SET_NOT_WATCHED, SET_WATCHING, SET_WATCHED }
fun nextWatchState(current: WatchState, event: WatchEvent): WatchState
object CleanupPolicy { fun removable(files: List<StoredFile>, rule: CleanupRule, now: Long): List<StoredFile> }

// data
sealed interface SaveResult {
    data class Saved(val clipId: Long) : SaveResult
    data class AlreadySaved(val clipId: Long) : SaveResult
    data class Rejected(val code: ErrorCode) : SaveResult
}
class ClipRepository { suspend fun save(sharedText: String): SaveResult /* … */ }
```

## 6. Links

### 6.1 LinkParser
Ground truth: `docs/testing/fixtures/url-cases.json`, 40 cases. A throwaway parser passed all of them, so they are consistent.

1. Find links in the text: `http(s)://…`, or a supported host without a scheme. Drop trailing `. , ; : ! ? ) ] } ' "`.
2. Parse with `java.net.URI` and compare the **parsed host**, never a substring. Accept `youtube.com`, `facebook.com` with optional `www.`, `m.`, `music.`, `web.`; `youtu.be`; `fb.watch`.
3. YouTube id: 11 characters of `[A-Za-z0-9_-]`, from `youtu.be/ID`, `watch?v=`, `/shorts/`, `/live/`, `/embed/`. Playlist and time parameters are dropped.
4. Facebook id: digits, from `/reel/ID`, `/watch?v=ID`, `/<page>/videos/[slug/]ID`.
5. `facebook.com/share/…` and `fb.watch/…` → `needsResolve = true`.
6. First supported video link wins. Otherwise return the most specific error: `NOT_A_VIDEO` over `UNSUPPORTED_SITE` over `NO_LINK`.

Why step 5 matters **[checked]**: yt-dlp's Facebook extractor does not recognise `share/` or `fb.watch` links; it only matches the full forms.

### 6.2 LinkResolver
- Follow redirects by hand (`followRedirects(false)`), at most 5 hops, 10 s timeout, HTTPS only.
- Every hop's host must be a Facebook host from §6.1. Any other host stops the chain with `UNSUPPORTED_SITE`.
- If a hop lands on `/login/` with a `next=` parameter, parse `next`.
- Run each hop through `LinkParser`; stop at the first result with `needsResolve = false`.
- Nothing found → `LOGIN_REQUIRED`. The clip stays saved and opens by `original_url`.
- **[spike SP-2]** Whether Facebook gives a phone a redirect without signing in could not be tested here.

When a resolved key already exists, keep the older clip, copy the newer `saved_at` to it, move any jobs, and delete the newer row, all in one transaction.

### 6.3 Titles
`TitleCleaner.clean(platform, title, author, description): String?`, in `link/`, pure Kotlin. Ground truth: `title-cases.json`, 10 cases.

Facebook titles arrive as `9.9K views · 339 reactions | caption | page name` **[checked]**. For Facebook only: split on ` | `; drop the first part if it is only counts of views, reactions, comments or shares; drop the last part if it equals the author; join the rest. If nothing is left, or it is `Facebook video #…`, use the first non-empty line of the description, else null. YouTube titles are only trimmed.

## 7. Queue and background work

- **One queue, one download at a time.** `QueueWorker` is unique work named `queue` with policy `KEEP`. It takes the oldest `QUEUED` job, runs it, and repeats until none is left.
- After inserting a job, always enqueue `QueueWorker`. Before returning, the worker checks once more for `QUEUED` rows, so a job added at the last moment is not stranded.
- Constraint: `UNMETERED` when Wi-Fi only is on, else `CONNECTED`. Changing the setting re-enqueues with `REPLACE`.
- At start, the worker sets every `RUNNING` job back to `QUEUED`: only one worker exists, so those were interrupted.
- It calls `setForeground` with type `dataSync`. If Android refuses (`ForegroundServiceStartNotAllowedException`, possible when a network constraint starts it in the background), **catch it and continue as normal work**. That gives about 10 minutes; `--continue` lets the next run resume.
- `dataSync` is limited to 6 hours a day on Android 15+ **[checked]**. On stop, leave the job `QUEUED` and return `Result.retry()`.
- Cancel: set the row to `CANCELLED`, then `YoutubeDL.destroyProcessById("job-<id>")`. The runner re-reads the state before writing `DONE`, so a cancelled job can never finish.
- Automatic retries (`AUTO`): 3 attempts, 30 s exponential backoff, then `FAILED`.
- `MetadataWorker` is separate, unique per clip, short, with no notification.

```mermaid
stateDiagram-v2
  [*] --> QUEUED
  QUEUED --> RUNNING
  RUNNING --> DONE
  RUNNING --> FAILED
  RUNNING --> QUEUED: interrupted or auto retry
  QUEUED --> CANCELLED
  RUNNING --> CANCELLED
  FAILED --> QUEUED: Retry
  CANCELLED --> QUEUED: Retry
```

## 8. Download engine

### 8.1 What was found in youtubedl-android 0.18.1 [checked]
- Bundles Python 3.12 and QuickJS 2025-04-26, and passes `--js-runtimes quickjs:<path>` itself. That meets yt-dlp's current minimums (Python 3.11, QuickJS 2023-12-09).
- Bundles yt-dlp **2025.11.12**, over a year old. **It must be updated before the first download.**
- `updateYoutubeDL(context, UpdateChannel._STABLE)` fetches yt-dlp's latest GitHub release. The 2026.12.12 release contains the challenge-solver scripts, so nothing else is fetched.
- Licence GPL-3.0.

### 8.2 Commands
`YtDlpCommands` returns options as a list; tests compare lists. The format rules were run against the real format lists of one YouTube video and one Facebook reel **[checked]**.

Common: `--ignore-config --no-playlist --newline --no-mtime --socket-timeout 20 -R 3`

| Task | Options |
|---|---|
| Details | `--dump-single-json --skip-download` |
| YouTube video, height H | `-f "bv[height<=H][vcodec^=avc1][ext=mp4],ba[ext=m4a]" --continue -o "<work>/media.%(format_id)s.%(ext)s"` → **two files**, joined by `MediaJoiner` |
| Facebook video: Best, 1080, 720 | `-f "hd/sd/b[ext=mp4]" --continue -o "<work>/media.%(ext)s"` |
| Facebook video: 480, Data saver | `-f "sd/hd/b[ext=mp4]"`, rest the same |
| Audio | `-f "ba[ext=m4a]/sd/hd/b[ext=mp4]" --continue -o "<work>/audio.%(ext)s"`; `MediaJoiner` writes only the sound track |
| Captions | `--skip-download --write-subs --write-auto-subs --sub-langs "<lang>.*,.*-orig" --sub-format "json3/vtt/srt/best" --extractor-args "youtube:skip=translated_subs" -o "<work>/subs"` |
| Audio for speech | `-f "ba[ext=m4a]/ba/sd/b" -o "<work>/speech.%(ext)s"` |

- Data saver = 360. **Best = 1080 in v1**: YouTube's H.264 stops there, and H.264 with AAC plays on every phone and in WhatsApp.
- **Facebook formats report no height** **[checked]**, so a height filter matches nothing. That is why Facebook uses the names `hd` and `sd`. S-05 shows only "Better" and "Smaller" for Facebook clips.
- If the YouTube rule finds nothing below H, use the lowest H.264 height listed in the details.
- The URL passed is always `clip.canonical_url`, rebuilt from a validated id. Titles never go on the command line.
- Captions order: human-made in the chosen language, then automatic in the original language, then any.

### 8.3 Updating
- Before a job, if never updated or last checked over 24 h ago: update. If the update fails but an engine exists, carry on with it.
- On `UPDATE_ENGINE` errors: force one update and retry once per job. Still failing → `FAILED`.
- A mutex ensures updates and downloads never overlap.
- Initialisation unpacks files and is slow the first time. Do it on `Dispatchers.IO`, inside the engine, never in `Application.onCreate`.
- Accepted risk: updates are Python code trusted through HTTPS and GitHub, not a separate signature.

### 8.4 No ffmpeg (ADR-12)
`MediaJoiner` uses Android's `MediaExtractor` and `MediaMuxer` to copy one video and one sound track, or sound only, into an MP4 container without re-encoding.

Why not the wrapper's ffmpeg **[checked]**: its `libavcodec` needs `libwebp.so` and `libwebpmux.so`, which are aligned to 4 KB, so it may refuse to start on phones with 16 KB memory pages. It also adds about 36 MB. The YouTube video tested offered no format with picture and sound together, so there is no simple way round joining.

**[spike SP-1]** proves this on an emulator, including a 16 KB-page image. If it fails, add `ffmpeg` 0.18.1 and `--merge-output-format mp4`, and accept both costs.

### 8.5 Errors
`YtDlpErrorMapper.map(stderr)` uses the first matching rule. Ignore lines starting with `WARNING`, except the first row. Ground truth: `error-cases.json`, 27 cases, all passed by a throwaway mapper.

| # | Lower-case text contains (regex) | Code |
|---|---|---|
| 0 | warning `n challenge solving failed` **and** error `requested format` | EXTRACTOR_OUTDATED |
| 1 | `no space left on device`, `errno 28` | STORAGE_FULL |
| 2 | `cannot link executable`, `ffmpeg exited`, `ffmpeg is not installed`, `postprocessing:` | MERGE_FAILED |
| 3 | `not a bot` | BOT_CHECK |
| 4 | `confirm your age`, `age-restricted` | AGE_RESTRICTED |
| 5 | `not made this video available in your country`, `not available in your (country\|location\|region)`, `geo.?restrict` | GEO_BLOCKED |
| 6 | `live event will begin`, `premieres in`, `live stream recording is not available` | LIVE_NOT_SUPPORTED |
| 7 | `private video`, `video unavailable`, `has been removed`, `facebook said:`, `content isn.t available`, `no longer available` | PRIVATE_OR_REMOVED |
| 8 | `registered users`, `without being logged-in`, `login required`, `log in to`, `requires authentication` | LOGIN_REQUIRED |
| 9 | `http error 429`, `too many requests` | RATE_LIMITED |
| 10 | `no address associated`, `name resolution`, `timed out`, `network is unreachable`, `connection (reset\|refused\|aborted)`, `errno (7\|101\|104\|110\|111)\b` | OFFLINE |
| 11 | `http error 403`, `please report this issue`, `confirm you are on the latest version` | EXTRACTOR_OUTDATED |
| 12 | `requested format is not available` | FORMAT_UNAVAILABLE |
| 13 | anything else | UNKNOWN |

Keep the raw text (last 2,000 characters) in memory for "Copy details". Never store or log it in release builds: it contains links.

### 8.6 Publishing files
1. Before download, require free space ≥ 2 × expected size, or 300 MB if unknown. The file briefly exists twice.
2. File name: title with `\ / : * ? " < > |` and control characters replaced by a space, spaces collapsed, cut to 80 **code points**, then ` [<id>]` and the extension. Empty title → `Clip`.
3. Join or extract if needed (§8.4), then insert to MediaStore with `IS_PENDING = 1`, copy, set `IS_PENDING = 0`, insert `media_file`, delete the work folder. If anything fails, delete the pending row.

## 9. Transcripts

1. Ask the engine for captions. If found, parse and store.
2. None, and the clip is over 20 minutes → `TOO_LONG`. No key or no consent → `SERVICE_KEY_NEEDED`; the screen explains and offers paste or import.
3. Otherwise take the stored audio, or the sound from the stored video, or fetch the sound to the work folder. Send it, store the text, delete the temporary file whatever happens.
4. Paste or import works at any time and replaces the current transcript after a confirmation.

**CaptionParser** (fixtures `captions-*`):
- *json3*: join each event's `segs`; skip empty ones; an end time never passes the next start.
- *vtt / srt*: strip tags, decode entities, join lines. YouTube repeats the previous line in each new cue: when a cue starts within 50 ms of the last kept cue's end, drop its leading lines that also appeared in the previous cue. A cue left empty is skipped but still becomes "the previous cue".
- These rules were also run on one real YouTube caption file **[checked]**: json3 and vtt both gave the same 291 words in 52 lines, with no repeats.
- Corrupt input returns an empty list, never an exception. An empty list counts as "no captions".

**GroqTranscriptService** (OpenAI-compatible; address, model names and file types **[checked]** in Groq's official client):
- `POST https://api.groq.com/openai/v1/audio/transcriptions`, multipart, header `Authorization: Bearer <key>`
- Fields: `file` (m4a), `model=whisper-large-v3-turbo`, `response_format=verbose_json`, `timestamp_granularities[]=segment`, and `language` unless it is Auto
- Use `segments[].start`, `.end` (seconds) and `.text`, plus `language`. Ignore unknown fields.
- Refuse files over 24 MB before sending; the free limit is reported as 25 MB **[confirm in SP-3]**.
- Connect 15 s, whole call 120 s. Never retry a sent request automatically, except once on a connection failure.

| Answer | Code |
|---|---|
| 401, 403 | SERVICE_KEY_REJECTED |
| 413 | TOO_LONG |
| 429 | SERVICE_LIMIT; show `Retry-After` as a time if present |
| 5xx, or an answer that isn't the expected JSON | TRANSCRIBE_FAILED |
| No connection, timeout | OFFLINE |
| No segments, or only empty text | NO_SPEECH |

**TranscriptImporter**: `.srt` and `.vtt` go through `CaptionParser`. Plain text: one segment per non-empty line; a leading `[mm:ss]`, `m:ss` or `h:mm:ss` becomes its time, also when it stands on its own line above the text; otherwise times are −1 and the reader hides them. Ground truth: `import-cases.json`. Text with control characters is not text → `BAD_FILE`. Limit 2 MB, UTF-8 with or without a byte-order mark; anything else → `BAD_FILE`.

## 9A. Watching status

| From | Event | To |
|---|---|---|
| Not watched | Opened in the app for 5 s, or opened in YouTube/Facebook | Watching |
| Not watched, Watching | Played past 90 % in the app, or "Yes, finished" on return | Watched |
| Any | Set by hand | As chosen |
| Watched | Opened again | Watched (no change) |

YouTube and Facebook don't tell other apps how far you watched, so on return the app asks "Finished it?" once. No answer leaves it at Watching. Sharing a saved clip again never changes its status; the sheet shows it.

## 9B. Storage cleanup
- `CleanupPolicy.removable` picks files whose clip is `WATCHED` and `watched_at` is over 7 days ago. It always skips files that are marked Keep, used in the last hour (another app may still be reading a shared file), or belong to a clip with an active job.
- `CleanupWorker` runs daily and only when the rule is on. **Default off.** After the first downloaded clip becomes Watched, the app offers it once.
- Removing a file never removes the link, thumbnail, transcript or status.
- Remove through MediaStore for gallery files, directly for private ones. If the file is already gone, just drop the row.
- Leftovers in `cacheDir/work` older than a day and stale pending MediaStore rows are cleared at app start.

## 10. Sharing in and out

**In.** `ShareReceiverActivity`: exported, translucent, `ACTION_SEND` + `text/plain`, own task (`taskAffinity=""`, excluded from recents). It reads only `EXTRA_TEXT` and `EXTRA_SUBJECT`, cut to 10,000 characters, and ignores everything else.

**Out.** `ACTION_SEND` with `FLAG_GRANT_READ_URI_PERMISSION` and `ClipData` set.

| Item | Type | Content |
|---|---|---|
| Link | `text/plain` | Title, newline, `canonical_url` (`original_url` if unresolved) |
| Video / audio | `video/mp4` / `audio/mp4` | MediaStore link, or FileProvider when gallery is off |
| Transcript text | `text/plain` | Text; above 50,000 characters send a file instead |
| Transcript file | `text/plain` / `application/x-subrip` | FileProvider |

A video or audio file is offered only when stored. `last_used_at` is updated on every share and play. `<queries>` lists `com.whatsapp`, `com.whatsapp.w4b`, `com.facebook.katana`, `com.google.android.youtube`. If the chosen app disappears, fall back to the system menu.

**Open in app.** `ACTION_VIEW` on `canonical_url` (`original_url` for Facebook), package set to the platform's app if installed, otherwise without a package.

## 11. Security and privacy
- Exported components: launcher activity and `ShareReceiverActivity` only. All `PendingIntent`s immutable.
- `usesCleartextTraffic="false"`. No certificate pinning: there is no first-party host.
- FileProvider exposes only `filesDir/media` and `cacheDir/export`.
- The transcript key is entered by the user, never in the repository, a log, a backup or a crash message. Consent is asked once, naming the service and what is sent.
- Release builds log no links, titles or transcript text.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS` (asked at the first download). No storage permission.
- "Delete everything" in Settings: cancel jobs, delete media created by the app, clear database, thumbnails, transcript key and settings.

## 12. Environments, build and release
- `debug` (`app.cliptiffin.debug`) and `release`. A `FakeVideoEngine` can replace the real one in tests and UI work.
- GitHub Actions: on every pull request, lint, unit tests, screenshot tests, debug build, size check. Emulator tests nightly and on demand.
- Release: tag → signed APK on GitHub Releases. The signing key stays in GitHub secrets **and** in your own backup; losing it means users cannot update.
- Dependabot and secret scanning on.

## 13. Budgets
| Item | Budget |
|---|---|
| Share tap → saved | ≤ 1 s |
| Cold start | ≤ 1.5 s, mid-range phone |
| Search in 1,000 clips with transcripts | ≤ 200 ms |
| arm64 APK | ≤ 35 MB |

## 14. Decision log
| ID | Decision | Alternatives | Trade-off accepted |
|---|---|---|---|
| ADR-1 | Native Kotlin and Compose | Vue + Capacitor (closest to your stack), Flutter | New language for you. Share target, long downloads, embedded Python and native speech all need native code anyway; a web layer adds a bridge without removing it |
| ADR-2 | No backend | Python server running yt-dlp | A server would suit your Python skills, but costs money, is a single address for sites to block, and makes you the one downloading for others |
| ADR-3 | Manual dependency injection | Hilt | A little hand wiring; fewer plugins to break on a brand-new toolchain |
| ADR-4 | youtubedl-android behind `VideoEngine` | NewPipe Extractor (does not cover Facebook), own build | Tied to a library last released Nov 2025; replaceable |
| ADR-5 | GPL-3.0 | – | Required by ADR-4 when the app is distributed |
| ADR-6 | GitHub Releases, not Play | Play, F-Droid | Users must allow installing from outside Play |
| ADR-7 | One download at a time | Parallel | Slower for large batches; far simpler and gentler on rate limits |
| ADR-8 | WorkManager for all versions | User-initiated jobs on Android 14+ | Android's docs prefer the latter for user-started downloads; two code paths are not worth it for v1 |
| ADR-9 | **Replaced in 0.2.** Captions first, then Groq with your own free key, then paste or import | whisper.cpp on the phone; Supadata; scraping transcript websites | Sound of some clips leaves the phone, and a free allowance can shrink. In return: a much larger model, no native code, and two large build steps gone |
| ADR-10 | No sign-in for private posts | Stored cookies | Some Facebook posts will not download |
| ADR-12 | Join media with Android's own tools, not ffmpeg | Bundled ffmpeg | H.264 up to 1080p only, no embedded tags; 36 MB smaller and no 16 KB problem |
| ADR-11 | Files visible in the gallery by default | Hidden | Matches "download" as people understand it; can be switched off |

## 15. Open questions
- Which phone will the app live on? It must be 64-bit with Android 10 or later.
- Which languages should SP-3 test?
