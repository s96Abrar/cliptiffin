# Phase 3 build sheet: Data core

Branch `phase-3-data`. Nothing new on screen. Read `CLAUDE.md`, then this file step by step. The schema and signatures are in TRD §3 and §5; this sheet doesn't repeat them.

**Proven before you start.** Everything under a `file:` comment below was compiled and run with the versions of TRD §2.1: Robolectric API 36 (SQLite 3.44.3), plain JVM tests for `link`. **Not run:** `GalleryTarget` (only compiled; needs an emulator) and Android 10's older SQLite (`device-extra` covers it).

## 0. Before the first step

**Order: P3.1, P3.2, P3.3, P3.4, P3.5, P3.7, P3.8, P3.6, P3.9, P3.10.** One commit per step, named after its number. P3.6 needs P3.7 and P3.8.

**Copy proven code with this command, never by hand.** It writes the block that follows `<!-- file: PATH -->` in this sheet. Give one or more paths:
```bash
mkdir -p build && cat > build/take.py <<'EOS'
import os, re, sys
sheet = open("docs/phases/phase-3.md", encoding="utf-8").read()
for path in sys.argv[1:]:
    code = re.search(r"<!-- file: " + re.escape(path) + r" -->\n```kotlin\n(.*?)```\n", sheet, re.S).group(1)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w", encoding="utf-8").write(code)
    print(path, len(code.splitlines()), "lines")
EOS
python3 build/take.py app/src/main/java/app/cliptiffin/link/HttpCalls.kt
```
`M` below means `app/src/main/java/app/cliptiffin`, `T` means `app/src/test/java/app/cliptiffin`. Tests come first: write the step's tests, see them fail (or not compile), then take or write the code.

**Rules for every test in this phase**
- Forbidden also in tests: `runBlocking`, `Dispatchers.IO`, `Dispatchers.Default`, `Thread.sleep`, `System.currentTimeMillis`. Use `runTest`. For real parallel work use `Executors.newFixedThreadPool(8).asCoroutineDispatcher()` and close it in `@After`.
- `AppDispatchers` in tests: `AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)`.
- Tests with a database: `@RunWith(RobolectricTestRunner::class)`; close the database in `@After`. Parallel tests need a file database: `ClipTiffinDatabase.open(ApplicationProvider.getApplicationContext(), "test.db")`. An in-memory one has no write-ahead log. Give 100-round tests `runTest(timeout = 60.seconds)`.
- `link` and `watch` tests are plain JUnit, without Robolectric.
- Fixtures are on the test classpath as `/fixtures/<name>` (phase 1). Assert the number of rows too, so an empty file can't pass.
- Emulator tests (`androidTest`): **no spaces in method names**, because minSdk 29 can't hold them. Write `TC_DEL_4_file_already_gone`.
- Add the types of each step to `ContractsTest`.

If Gradle reports a missing hash in `gradle/verification-metadata.xml`, a library was not covered in phase 1. Stop and report it.

## P3.1 Link parser and shared title
Files: `M/link/ParsedLink.kt` (TRD §5), `M/link/LinkParser.kt`, `M/link/SharedTitle.kt`; tests `T/link/LinkParserTest.kt`, `T/link/SharedTitleTest.kt`. Rules: TRD §6.1 and §6.3.

Both classes use this one expression, in `LinkParser.kt`:
```kotlin
internal val LINK_IN_TEXT = Regex(
    "https?://[^ \\t\\r\\n<>\"]+" +
        "|(?<![A-Za-z0-9@./_-])(?:(?:www\\.|m\\.|music\\.|web\\.)?(?:youtube|facebook)\\.com|youtu\\.be|fb\\.watch)/[^ \\t\\r\\n<>\"]+",
    RegexOption.IGNORE_CASE,
)
```
`LinkParser.parse`, for each match in `sharedText.take(10_000)`:
1. Drop trailing characters from `.,;:!?)]}'"’”`. No scheme → put `https://` in front.
2. `java.net.URI(address)`. `URISyntaxException` or a null host → `UNSUPPORTED_SITE`. Host in lower case. Split `rawPath` on `/` and drop empty parts.

| Host | Path | Result |
|---|---|---|
| `youtu.be` | first part | YouTube id |
| `youtube.com`, also `www.` `m.` `music.` `web.` | `watch` with `v=`; `shorts/ID`, `live/ID`, `embed/ID` | YouTube id |
| `fb.watch` | first part | token → `https://fb.watch/TOKEN/` |
| `facebook.com`, same prefixes | `reel/ID` | `https://www.facebook.com/reel/ID` |
| | `watch` with `v=ID`; `X/videos/ID`; `X/videos/SLUG/ID` (3 or 4 parts) | `https://www.facebook.com/watch/?v=ID` |
| | `share/TOKEN`, `share/r/TOKEN`, `share/v/TOKEN` | same address on `www.facebook.com`, ending in `/` |
| any other host | | `UNSUPPORTED_SITE` |

- YouTube id `[A-Za-z0-9_-]{11}`, Facebook id `[0-9]{1,30}`, token `[A-Za-z0-9_-]{1,100}`, always with `matches()` on the whole part. Not matching → `NOT_A_VIDEO`.
- Keys: `yt:ID`, `fb:ID`, `fbshare:TOKEN`. YouTube address: `https://www.youtube.com/watch?v=ID`. `originalUrl` is the link found, after step 1.
- First good link wins. Otherwise the most specific error: `NOT_A_VIDEO`, then `UNSUPPORTED_SITE`, then `NO_LINK`.

`SharedTitle.from`: try the subject, then the text. In each: `take(10_000)`, replace `LINK_IN_TEXT` by a space, take the first line with a letter, a digit or a symbol (`Character.getType` is `OTHER_SYMBOL`, `MATH_SYMBOL` or `CURRENCY_SYMBOL`; go by code points, an emoji is two chars). Collapse `[\\p{Z}\\t]+` to one space, trim, drop trailing characters from ``()[]{}'"’”“‘-–—,.:|`` and spaces, cut to 80 code points with `offsetByCodePoints`. Nothing left → null.

**Traps**
- Never write `\d`, `\w`, `\s` or `isDigit()` here. On Android `\d` also matches Bangla digits; on the JVM it doesn't, so tests would not notice.
- `check_forbidden.py` rejects the text `http:` + `//` and `contains("youtu…`. `https?://` is fine.

| Test | Expect |
|---|---|
| `TC-LNK-1 every row of url-cases` | 40 rows: platform, key, canonical address, `needsResolve`, or the error |
| `TC-SEC-1 lookalike hosts` | The rows `lookalike host`, `userinfo trick`, `suffix trick` by name |
| `TC-LNK-1 a link inside a link` | `https://www.facebook.com/l.php?u=https://youtu.be/dQw4w9WgXcQ` → `NOT_A_VIDEO` |
| `TC-LNK-2 a megabyte of anything` | 1,000,000 random characters (`java.util.Random(4)`) from ``https://youtu.be/ facebook.com.w?=&\n"'()ক``, `"https://".repeat(100_000)`, `"www.".repeat(100_000)`: an answer, `@Test(timeout = 2000)`. Took 0.1 s |
| `TC-LNK-3 every row of shared-text-cases` | 10 rows |

Prove: `./gradlew :app:testDebugUnitTest --tests '*LinkParser*' --tests '*SharedTitle*'`

## P3.2 Title cleaner
Files: `M/link/TitleCleaner.kt`, `T/link/TitleCleanerTest.kt`. YouTube: trim, blank → null. Facebook:
1. Split on `" | "`, trim each part.
2. Drop the first part if it is only counts. With `COUNT = "[0-9][0-9.,]*[KMB]? (?:views?|reactions?|comments?|shares?)"` the whole part must match `"$COUNT(?: · $COUNT)*"`, ignoring case.
3. Drop the last part if it equals the trimmed author.
4. Join with `" | "`. If that is empty or matches `Facebook video #[0-9]+`: the first non-empty line of the description, trimmed, else null.

Test `TC-META-5 every row of title-cases`: 10 rows. Row 7 (`How 3 reactions changed my channel`) must stay whole.

## P3.3 Link resolver
Files: `M/link/HttpCalls.kt`, `M/link/LinkResolver.kt`, `T/fakes/RouteToMockServer.kt`, `T/link/LinkResolverTest.kt`. Take the first three from here.

<!-- file: app/src/main/java/app/cliptiffin/link/HttpCalls.kt -->
```kotlin
package app.cliptiffin.link

import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response

/** Runs the call on OkHttp's own threads. Cancelling the coroutine cancels the request. The caller closes the response. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) =
            continuation.resume(response) { _, unused, _ -> unused.close() }
    })
}
```
<!-- file: app/src/main/java/app/cliptiffin/link/LinkResolver.kt -->
```kotlin
package app.cliptiffin.link

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** Finds the video behind a Facebook share link by following its redirects by hand. TRD §6.2. */
class LinkResolver(client: OkHttpClient, private val dispatchers: AppDispatchers) {
    // newBuilder keeps the interceptors, so the tests' RouteToMockServer still works.
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .callTimeout(REQUEST_SECONDS, TimeUnit.SECONDS)
        .build()

    suspend fun resolve(link: ParsedLink): Outcome<ParsedLink> = withContext(dispatchers.io) {
        if (!link.needsResolve) return@withContext Outcome.Ok(link)
        var address = link.canonicalUrl.toHttpUrlOrNull()
        repeat(MAX_REQUESTS) {
            val asked = address?.takeIf(::mayAsk) ?: return@withContext failed(ErrorCode.UNKNOWN)
            val answer = try { ask(asked) } catch (_: IOException) { return@withContext failed(ErrorCode.OFFLINE) }
            if (answer.status == 429) return@withContext failed(ErrorCode.RATE_LIMITED)
            if (answer.status !in REDIRECTS || answer.location == null) return@withContext failed(ErrorCode.UNKNOWN)
            // Resolved against the address asked for, never response.request.url: a test may have routed that elsewhere.
            val next = asked.resolve(answer.location)?.takeIf(::mayAsk) ?: return@withContext failed(ErrorCode.UNKNOWN)
            if (next.pathSegments.first() in SIGN_IN) {
                val video = next.queryParameter("next")?.let(::videoIn) ?: return@withContext failed(ErrorCode.LOGIN_REQUIRED)
                return@withContext Outcome.Ok(video.copy(originalUrl = link.originalUrl))
            }
            videoIn(next.toString())?.let { return@withContext Outcome.Ok(it.copy(originalUrl = link.originalUrl)) }
            address = next
        }
        failed(ErrorCode.UNKNOWN)
    }

    private class Answer(val status: Int, val location: String?)

    private suspend fun ask(address: HttpUrl): Answer {
        val call = http.newCall(Request.Builder().url(address).build())
        val response = call.await()
        val answer = Answer(response.code, response.header("Location"))
        // Cancel first: closing alone would read on for up to 100 ms to save the connection.
        call.cancel()
        response.close()
        return answer
    }

    private fun mayAsk(url: HttpUrl) =
        url.isHttps && url.port == 443 && url.host in HOSTS && url.username.isEmpty() && url.password.isEmpty()

    private fun videoIn(address: String): ParsedLink? =
        (LinkParser.parse(address) as? Outcome.Ok)?.value?.takeIf { it.platform == Platform.FACEBOOK && !it.needsResolve }

    private fun failed(code: ErrorCode) = Outcome.Err(AppError(code))

    private companion object {
        const val MAX_REQUESTS = 5
        const val REQUEST_SECONDS = 10L
        val HOSTS = setOf("www.facebook.com", "m.facebook.com", "web.facebook.com", "facebook.com", "fb.watch")
        val SIGN_IN = setOf("login", "login.php")
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}
```
<!-- file: app/src/test/java/app/cliptiffin/fakes/RouteToMockServer.kt -->
```kotlin
package app.cliptiffin.fakes

import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/** Sends every request to the test server, after production code has checked its address. [asked] holds the real addresses. */
class RouteToMockServer(private val server: MockWebServer) : Interceptor {
    val asked = CopyOnWriteArrayList<HttpUrl>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        asked += request.url
        val here = server.url("/")
        val url = request.url.newBuilder().scheme(here.scheme).host(here.host).port(here.port).build()
        return chain.proceed(request.newBuilder().url(url).header("X-Asked", request.url.toString()).build())
    }
}
```

