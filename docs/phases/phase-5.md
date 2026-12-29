# Phase 5 build sheet: Engine

Branch `phase-5-engine`. Needs phases 1, 3 and 4. Read `CLAUDE.md`, then this file step by step. Rules and signatures are in TRD §7.5, §7.6 and §8; this sheet doesn't repeat them.

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## 0. Before the first step

**The hard files are finished and in the worktree. Don't rewrite them.** You wire them in (P5.3, P5.4, P5.6), run their tests and commit them step by step. If a finished file doesn't compile, a name from phase 3 or 4 differs: change the call, not the logic, and report it.

| Finished | Files |
|---|---|
| Engine | `M/engine/`: everything except `VideoEngine.kt`, which phase 3 made |
| Details | `M/jobs/EngineDetailsStep.kt` |
| Tests | `T/engine/*Test.kt` (12 classes), `T/jobs/EngineDetailsStepTest.kt`, `T/EngineAtStartTest.kt` |
| Fakes | `T/fakes/`: `FakeEngineProgram`, `FakeEngineUpdater`, `FakeVideoEngine`, `FakeGitHub`, `TestSigner` |
| Emulator | `A/engine/RealEngineTest.kt`, `A/LiveSpikeTest.kt`, `app/src/androidTest/assets/live-links.txt` |
| Data | `app/src/main/assets/cacert.pem`, `docs/testing/fixtures/engine-releases/`, `config/cacert-date.txt`, `config/allowed-hosts.txt` |
| Scripts | `scripts/check_cacert.py`, `live_report.py`, `run_live_spike.sh`, their examples in `scripts/tests/`, `.github/workflows/live-spike.yml` |

**Proven.** All of it ran on top of phase 3's real code: `check` green (114 tests of this phase, lint, coverage). Also:
- The options of TRD §8.2 with yt-dlp 2025.11.12 and 2026.12.12, running in the library's own Python inside Android 11's system files: all 16 rows of `format-cases.json`, two real answers, download, going on after a stop, 403, live.
- The library itself with the real classes: unpacking, version, progress, failure. Cancelling ended the process in 0.1 s. An exception in our progress code does no harm.
- The certificate file we replace is the one that counts: a test server was refused with our list and accepted only when its own authority was in that file.
- A real release (2026.12.12) fetched from GitHub and checked with the key in the app.
- Every step at which the app can be killed during a first start, an update and a failed update, and again during the repair.

**Not proven, so look closely**
- Nothing ran on an emulator. `RealEngineTest` and `LiveSpikeTest` are only compiled.
- GitHub's release list was blocked here. `FakeGitHub` writes it by hand. P5.8 is the first real look at it.
- No media file was fetched from a real site.
- R8: the minified app builds with the engine in it, but was not started.

**No new library, no new text in `strings.xml`, and nothing to add to `gradle/verification-metadata.xml`.** If Gradle asks for a hash, stop and report it.

**Traps for the whole phase**
- Never call the library outside `LibraryProgram`. `updateYoutubeDL`, `getInfo` and `destroyProcessById` are refused by `check_forbidden.py`.
- `EngineFailure.output` is raw text with links in it. Never log it, put it into a message or compare it in a test failure text on the emulator.
- The locks of `EngineGate` can't be taken twice. `YtDlpEngine` takes them itself, so nobody else calls `gate`.
- `onNewEngine` runs while the engine is locked. It may only queue work.

## P5.1 Commands, errors, sizes, redaction
Files: `M/engine/YtDlpCommands.kt`, `YtDlpErrorMapper.kt`, `FormatSizes.kt`, `Redactor.kt`, `EngineDetails.kt`, `DownloadOutput.kt` and their tests.

Do: run the tests, read the files once, commit.

| Tests | Show |
|---|---|
| `YtDlpCommandsTest` | TC-CMD-1, TC-SEC-2: whole lists for every site, quality and kind; a hostile language code or link never becomes an option |
| `FormatSizesTest` | TC-CMD-2: 16 rows; surround sound is not chosen |
| `YtDlpErrorMapperTest` | TC-ERR-1: 33 rows, and more texts from yt-dlp's source |
| `RedactorTest` | TC-SEC-10; 50,000 odd characters take no time |
| `EngineDetailsTest`, `DownloadOutputTest` | Both sites' answers; progress 0 to 100 once over two files |

