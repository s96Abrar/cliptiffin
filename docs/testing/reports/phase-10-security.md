# Security review (P10.4)

Date: 2026-12-30. Every rule of TRD §11 and every SEC ruling of `critique-review.md`, read against the code after phase 9 by a reviewer who wrote none of it, plus the minified preview build opened up (R8 mapping, `usage.txt`, `seeds.txt`, the code of the APK).

**No open fault of level High or above.** Nothing was contacted, and nothing ran on a phone: what only a phone can show is under "Not proven".

`M` = `app/src/main/java/app/cliptiffin`.

## Faults
| # | Severity | Fault | State |
|---|---|---|---|
| 1 | Medium | In the minified app the classes whose names go into Android's saved state (the open tab, sheet and dialog, Compose's own state holders) had shortened names, and each build shortens them differently. Reopening an app that was updated in the background could close it once, or give one screen another's values. Read from the mapping file, not reproduced | Fixed: three `-keepnames` rules in `app/proguard-rules.pro`; checked in the new mapping. P10.5 tries it on an emulator |
| 2 | Low | A shared address with a name, password or port in it was stored and exported as it was | Fixed: `LinkParser.kt:51-53`, `LinkParserTest` |
| 3 | Low | `check_manifest.py` compared which parts are exported, but not what their intent filters let in | Fixed: `filters` in `config/manifest-allowlist.json`; three bad examples |
| 4 | Low | `check_workflows.py` looked for a stranger's text only in `run:`, not in an action's `script:`, and not for the whole `github` object | Fixed; five bad examples |
| 5 | Low | TC-SEC-5 and TC-SEC-6 (hosts, system log) have never run | Phase 10 sheet, group C |
| 6 | Low | `DetailsWorker` catches exceptions but not an `Error` such as "out of memory"; WorkManager would log that one. No link, title or key is in it | Accepted |

Looked at and left: an import can bring a clip as "Watched" with an old date. The clean-up still takes no file watched before it was switched on, and an import brings no files.

## TRD §11.1, manifest
| Rule | Where |
|---|---|
| Only the two ways in are exported, the rest needs a system permission | `AndroidManifest.xml:41,73`; not exported: `:55,62,88,96,102`; `config/manifest-allowlist.json`, compared by `scripts/check_manifest.py` in `check` and `release-build` |
| No backup, no transfer, no plain HTTP | `AndroidManifest.xml:27-36`; `res/xml/data_extraction_rules.xml`, `full_backup_content.xml` shut out all nine places; `network_security_config.xml` trusts the system's authorities only |
| Exported activities take nothing but two texts or a clip number | `M/MainActivity.kt:34,100-117`, `M/share/SaveActivity.kt:33,88-98`; intent extras never reach a saved state (`M/ui/ViewModels.kt:28`) |

## TRD §11.2, rules
| Rule | Where |
|---|---|
| Immutable `PendingIntent`s | `M/jobs/AndroidQueueNotifier.kt:128,170-173`; no title on the lock screen `:118-125` |
| FileProvider shows two folders | `res/xml/file_paths.xml`; one file per grant `M/share/ShareOut.kt:115-120`; paths checked `M/files/PrivateTarget.kt:74-86` |
| Notifications asked at the first download | `M/ui/ClipTiffinRoot.kt:477-487` |
| Nothing logged | No `Log.` or `println` in `M` (`scripts/check_forbidden.py`). In the APK only libraries can log. The engine's library writes one fixed sentence when a stream breaks |
| Workers catch their exceptions | `M/jobs/QueueWorker.kt:32-48`, `QueueWorks.kt:95-106`, `DetailsWorker.kt:21-31`, `M/files/Cleanup.kt:84-95` |
| Delete everything, in order | `M/files/AppWiper.kt:37-47`, `M/jobs/DownloadQueue.kt:98-109`, `M/data/MediaRepository.kt:122-146`, `M/AppContainer.kt:196` |
| No keys or real addresses in fixtures and CI | `scripts/check_forbidden.py`, run by `check`, also over the whole repository |

