# ClipTiffin

Android app: share a Facebook or YouTube link in, watch it later, track what is watched, keep its video, audio or text, share it out, clean up files. No backend, no accounts, no analytics.

## Where things are
| Need | File |
|---|---|
| What to do next | `docs/lifecycle/status.md`, then `docs/sdlc/implementation-plan.md` |
| Exact work for the current phase | `docs/phases/phase-N.md` |
| Signatures, data, commands, error rules | `docs/sdlc/TRD.md` |
| Look, words, states | `docs/sdlc/design-brief.md`, `docs/design/mockups.png` |
| Tests | `docs/testing/test-plan.md`, `docs/testing/fixtures/`, `docs/testing/reports/` |
| Preview app, versions, releasing | `docs/release/release-plan.md` |

## Roles
You are one of three: **preparer** (writes `docs/phases/phase-N.md`), **implementer** (does the steps), **tester** (runs and reviews everything, writes `docs/testing/reports/phase-N.md`). Plan §2 says what each hands over. If nobody told you which, ask.

## Rules
1. One branch and one pull request per phase, one commit per step (`P3.4: …`). Do nothing outside the step.
2. Tests first. Never change a fixture, delete a test or loosen an assertion to get green.
3. Use TRD §5 signatures and the TRD §3 schema exactly. If one must change, stop and ask.
4. No new dependency or version change that isn't in TRD §2.1. Ask.
5. AGP 9 compiles Kotlin itself: don't apply `org.jetbrains.kotlin.android`. Gradle and tests run on JDK 21.
6. The engine only ever receives `clip.canonical_url` of a resolved clip. Titles and shared text never go on a command line.
7. Compare parsed hosts, never `contains("youtube.com")`.
8. UI never touches DAOs, files or the engine. Each screen has one `UiState` type.
9. Blocking work runs on the injected IO dispatcher. Rethrow `CancellationException`.
10. No literal colours, sizes or text in UI code: theme and `strings.xml` only. Yellow means "stored on this phone", nothing else.
11. Never log links, titles, transcript text, raw engine output or the transcript key. The key is never in code, tests or CI.
12. Saving a link never starts a download. Only `CleanupPolicy` chooses files to remove: never a **Protected** one, never one of a clip that isn't Watched. The owner can remove any file by hand.
13. Deleting a clip deletes its files, also from the gallery. The app says so first, and offers Undo.
14. `EXTRACTOR_OUTDATED` jobs stay `FAILED`, are shown under Next with "Check now", and are queued again after an engine update (TRD §7.4, §7.9).
15. Pull requests never contact the live sites. Only the workflows started by hand do, with public test links and no keys.
16. Never create a tag, a release or a release key, and never approve or reject the job `sign` of `release.yml`. Only the owner does. A new number in `version.txt` on `main` starts a release, so change it only when the owner asked for that version. `config/preview.p12` is public on purpose.
17. An **owner check** is never ticked by an agent.
18. No player and no play controls inside the app; files open in the phone's player.

## Commands
- `./gradlew check` runs everything the `check` job needs, screenshots and Python checks included
- `./gradlew :app:testDebugUnitTest --tests '*LinkParser*'` runs one test class. It does **not** compare screenshots
- `./gradlew verifyRoborazziDebug` compares screenshots; `recordRoborazziDebug` updates them. Look at each changed image before committing
- `./gradlew connectedDebugAndroidTest` needs an emulator. The `device` job runs it on `main` after each merge, not on pull requests
- Before merging a change to screens, navigation, downloads, storage, the engine, the manifest or the build, run `gh workflow run device-extra.yml --ref <branch>` and wait for green. If `device` is red on `main`, repair that before anything else

## Stop and ask when
A test has failed three times, a fixture looks wrong, or the documents disagree. Say what you tried.