Prove: `./gradlew :app:testDebugUnitTest --tests '*YtDlpCommandsTest' --tests '*FormatSizesTest' --tests '*YtDlpErrorMapperTest' --tests '*RedactorTest' --tests '*EngineDetailsTest' --tests '*DownloadOutputTest'`

## P5.2 Signature check
Files: `M/engine/ReleaseVerifier.kt`, `T/engine/ReleaseVerifierTest.kt`, `T/fakes/TestSigner.kt`, the fixtures.

Do: run, commit. **Change nothing in `ReleaseVerifier.kt`.** The key is a constant there; `TC-ENG-9 the key in the app has the fingerprint of TRD 8_3` rebuilds its fingerprint. The key has no end date and the app looks at none (TRD §8.3).

`ReleaseVerifierTest` (TC-ENG-9, TC-ENG-8): four real releases are good; every single flipped bit of a real signature, another key, another algorithm or kind, notes that expire or are doubled, wrong padding, missing and extra bytes are false.

Prove: `./gradlew :app:testDebugUnitTest --tests '*ReleaseVerifierTest'`

## P5.3 Certificates
Files: `M/engine/CaBundle.kt`, `T/engine/AssetCaBundleTest.kt`, `cacert.pem`, `config/cacert-date.txt`, `scripts/check_cacert.py`, `app/build.gradle.kts`.

In `app/build.gradle.kts`, next to the other `repoCheck` lines, and in `repoChecks`:
```kotlin
val checkCacert = repoCheck("checkCacert", "check_cacert.py", "Checks the list of certificate authorities.")
```
```kotlin
    dependsOn(checkForbidden, checkFixtures, checkWorkflows, checkCacert, checkManifest)
```
The list is `cacert.pem` of certifi 2026.11.20 from PyPI, unchanged. `check` never looks at its age, so a pull request can't break by waiting; `check_cacert.py --release` refuses more than 90 days (phase 10 puts it into `release.yml`).

Prove: `./gradlew :app:checkCacert :app:testDebugUnitTest --tests '*AssetCaBundleTest'` and `python3 -B scripts/check_cacert.py --release`

## P5.4 Engine gate and wrapper
Files: `M/engine/EngineGate.kt`, `EngineProgram.kt`, `YtDlpEngine.kt`, `M/AppContainer.kt`, `app/build.gradle.kts`, `config/min-device-tests.txt`, tests `EngineGateTest`, `YtDlpEngineTest`, `EngineAtStartTest`, `A/engine/RealEngineTest.kt`, fakes.

1. `M/AppContainer.kt`, at the end. `http`, `settings`, `jobs` and `clips` are the objects of phases 3 and 4; use the names that are there. **Everything stays `by lazy`.**
```kotlin
    // --- Engine. Nothing here runs before the first engine call: opening the app must not touch it. ---

    private val engineGate = EngineGate()
    private val engineProgram by lazy { LibraryProgram(context) }

    val engineUpdater: EngineUpdater by lazy {
        YtDlpUpdater(
            program = engineProgram,
            certificates = AssetCaBundle(engineProgram.certificates) { context.assets.open("cacert.pem") },
            releases = EngineReleases(http, clock),
            gate = engineGate,
            settings = settings,
            dispatchers = dispatchers,
            clock = clock,
            // Runs while the engine is locked, so only ever queue work here.
            onNewEngine = {
                jobs.requeueOutdated()
                clips.retryDetails(atOnce = true)
            },
        )
    }

    val engine: VideoEngine by lazy { YtDlpEngine(engineProgram, engineUpdater, engineGate, dispatchers) }
```
2. `app/build.gradle.kts`, in the `sourceSets` block above the `androidTest` line that is there:
```kotlin
        getByName("androidTest").assets.directories += rootProject.file("docs/testing/fixtures").path
```
3. Raise `config/min-device-tests.txt` by 5. `LiveSpikeTest` is skipped without its argument and doesn't count.

| Tests | Show |
|---|---|
| `YtDlpEngineTest` | TC-SEC-8, TC-SEC-10, TC-CMD-4, TC-JOB-18 (part), TC-META-6: 16 wrong addresses are refused before anything runs; no exception but a cancellation leaves; captions that came before an error are used |
| `EngineGateTest` | TC-ENG-4: details go on while an update waits for a download |
| `EngineAtStartTest` | Opening the app doesn't make the engine's folder |
| `RealEngineTest` (emulator) | TC-ENG-10, TC-SEC-7, TC-CMD-3, TC-JOB-18: version, certificates, 16 rows, no engine left 2 s after cancelling. No network |