## SEC rulings
| Ruling | Kept by |
|---|---|
| SEC-1 certificates | `M/engine/CaBundle.kt:18-47`: compared by hash before every use (`EngineUpdater.kt:81,128`), otherwise `ENGINE_NOT_READY`. The list is of 2026-11-20: young enough until 2027-02-18, so no new one now |
| SEC-2 updater | `M/engine/EngineReleases.kt:78-113,183-190` (own addresses, allowed hosts, redirects by hand, sizes), `ReleaseVerifier.kt:45-118,201-213` (signature before anything is unpacked), `EngineUpdater.kt:190-237` (no older version, 3 days, swap and way back) |
| SEC-3 only resolved links, two sites | `M/engine/YtDlpEngine.kt:89-93`, `YtDlpCommands.kt:14-38,71`, `M/jobs/JobRunner.kt:272-286`, `DetailsRunner.kt:79-108` |
| SEC-4 pipeline | `scripts/check_workflows.py`; all workflows read-only and without secrets. `release.yml` comes with P10.6 |
| SEC-5 nothing private in CI | `scripts/live_report.py`, `scripts/check_forbidden.py` |
| SEC-6 capture | Fault 5 |
| SEC-7 backup off | Above |
| SEC-8 Groq | Code only in the header, no redirects, one host, sound named `audio.m4a`: `M/transcript/GroqTranscriptService.kt:50-111,195`; consent and code asked for twice `TranscriptJob.kt:113,140`; sound deleted `:118-122`; AES-GCM with a Keystore key `KeystoreCipher.kt`; only the last four characters on the screen `M/ui/transcript/ServiceViewModel.kt:40,109` |
| SEC-9 allow-list | Above |
| SEC-10 wipe | Above |
| SEC-11 dependencies | `gradle/verification-metadata.xml`; `.github/dependabot.yml`: security and actions only, after 7 days |
| SEC-12 engine's words | `M/engine/EngineProgram.kt:35`, `YtDlpEngine.kt:95-119`, `Redactor.kt` |

Also read: hosts of links and pictures are compared as parsed hosts (`M/link/LinkParser.kt:24-51`, `LinkResolver.kt:38-77`, `M/files/Thumbnails.kt:93-129`); an imported file is limited and its links go through `LinkParser` (`M/data/LibraryTransfer.kt:380-396`).

## The minified build
| Part | Verdict |
|---|---|
| youtubedl-android | Safe: kept whole. `res/raw/ytdlp` is in the APK, renamed; it is found by number |
| Jackson | Safe: kept whole. The app itself uses it nowhere |
| Commons Compress, Commons IO | Safe since phase 9. `ExtraFieldUtils` is the only place that makes objects from classes, and every `ZipExtraField` keeps its constructor. The rest is called directly |
| kotlinx.serialization | Safe: every serializer is called from compiled code; its names are texts in the code, not class names, so routes, sheets, exports and the engine's JSON don't change |
| Room | Safe: databases and their constructor are kept; the DAOs are called directly |
| Workers | Safe: all four keep name and constructor, so work planned by an older version still starts |
| DataStore | Safe: the library keeps the fields it looks up. Settings are stored by texts in the code |
| OkHttp, coroutines | Safe: their optional parts are looked up with a fallback; the service files name the new names. `PublicSuffixDatabase.list` is there and not used |
| Coil | Safe: no service file and no lookup by name is left; pictures are local files |
| Enums in the database, settings and exports | Safe: stored by `name`, a text in the code |
| Enums and others in the saved state | Fault 1 |
| Resources | Safe: the app looks up none by name. The two JSON lists and all licences are in `assets`, which isn't shrunk |

## Not proven
- Faults 1 and 5 on an emulator (groups B and C of the sheet).
- What yt-dlp contacts after a site has answered. Only its command line and its two extractors limit that.
- The signature shows that a release was signed with yt-dlp's key, not that yt-dlp's own build was sound (ADR-13).
- Before the first release: the gaps named in `docs/legal/licences.md`.
