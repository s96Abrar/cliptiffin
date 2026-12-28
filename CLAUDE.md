# ClipTiffin

Android app: share a Facebook or YouTube link in, watch it later, track what is watched, keep its video, audio or text, share it out, clean up files. No backend, no accounts, no analytics.

## Where things are
| Need | File |
|---|---|
| What to do next | `docs/lifecycle/status.md`, then `docs/sdlc/implementation-plan.md` |
| Signatures, data, commands, error rules | `docs/sdlc/TRD.md` |
| Look, words, states | `docs/sdlc/design-brief.md`, `docs/design/mockups.png` |
| Tests | `docs/testing/test-plan.md`, `docs/testing/fixtures/` |

## Rules
1. One plan step per branch and pull request. Do nothing outside the step.
2. Tests first. Never change a fixture, delete a test or loosen an assertion to get green.
3. Use TRD §5 signatures exactly. If one must change, stop and ask.
4. No new dependency or version change that isn't in TRD §2.1. Ask.
5. AGP 9 compiles Kotlin itself: don't apply `org.jetbrains.kotlin.android`.
6. The engine only ever receives `clip.canonical_url`. Titles and shared text never go on a command line.
7. Compare parsed hosts, never `contains("youtube.com")`.
8. UI never touches DAOs, files or the engine. Each screen has one `UiState` sealed type.
9. Blocking work runs on the injected IO dispatcher. Rethrow `CancellationException`.
10. No literal colours, sizes or text in UI code: theme and `strings.xml` only.
11. Never log links, titles, transcript text or the transcript key. The key is never in code, tests or CI.
12. Saving a link never starts a download. Only `CleanupPolicy` chooses files to remove, and never for a clip that isn't Watched, unless the user removes it by hand.
13. Never run tests against the live sites from CI. The only exception is the manual, throwaway spike run in IP-03.

## Commands
- `./gradlew check` runs everything a pull request needs
- `./gradlew :app:testDebugUnitTest --tests '*LinkParser*'` runs one test class
- `./gradlew recordRoborazziDebug` updates screenshots; look at each changed image before committing

## Stop and ask when
A test has failed three times, a fixture looks wrong, or the documents disagree. Say what you tried.