Prove: `./gradlew :app:testDebugUnitTest --tests '*EngineGateTest' --tests '*YtDlpEngineTest' --tests '*EngineAtStartTest' :app:assembleDebugAndroidTest`; the emulator tests run in CI.

**Trap:** a fresh engine needs about 45 MB, unpacked at the first call. That takes seconds. Don't "warm it up" at start.

## P5.5 Engine updater
Files: `M/engine/EngineReleases.kt`, `EngineUpdater.kt`, tests `EngineReleasesTest`, `EngineUpdaterTest`, fake `FakeGitHub`.

Do: run, commit. The order of the file operations is what makes it safe: the mark `yt-dlp.unverified` comes first and goes last. **Don't reorder a line in `swap` or `repair`.**

| Tests | Show |
|---|---|
| `EngineUpdaterTest` | TC-ENG-1, 2, 4, 6, 7, 8, TC-SEC-7: when it checks; what stays after each failure; killed before every change |
| `EngineReleasesTest` | TC-ENG-1, 8: versions, dates, sizes, redirects to other hosts, GitHub's limit, no cookies |

Prove: `./gradlew :app:testDebugUnitTest --tests '*EngineReleasesTest' --tests '*EngineUpdaterTest'` (about 45 s)

## P5.6 Details from the engine
Files: `M/jobs/EngineDetailsStep.kt` (finished), `M/jobs/DetailsWorker.kt`, `M/ui/clip/ClipScreen.kt`, the place that notices "app comes to the front".

1. `DetailsWorker`: build one `EngineDetailsStep(container.engine, container.clips) { id, address -> … }`. The last argument is phase 4's picture download; a failure there keeps the old picture and fails nothing.
2. In its loop, after resolving and oEmbed, as step 3 of TRD §7.6:
   - `applyResolved` returns the id that is left after a merge. **Go on with that id**, and read the clip again for its `canonicalUrl`.
   - A clip whose link still needs resolving never gets here.
   - `if (!step.run(id, canonicalUrl)) continue`
3. If a clip failed and is still `PENDING` or `BASIC`, the worker ends with `Result.retry()`; WorkManager then waits 30 s and longer. Without this nothing asks again.
4. When the app comes to the front and is online: `clips.retryDetails()`, then `DetailsScheduler.schedule()` in any case. The second call picks up the clips that phase 4 left at `BASIC` because there was no engine.
5. `ClipScreen`: "Try details again" and "Check again" both call `clips.retryDetails(id)`. The texts are there from phase 4.

| Test | Expect |
|---|---|
| `EngineDetailsStepTest` (finished) | TC-META-1, 4, 7, TC-RES-4; a live video keeps its title and is asked for again after an hour |
| `DetailsWorkerTest`: `TC-META-1 oEmbed, then the engine` | `BASIC` with title and picture, then `OK` with length and sizes |
| `TC-META-6 fifteen clips` | 15 clips, `FakeVideoEngine.onDetails` counts calls that overlap: at most 1; 15 addresses, each once |
| `TC-META-7 a failure is asked again` | `RATE_LIMITED` isn't repeated, `OFFLINE` gives `Result.retry()`; after 3 tries `FAILED` and `Result.success()` |
| `TC-META-1 a merged clip` | The surviving id gets the details |
| `clips left without an engine` | A clip in `BASIC`: `schedule()` at the front, then `OK` |

Prove: `./gradlew :app:testDebugUnitTest --tests '*EngineDetailsStepTest' --tests '*DetailsWorkerTest'`

## P5.7 Unresolved links never reach the engine
`YtDlpEngine` refuses every address that `LinkParser` wouldn't write itself (TC-SEC-8 in `YtDlpEngineTest`, green since P5.4). Add to `DetailsWorkerTest`:

| Test | Expect |
|---|---|
| `TC-SEC-8 a link that can't be resolved` | A Facebook share link; the resolver answers `LOGIN_REQUIRED`: the clip holds that code and `FakeVideoEngine.urls` is empty |
| `TC-SEC-8 no unresolved address in any row` | One clip of every kind of link: no address in `urls` contains `/share/` or `fb.watch` |

Prove: `./gradlew :app:testDebugUnitTest --tests '*DetailsWorkerTest' --tests '*YtDlpEngineTest'`