**Traps**
- Resolve `Location` against the address asked for. `response.request.url` is the test server's address in tests, and the tests would then pass or fail for the wrong reason.
- `call.cancel()` stands before `response.close()`. Without it, two answers with 50 MB bodies made the app read 100 MB. With it: 135 bytes.
- OkHttp itself repeats a 503 with `Retry-After: 0` once, to the same host. Known and harmless.
- `MockWebServer().use { }` once for each fixture row, so `requestCount` starts at 0. Build responses with `MockResponse.Builder()`.

| Test | Expect |
|---|---|
| `TC-RES-1 every row of redirect-cases` | 19 rows: result or error, `originalUrl` = the shared link, `server.requestCount` = `requests` |
| `TC-RES-2 no other host is ever asked` | In every row, each address in `route.asked` is `https` on `www.facebook.com`, `m.facebook.com` or `fb.watch` |
| `TC-RES-2 tricks in Location` | One request and `UNKNOWN` for each: `https://www.facebook.com:8443/x`, `https://evil@www.facebook.com/x`, `//evil.example/reel/1`, `intent://www.facebook.com/#Intent;end`, `fb://reel/1`, `https://facebook.com.evil.example/`, `https://localhost/`, `https://[::1]/`, `https://www.facebook.com%2eevil.example/`, `\\evil.example\reel\1`, `http://www.facebook.com/reel/1`, `https://www.youtube.com/watch?v=dQw4w9WgXcQ` |
| `TC-RES-2 sign-in page naming something else` | `LOGIN_REQUIRED` for `next=` an encoded YouTube link, `/reel/1`, and an encoded `/share/r/abc/` link |
| `TC-RES-1 no cookies` | A client whose `CookieJar` always returns a cookie: no request has a `Cookie` header |
| `TC-RES-2 the body is not read` | Two answers with `Buffer().write(ByteArray(50_000_000))`; a `SocketFactory` whose sockets count the bytes of `getInputStream().read(b, off, len)`: under 200,000 |
| `TC-RES-6 timeout` | `headersDelay(20, SECONDS)` → `OFFLINE` (takes 10 real seconds); `onRequestStart(SocketEffect.CloseSocket())`, enqueued twice → `OFFLINE` |
| `TC-RES-6 cancelling stops the request` | Launch on an own thread, `server.takeRequest()`, `cancelAndJoin()` returns at once while the answer is delayed by 8 s |

## P3.4 Database
Files: `app/build.gradle.kts`, `M/data/db/*`, `app/schemas/…/1.json` (**already in the branch, made by the proven code**), `T/data/db/DatabaseTest.kt`.

1. In `app/build.gradle.kts`, if it isn't there: the KSP and serialization plugins, `ksp(libs.room.compiler)`, and at top level
   ```kotlin
   ksp { arg("room.schemaLocation", "$projectDir/schemas") }
   ```
2. Make `Entities.kt` and `FtsTokenchars.kt` from the TRD and the fixture. Don't type them:

```bash
python3 - <<'EOS'
import os, re
folder = "app/src/main/java/app/cliptiffin/data/db/"
os.makedirs(folder, exist_ok=True)
trd = open("docs/sdlc/TRD.md", encoding="utf-8").read()
entities = re.search(r"### 3\.1 Entities.*?```kotlin\n(.*?)\n@Database\(", trd, re.S).group(1).rstrip()
room = ["ColumnInfo", "Entity", "ForeignKey", "Fts4", "FtsOptions", "Index", "PrimaryKey"]
core = ["ErrorCode", "JobStage", "JobState", "JobType", "MediaKind", "MetaState", "Platform", "TranscriptSource", "VideoQuality", "WatchState"]
imports = [f"import androidx.room.{n}" for n in room] + [f"import app.cliptiffin.core.{n}" for n in core]
open(folder + "Entities.kt", "w", encoding="utf-8").write("package app.cliptiffin.data.db\n\n" + "\n".join(imports) + "\n\n" + entities + "\n")
marks = re.findall(r"\\u[0-9A-F]{4}", open("docs/testing/fixtures/fts-tokenchars.txt").read())
assert len(marks) == 226
lines = ['        "' + "".join(marks[i:i + 16]) + '"' for i in range(0, 226, 16)]
open(folder + "FtsTokenchars.kt", "w").write(
    "package app.cliptiffin.data.db\n\n"
    "/** Marks that belong to a word. SQLite otherwise cuts Bangla at every vowel sign. Part of the schema: never change it. */\n"
    'const val FTS_TOKENCHARS: String =\n    "tokenchars=" +\n' + " +\n".join(lines) + "\n")
EOS
```

3. Take the eight files below and the test.
4. Build. `git diff --exit-code app/schemas` must be clean, and `identityHash` in `1.json` is `064eb3d3431ab3c2c621a0a237a5ec0c`. **If either differs, an entity differs from the TRD. Fix the entity, never the hash.**

DAOs are not part of the schema; later phases may add queries to them.

<!-- file: app/src/main/java/app/cliptiffin/data/db/ClipTiffinDatabase.kt -->
```kotlin
package app.cliptiffin.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** SQLite before Android 12 accepts 999 values in one statement. Longer id lists are cut into pieces of this size. */
const val MAX_IDS = 500

@Database(
    entities = [ClipEntity::class, MediaFileEntity::class, JobEntity::class, TranscriptEntity::class,
        SegmentEntity::class, ClipFtsEntity::class, TrashEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ClipTiffinDatabase : RoomDatabase() {
    abstract fun clips(): ClipDao
    abstract fun library(): LibraryDao
    abstract fun media(): MediaDao
    abstract fun jobs(): JobDao
    abstract fun transcripts(): TranscriptDao
    abstract fun search(): SearchDao
    abstract fun trash(): TrashDao

    companion object {
        const val FILE_NAME = "cliptiffin.db"

        fun open(context: Context, name: String = FILE_NAME): ClipTiffinDatabase =
            Room.databaseBuilder(context.applicationContext, ClipTiffinDatabase::class.java, name)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/ClipDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.WatchState

@Dao
interface ClipDao {
    @Insert suspend fun insert(clip: ClipEntity): Long

    @Query("SELECT * FROM clip WHERE media_key = :key")
    suspend fun byKey(key: String): ClipEntity?

    /** Also a deleted clip. For transactions only, never for a screen. */
    @Query("SELECT * FROM clip WHERE id = :id")
    suspend fun byId(id: Long): ClipEntity?

    @Query("UPDATE clip SET saved_at = :now, deleted_at = NULL WHERE id = :id")
    suspend fun savedAgain(id: Long, now: Long)

    // Titles
    @Query("UPDATE clip SET title = :title, title_edited = 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun rename(id: Long, title: String): Int

    @Query(
        """UPDATE clip SET title = NULL, title_edited = 0, meta_state = 'PENDING', meta_error = NULL, meta_attempts = 0
           WHERE id = :id AND title_edited = 1 AND deleted_at IS NULL""",
    )
    suspend fun forgetOwnTitle(id: Long): Int

    // Details. Each keeps an edited title, and none can touch a deleted clip.
    @Query(
        """UPDATE clip SET title = CASE WHEN title_edited = 1 THEN title ELSE COALESCE(:title, title) END,
             author = COALESCE(:author, author), meta_state = 'BASIC', meta_error = NULL
           WHERE id = :id AND deleted_at IS NULL AND meta_state = 'PENDING'""",
    )
    suspend fun applyBasic(id: Long, title: String?, author: String?): Int

    @Query(
        """UPDATE clip SET title = CASE WHEN title_edited = 1 THEN title ELSE COALESCE(:title, title) END,
             author = COALESCE(:author, author), duration_ms = COALESCE(:durationMs, duration_ms),
             sizes_json = COALESCE(:sizesJson, sizes_json),
             meta_state = 'OK', meta_error = NULL, meta_attempts = 0, meta_checked_at = :now
           WHERE id = :id AND deleted_at IS NULL""",
    )
    suspend fun applyDetails(id: Long, title: String?, author: String?, durationMs: Long?, sizesJson: String?, now: Long): Int

    @Query(
        """UPDATE clip SET thumb_path = :path, thumb_width = :width, thumb_height = :height, average_color = :color
           WHERE id = :id AND deleted_at IS NULL""",
    )
    suspend fun applyThumbnail(id: Long, path: String, width: Int, height: Int, color: Int): Int

    /** SQLite reads every value on the right before it writes, so both uses of meta_attempts see the old number. */
    @Query(
        """UPDATE clip SET meta_error = :code, meta_checked_at = :now, meta_attempts = meta_attempts + 1,
             meta_state = CASE WHEN :mayRepeat AND meta_attempts + 1 < 3 THEN meta_state ELSE 'FAILED' END
           WHERE id = :id AND deleted_at IS NULL""",
    )
    suspend fun applyDetailsError(id: Long, code: ErrorCode, mayRepeat: Boolean, now: Long): Int

    @Query(
        """UPDATE clip SET meta_attempts = 0,
             meta_state = CASE WHEN title IS NOT NULL AND title_edited = 0 THEN 'BASIC' ELSE 'PENDING' END
           WHERE id = :id AND deleted_at IS NULL AND meta_state = 'FAILED'""",
    )
    suspend fun retryDetails(id: Long): Int

    @Query(
        """UPDATE clip SET meta_attempts = 0,
             meta_state = CASE WHEN title IS NOT NULL AND title_edited = 0 THEN 'BASIC' ELSE 'PENDING' END
           WHERE deleted_at IS NULL AND meta_state = 'FAILED' AND meta_error NOT IN (:never)
             AND (meta_checked_at IS NULL OR meta_checked_at <= :checkedBefore)""",
    )
    suspend fun retryAllDetails(never: List<ErrorCode>, checkedBefore: Long): Int

    /** What DetailsWorker still has to do, newest first (TRD §7.6). */
    @Query(
        """SELECT * FROM clip WHERE deleted_at IS NULL AND meta_state IN ('PENDING', 'BASIC')
           ORDER BY saved_at DESC, id DESC""",
    )
    suspend fun waitingForDetails(): List<ClipEntity>

    // Resolving and merging
    @Query(
        """UPDATE clip SET media_key = :mediaKey, canonical_url = :canonicalUrl, needs_resolve = 0,
             meta_state = 'PENDING', meta_error = NULL, meta_attempts = 0 WHERE id = :id""",
    )
    suspend fun resolved(id: Long, mediaKey: String, canonicalUrl: String)

    @Query(
        """UPDATE clip SET saved_at = :savedAt, shared_title = :sharedTitle, title = :title, title_edited = :titleEdited,
             watch_state = :watchState, watched_at = :watchedAt, last_opened_at = :lastOpenedAt, position_ms = :positionMs,
             deleted_at = NULL WHERE id = :id""",
    )
    suspend fun merged(
        id: Long, savedAt: Long, sharedTitle: String?, title: String?, titleEdited: Boolean,
        watchState: WatchState, watchedAt: Long?, lastOpenedAt: Long?, positionMs: Long,
    )

    @Query("DELETE FROM clip WHERE id = :id")
    suspend fun deleteNow(id: Long)

    // Watching
    @Query("SELECT id, watch_state FROM clip WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun watchStates(ids: List<Long>): List<IdAndWatchState>

    @Query(
        """UPDATE clip SET watch_state = :state, watched_at = CASE WHEN :state = 'WATCHED' THEN :now END
           WHERE id = :id AND watch_state != :state""",
    )
    suspend fun setWatchState(id: Long, state: WatchState, now: Long)

    @Query("UPDATE clip SET last_opened_at = :now WHERE id IN (:ids)")
    suspend fun opened(ids: List<Long>, now: Long)

    @Query("UPDATE clip SET position_ms = :positionMs WHERE id = :id AND position_ms != :positionMs")
    suspend fun setPosition(id: Long, positionMs: Long)

    // Deleting. MAX_IDS ids at most.
    @Query("UPDATE clip SET deleted_at = :now WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun hide(ids: List<Long>, now: Long)

    @Query("UPDATE clip SET deleted_at = NULL WHERE id IN (:ids)")
    suspend fun unhide(ids: List<Long>)

    @Query("DELETE FROM clip WHERE deleted_at <= :limit")
    suspend fun purge(limit: Long): Int

    @Query("SELECT EXISTS (SELECT 1 FROM clip WHERE id = :id AND deleted_at IS NULL)")
    suspend fun isThere(id: Long): Boolean

    // The search row (DATA-6)
    @Insert suspend fun insertSearchRow(row: ClipFtsEntity)

    @Query("UPDATE clip_fts SET title = :title, author = :author WHERE rowid = :id")
    suspend fun updateSearchTitle(id: Long, title: String, author: String)

    @Query("UPDATE clip_fts SET body = :body WHERE rowid = :id")
    suspend fun updateSearchBody(id: Long, body: String)

    @Query("DELETE FROM clip_fts WHERE rowid = :id")
    suspend fun deleteSearchRow(id: Long)

    @Query("DELETE FROM clip_fts WHERE rowid IN (SELECT id FROM clip WHERE deleted_at <= :limit)")
    suspend fun purgeSearchRows(limit: Long)
}

data class IdAndWatchState(val id: Long, @androidx.room.ColumnInfo(name = "watch_state") val watchState: WatchState)
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/LibraryDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import kotlinx.coroutines.flow.Flow

/** One library row as the database returns it. The unique indexes make sure each join finds at most one row. */
data class LibraryItem(
    val id: Long,
    val platform: Platform,
    @ColumnInfo(name = "shown_title") val shownTitle: String?,
    val author: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
    @ColumnInfo(name = "thumb_path") val thumbPath: String?,
    @ColumnInfo(name = "thumb_width") val thumbWidth: Int?,
    @ColumnInfo(name = "thumb_height") val thumbHeight: Int?,
    @ColumnInfo(name = "average_color") val averageColor: Int?,
    @ColumnInfo(name = "meta_state") val metaState: MetaState,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    @ColumnInfo(name = "watch_state") val watchState: WatchState,
    @ColumnInfo(name = "position_ms") val positionMs: Long,
    @ColumnInfo(name = "video_bytes") val videoBytes: Long?,
    @ColumnInfo(name = "audio_bytes") val audioBytes: Long?,
    @ColumnInfo(name = "has_text") val hasText: Boolean,
    @ColumnInfo(name = "video_job") val videoJob: Long?,
    @ColumnInfo(name = "video_state") val videoState: JobState?,
    @ColumnInfo(name = "video_error") val videoError: ErrorCode?,
    @ColumnInfo(name = "audio_job") val audioJob: Long?,
    @ColumnInfo(name = "audio_state") val audioState: JobState?,
    @ColumnInfo(name = "audio_error") val audioError: ErrorCode?,
    @ColumnInfo(name = "text_job") val textJob: Long?,
    @ColumnInfo(name = "text_state") val textState: JobState?,
    @ColumnInfo(name = "text_error") val textError: ErrorCode?,
)

private const val ITEMS = """
SELECT c.id, c.platform, COALESCE(c.title, c.shared_title) AS shown_title, c.author, c.duration_ms,
  c.thumb_path, c.thumb_width, c.thumb_height, c.average_color, c.meta_state, c.saved_at, c.watch_state, c.position_ms,
  v.size_bytes AS video_bytes, a.size_bytes AS audio_bytes, t.id IS NOT NULL AS has_text,
  jv.id AS video_job, jv.state AS video_state, jv.error_code AS video_error,
  ja.id AS audio_job, ja.state AS audio_state, ja.error_code AS audio_error,
  jt.id AS text_job, jt.state AS text_state, jt.error_code AS text_error
FROM clip c
LEFT JOIN media_file v ON v.clip_id = c.id AND v.kind = 'VIDEO' AND v.deleted_at IS NULL
LEFT JOIN media_file a ON a.clip_id = c.id AND a.kind = 'AUDIO' AND a.deleted_at IS NULL
LEFT JOIN transcript t ON t.clip_id = c.id
LEFT JOIN job jv ON jv.clip_id = c.id AND jv.type = 'VIDEO'
LEFT JOIN job ja ON ja.clip_id = c.id AND ja.type = 'AUDIO'
LEFT JOIN job jt ON jt.clip_id = c.id AND jt.type = 'TRANSCRIPT'
"""

data class StateCount(@ColumnInfo(name = "watch_state") val watchState: WatchState, val amount: Int)

data class ClipWithAll(
    @Embedded val clip: ClipEntity,
    @Relation(parentColumn = "id", entityColumn = "clip_id") val media: List<MediaFileEntity>,
    @Relation(parentColumn = "id", entityColumn = "clip_id") val jobs: List<JobEntity>,
    @Relation(parentColumn = "id", entityColumn = "clip_id") val transcript: TranscriptEntity?,
)

@Dao
interface LibraryDao {
    /** [sort] is the name of a LibrarySort. [chosen]: at least one of the four "on this phone" filters is set. */
    @Query(
        ITEMS + """
WHERE c.deleted_at IS NULL AND c.watch_state IN (:states)
  AND (:platform IS NULL OR c.platform = :platform)
  AND (NOT :short OR c.duration_ms < 180000)
  AND (NOT :chosen OR (:video AND v.id IS NOT NULL) OR (:audio AND a.id IS NOT NULL) OR (:text AND t.id IS NOT NULL)
    OR (:nothing AND v.id IS NULL AND a.id IS NULL AND t.id IS NULL))
ORDER BY CASE WHEN :sort = 'SHORTEST' THEN c.duration_ms IS NULL END,
  CASE WHEN :sort = 'SHORTEST' THEN c.duration_ms END,
  CASE WHEN :sort = 'OLDEST' THEN c.saved_at END,
  c.saved_at DESC, c.id DESC
""",
    )
    fun items(
        states: List<WatchState>, platform: Platform?, short: Boolean,
        chosen: Boolean, video: Boolean, audio: Boolean, text: Boolean, nothing: Boolean, sort: String,
    ): Flow<List<LibraryItem>>

    @Query(
        ITEMS + """
WHERE c.deleted_at IS NULL AND c.watch_state = 'WATCHING'
ORDER BY c.last_opened_at DESC, c.saved_at DESC, c.id DESC LIMIT 5
""",
    )
    fun continueRow(): Flow<List<LibraryItem>>

    @Query("SELECT watch_state, COUNT(*) AS amount FROM clip WHERE deleted_at IS NULL GROUP BY watch_state")
    fun counts(): Flow<List<StateCount>>

    @Transaction
    @Query("SELECT * FROM clip WHERE id = :id AND deleted_at IS NULL")
    fun clip(id: Long): Flow<ClipWithAll?>

    /** For search results; the caller restores the order. At most 100 ids. */
    @Query(ITEMS + "WHERE c.deleted_at IS NULL AND c.id IN (:ids)")
    suspend fun itemsById(ids: List<Long>): List<LibraryItem>
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/MediaDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import kotlinx.coroutines.flow.Flow

data class KindBytes(val kind: MediaKind, val bytes: Long)

data class StoredFileItem(
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    @ColumnInfo(name = "clip_title") val clipTitle: String?,
    val platform: Platform,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    @ColumnInfo(name = "thumb_path") val thumbPath: String?,
    val kind: MediaKind,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "is_protected") val isProtected: Boolean,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "watch_state") val watchState: WatchState,
    @ColumnInfo(name = "watched_at") val watchedAt: Long?,
    @ColumnInfo(name = "has_active_job") val hasActiveJob: Boolean,
)

private const val STORED_FILES = """
SELECT m.id AS media_id, m.clip_id, COALESCE(c.title, c.shared_title) AS clip_title, c.platform, c.saved_at, c.thumb_path,
  m.kind, m.size_bytes, m.is_protected, m.last_used_at, c.watch_state, c.watched_at,
  EXISTS (SELECT 1 FROM job j WHERE j.clip_id = m.clip_id AND j.state IN ('QUEUED', 'RUNNING')) AS has_active_job
FROM media_file m JOIN clip c ON c.id = m.clip_id
WHERE m.deleted_at IS NULL AND c.deleted_at IS NULL
ORDER BY m.size_bytes DESC, m.id
"""

@Dao
interface MediaDao {
    @Insert suspend fun insert(file: MediaFileEntity): Long

    /** Hidden rows too: the unique index counts them. */
    @Query("SELECT * FROM media_file WHERE clip_id = :clipId")
    suspend fun allOfClip(clipId: Long): List<MediaFileEntity>

    @Query("SELECT * FROM media_file WHERE clip_id = :clipId AND kind = :kind")
    suspend fun ofKind(clipId: Long, kind: MediaKind): MediaFileEntity?

    @Query("DELETE FROM media_file WHERE id = :id")
    suspend fun deleteNow(id: Long)

    @Query("UPDATE media_file SET clip_id = :clipId WHERE id = :id")
    suspend fun moveTo(id: Long, clipId: Long)

    @Query("SELECT kind, SUM(size_bytes) AS bytes FROM media_file WHERE deleted_at IS NULL GROUP BY kind")
    fun bytesByKind(): Flow<List<KindBytes>>

    @Query(STORED_FILES) fun storedFiles(): Flow<List<StoredFileItem>>
    @Query(STORED_FILES) suspend fun storedFilesNow(): List<StoredFileItem>

    @Query("UPDATE media_file SET is_protected = :value WHERE id = :id")
    suspend fun setProtected(id: Long, value: Boolean)

    @Query("UPDATE media_file SET last_used_at = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long)

    // Removing. MAX_IDS ids at most.
    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM media_file WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun bytesOf(ids: List<Long>): Long

    @Query("UPDATE media_file SET deleted_at = :now WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun hide(ids: List<Long>, now: Long)

    @Query("UPDATE media_file SET deleted_at = NULL WHERE id IN (:ids)")
    suspend fun unhide(ids: List<Long>)

    @Query("DELETE FROM media_file WHERE deleted_at <= :limit")
    suspend fun purge(limit: Long): Int
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/JobDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.JobType
import app.cliptiffin.core.VideoQuality
import kotlinx.coroutines.flow.Flow

data class JobWithClip(
    @Embedded val job: JobEntity,
    @ColumnInfo(name = "shown_title") val shownTitle: String?,
    @ColumnInfo(name = "clip_thumb") val thumbPath: String?,
)

@Dao
interface JobDao {
    @Insert suspend fun insert(job: JobEntity): Long

    @Query("SELECT * FROM job WHERE id = :id") suspend fun byId(id: Long): JobEntity?
    @Query("SELECT * FROM job WHERE clip_id = :clipId") suspend fun allOfClip(clipId: Long): List<JobEntity>
    @Query("SELECT * FROM job WHERE clip_id = :clipId AND type = :type") suspend fun ofType(clipId: Long, type: JobType): JobEntity?
    @Query("DELETE FROM job WHERE id = :id") suspend fun deleteNow(id: Long)
    @Query("UPDATE job SET clip_id = :clipId WHERE id = :id") suspend fun moveTo(id: Long, clipId: Long)

    @Query(
        """SELECT j.*, COALESCE(c.title, c.shared_title) AS shown_title, c.thumb_path AS clip_thumb
           FROM job j JOIN clip c ON c.id = j.clip_id WHERE c.deleted_at IS NULL ORDER BY j.created_at, j.id""",
    )
    fun observe(): Flow<List<JobWithClip>>

    /** Asked again: as good as new, except its id. Never a job that is waiting or running. */
    @Query(
        """UPDATE job SET state = 'QUEUED', quality = :quality, then_share = :thenShare, allow_metered = 0,
             needs_media = CASE WHEN type = 'TRANSCRIPT' THEN 0 ELSE 1 END, stage = NULL, attempts = 0, interruptions = 0,
             engine_retried = 0, not_before = 0, retry_at = NULL, error_code = NULL, bytes_needed = NULL, output_uri = NULL,
             created_at = :now, updated_at = :now
           WHERE id = :id AND state NOT IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun askAgain(id: Long, quality: VideoQuality?, thenShare: Boolean, now: Long): Int

    /** Try again: keeps the quality, "Use mobile data" and "then share". */
    @Query(
        """UPDATE job SET state = 'QUEUED', needs_media = CASE WHEN type = 'TRANSCRIPT' THEN 0 ELSE 1 END,
             stage = NULL, attempts = 0, interruptions = 0, engine_retried = 0, not_before = 0, retry_at = NULL,
             error_code = NULL, bytes_needed = NULL, created_at = :now, updated_at = :now
           WHERE id = :id AND state IN ('FAILED', 'CANCELLED')""",
    )
    suspend fun retry(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'QUEUED', needs_media = CASE WHEN type = 'TRANSCRIPT' THEN 0 ELSE 1 END,
             stage = NULL, attempts = 0, interruptions = 0, engine_retried = 0, not_before = 0, retry_at = NULL,
             error_code = NULL, bytes_needed = NULL, updated_at = :now
           WHERE state = 'FAILED' AND error_code = 'EXTRACTOR_OUTDATED'""",
    )
    suspend fun requeueOutdated(now: Long): Int

    @Query(
        """UPDATE job SET state = 'CANCELLED', stage = NULL, updated_at = :now
           WHERE id = :id AND state IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun cancel(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'CANCELLED', stage = NULL, updated_at = :now
           WHERE clip_id IN (:clipIds) AND state IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun cancelOfClips(clipIds: List<Long>, now: Long): Int

    @Query("SELECT id FROM job WHERE state IN ('QUEUED', 'RUNNING')") suspend fun activeIds(): List<Long>

    @Query("UPDATE job SET allow_metered = 1, updated_at = :now WHERE id = :id AND state = 'QUEUED'")
    suspend fun useMobileData(id: Long, now: Long): Int

    // For the queue in phase 6 (TRD §7.3). They are here so that their indexes and conditions are tested with the schema.
    @Query(
        """SELECT * FROM job WHERE state = 'QUEUED' AND not_before <= :now
             AND (:unmetered OR NOT :wifiOnly OR allow_metered = 1 OR needs_media = 0)
           ORDER BY created_at, id LIMIT 1""",
    )
    suspend fun nextDue(now: Long, unmetered: Boolean, wifiOnly: Boolean): JobEntity?

    @Query("UPDATE job SET state = 'RUNNING', stage = 'FETCHING', updated_at = :now WHERE id = :id AND state = 'QUEUED'")
    suspend fun start(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'DONE', stage = NULL, output_uri = NULL, error_code = NULL, updated_at = :now
           WHERE id = :id AND state = 'RUNNING'""",
    )
    suspend fun finish(id: Long, now: Long): Int
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/TranscriptDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class SegmentItem(
    @ColumnInfo(name = "transcript_id") val transcriptId: Long,
    val idx: Int,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,
)

data class TranscriptWithSegments(
    @Embedded val transcript: TranscriptEntity,
    @Relation(entity = SegmentEntity::class, parentColumn = "id", entityColumn = "transcript_id") val segments: List<SegmentItem>,
)

@Dao
interface TranscriptDao {
    @Transaction
    @Query("SELECT t.* FROM transcript t JOIN clip c ON c.id = t.clip_id WHERE t.clip_id = :clipId AND c.deleted_at IS NULL")
    fun ofClip(clipId: Long): Flow<TranscriptWithSegments?>

    @Query("SELECT id FROM transcript WHERE clip_id = :clipId") suspend fun idOfClip(clipId: Long): Long?
    @Insert suspend fun insert(transcript: TranscriptEntity): Long
    @Insert suspend fun insertSegments(segments: List<SegmentEntity>)
    @Query("DELETE FROM transcript WHERE clip_id = :clipId") suspend fun deleteOfClip(clipId: Long): Int
    @Query("SELECT s.text FROM transcript_segment s JOIN transcript t ON t.id = s.transcript_id WHERE t.clip_id = :clipId ORDER BY s.idx")
    suspend fun texts(clipId: Long): List<String>
    @Query("UPDATE transcript SET clip_id = :clipId WHERE id = :id") suspend fun moveTo(id: Long, clipId: Long)
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/SearchDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query

/** [columns]: one 32-bit number for each searched word, in the byte order of the phone. Bit 0 title, bit 1 author, bit 2 body. */
class SearchMatch(
    @ColumnInfo(name = "clip_id") val clipId: Long,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    val columns: ByteArray,
)

/** [hit] is "column word byteOffset size" of the first hit, then the start of the next ones. */
data class FirstHit(@ColumnInfo(name = "clip_id") val clipId: Long, val hit: String)

data class LineAround(
    val idx: Int,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,
)

@Dao
interface SearchDao {
    /** Every clip that has all words. matchinfo reads only the index; offsets would read every text again and is 5 times slower. */
    @Query(
        """SELECT clip_fts.rowid AS clip_id, c.saved_at, matchinfo(clip_fts, 'b') AS columns
           FROM clip_fts CROSS JOIN clip c ON c.id = clip_fts.rowid
           WHERE clip_fts MATCH :words AND c.deleted_at IS NULL""",
    )
    suspend fun matches(words: String): List<SearchMatch>

    /**
     * The first hit in each of these clips, for clips with hits in the text only: offsets() goes column by column, so its
     * first four numbers are then the first hit in the text. Never read more of it: it can be megabytes long.
     * The + keeps SQLite from searching once for each id.
     */
    @Query(
        """SELECT rowid AS clip_id, substr(offsets(clip_fts), 1, 48) AS hit FROM clip_fts
           WHERE clip_fts MATCH :words AND +rowid IN (:ids)""",
    )
    suspend fun firstHits(words: String, ids: List<Long>): List<FirstHit>

    /** Line breaks before [byteOffset] in the stored text. That is the segment's idx. Counted in SQLite: a text can be 2 MB. */
    @Query(
        """SELECT length(CAST(head AS TEXT)) - length(replace(CAST(head AS TEXT), char(10), ''))
           FROM (SELECT substr(CAST(body AS BLOB), 1, :byteOffset) AS head FROM clip_fts WHERE rowid = :clipId)""",
    )
    suspend fun lineAt(clipId: Long, byteOffset: Int): Int

    @Query(
        """SELECT s.idx, s.start_ms, s.end_ms, s.text FROM transcript t JOIN transcript_segment s ON s.transcript_id = t.id
           WHERE t.clip_id = :clipId AND s.idx BETWEEN :from AND :to ORDER BY s.idx""",
    )
    suspend fun lines(clipId: Long, from: Int, to: Int): List<LineAround>
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/db/TrashDao.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** How long Undo is possible. A purge leaves younger deletions alone. */
const val UNDO_MS = 10_000L

/** Files still to be deleted. Always written in the transaction that removes the row pointing at the file. */
@Dao
interface TrashDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(files: List<TrashEntity>)

    @Query("SELECT uri FROM file_trash ORDER BY created_at, uri")
    suspend fun all(): List<String>

    @Query("DELETE FROM file_trash WHERE uri = :uri")
    suspend fun remove(uri: String)

    /** Everything on the phone that belongs to clips deleted at or before [limit]. Run it before ClipDao.purge. */
    @Query(
        """INSERT OR IGNORE INTO file_trash (uri, created_at)
           SELECT uri, :now FROM media_file WHERE clip_id IN (SELECT id FROM clip WHERE deleted_at <= :limit)
           UNION SELECT output_uri, :now FROM job
             WHERE output_uri IS NOT NULL AND clip_id IN (SELECT id FROM clip WHERE deleted_at <= :limit)
           UNION SELECT thumb_path, :now FROM clip WHERE deleted_at <= :limit AND thumb_path IS NOT NULL
           UNION SELECT 'export/' || id, :now FROM clip WHERE deleted_at <= :limit""",
    )
    suspend fun addFilesOfPurgedClips(limit: Long, now: Long)

    @Query(
        """INSERT OR IGNORE INTO file_trash (uri, created_at)
           SELECT uri, :now FROM media_file WHERE deleted_at <= :limit""",
    )
    suspend fun addRemovedFiles(limit: Long, now: Long)
}
```

This test builds a version 1 database from `1.json` alone, puts a row in and opens it with the app's code. The number in it is what stops a silent change: a build rewrites `1.json`, but not the test.

<!-- file: app/src/test/java/app/cliptiffin/data/db/DatabaseTest.kt -->
```kotlin
package app.cliptiffin.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.WatchState
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    // Changing an entity changes this number. Then stop and ask: CLAUDE.md rule 3.
    private val hash = "064eb3d3431ab3c2c621a0a237a5ec0c"

    @Test fun `TC-MIG-1 version 1 is frozen and opens with its data`() = runTest {
        val schema = Json.parseToJsonElement(File("schemas/app.cliptiffin.data.db.ClipTiffinDatabase/1.json").readText()).jsonObject.getValue("database").jsonObject
        fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
        assertThat(schema.text("identityHash")).isEqualTo(hash)
        val entities = schema.getValue("entities").jsonArray.map { it.jsonObject }
        assertThat(entities.map { it.text("tableName") }).containsExactly("clip", "media_file", "job", "transcript", "transcript_segment", "clip_fts", "file_trash")

        val file = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            for (entity in entities) {
                old.execSQL(entity.text("createSql").replace("\${TABLE_NAME}", entity.text("tableName")))
                entity["indices"]?.jsonArray?.forEach { old.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", entity.text("tableName"))) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO clip (media_key, platform, canonical_url, original_url, needs_resolve, saved_at) VALUES ('yt:a', 'YOUTUBE', 'c', 'o', 0, 5)")
            old.version = 1
        }
        val db = ClipTiffinDatabase.open(ApplicationProvider.getApplicationContext(), "old.db")
        with(db.clips().byKey("yt:a")!!) {
            assertThat(listOf(metaState, watchState, titleEdited, positionMs, deletedAt)).containsExactly(MetaState.PENDING, WatchState.NOT_WATCHED, false, 0L, null).inOrder()
        }
        assertThat(db.openHelper.writableDatabase.query("PRAGMA journal_mode").use { it.moveToFirst(); it.getString(0) }).isEqualTo("wal")
        assertThat(db.openHelper.writableDatabase.query("PRAGMA foreign_keys").use { it.moveToFirst(); it.getInt(0) }).isEqualTo(1)
        db.close()
    }
}
```

Add to `DatabaseTest` yourself: `TC-SRCH-2 token characters equal the fixture` (decode `\uXXXX` in the fixture; `FTS_TOKENCHARS` equals `"tokenchars="` + the result; length 237).

**Traps:** SQLite before Android 12 takes 999 values per statement, and "Select all" can send more. Cut id lists with `chunked(MAX_IDS)`. · No type converters: Room stores enums by name.

## P3.5 Files on the phone
Files: `app/build.gradle.kts`, `M/files/MediaTarget.kt`, `M/files/StoredFile.kt` (`StorageUsage`, `StoredFile`), `M/files/FreeSpace.kt`, `M/files/FileNames.kt`, `M/files/WorkDirs.kt`, `M/files/GalleryTarget.kt`, `M/files/PrivateTarget.kt`; fakes `FakeMediaTarget`, `FakeFreeSpace`; tests `FileNamesTest`, `WorkDirsTest`, `PrivateTargetTest`; `app/src/androidTest/java/app/cliptiffin/files/GalleryTargetTest.kt`; `config/min-device-tests.txt`.

- `app/build.gradle.kts`, else Java can't read Bangla file names back on a machine without a UTF-8 locale:
  ```kotlin
  tasks.withType<Test>().configureEach { environment("LC_ALL", "C.UTF-8") }
  ```
- `FreeSpace.kt`: the interface, and `class PhoneFreeSpace(context: Context) : FreeSpace` = `StatFs(context.filesDir.path).availableBytes`.
- `FileNames.forMedia(title, siteId, extension)`, pure Kotlin: replace `\ / : * ? " < > |` and every `Character.isISOControl` character with a space; collapse spaces; trim spaces and dots at both ends; cut to 160 UTF-8 bytes by adding whole code points; trim again; empty → `Clip`. Result `"$title [$siteId].$extension"`. Clean `siteId` to `[A-Za-z0-9_-]` first.
- `WorkDirs(root)`: `dirFor(id)` = `File(root, "$id")`, created. `clear(id)` = delete recursively. `clearOrphans(active, olderThan)` deletes a folder when its name is not the number of an active job **and** `lastModified() < olderThan`; an unknown name counts as not active.
- `FakeMediaTarget`: public `files`, `pending`, `stuck` (uris whose `delete` answers false), `calls`. `createPending` returns `content://fake/<name>`.

<!-- file: app/src/main/java/app/cliptiffin/files/GalleryTarget.kt -->
```kotlin
package app.cliptiffin.files

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.core.net.toUri
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.MediaKind
import java.io.FileDescriptor
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.withContext

/** Movies/ClipTiffin and Music/ClipTiffin. Needs no permission: from Android 10 an app may write and delete its own items. */
class GalleryTarget(context: Context, private val dispatchers: AppDispatchers) : MediaTarget {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val sounds = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    override suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String = withContext(dispatchers.io) {
        val folder = if (kind == MediaKind.VIDEO) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/ClipTiffin")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(if (kind == MediaKind.VIDEO) videos else sounds, values)
        uri?.toString() ?: throw IOException("The gallery made no item")
    }

    override suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T = withContext(dispatchers.io) {
        val file = resolver.openFileDescriptor(uri.toUri(), "rw") ?: throw FileNotFoundException()
        file.use { block(it.fileDescriptor) }
    }

    override suspend fun finish(uri: String): Long = withContext(dispatchers.io) {
        val item = uri.toUri()
        val size = resolver.openFileDescriptor(item, "r")?.use { it.statSize } ?: throw FileNotFoundException()
        val changed = resolver.update(item, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        if (changed == 0) throw FileNotFoundException()
        size
    }

    /**
     * SecurityException has two reasons: the item is gone already, which is as good as deleted, or it belongs to an
     * earlier installation of the app and can't be deleted without asking. Opening it tells which.
     */
    override suspend fun delete(uri: String): Boolean = withContext(dispatchers.io) {
        try {
            resolver.delete(uri.toUri(), null, null) > 0 || !isThere(uri)
        } catch (_: SecurityException) {
            !isThere(uri)
        }
    }

    override suspend fun exists(uri: String): Boolean = withContext(dispatchers.io) { isThere(uri) }

    /** Opening tells the truth also when another app removed the file and left the gallery's row. */
    private fun isThere(uri: String): Boolean = try {
        resolver.openFileDescriptor(uri.toUri(), "r")?.use { true } ?: false
    } catch (_: FileNotFoundException) {
        false
    } catch (_: SecurityException) {
        true
    }

    override suspend fun pendingUris(): List<String> = withContext(dispatchers.io) { pendingIn(videos) + pendingIn(sounds) }

    @Suppress("DEPRECATION") // setIncludePending is the only way on Android 10
    private fun pendingIn(collection: Uri): List<String> {
        val own = "${MediaStore.MediaColumns.IS_PENDING} = 1 AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE '%/ClipTiffin/'"
        val from = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) collection else MediaStore.setIncludePending(collection)
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, own)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        return resolver.query(from, arrayOf(MediaStore.MediaColumns._ID), query, null)?.use { rows ->
            buildList { while (rows.moveToNext()) add(Uri.withAppendedPath(collection, rows.getLong(0).toString()).toString()) }
        }.orEmpty()
    }
}
```
<!-- file: app/src/main/java/app/cliptiffin/files/PrivateTarget.kt -->
```kotlin
package app.cliptiffin.files

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.MediaKind
import java.io.File
import java.io.FileDescriptor
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.withContext

/**
 * Files only this app can see: `file://` addresses in filesDir/media. An unfinished one has an empty `<name>.pending` beside it.
 * [delete] also takes the short names in file_trash: `thumbs/12.jpg` (in filesDir) and `export/12` (in cacheDir).
 */
class PrivateTarget(context: Context, private val dispatchers: AppDispatchers) : MediaTarget {
    private val files: File = context.applicationContext.filesDir
    private val cache: File = context.applicationContext.cacheDir
    private val media = File(files, "media")

    override suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String = withContext(dispatchers.io) {
        media.mkdirs()
        val dot = fileName.lastIndexOf('.').takeIf { it > 0 } ?: fileName.length
        val names = sequenceOf(fileName) + generateSequence(1) { it + 1 }.map { fileName.substring(0, dot) + " ($it)" + fileName.substring(dot) }
        val file = names.map { File(media, it) }.first { it.createNewFile() }
        mark(file).createNewFile()
        Uri.fromFile(file).toString()
    }

    override suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T = withContext(dispatchers.io) {
        RandomAccessFile(existing(uri), "rw").use { block(it.fd) }
    }

    override suspend fun finish(uri: String): Long = withContext(dispatchers.io) {
        val file = existing(uri)
        mark(file).delete()
        file.length()
    }

    override suspend fun delete(uri: String): Boolean = withContext(dispatchers.io) {
        val file = fileOf(uri) ?: return@withContext true    // nothing of ours: never touch it, and forget it
        mark(file).delete()
        file.deleteRecursively()
    }

    override suspend fun exists(uri: String): Boolean = withContext(dispatchers.io) { fileOf(uri)?.isFile == true }

    override suspend fun pendingUris(): List<String> = withContext(dispatchers.io) {
        media.listFiles { file -> file.name.endsWith(PENDING) }.orEmpty()
            .map { Uri.fromFile(File(media, it.name.removeSuffix(PENDING))).toString() }
    }

    private fun mark(file: File) = File(file.path + PENDING)

    private fun existing(uri: String): File = fileOf(uri)?.takeIf { it.isFile } ?: throw FileNotFoundException()

    /** Null for anything outside the app's three folders, `..` and links included. */
    private fun fileOf(uri: String): File? {
        val (folder, file) = when {
            uri.startsWith("file:") -> media to File(uri.toUri().path ?: return null)
            uri.startsWith("thumbs/") -> File(files, "thumbs") to File(files, uri)
            uri.startsWith("export/") -> File(cache, "export") to File(cache, uri)
            else -> return null
        }
        return try {
            file.canonicalFile.takeIf { it.path.startsWith(folder.canonicalPath + File.separator) }
        } catch (_: IOException) {
            null
        }
    }

    private companion object {
        const val PENDING = ".pending"
    }
}
```

| Test | Expect |
|---|---|
| `TC-FILE-2 names` | id `abc`, `mp4`: 80 × 😀 → 40 × 😀 + ` [abc].mp4`; 300 × `ক` → 53 × `ক` (159 bytes); `a/b` → `a b [abc].mp4`; null, `""`, `/`, `..` → `Clip [abc].mp4`; each name can be created with `createNewFile()` in a temporary folder |
| `TC-FILE-2 private files` | Same name twice gives two addresses; both pending; after `finish` one pending; size right; `delete` true, and true again |
| `TC-FILE-2 private target stays in its folders` | `delete` of `thumbs/../keep.txt`, `file://<filesDir>/keep.txt`, `file://<filesDir>/media/../keep.txt`, `export/..`, `thumbs/`, `keep.txt`: `filesDir/keep.txt` still exists. `export/12` removes `cacheDir/export/12` with its content |
| WorkDirs | An active old folder stays, a fresh orphan stays, an old orphan goes |
| Emulator `TC_FILE_2_gallery_names` | `createPending` with the 80-emoji and the Bangla name, write 3 bytes, `finish` = 3, `exists`, `delete` |
| Emulator `TC_DEL_4_file_already_gone` | Pending item listed by `pendingUris`; after `finish` not listed; delete it with `contentResolver.delete`; `exists` false; `delete` true. In P3.8 add: `dropMissing(clipId)` empties the slot |

Raise `config/min-device-tests.txt` by 2. No storage permission: the manifest check stays unchanged.

## P3.7 Watching rules
Files: `M/watch/WatchRules.kt`, `T/watch/WatchRulesTest.kt`. TRD §9A. `OPENED_IN_APP`, `OPENED_OUTSIDE`: Not watched → Watching, else unchanged. `FINISHED`, `SET_WATCHED` → Watched. `SET_NOT_WATCHED`, `SET_WATCHING` → as named. `shouldAskFinished(pending, now)`: false for null, else `now - pending.openedAt in 20_000L..604_800_000L`.

| Test | Expect |
|---|---|
| `TC-WCH-1 every state and event` | All 18 pairs written out as a table in the test |
| `TC-WCH-2 when to ask` | null, 19,999 ms, 20,000, 604,800,000, 604,800,001, −1 → no, no, yes, yes, no, no |

## P3.8 Media, transcript and job repositories
Files: `M/transcript/Segment.kt` (the one data class), `M/data/SearchText.kt`, `M/data/TranscriptRepository.kt`, `M/data/ReplaceMedia.kt`, `M/data/MediaRepository.kt`, `M/jobs/QueueScheduler.kt`, `M/jobs/JobCanceller.kt`, `M/jobs/JobRepository.kt` (with `DownloadItem`, `EnqueueResult`); `T/fakes/RecordingScheduler.kt`; tests with the same names.

**Changed in TRD §5:** `JobRepository` takes a `JobCanceller`, not a `JobRunner`. `JobRunner` needs seven classes of later phases and will implement it. A caller that passes a `JobRunner` still compiles.

<!-- file: app/src/main/java/app/cliptiffin/data/SearchText.kt -->
```kotlin
package app.cliptiffin.data

import java.text.Normalizer

private const val MAX_WORDS = 20
private val JOINERS = Regex("[\\u200C\\u200D]")
private val SPACES = Regex("[\\p{Z}\\t]+")
private val LINE_BREAKS = Regex("\\r\\n|[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]")

/**
 * The one spelling used in clip_fts and in every query. Keyboards write some Bangla letters (ড়, ঢ়, য়) as one
 * character or as two, and joiners are invisible. Without this, a word could miss itself.
 */
fun searchable(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC).replace(JOINERS, "").replace(ARABIC_MARKS, "")

/** One line for each segment, so that counting line breaks gives the segment's idx (TRD §9.5). */
fun searchBody(texts: List<String>): String = texts.joinToString("\n") { searchable(oneLine(it)) }

fun oneLine(text: String): String = text.replace(LINE_BREAKS, " ")

/** `"word*"` for each typed word, or null when nothing can be searched. The star must be inside the quotes. */
fun searchWords(typed: String): String? = searchable(oneLine(typed)).split(SPACES)
    .map { it.replace("\"", "").replace("*", "") }
    .filter { word -> word.codePoints().anyMatch { Character.isLetterOrDigit(it) } }
    .take(MAX_WORDS)
    .joinToString(" ") { "\"$it*\"" }
    .ifEmpty { null }
```
<!-- file: app/src/main/java/app/cliptiffin/data/TranscriptRepository.kt -->
```kotlin
package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.core.Clock
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.SegmentEntity
import app.cliptiffin.data.db.TranscriptEntity
import app.cliptiffin.transcript.Segment
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class TranscriptRepository(private val db: ClipTiffinDatabase, private val clock: Clock) {
    private val dao = db.transcripts()

    fun transcript(clipId: Long): Flow<TranscriptView?> = dao.ofClip(clipId).map { found ->
        found?.let {
            TranscriptView(
                it.transcript.language, it.transcript.source,
                it.segments.sortedBy { line -> line.idx }.map { line -> Segment(line.startMs, line.endMs, line.text) },
            )
        }
    }.distinctUntilChanged().flowOn(db.queryExecutor.asCoroutineDispatcher())

    /** The clip may be gone by now. Then nothing is stored. */
    suspend fun replace(clipId: Long, language: String?, source: TranscriptSource, segments: List<Segment>) = db.withTransaction {
        if (!db.clips().isThere(clipId)) return@withTransaction
        val lines = segments.map { it.copy(text = oneLine(it.text)) }
        dao.deleteOfClip(clipId)
        val id = dao.insert(TranscriptEntity(clipId = clipId, language = language, source = source, createdAt = clock.now()))
        dao.insertSegments(lines.mapIndexed { idx, line ->
            SegmentEntity(transcriptId = id, idx = idx, startMs = line.startMs, endMs = line.endMs, text = line.text)
        })
        db.clips().updateSearchBody(clipId, searchBody(lines.map { it.text }))
    }

    suspend fun remove(clipId: Long) = db.withTransaction {
        dao.deleteOfClip(clipId)
        db.clips().updateSearchBody(clipId, "")
    }
}
```
<!-- file: app/src/main/java/app/cliptiffin/data/ReplaceMedia.kt -->
```kotlin
package app.cliptiffin.data

import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.TrashEntity

/**
 * Puts a finished file in the place of an earlier one of the same kind (DATA-2). Call it inside a transaction.
 * The unique index also counts a hidden row, so that one goes too. The protection stays.
 */
internal suspend fun ClipTiffinDatabase.replaceMedia(file: MediaFileEntity): Long {
    val old = media().ofKind(file.clipId, file.kind) ?: return media().insert(file)
    if (old.uri != file.uri) trash().add(listOf(TrashEntity(old.uri, file.createdAt)))
    media().deleteNow(old.id)
    return media().insert(file.copy(isProtected = file.isProtected || old.isProtected))
}
```

**`MediaRepository`.** `UNDO_MS` is in `TrashDao.kt`. `private val background = db.queryExecutor.asCoroutineDispatcher()`. Which target: `if (uri.startsWith("content:")) gallery else private`.

| Function | Does |
|---|---|
| `usage` | `bytesByKind().distinctUntilChanged().map { … freeSpace.bytes() }.flowOn(background)`; a missing kind is 0 |
| `files` | `storedFiles()` mapped to `StoredFileRow`, `distinctUntilChanged`, `flowOn(background)` |
| `cleanupCandidates` | `storedFilesNow()` mapped to `StoredFile` |
| `remove` | Transaction: `distinct().chunked(MAX_IDS)`; sum of `bytesOf`, then `hide` with `clock.now()`. No file is touched |
| `undoRemove` | `unhide` in pieces |
| `purgeRemoved(now)` | One transaction: `trash().addRemovedFiles(now - UNDO_MS, now)`, then `media().purge(now - UNDO_MS)` |
| `emptyTrash` | **Not** in a transaction. For each uri in `trash().all()`: `delete`; true → remove the row, false → return the uri |
| `dropMissing` | Rows of the clip that are not hidden and whose target says `exists == false`: `deleteNow` |

**`JobRepository`.** All state changes are the conditional updates in `JobDao`; their return value says whether anything changed. Never read a state and then write it.

| Function | Does |
|---|---|
| `enqueue` | Transaction: clip gone or deleted (`clips().isThere`) → `AlreadyActive(0)`. No row of that type → insert `QUEUED`. Else `askAgain`: 1 → `Added(old id)`, 0 → `AlreadyActive(old id)`. Quality is stored for VIDEO only. `needsMedia = type != TRANSCRIPT`. After the transaction, `scheduler.schedule()` only if added |
| `enqueueAll` | One transaction, `distinct()`, quality null (the queue uses the setting). Skips what is stored already. One `schedule()` at the end if any were added |
| `cancel` | `dao.cancel` = 1 → `runner.cancel(id)`, `schedule()`. 0 → nothing |
| `retry`, `useMobileData`, `requeueOutdated` | The update; `schedule()` if it changed something |
| `cancelAll` | `activeIds()`, then `cancel` each |
| `observe` | `DownloadItem`: `clipTitle = shownTitle.orEmpty()`; `waitingForWifi = QUEUED && needsMedia && !allowMetered`; error from `errorCode`, `retryAt`, `bytesNeeded`; `distinctUntilChanged()` |

`RecordingScheduler : DetailsScheduler` and `RecordingQueueScheduler : QueueScheduler` are two classes, each with `var calls`. One class can't have both a plain and a `suspend fun schedule()`. (`DetailsScheduler` comes with P3.6; add that fake there.)

Put clips in with `db.clips().insert(…)` **and** `insertSearchRow(ClipFtsEntity(id, "", "", ""))`: updating a search row that isn't there changes nothing, silently.

| Test | Expect |
|---|---|
| `TC-JOB-12 five taps at once` | 5 parallel `enqueue` on the thread pool: one `Added`, one row, one `schedule()` |
| `TC-JOB-12 asked again after cancel` | Same id, `QUEUED`, new quality, counters 0 |
| `TC-JOB-4 cancel wins over finish` | `start` → 1, again → 0; `cancel`; `finish` → 0 |
| `TC-JOB-21 only outdated jobs come back` | Three `EXTRACTOR_OUTDATED`, one `FORMAT_UNAVAILABLE`: answer 3 |
| `TC-JOB-16 next job` | `nextDue`: skips a `not_before` in the future; on mobile data takes only `allow_metered` or `needs_media = 0`; oldest first |
| `TC-DEL-1 remove one file and undo` | Returned bytes; hidden, back; the later purge leaves it |
| `TC-DEL-3 a stuck file stays in the trash` | `emptyTrash` returns it; next time it goes |
| `DATA-2 a new download replaces the file` | Protected and hidden old file, then `replaceMedia`: one row, new uri, protected, not hidden; old uri in the trash |
| `TC-SRCH-4 replacing a transcript leaves nothing` | One row in `transcript`, only the new lines in `transcript_segment`, old word not found with `db.search().matches` |
| `DATA-4 clip already gone` | `replace` for an unknown clip: no exception, no rows |

## P3.6 Clip repository
Files: `M/data/ClipRepository.kt`, `M/data/SaveResult.kt`, `M/data/LibraryFilter.kt` (`LibraryTab`, `LibrarySort`, `LibraryFilter`), `M/data/ClipRow.kt` (`SlotStatus`, `Slot`, `ClipRow`, `ClipView` and the mappers), `M/data/DetailsScheduler.kt`, `M/link/BasicDetails.kt`, `M/engine/VideoEngine.kt`: **only** the block from `// engine/VideoEngine.kt` to before `// engine/YtDlpCommands.kt` in TRD §5. Copy all types from TRD §5.

<!-- file: app/src/main/java/app/cliptiffin/data/ClipRepository.kt -->
```kotlin
package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.RetryPolicy
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MAX_IDS
import app.cliptiffin.data.db.TrashEntity
import app.cliptiffin.data.db.UNDO_MS
import app.cliptiffin.engine.ClipDetails
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.link.LinkParser
import app.cliptiffin.link.ParsedLink
import app.cliptiffin.link.SharedTitle
import app.cliptiffin.link.TitleCleaner
import app.cliptiffin.watch.WatchEvent
import app.cliptiffin.watch.nextWatchState
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

private const val RETRY_DETAILS_AFTER_MS = 3_600_000L

class ClipRepository(
    private val db: ClipTiffinDatabase,
    private val scheduler: DetailsScheduler,
    private val clock: Clock,
) {
    private val clips = db.clips()
    private val media = db.media()
    private val jobs = db.jobs()
    private val transcripts = db.transcripts()

    // Building a thousand rows must not happen on the screen's thread.
    private val background = db.queryExecutor.asCoroutineDispatcher()

    fun library(filter: LibraryFilter): Flow<List<ClipRow>> = db.library().items(
        states = when (filter.tab) {
            LibraryTab.NOT_WATCHED -> listOf(WatchState.NOT_WATCHED)
            LibraryTab.WATCHING -> listOf(WatchState.WATCHING)
            LibraryTab.WATCHED -> listOf(WatchState.WATCHED)
            LibraryTab.ALL -> WatchState.entries
        },
        platform = filter.platform,
        short = filter.underThreeMinutes,
        chosen = filter.stored.isNotEmpty() || filter.nothingStored,
        video = JobType.VIDEO in filter.stored,
        audio = JobType.AUDIO in filter.stored,
        text = JobType.TRANSCRIPT in filter.stored,
        nothing = filter.nothingStored,
        sort = filter.sort.name,
    ).map { items -> items.map { it.toRow() } }.distinctUntilChanged().flowOn(background)

    fun continueRow(): Flow<List<ClipRow>> =
        db.library().continueRow().map { items -> items.map { it.toRow() } }.distinctUntilChanged().flowOn(background)

    fun counts(): Flow<Map<LibraryTab, Int>> = db.library().counts().map { found ->
        val by = found.associate { it.watchState to it.amount }
        mapOf(
            LibraryTab.NOT_WATCHED to (by[WatchState.NOT_WATCHED] ?: 0),
            LibraryTab.WATCHING to (by[WatchState.WATCHING] ?: 0),
            LibraryTab.WATCHED to (by[WatchState.WATCHED] ?: 0),
            LibraryTab.ALL to by.values.sum(),
        )
    }.distinctUntilChanged()

    fun clip(id: Long): Flow<ClipView?> =
        db.library().clip(id).map { it?.toView(readSizes(it.clip.sizesJson)) }.distinctUntilChanged().flowOn(background)

    suspend fun save(sharedText: String, subject: String? = null): SaveResult {
        val link = when (val parsed = LinkParser.parse(sharedText)) {
            is Outcome.Err -> return SaveResult.Rejected(parsed.error.code)
            is Outcome.Ok -> parsed.value
        }
        val words = SharedTitle.from(subject, sharedText)
        val result = db.withTransaction {
            val now = clock.now()
            val known = clips.byKey(link.mediaKey)
            if (known == null) {
                val id = clips.insert(
                    ClipEntity(
                        mediaKey = link.mediaKey, platform = link.platform, canonicalUrl = link.canonicalUrl,
                        originalUrl = link.originalUrl, needsResolve = link.needsResolve, sharedTitle = words, savedAt = now,
                    ),
                )
                clips.insertSearchRow(ClipFtsEntity(id, searchable(words.orEmpty()), "", ""))
                SaveResult.Saved(id)
            } else {
                clips.savedAgain(known.id, now)
                if (known.deletedAt != null) SaveResult.Saved(known.id) else SaveResult.AlreadySaved(known.id, known.watchState)
            }
        }
        scheduler.schedule()
        return result
    }

    suspend fun rename(id: Long, title: String?) {
        val own = title?.let(::oneLine)?.trim().orEmpty()
        val fetchAgain = db.withTransaction {
            val changed = if (own.isEmpty()) clips.forgetOwnTitle(id) else clips.rename(id, own)
            if (changed > 0) writeSearchTitle(id)
            own.isEmpty() && changed > 0
        }
        if (fetchAgain) scheduler.schedule()
    }

    /**
     * The clip now has its real address. When another clip has it already, the two become one: the older stays (the smaller id).
     * TRD §3.3. Returns the id of the clip that remains.
     */
    suspend fun applyResolved(id: Long, link: ParsedLink): Long {
        val remaining = db.withTransaction { resolveOrMerge(id, link) }
        scheduler.schedule()                           // its details can be fetched now
        return remaining
    }

    private suspend fun resolveOrMerge(id: Long, link: ParsedLink): Long {
        val asked = clips.byId(id)
        if (asked == null || asked.deletedAt != null || !asked.needsResolve || link.needsResolve) return id
        val other = clips.byKey(link.mediaKey)
        if (other == null) {
            clips.resolved(id, link.mediaKey, link.canonicalUrl)
            return id
        }
        val keep = if (asked.id < other.id) asked else other
        val drop = if (keep === asked) other else asked
        val trash = mutableListOf<String>()

        // What the kept clip already had, before anything moves (see the jobs below).
        val storedKinds = media.allOfClip(keep.id).filter { it.deletedAt == null }.map { it.kind }.toSet()
        val hasText = transcripts.idOfClip(keep.id) != null
        // Files. A hidden one loses against one that is there.
        val kept = media.allOfClip(keep.id).associateBy { it.kind }
        for (file in media.allOfClip(drop.id)) {
            val mine = kept[file.kind]
            if (mine == null || (mine.deletedAt != null && file.deletedAt == null)) {
                if (mine != null) { trash += mine.uri; media.deleteNow(mine.id) }
                media.moveTo(file.id, keep.id)
            } else {
                trash += file.uri
            }
        }
        // Text
        val text = transcripts.idOfClip(drop.id)
        val moveText = text != null && transcripts.idOfClip(keep.id) == null
        if (moveText) transcripts.moveTo(text, keep.id)
        // Jobs. One that is waiting or running wins over one that has ended, unless the kept clip already had that file or text
        // before the merge. Taken before anything moves, so a file or text moved in here does not count as already had.
        val keptJobs = jobs.allOfClip(keep.id).associateBy { it.type }
        for (job in jobs.allOfClip(drop.id)) {
            val mine = keptJobs[job.type]
            val stored = when (job.type) {
                JobType.VIDEO -> MediaKind.VIDEO in storedKinds
                JobType.AUDIO -> MediaKind.AUDIO in storedKinds
                JobType.TRANSCRIPT -> hasText
            }
            if (mine == null || (job.state.isActive() && !mine.state.isActive() && !stored)) {
                if (mine != null) { mine.outputUri?.let { trash += it }; jobs.deleteNow(mine.id) }
                jobs.moveTo(job.id, keep.id)
            } else {
                job.outputUri?.let { trash += it }
            }
        }
        drop.thumbPath?.let { trash += it }
        trash += "export/${drop.id}"
        db.trash().add(trash.map { TrashEntity(it, clock.now()) })

        val further = if (drop.watchState > keep.watchState) drop else keep
        clips.merged(
            id = keep.id,
            savedAt = maxOf(keep.savedAt, drop.savedAt),
            sharedTitle = keep.sharedTitle ?: drop.sharedTitle,
            title = if (!keep.titleEdited && drop.titleEdited) drop.title else keep.title,
            titleEdited = keep.titleEdited || drop.titleEdited,
            watchState = further.watchState,
            watchedAt = further.watchedAt,
            lastOpenedAt = listOfNotNull(keep.lastOpenedAt, drop.lastOpenedAt).maxOrNull(),
            positionMs = if (keep.positionMs > 0) keep.positionMs else drop.positionMs,
        )
        // The search row can't be moved: its rowid is the clip's id.
        if (moveText) clips.updateSearchBody(keep.id, searchBody(transcripts.texts(keep.id)))
        clips.deleteSearchRow(drop.id)
        clips.deleteNow(drop.id)                       // before the key moves: media_key is unique
        if (keep.needsResolve) clips.resolved(keep.id, link.mediaKey, link.canonicalUrl)
        writeSearchTitle(keep.id)
        return keep.id
    }

    suspend fun applyBasic(id: Long, details: BasicDetails) = db.withTransaction {
        val clip = clips.byId(id) ?: return@withTransaction
        val title = TitleCleaner.clean(clip.platform, details.title, details.author, null)
        if (clips.applyBasic(id, title, details.author?.trim()?.ifEmpty { null }) > 0) writeSearchTitle(id)
    }

    suspend fun applyDetails(id: Long, details: ClipDetails) = db.withTransaction {
        val clip = clips.byId(id) ?: return@withTransaction
        val title = TitleCleaner.clean(clip.platform, details.title, details.author, details.description)
        val sizes = details.sizes.takeIf { it.isNotEmpty() }?.let(::writeSizes)
        val author = details.author?.trim()?.ifEmpty { null }
        if (clips.applyDetails(id, title, author, details.durationMs, sizes, clock.now()) > 0) writeSearchTitle(id)
    }

    suspend fun applyThumbnail(id: Long, path: String, width: Int, height: Int, averageColor: Int) {
        clips.applyThumbnail(id, path, width, height, averageColor)
    }

    suspend fun applyDetailsError(id: Long, code: ErrorCode) {
        val mayRepeat = code == ErrorCode.UNKNOWN || code.retry == RetryPolicy.AUTO || code.retry == RetryPolicy.UPDATE_ENGINE
        clips.applyDetailsError(id, code, mayRepeat, clock.now())
    }

    suspend fun retryDetails(id: Long? = null, atOnce: Boolean = false) {
        val changed = if (id != null) {
            clips.retryDetails(id)
        } else {
            val never = ErrorCode.entries.filter { it.retry == RetryPolicy.NEVER }
            clips.retryAllDetails(never, if (atOnce) Long.MAX_VALUE else clock.now() - RETRY_DETAILS_AFTER_MS)
        }
        if (changed > 0) scheduler.schedule()
    }

    suspend fun watch(ids: List<Long>, event: WatchEvent): Map<Long, WatchState> = db.withTransaction {
        val now = clock.now()
        val opened = event == WatchEvent.OPENED_IN_APP || event == WatchEvent.OPENED_OUTSIDE
        ids.chunked(MAX_IDS).flatMap { part ->
            if (opened) clips.opened(part, now)
            clips.watchStates(part).onEach { clips.setWatchState(it.id, nextWatchState(it.watchState, event), now) }
        }.associate { it.id to it.watchState }
    }

    suspend fun restoreWatch(previous: Map<Long, WatchState>) = db.withTransaction {
        previous.forEach { (id, state) -> clips.setWatchState(id, state, clock.now()) }
    }

    suspend fun setPosition(id: Long, positionMs: Long) = clips.setPosition(id, positionMs)

    suspend fun delete(ids: List<Long>) = db.withTransaction {
        val now = clock.now()
        ids.chunked(MAX_IDS).forEach { jobs.cancelOfClips(it, now); clips.hide(it, now) }
    }

    suspend fun undoDelete(ids: List<Long>) = db.withTransaction { ids.chunked(MAX_IDS).forEach { clips.unhide(it) } }

    /** One limit for every statement, in one transaction: a clip that was saved again meanwhile is not touched. */
    suspend fun purgeDeleted(now: Long) = db.withTransaction {
        val limit = now - UNDO_MS
        db.trash().addFilesOfPurgedClips(limit, now)
        clips.purgeSearchRows(limit)
        clips.purge(limit)
        Unit
    }

    /** Copies the shown title and the author into the search row. Call it in the transaction that changed them. */
    private suspend fun writeSearchTitle(id: Long) {
        val clip = clips.byId(id) ?: return
        clips.updateSearchTitle(id, searchable((clip.title ?: clip.sharedTitle).orEmpty()), searchable(clip.author.orEmpty()))
    }

    private fun JobState.isActive() = this == JobState.QUEUED || this == JobState.RUNNING
}

internal fun writeSizes(sizes: Map<VideoQuality, Long>): String =
    JsonObject(sizes.entries.associate { it.key.name to JsonPrimitive(it.value) }).toString()

internal fun readSizes(json: String?): Map<VideoQuality, Long> {
    val found = json?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return emptyMap()
    return VideoQuality.entries.mapNotNull { quality ->
        (found[quality.name] as? JsonPrimitive)?.longOrNull?.let { quality to it }
    }.toMap()
}
```

Mappers in `ClipRow.kt`. The rule for a slot, for the list and for the clip screen:
```kotlin
/** A stored file always counts as stored, whatever its last job did. */
internal fun slot(type: JobType, stored: Boolean, sizeBytes: Long?, jobId: Long?, state: JobState?, error: ErrorCode?): Slot = when {
    stored -> Slot(type, SlotStatus.STORED, jobId, sizeBytes = sizeBytes)
    state == JobState.QUEUED -> Slot(type, SlotStatus.QUEUED, jobId)
    state == JobState.RUNNING -> Slot(type, SlotStatus.WORKING, jobId)
    state == JobState.FAILED -> Slot(type, SlotStatus.FAILED, jobId, error)
    else -> Slot(type, SlotStatus.EMPTY, jobId)              // DONE without a file, CANCELLED, or no job
}
```
- `internal fun LibraryItem.toRow(): ClipRow` — title is `shownTitle`; slots in the order VIDEO, AUDIO, TRANSCRIPT; stored means `videoBytes != null`, `audioBytes != null`, `hasText`.
- `internal fun ClipWithAll.toView(sizes: Map<VideoQuality, Long>): ClipView` — use only media rows with `deletedAt == null`; title is `title ?: sharedTitle`; the same `slot` function.

**Decisions in this code you must keep**
- `purgeDeleted` uses one limit for all statements in one transaction. Reading ids first and deleting them later loses a clip that is saved in between.
- In a merge, `media_key` moves only after the other row is deleted; the column is unique.
- Every change of a title or author calls `writeSearchTitle` in the same transaction.
- Rows are built on `background`, never on the screen's thread.
- The flows end in `distinctUntilChanged()`: a job's stage or a file's `last_used_at` changes the tables, not the list.
- `delete` cancels jobs in the database only. Undo doesn't bring a cancelled download back.

| Test (`ClipRepositoryTest`, file database) | Expect |
|---|---|
| `TC-SAVE-2 one clip for every form of the link` | Second answer `AlreadySaved(id, NOT_WATCHED)`, `savedAt` = new time, count 1 |
| `TC-SAVE-3 twenty at once, 100 rounds` | Each round on the pool: 1 `Saved`, 19 `AlreadySaved` |
| `TC-SAVE-9 saved again before the purge` | Clip with file and transcript, delete, +5 s, save → `Saved(same id)`, purge at +60 s: all there, trash empty |
| `TC-SAVE-10 save and purge at once, 100 rounds` | `purgeDeleted(clock.time + 10_000)` beside `save`: afterwards the clip exists and `deletedAt` is null |
| `TC-DEL-1 delete and undo` | `clip(id)` null, list empty; then back with its file |
| `TC-DEL-2 purge` | At 9,999 ms nothing; at 10,000 ms clip, jobs, transcript and search row gone; another clip untouched |
| `TC-DEL-3 killed between purge and deleting` | Trash = gallery uri, private uri, `thumbs/<id>.jpg`, `export/<id>`; a new `MediaRepository` empties it |
| `TC-RES-5 the older clip is resolved already` | Both have video and transcript, the newer also audio, a waiting audio job, shared words, Watched. Remains: older id, its video and text, the audio, the job, the words as title, newer `savedAt`, Watched with `watchedAt`. Trash = the newer video and `export/<new>` |
| `TC-RES-5 the older clip is the share link` | Its id stays with the new key, `needsResolve` false, `originalUrl` unchanged. Its **hidden** video gives way to the newer clip's; its `FAILED` job to the waiting one, and that job's `outputUri` is in the trash. The moved text is found by search |
| `TC-RES-5 deleted clips` | Resolving a deleted clip changes nothing. Merging into a deleted clip brings it back |
| `TC-REN-1 the owner's name stays` | `rename(" My\nrice ")` → `My rice`; `applyBasic` and `applyDetails` keep it, state `OK`, author stored; search finds `ric`, not the site's title |
| `TC-REN-2 back to the original name` | `rename("  ")` → title null, `PENDING`, one more `schedule()`; `rename(null)` on a clip without an own name changes nothing |
| `TC-META-7 tries` | `OFFLINE` twice → still `PENDING`, third → `FAILED`. `retryDetails()` before 1 h: nothing; after: `PENDING`. `LOGIN_REQUIRED`: `FAILED` at once; `retryDetails(atOnce = true)` leaves it; `retryDetails(id)` retries it |
| `TC-META-4 clip deleted meanwhile` | `applyBasic`, `applyDetails`, `applyThumbnail`, `applyDetailsError` on a deleted clip change nothing |
| `TC-WCH-1 stored state` | `watchedAt` set with Watched, null after; `lastOpenedAt` only for the two OPENED events; the answer holds the previous states; `restoreWatch` puts them back |
| `TC-SEL-1 1,200 clips at once` | `watch`, `restoreWatch`, `delete`, `purgeDeleted` with 1,200 ids work |
| `TC-JOB-2 a job's stage never redraws the list` | Turbine on `library`: QUEUED, then `start` → WORKING, then `touch` and a changed `stage`, then a stored file: the next item is STORED, nothing between |

For titles in search use `db.search().matches("\"ric*\"")` here; `SearchRepository` comes next.

## P3.9 Library list and search
Files: `M/data/SearchRepository.kt`; tests `T/data/LibraryTest.kt`, `T/data/SearchRepositoryTest.kt`, `T/data/db/QueryPlanTest.kt`, `T/data/SearchSpeedTest.kt`; `app/src/androidTest/java/app/cliptiffin/data/SearchDeviceTest.kt`.

<!-- file: app/src/main/java/app/cliptiffin/data/SearchRepository.kt -->
```kotlin
package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.SearchMatch
import app.cliptiffin.transcript.Segment
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val MAX_HITS = 100

class SearchRepository(private val db: ClipTiffinDatabase) {
    private val dao = db.search()

    /** One transaction, so that a transcript replaced meanwhile can't give a wrong line. */
    suspend fun search(text: String): List<SearchHit> {
        val words = searchWords(text) ?: return emptyList()
        return db.withTransaction {
            val best = dao.matches(words).map { it to foundIn(it) }
                .sortedWith(compareBy<Pair<SearchMatch, FoundIn>> { it.second }.thenByDescending { it.first.savedAt }.thenByDescending { it.first.clipId })
                .take(MAX_HITS)
            val rows = db.library().itemsById(best.map { it.first.clipId }).associateBy { it.id }
            val inText = best.filter { it.second == FoundIn.TEXT }.map { it.first.clipId }
            val firstHits = dao.firstHits(words, inText).associate { it.clipId to it.hit }
            best.mapNotNull { (match, foundIn) ->
                val row = rows[match.clipId]?.toRow() ?: return@mapNotNull null
                val hit = firstHits[match.clipId] ?: return@mapNotNull SearchHit(row, foundIn, null, emptyList())
                val idx = dao.lineAt(match.clipId, byteOffset = hit.split(' ')[2].toInt())
                val lines = dao.lines(match.clipId, idx - 1, idx + 1)
                SearchHit(row, foundIn, idx, lines.map { Segment(it.startMs, it.endMs, it.text) })
            }
        }
    }

    /** The first column in which any of the words was found. */
    private fun foundIn(match: SearchMatch): FoundIn {
        val numbers = ByteBuffer.wrap(match.columns).order(ByteOrder.nativeOrder()).asIntBuffer()
        var columns = 0
        while (numbers.hasRemaining()) columns = columns or numbers.get()
        return FoundIn.entries.first { columns and (1 shl it.ordinal) != 0 }
    }
}
```
<!-- file: app/src/test/java/app/cliptiffin/data/db/QueryPlanTest.kt -->
```kotlin
package app.cliptiffin.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.WatchState
import com.google.common.truth.Truth.assertWithMessage
import java.util.Collections
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs every query that grows with the library and asks SQLite how it finds the rows. */
@RunWith(RobolectricTestRunner::class)
class QueryPlanTest {
    private val seen: MutableSet<String> = Collections.synchronizedSet(linkedSetOf())
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ClipTiffinDatabase::class.java)
        .setQueryCallback({ sql, _ -> seen += sql }, Runnable::run)
        .build()

    @After fun close() = db.close()

    @Test fun `no query reads a whole table`() = runTest {
        db.library().items(WatchState.entries, null, false, false, false, false, false, false, "NEWEST").first()
        db.library().continueRow().first()
        db.library().counts().first()
        db.library().clip(1).first()
        db.library().itemsById(listOf(1, 2))
        db.clips().byKey("yt:a")
        db.clips().waitingForDetails()
        db.clips().retryAllDetails(listOf(ErrorCode.NO_LINK), 1)
        db.clips().hide(listOf(1, 2), 1)
        db.trash().addFilesOfPurgedClips(1, 1)
        db.clips().purgeSearchRows(1)
        db.clips().purge(1)
        db.trash().addRemovedFiles(1, 1)
        db.media().purge(1)
        db.media().storedFilesNow()
        db.jobs().ofType(1, JobType.VIDEO)
        db.jobs().cancelOfClips(listOf(1, 2), 1)
        db.jobs().requeueOutdated(1)
        db.jobs().nextDue(1, unmetered = true, wifiOnly = true)
        db.transcripts().ofClip(1).first()
        db.search().matches("\"a*\"")
        db.search().firstHits("\"a*\"", listOf(1, 2))
        db.search().lineAt(1, 1)
        db.search().lines(1, 0, 2)

        val queries = seen.toList().filter { sql ->
            Regex("^\\s*(SELECT|INSERT|UPDATE|DELETE)").containsMatchIn(sql) && "room_table" !in sql && "sqlite_master" !in sql && "changes()" !in sql
        }
        assertWithMessage("queries seen").that(queries.size).isAtLeast(24)
        for (sql in queries) {
            val plan = db.openHelper.writableDatabase.query("EXPLAIN QUERY PLAN $sql").use { rows ->
                buildList { while (rows.moveToNext()) add(rows.getString(3)) }
            }
            // The search table is always "scanned"; INDEX 1 and above mean by rowid or by word, 0 means all of it.
            val slow = plan.filter { it.startsWith("SCAN") && !Regex("VIRTUAL TABLE INDEX [1-9]").containsMatchIn(it) }
            assertWithMessage(sql).that(slow).isEmpty()
        }
    }
}
```

**Measured** on the build machine, 1,000 clips with 150 to 2,000 lines each, 39 MB: library list 5 to 9 ms; search for a common two-letter start 11 ms, two words 3 ms, one letter that is in every clip 105 ms. With `offsets` for every hit it was 220 ms and 450 ms.

**Traps:** without `CROSS JOIN` in `matches`, SQLite searched again for every clip; that ran for minutes. · The star is inside the quotes. · `matchinfo` numbers are in the phone's byte order, so `ByteOrder.nativeOrder()`. · Never load `body` or a whole `offsets` answer into the app: one row may not exceed 2 MB.

| Test | Expect |
|---|---|
| `TC-LIB-1 filters and sorts` | YouTube a (saved 1, 180,000 ms, video), Facebook b (2, no length, nothing), c (3, 179,999 ms, audio and text), d (3, 5 ms, Watched). Default: c b a. All: d c b a. Oldest: a b d c. Shortest: d c a b (no length last). Under 3 minutes: d c. Facebook: b. Stored video or text: c a. Nothing stored: d b. Video or nothing: d b a |
| `TC-WCH-6 continue row` | 6 Watching clips: 5, last opened first, never opened last |
| `TC-SRCH-1 words and lines` | Title hit before author hit before text hit; for text `segmentIndex` and the lines before and after; line 0 and the last line; a line with a line break inside still counts as one; an empty line counts |
| `TC-SRCH-2 scripts` | `কি` finds `কি খবর`, not `কা কু কে`; `বাং` and `বাংলা` find `বাংলা গান`, not `ব ল`; `cafe` and `café` find `Café visit`; `محم` finds `محمد يقرأ`; `বিরি\u09DFা` finds text written `বিরি\u09AF\u09BCানি`; `পা\u09A1\u09BCা` finds `পা\u09DCা`; `र्य` finds `र्\u200Dय` |
| `TC-SRCH-3 odd input` | Empty list, no exception: `"` `*` `-` `'` `()` blank, `"""*`, `\u0000`, 20,000 letters, 5,000 words. Found in `Tom's OR near -minus C++`: `OR`, `tom's`, `- tom`, `c++`, `tom\u00A0near` |
| `TC-SRCH-4 old words go` | After replacing, renaming, deleting; after the purge `clip_fts` is empty |
| `TC-PERF-3 search in 1,000 clips` | Print the times of a word in every clip, a rare one and the library list. Assert only the number of results: times never block a merge |
| Emulator `TC_SRCH_2_scripts` | The first three rows of TC-SRCH-2, in a file database. Raises `config/min-device-tests.txt` by 1. It also runs in `device-extra` on API 29: the first check of `matchinfo 'b'` and the token characters on old SQLite |

## P3.10 Settings
Files: `M/data/Settings.kt` (TRD §5; `PendingFinish` is in `watch`), `M/data/SettingsRepository.kt`, `M/AppContainer.kt`, `T/data/SettingsRepositoryTest.kt`.

```kotlin
fun settingsStore(context: Context, scope: CoroutineScope): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    scope = scope,
) { context.preferencesDataStoreFile("settings") }          // files/datastore/settings.preferences_pb
```
- Keys have the property names. Enums are stored as their `name`; an unknown name gives the default. `null` removes the key. `recentSearches` is a JSON list; not JSON → empty; keep 5. `pendingFinish` is two keys, `pendingFinishClipId` and `openedOutsideAt`; one missing → null.
- `settings = store.data.map(::read).distinctUntilChanged()`. `update` does `store.edit { write(it, change(read(it))) }`: one step, so two updates at once both count.
- `AppContainer`: `by lazy` for the database (`ClipTiffinDatabase.open`), one `OkHttpClient()`, the resolver, both targets, `PhoneFreeSpace`, the settings store (scope `SupervisorJob() + dispatchers.io`) and all repositories. `DetailsScheduler`, `QueueScheduler` (`object : … { override … = Unit }`, they are plain interfaces) and `JobCanceller { }` do nothing for now, with a comment naming phase 4 and phase 6. Nothing opens the database in `Application.onCreate`.

| Test | Expect |
|---|---|
| `TC-SET-1 every setting survives a restart` | Every property changed to something that is not its default; `Job().cancelAndJoin()` of the first store's scope; a new store reads the same. Compare the whole `Settings` |
| `TC-SET-1 two updates at once` | 50 parallel updates that add 1 to `cleanupEnabledAt` → 50 |
| `TC-SET-2 damaged file` | 100 bytes of rubbish in the file: defaults, and writing works again. An unknown enum name: only that one is the default |

**Trap:** two stores on one file at the same time throw. Cancel and join the first scope before making the second.

## Security, privacy, performance of this phase
| Point | Shown by |
|---|---|
| Only parsed hosts count; no other host, port or user name is ever contacted | TC-SEC-1, TC-RES-1, TC-RES-2 |
| No cookies, no body, 5 requests, 10 s each | TC-RES-1, TC-RES-2, TC-RES-6 |
| Shared text can't slow the app down or grow the database | TC-LNK-2 |
| Search text is data, never query language | TC-SRCH-3 |
| A name in the trash can't delete outside the app's folders | TC-FILE-2 |
| Nothing logged; no link or title in an exception message of ours | `check_forbidden.py`; tester reads the code |
| Every growing query uses an index | `QueryPlanTest` |
| The schema can't change unnoticed | TC-MIG-1 with the fixed number, and `git diff --exit-code app/schemas` |

## For later phases
- **Phase 4:** `DetailsWorker` takes its clips from `ClipDao.waitingForDetails()`. Pull-to-refresh calls `retryDetails(atOnce = true)`. Store thumbnails as `thumbs/<clipId>.jpg` exactly, the trash knows them by that name.
- **Phase 6:** `JobRunner : JobCanceller`. The last transaction of TRD §8.6 is `jobs().finish(id, now)`, and only if that is 1, `replaceMedia(file)`. After `ClipRepository.delete`, the running job must notice that its row says `CANCELLED`; `delete` can't call the runner. The work folder holds a file `quality` (DATA-3).
- **Phase 9:** TC-CLN-3 wants the row back when a file can't be deleted. `purgeRemoved` moves it to the trash instead, so by then the row is gone. **Decided in phase 9:** the file goes first and its row after it, so a file that can't be deleted keeps its row and is listed again (TRD §3.3, §9B).

## Hand over
`./gradlew check`; `git diff --exit-code app/schemas`; push; `check`, `release-build` and `device` green; start `device-extra` once by hand for API 29. Update `traceability.md` and `status.md`.

**Owner checks, phase 3:** none.