## P5.8 Live spike SP-1
Files: `.github/workflows/live-spike.yml`, `scripts/run_live_spike.sh`, `scripts/live_report.py`, `A/LiveSpikeTest.kt`, `live-links.txt`, `config/allowed-hosts.txt`, `app/build.gradle.kts`.

In `app/build.gradle.kts`, above `checkManifest`, and `checkLiveReport` into `repoChecks`:
```kotlin
val checkLiveReport = repoCheck("checkLiveReport", "live_report.py", "Tests the filter of the live check on its examples.")
checkLiveReport.configure { args("--self-test") }
```
Prove here: `./gradlew :app:checkLiveReport :app:checkWorkflows :app:assembleDebugAndroidTest`. **You don't start the workflow.** The orchestrator does, on this branch, after the push.

What the run's summary must show:

| Line | Good | Otherwise |
|---|---|---|
| `engine` | `OK` and a version **newer than 2025.11.12** | 2025.11.12: the update failed; see the next line |
| `update` | `OK` | `RATE_LIMITED`: GitHub's limit for shared machines; start again later. `UNKNOWN`: a release was refused. **Stop, this is a defect** |
| `details`, `captions` | `OK`, 1 or more sizes for YouTube | "refused": the site doesn't like GitHub's machines. Goes to the owner |
| `download` | `OK`; `short` has video and audio, `facebook` has video | As above |
| `host` | Only hosts of TRD §4 | `NOT ALLOWED`: ask the owner before adding one. One lab call also tried `www.google.com`, probably YouTube's page for unusual traffic |

The clips: a Blender film (Creative Commons), and a Short and a reel by NASA (a United States agency, free of copyright). If one is gone, take another public clip of the same kind. Write the result into the phase report **without links**.

## Security, privacy, performance of this phase
| Point | Shown by |
|---|---|
| Only an engine signed by yt-dlp's key ever runs; never an older one | TC-ENG-7, 8, 9 |
| A stolen authority is not trusted; no engine call without our list | TC-SEC-7, `checkCacert` |
| Only canonical addresses of two sites; three extractors; no option from outside | TC-SEC-2, TC-SEC-8, TC-CMD-1 |
| GitHub learns nothing; redirects only to the hosts of NET-4 | `EngineReleasesTest` |
| No raw output in a message, a cause, a log or CI | `YtDlpEngineTest`, `RedactorTest`, `checkLiveReport` |
| Hosts of the engine | P5.8 |
| Nothing at app start or on the main thread | `EngineAtStartTest`; tester reads that every blocking call is inside `dispatchers.io` |
| At most one details call and one download | `EngineGateTest`, TC-META-6 |

**Numbers.** App: 21.5 MB for arm64, about 18 MB of it the engine; 45 MB more after unpacking. Engine start on the build machine: 0.9 s, 53 MB of memory; reading a large answer 1.4 s, 67 MB. Expect several times that on a phone, so never wait for the engine on a screen without showing it. Real details took 2 to 14 s. All native files, also those inside the Python archive, are made for 16 KB pages. `proguard-rules.pro` needs no change; the rule for Jackson costs 0.8 MB and stays, because the library makes a Jackson object when it loads.

## For later phases
- **Phase 6:** `engine.download` checks and updates the engine itself. `JobRunner` calls `engineUpdater.update(force = true)` only **after** a download has returned, never from its progress callback. That callback comes on the library's own thread and up to ten times a second; the runner slows it down (TRD §7.7). An unfinished file ends in `.part` and is continued if the work folder stays.
- **Phase 8:** `CaptionFile.language` is the plain code (`en`, not `en-orig`).
- **Phase 9:** `engineUpdater.status` has `version = null` until the engine's first call in this process. Settings shows the version from `engine.version()`, started by the screen, not at app start.
- **Phase 10:** `check_cacert.py --release` in `release.yml`. TC-SEC-5 reads `config/allowed-hosts.txt`. Licences: `cacert.pem` is MPL-2.0.

## Hand over
`./gradlew check assembleRelease assembleDebugAndroidTest`; push; `check`, `release-build` and `device` green; `device-extra` once by hand (Android 10 and 16 KB pages run the real engine there); `live-spike` once by hand. Update `traceability.md` and `status.md`.

**Owner checks, phase 5** (never ticked by an agent)
- [ ] Install the preview app. Save three links from each site. Titles, pictures and lengths appear.
- [ ] If P5.8 was refused by a site: does it work at home, with the preview app?
