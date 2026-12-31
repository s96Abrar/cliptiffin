# Test plan: ClipTiffin v1

Version: 0.4   Status: In review   Last updated: 2026-12-28
Changelog: 0.4 device tests run after the merge, not on pull requests · 0.3 "Where" for every case; new cases from the critique; screenshot, retry and caption contradictions fixed; device tests on every pull request · 0.2 emulator testing, online transcripts

## 1. Layers
| Where | Tools | Runs | Network |
|---|---|---|---|
| **JVM** | JUnit 4, Truth, Turbine, coroutines-test, Robolectric (API 36, Java 21), work-testing, Compose test, Roborazzi, MockWebServer | Every pull request, job `check` | Local only |
| **CI** | Python scripts and Gradle checks | Every pull request, jobs `check` and `release-build` | None |
| **Emulator** | AndroidX test, Compose test, real MediaStore, Keystore, codecs, WorkManager and engine files | On `main` after every merge on API 36, job `device`, and required for a release; nightly on API 29 and a 16 KB-page image | Local test server |
| **Manual run** | GitHub workflows started by hand: `live-spike.yml` | When the phase asks, and before a release | Real sites, public test links, no keys |
| **Owner** | A real phone, or an emulator on the owner's own computer | Before a phase is called finished, and before a release | Real sites, home connection |

Pull requests never touch the live sites: sites change and block shared addresses, so a red result would say nothing about the code.

**Why emulator and owner.** YouTube and Facebook often refuse data-centre addresses, where GitHub's emulators live. A failed download there may be the address, not the app. So real downloads count only from the owner's connection. TalkBack by ear, WhatsApp and real-phone speed also need a person.

What an emulator must do, because Robolectric can't: Android Keystore, real MediaStore, codecs, the foreground service start, and running the engine.

## 2. Rules
1. Write the test first, see it fail, then write the code.
2. Never edit a fixture, delete a test or weaken an assertion to get green. If a fixture looks wrong, stop and report it.
3. Use the test doubles in TRD §5. No sleeping; use virtual time and `FakeClock`.
4. A bug fix starts with a test that reproduces it.
5. A test method's name starts with its ID: `` `TC-JOB-9 job added while the worker ends` ``. On the emulator (`androidTest`) a name can't hold spaces, because Android 10 refuses them; write `` `TC-JOB-14_worker_goes_to_the_foreground` ``.
6. **Screenshots** are compared by `verifyRoborazziDebug`, which `./gradlew check` runs. A missing picture is a failure. Pictures live in `app/src/test/snapshots/`. After `recordRoborazziDebug`, look at every changed picture and list it in the pull request.
7. Performance numbers from an emulator are reported, never used to block a merge.
8. Coverage: 90 % of lines in the pure packages named in TRD §12.1, by Kover. No target anywhere else.
9. An owner case is never ticked by an agent. It stays open in `docs/lifecycle/status.md`.

## 3. Fixtures (`docs/testing/fixtures`)
| File | Content |
|---|---|
| `url-cases.json` | 25 accepted, 15 rejected links |
| `shared-text-cases.json` | 10 shares → words used as a first title |
| `redirect-cases.json` | 19 chains of answers → result and number of requests |
| `oembed-cases.json` | 5 answers from YouTube's oEmbed |
| `title-cases.json` | 10 site titles → clean titles |
| `error-cases.json` | 33 engine messages → code and retry policy |
| `engine-releases/<version>.sums`, `.sig` | The hash list and signature of four real yt-dlp releases, 2023 to 2026, byte for byte |
| `formats-*.info.json`, `format-cases.json` | Four invented format lists; 16 expected choices and sizes |
| `captions-rolling.vtt`, `captions-manual.srt`, `captions-auto.json3`, `captions-repeated.srt` + `.expected.json` | Repeated lines, Bangla, tags, append events; the same words said twice in a row |
| `captions-corrupt.vtt` | Must give an empty list |
| `service-response.json` + `.expected.json` | Groq answer with a blank last line |
| `import-cases.json` | 11 pasted or imported texts |
| `library-import.json` + `.expected.json` | A library file with good, repeated, hostile and unknown entries; 4 bad files |
| `fts-tokenchars.txt` | The one line behind `FTS_TOKENCHARS` |

All but the yt-dlp releases are hand-written to match real formats. None is a capture from a video site. Two video samples, `sample-video.mp4` (H.264, 3 s) and `sample-audio.m4a` (AAC, 3 s), are made by `scripts/make-samples.sh` in step P6.1.

A real capture may be added only after cleaning it as in TRD §11.2, from a public-domain or Creative Commons video.

## 4. Test cases
**F** marks a failure scenario.

### Links, saving and details
| ID | FR | Case | Expected | Where |
|---|---|---|---|---|
| TC-LNK-1 | FR-01 | Every row of `url-cases.json` | As listed | JVM |
| TC-LNK-2 F | FR-01 | 1 MB of random text | An answer, no crash; test limit 2 s | JVM |
| TC-LNK-3 | FR-01 | Every row of `shared-text-cases.json` | As listed; the site's title replaces it later | JVM |
| TC-SAVE-1 | FR-01 | Share a valid link | One clip, `Saved`, details work queued | JVM |
| TC-SAVE-2 | FR-03 | Same video as short, shorts and watch links | One clip, `AlreadySaved`, `saved_at` updated | JVM |
| TC-SAVE-3 F | FR-03 | Same link saved 20 times in parallel, 100 rounds | One clip, no exception | JVM |
| TC-SAVE-4 F | FR-01 | Offline | Saved; details wait | JVM |
| TC-SAVE-5 F | FR-01 | Share with no text extra, or an image | `NO_LINK`, no crash | JVM |
| TC-SAVE-6 | FR-02 | Paste and save | Saved; the clipboard is untouched until Paste is tapped | JVM |
| TC-SAVE-7 F | FR-02 | Bad link in the field | Error under the field, text kept | JVM |
| TC-SAVE-8 | FR-01 | After saving | No download job. Sheet closes after the recommended timeout for 4 s; not while renaming or on an error; a tap outside closes it | JVM |
| TC-SAVE-9 F | FR-03 | Delete a clip, save the same link, run the purge | Clip, file and transcript remain; answer is `Saved` | JVM |
| TC-SAVE-10 F | FR-03 | Save and purge in parallel, 100 rounds | The clip is never lost | JVM |
| TC-SAVE-11 | FR-02 | Shortcut "Save copied link": link, no link | Saved; "No link copied" message. The activity is not exported | Emulator |
| TC-REN-1 | FR-25 | Rename in the save sheet and on S-03, then details arrive | The owner's name stays; search finds it | JVM |
| TC-REN-2 | FR-25 | "Use the original name" | Title empty, details fetched again | JVM |
| TC-RES-1 | FR-04 | Every row of `redirect-cases.json` | Result and number of requests as listed | JVM |
| TC-RES-2 F | FR-04 | Foreign, local and http hosts in the list | The test server records no request for them | JVM |
| TC-RES-3 F | FR-04 | Share link, clip opened after `UNKNOWN` three times | Clip kept; opens in Facebook; tried again on the next app start | JVM |
| TC-RES-4 F | FR-04 | `LOGIN_REQUIRED`, then "Check again" with a good answer | Resolved, details fetched, Video and Audio usable | JVM |
| TC-RES-5 | FR-04 | Resolves to a clip already saved; both have a transcript and a video | One clip; the older clip's are kept; the other file is in `file_trash`; jobs kept | JVM |
| TC-RES-6 F | FR-04 | Timeout | `OFFLINE`, retried, clip kept | JVM |
| TC-META-1 | FR-05 | YouTube: oEmbed, then engine details | `BASIC` with title and picture, then `OK` with length and sizes. Every row of `oembed-cases.json` | JVM |
| TC-META-2 F | FR-05 | Details without title or length | Clip shows the shared words, else the fallback title; no crash | JVM |
| TC-META-3 F | FR-05 | Picture 404, 6 MB, or from another host | Details kept, site tile shown | JVM |
| TC-META-4 F | FR-05 | Clip deleted while details load | No clip reappears | JVM |
| TC-META-5 | FR-05 | Every row of `title-cases.json` | As listed | JVM |
| TC-META-6 F | FR-05 | 15 clips saved offline, then online | Never more than one details call at a time; each once per run | JVM |
| TC-META-7 F | FR-05 | Failed details: app opened after 1 h, pulled down, engine updated | Tried again; not before 1 h by itself; at most 3 tries in a row | JVM |

### Library, status, search, delete
| ID | FR | Case | Expected | Where |
|---|---|---|---|---|
| TC-LIB-1 | FR-06 | Tabs, filters and sorts combined | Right clips in the right order | JVM |
| TC-LIB-2 | FR-06 | Mark watched, Undo | Moves and returns to the same place | JVM |
| TC-LIB-3 | FR-06 | Each value of `LibraryEmpty`: first use, all caught up, Watching empty, Watched empty, filter | Five different messages from the brief | JVM |
| TC-LIB-4 F | FR-06 | Process death with filters, sort and scroll set | Restored | JVM |
| TC-LIB-5 | FR-06 | Row: tap picture, tap text, landscape and portrait pictures, pills | Plays or opens outside; opens S-03; right shapes; only existing things have pills | JVM |
| TC-SEL-1 | FR-27 | Select 5 of 8: Get video, Get audio, Watched, Delete | Right jobs with the saved quality, stored ones skipped and counted; Undo covers all | JVM |
| TC-SEL-2 F | FR-27 | Selection, then rotate, process death, back | Kept, kept, cleared | JVM |
| TC-WCH-1 | FR-24 | Every pair of state and event in TRD §9A | As in the table | JVM |
| TC-WCH-2 | FR-24 | Open outside, come back after 19 s, 20 s, 7 days, 7 days and 1 s | No card, card, card, no card. The card names the clip | JVM |
| TC-WCH-3 F | FR-24 | App killed while YouTube is open | Watching is kept; the card shows at the next start | JVM |
| TC-WCH-4 | FR-24 | Share a watched clip in again | Stays Watched, "Watch again" offered | JVM |
| TC-WCH-5 | FR-24 | Finished card: Watched, Undo, Not yet; clip deleted meanwhile | As in TRD §9A; the card goes | JVM |
| TC-WCH-6 | FR-24 | Continue row | At most 5 Watching clips, last opened first, only on Not watched | JVM |
| TC-OPEN-1 | FR-07 | App installed | Intent has the right link and package; Facebook gets the original link | JVM |
| TC-OPEN-2 F | FR-07 | App missing, then no browser either | Browser; then Copy link | JVM |
| TC-SRCH-1 | FR-17 | Whole word and start of a word in title, author, transcript | Found; the opened line's `idx` is right | JVM |
| TC-SRCH-2 | FR-17 | Bangla, Arabic, accents. `কি`, `বাং`, `cafe` | Found. `কি` must **not** find `কা কু কে` | JVM, Emulator (API 29) |
| TC-SRCH-3 F | FR-17 | Input `"`, `*`, `OR`, `-`, `'` | No crash, treated as text | JVM |
| TC-SRCH-4 | FR-17 | Transcript replaced, clip renamed or deleted | Old words no longer match | JVM |
| TC-DEL-1 | FR-18 | Delete, Undo; one file removed, Undo | Everything back | JVM |
| TC-DEL-2 | FR-18 | Delete, wait | Rows, files, picture, exports, search entry gone | JVM |
| TC-DEL-3 F | FR-18 | App killed during Undo time, and between the purge and deleting the file | Purged at next start; `file_trash` emptied | JVM |
| TC-DEL-4 F | FR-18 | File already gone from the gallery | Compartment empties, no crash | Emulator |
| TC-DEL-5 | FR-18 | Delete a clip with and without stored files | With: asks, says the size and that the gallery copy goes too; there is no "clip only" choice. Without: no question | JVM |
| TC-LEX-1 | FR-26 | Export a library, import it into an empty one | Same links, titles, status, transcripts. No media, settings or key in the file | JVM |
| TC-LEX-2 F | FR-26 | `library-import.json` and its bad files | As in the expected file; bad files give `BAD_LIBRARY_FILE` and write nothing | JVM |
| TC-LEX-3 | FR-26 | Import over an existing library, twice | Rules of TRD §9C; the second time changes nothing | JVM |
| TC-LEX-4 | FR-26 | Through the real file picker | File written and read back | Emulator |

### Downloads and engine
| ID | FR | Case | Expected | Where |
|---|---|---|---|---|
| TC-CMD-1 | FR-08, 09 | Options for each site, quality, audio, sound, captions | Exact lists from TRD §8.2, each with `--use-extractors` | JVM |
| TC-CMD-2 | FR-08 | `FormatSizes` with every row of `format-cases.json` | As listed | JVM |
| TC-CMD-3 | FR-08 | The real engine with `--load-info-json` and each `formats-*.info.json` | Picks the formats in `format-cases.json`; a portrait video at 720 gives 720 × 1280 | Emulator |
| TC-CMD-4 F | FR-08 | Only a sound file arrives for a video job | `FORMAT_UNAVAILABLE`, nothing published | JVM |
| TC-ERR-1 | FR-10 | Every row of `error-cases.json` | As listed | JVM |
| TC-ERR-2 | FR-10 | Every `ErrorCode` | Has the texts of brief §7; no `NEVER` code offers "Try again" | JVM |
| TC-JOB-1 | FR-10 | Three jobs | One at a time, in order | JVM |
| TC-JOB-2 | FR-10 | 100 progress events over two files | No database write, no new library list; never goes backwards; at most two updates a second | JVM |
| TC-JOB-3 | FR-10 | Cancel while waiting, updating, fetching, downloading, joining, copying, sending | `CANCELLED`, work folder gone, next job runs | JVM |
| TC-JOB-4 F | FR-10 | Cancel arrives just as it finishes | Never `DONE` after cancel; no file left | JVM |
| TC-JOB-5 F | FR-10 | Connection drops 3 times, then 4 | Finishes after waits of 30, 60, 120 s; `FAILED(OFFLINE)` | JVM |
| TC-JOB-6 F | FR-10 | Private video | `FAILED`, one attempt only | JVM |
| TC-JOB-7 F | FR-10 | First job fails | Second still runs | JVM |
| TC-JOB-8 F | FR-10 | Killed while `RUNNING` | Queued again; the same work folder is used, so it continues | JVM |
| TC-JOB-9 F | FR-10 | Job added after the worker's last empty check | Runs without another tap | JVM |
| TC-JOB-10 F | FR-10 | Foreground start refused | Carries on as normal work | JVM |
| TC-JOB-11 F | FR-10 | Wi-Fi only, on mobile data, two videos waiting; "Use mobile data" for one | Only that one runs | JVM |
| TC-JOB-12 F | FR-10 | Tap Video five times fast | One job | JVM |
| TC-JOB-13 F | FR-10 | Notifications refused | Download still works; asked once only | JVM |
| TC-JOB-14 | FR-10 | A real worker starts on API 29 and 36 | Goes to the foreground, no crash | Emulator |
| TC-JOB-15 F | FR-10 | Change Wi-Fi only while the engine ignores cancelling for 2 s | Never two downloads at once | JVM |
| TC-JOB-16 F | FR-10 | A fails `OFFLINE`, B waits | B runs during A's wait | JVM |
| TC-JOB-17 F | FR-10 | A kills the process 5 times | A is `FAILED(UNKNOWN)`, B runs | JVM |
| TC-JOB-18 F | FR-10 | Cancel a running engine call | No engine process left after 2 s | Emulator |
| TC-JOB-19 F | FR-10 | Killed after each step of TRD §8.6 | One gallery file and one row, or none | JVM |
| TC-JOB-20 F | FR-10 | On mobile data, Wi-Fi only on: a video waits, then Text is tapped | Captions run at once; the sound for Groq waits | JVM |
| TC-JOB-21 | FR-19 | Three jobs `FAILED(EXTRACTOR_OUTDATED)`, one `FAILED(FORMAT_UNAVAILABLE)`; a new engine is installed by the daily check, and by "Check now" | The three are `QUEUED` with counters cleared; the fourth stays | JVM |
| TC-JOB-22 | FR-19 | `downloadGroup` for every row of TRD §7.9 | As listed; `EXTRACTOR_OUTDATED` is under Next with "Check now" and sends no "needs you" notification | JVM |
| TC-FILE-1 | FR-08 | Publish to the gallery, and private | Right folder, type, name; plays in the gallery | Emulator |
| TC-FILE-2 | FR-08 | Names: 80 emoji, `/`, 300 Bangla letters, empty, `..` | Safe; title at most 160 bytes; the file can be created | JVM, Emulator |
| TC-FILE-3 F | FR-08 | Space runs out before, during download, during joining | `STORAGE_FULL` with the missing size; no pending rows or leftovers | JVM |
| TC-FILE-4 F | FR-08 | Engine reports success but no file | `FORMAT_UNAVAILABLE` for video, `UNKNOWN` otherwise; never `DONE` | JVM |
| TC-ENG-1 | FR-19 | First use, 23 h, 25 h; release 2 days old, 3 days old; switch off | Updates, doesn't, does; waits, takes it; never by itself | JVM |
| TC-ENG-2 F | FR-19 | Update fails with an engine present | Download goes on; no new check for 1 h | JVM |
| TC-ENG-3 F | FR-19 | Site broke; update helps, or doesn't | One more try and done; `FAILED(EXTRACTOR_OUTDATED)` | JVM |
| TC-ENG-4 F | FR-19 | Update asked for during a download, and during details | Waits its turn | JVM |
| TC-ENG-5 F | FR-08, 09 | Joining: normal, no sound track, damaged, cut short, straight into a gallery item, on 16 KB pages | Plays; saved without sound; `MERGE_FAILED`; `MERGE_FAILED`; plays; plays | Emulator |
| TC-ENG-6 F | FR-19 | Killed at each step of the swap; half-written engine file | A working engine at the next start | JVM |
| TC-ENG-7 F | FR-19 | New engine doesn't start, or prints another version | The earlier one is back, answer `Failed` | JVM |
| TC-ENG-8 F | FR-19 | Wrong hash, wrong signature, no `.sig`, extra bytes, lower version | Old engine kept, nothing run | JVM |
| TC-ENG-9 | FR-19 | `ReleaseVerifier` with a key pair made in the test, and the shipped key's fingerprint | True for good, false for one changed bit; fingerprint matches TRD §8.3 | JVM |
| TC-ENG-10 | FR-19 | The real engine starts | `--version` prints a version | Emulator |

### Storage clean-up
| ID | FR | Case | Expected | Where |
|---|---|---|---|---|
| TC-CLN-1 | FR-23 | The daily worker with the real gallery and private files; a file that is open in another app | The right files go; the open one can be read to its end | Emulator |
| TC-CLN-1 | FR-23 | Policy: rule off, 6 and 8 days, Protected, used 6 and 8 days ago, active job, not watched, watched before `cleanupEnabledAt` | Only the right files chosen | JVM |
| TC-CLN-2 | FR-23 | Remove files from watched clips | Files gone; links, text and status stay; Protected skipped; freed size correct | JVM |
| TC-CLN-3 F | FR-23 | File already deleted elsewhere; file that can't be deleted | Row dropped; `DELETE_FAILED`, that row comes back, the rest continue | JVM |
| TC-CLN-4 F | FR-23 | Clean-up interrupted | Runs again safely, nothing half removed | JVM |
| TC-CLN-5 F | FR-23 | Old work folders and pending gallery rows, while a job publishes | Cleared; the active job's are not | Emulator |
| TC-CLN-6 F | FR-23 | Clock set far ahead, then back; a week without a run | Nothing removed when a time is in the future, nor in the first run after a jump | JVM |
| TC-CLN-7 | FR-23 | Protect on S-14 and on S-03; download the same kind again | One file; all stored files; the mark stays | JVM |
| TC-CLN-8 | FR-23 | Switch on: nothing qualifies, "Remove them too", "Only from now on"; offer shown once | As in TRD §9B | JVM |

### Transcripts
| ID | FR | Case | Expected | Where |
|---|---|---|---|---|
| TC-CAP-1 | FR-11 | Caption fixtures, with the right `automatic` value | Exactly the expected files | JVM |
| TC-CAP-2 F | FR-11 | Corrupt, empty, wrong extension | Empty list, no exception | JVM |
| TC-CAP-3 | FR-11 | Human-made and automatic both exist; only another language exists | Human-made used; used and named | JVM |
| TC-TRN-1 | FR-12 | No captions, set up and agreed | Exactly the parts in TRD §9.3, file name `audio.m4a`, key only in the header; `service-response.json` becomes the expected lines | JVM |
| TC-TRN-2 F | FR-12 | No key; key but "Agree and get text" not tapped | `SERVICE_KEY_NEEDED`; the server receives **nothing**, or only the key check after Paste | JVM |
| TC-TRN-3 F | FR-12 | 401, 413, 429 with and without `Retry-After`, 500, web page instead of JSON, timeout | Codes as in TRD §9.3 | JVM |
| TC-TRN-4 F | FR-12 | Music only | `NO_SPEECH` | JVM |
| TC-TRN-5 F | FR-12 | 20:01 long; 25 MB file | `TOO_LONG`, nothing sent | JVM |
| TC-TRN-6 F | FR-12 | Cancel while sending; app killed | Request stopped, temporary sound file gone | JVM |
| TC-TRN-7 F | FR-12 | Key: saved, read back, replaced, removed; Keystore lost | Never in plain text on disk; a lost key reads as "not set" | Emulator |
| TC-TRN-8 | FR-12 | S-12: steps, wrong format, refused, not reached, leave and return, restart; "Agree and turn on" | Texts of the brief; "Finish setup"; key stored only on the agree tap | JVM |
| TC-IMP-1 | FR-22 | Every row of `import-cases.json` | As listed | JVM |
| TC-IMP-2 F | FR-22 | File over 2 MB; file no longer readable | `BAD_FILE`; old transcript kept | JVM |
| TC-IMP-3 | FR-22 | Import over an existing transcript | Asks first; search finds the new words only | JVM |
| TC-RDR-1 | FR-13 | Hide times, copy all, copy selection, search | As in the brief | JVM |
| TC-RDR-2 | FR-13 | Tap a line: YouTube and Facebook, each stored and not stored | YouTube opens with `&t=`; Facebook lines are not tappable | JVM |
| TC-EXP-1 | FR-14 | `.txt` and `.srt`, also for `captions-repeated` | Exact text; `.srt` parses back to the same lines | JVM |

### Watch, share, settings
| ID | FR | Case | Expected | Where |
|---|---|---|---|---|
| TC-PLY-1 | FR-15 | Play a stored video and audio, gallery and private | The phone's player gets `ACTION_VIEW`, the file's address and type; it can read that file only, not write; no title or link | Emulator, JVM |
| TC-PLY-2 F | FR-15 | No app can play it | The message that names VLC; status, question and `last_used_at` as before | JVM |
| TC-PLY-3 F | FR-15 | File gone, or damaged | Gone: "This file is gone", **Get it again**. Damaged: handed over and kept; the player says what is wrong | Emulator (gone), JVM |
| TC-PLY-4 | FR-15 | Play, then come back | Watching at once; the clip page asks "Finished watching?" | Emulator, JVM |
| TC-SHR-1 | FR-16 | Each kind, gallery on and off | Right type; a second test app can read it, can't write it, and can't read another file | Emulator, JVM |
| TC-SHR-2 F | FR-16 | WhatsApp removed meanwhile | System menu | JVM |
| TC-SHR-3 F | FR-16 | Transcript over 50,000 characters | Sent as a file, no crash | JVM |
| TC-SHR-4 | FR-16 | S-11: Link chosen first, sizes shown, hint at `LARGE_VIDEO_BYTES` and one byte over | No hint, hint | JVM |
| TC-SHR-5 | FR-16 | "Get video, then share", app open, app closed, process killed | Snackbar or notification with Share | JVM |
| TC-SET-1 | FR-20 | Each setting | Survives restart and takes effect | JVM |
| TC-SET-2 F | FR-20 | Settings file damaged | Defaults, no crash | JVM |
| TC-SET-3 | FR-20 | Storage figures; the size of the text beside a real database, Latin and Bangla | Match the files; the text within a fifth, and gone with its clip | JVM |
| TC-SET-4 | FR-20 | Delete everything, also during a download or a transcript, also with a file that can't be deleted, also on a full phone | Order of TRD §11.2; "Try again" and "Delete the rest"; what remains is listed | JVM |
| TC-SET-4 | FR-20 | The same with the real gallery, private files and Keystore, up to the last call | No file of the app is left; a document saved elsewhere stays | Emulator |
| TC-SET-4 | FR-20 | Android's own clearing of the storage, which ends the process and any test in it | The installed app starts like a new one | By hand, and in `smoke.py` |
| TC-SET-5 | FR-20 | Engine settings: version, Check now, switch, failed check | Texts of the brief | JVM |
| TC-SET-7 F | FR-20, FR-23 | Full phone: open a clip, share a file, remove a file, choose a setting, remove the Groq code, start the app | No crash; the owner is told; removing works, without Undo | JVM |
| TC-SET-8 F | FR-14, FR-20 | A document that can't be written completely: "Save as", export | Deleted again; an earlier file that wasn't opened stays; where nothing can be deleted the owner is told | JVM |
| TC-SET-6 | FR-20 | About: licences page | Every shipped part in `licences.md` is listed; source link; personal-use note | JVM |
| TC-FST-1 | FR-21 | First run; share before first run | Shown once; share works | JVM |
| TC-FST-2 | FR-21 | YouTube and Facebook installed, one, none | Right buttons | JVM |

### Security and privacy
| ID | NFR | Case | Expected | Where |
|---|---|---|---|---|
| TC-SEC-1 F | SEC-1 | Lookalike hosts and userinfo tricks | Rejected (in `url-cases.json`) | JVM |
| TC-SEC-2 F | SEC-1 | Text containing `--exec`, quotes, newlines | Never reaches the command | JVM |
| TC-SEC-3 F | SEC-1 | Hostile extras sent to the share activity | Ignored | Emulator |
| TC-SEC-4 | SEC-2 | Merged release manifest against the allow-list in TRD §11.1 | Exactly equal | CI |
| TC-SEC-5 | PRIV-1 | Minified app, all its packets blocked except questions for names, while saving, getting details, updating and downloading | Every name is in `config/allowed-hosts.txt`; `www.youtube.com` is among them | Emulator |
| TC-SEC-6 | PRIV-1 | System log of the minified app during a session with details and a download that find no internet, a text by hand, search and export | No part of the link or the text | Emulator |
| TC-SEC-7 F | SEC-1 | Certificates after start, after a simulated second unpacking, and when the overwrite fails | Hash equals the asset; `emSign ECC Root CA - G3` absent; `ENGINE_NOT_READY` and no engine call | Emulator |
| TC-SEC-8 F | SEC-1 | Job on an unresolved clip; resolving fails | The engine never gets a `/share/` or `fb.watch` address; the job ends with the resolver's code | JVM |
| TC-SEC-9 | SEC-2 | Repository search from TRD §11.3 | No keys, private links or real media addresses | CI |
| TC-SEC-10 | PRIV-1 | `Redactor` with every `error-cases.json` text and a real path | No address, id or path left | JVM |
| TC-BAK-1 | PRIV-1 | Backup settings in the merged manifest | `allowBackup` false; rules exclude everything for cloud and device transfer | CI |

### Look, access and speed
| ID | NFR | Case | Expected | Where |
|---|---|---|---|---|
| TC-UI-1 | UX-1 | Screenshot of every component and screen state in the brief: light, dark, 200 % text, right-to-left; key screens also at 130 % and in landscape | Equal to the approved pictures | JVM |
| TC-UI-2 | UX-1 | Walk through every screen with sample data | Finished; accessibility checks pass; pictures uploaded as `ui-screens` | Emulator |
| TC-UI-3 | UX-1 | Both colour schemes | No role is purple (brief §4) | JVM |
| TC-UI-4 | UX-1 | Animator scale 0 | No movement; same end result | JVM |
| TC-UI-5 | UX-1 | Back from a clip with the gesture: held at any point, a short swipe, taken back; and the back button | Never both screens at once; the clip page is gone within 0.35 s; taken back, it is as before | JVM |
| TC-UI-6 | UX-1 | Cards of the library with a short and a very long title, without details, with every kind of pill, at 100 and 130 % text | All equally high | JVM |
| TC-UI-7 | UX-1 | The floating bar over black and over white, while a page scrolls behind it, and a row that looks out below it | Its words have a contrast of 4.5; what shows through moves with the page; the row below can't be tapped and isn't read out | JVM, Emulator |
| TC-A11Y-1 | A11Y-1 | Contrast of every pair in brief §4.1, blended colours included | At least the **Needed** column | JVM |
| TC-A11Y-2 | A11Y-1 | Touch targets | ≥ 48 dp | JVM |
| TC-A11Y-3 | A11Y-1 | 200 % text on all screens, Bangla titles | Nothing cut off | JVM |
| TC-A11Y-4 | A11Y-1 | TalkBack through save, get text, share | Finished without looking | Owner |
| TC-A11Y-5 | L10N-1 | Long and right-to-left test languages | Nothing cut off or unmirrored | JVM |
| TC-A11Y-6 | A11Y-1 | TalkBack texts and custom actions | Exactly as brief §11.1 | JVM |
| TC-PERF-1 | G-1 | Share → saved, 20 runs | 95 % within 1 s | Emulator, Owner |
| TC-PERF-2 | PERF-1 | Cold start of the preview build | ≤ 1.5 s on the owner's phone | Emulator, Owner |
| TC-PERF-3 | PERF-1 | 1,000 clips with transcripts, also during a download | ≤ 5 % slow frames; search ≤ 200 ms | Emulator, Owner |

### Build and release
| ID | NFR | Case | Expected | Where |
|---|---|---|---|---|
| TC-CI-1 | UX-1 | Change one colour on purpose | `./gradlew check` fails and shows the difference. Proven once, noted in the phase report | CI |
| TC-CI-2 | SEC-2 | Change one hash in `verification-metadata.xml` | The build fails. Proven once | CI |
| TC-CI-3 | SEC-2 | `scripts/check_forbidden.py`, `check_workflows.py`, `check_manifest.py` against their own bad examples | Each finds its example | CI |
| TC-CON-1 | REL-1 | `ContractsTest` uses every type and signature in TRD §5 | Compiles | JVM |
| TC-MIG-1 | REL-1 | Exported schema; later, every version to the latest | Version 1 equals `app/schemas/…/1.json`; data kept | JVM |
| TC-REL-1 | SIZE-1 | Minified x86_64 preview build, flight mode: share a link, open Settings | "Saved" is shown; engine version is shown; no crash | CI |
| TC-REL-2 | REL-1 | Install the previous preview APK, add data, install the new one over it | Data kept; version code higher | Emulator |
| TC-REL-3 | SIZE-1 | Size of the arm64 release APK | ≤ 35 MB | CI |
| TC-REL-4 | REL-1 | Preview and release side by side; move the library with export and import | Both work; library complete | Owner |

### Live
| ID | Goal | Case | Expected | Where |
|---|---|---|---|---|
| TC-LIVE-1 | G-2 | 10 public YouTube and 10 public Facebook links, chosen by the owner, video and audio, one Short and one long video | ≥ 9 of 10 each | Owner |
| TC-LIVE-2 | G-3 | 5 with captions, 5 without | Text for every one with speech; free allowance left noted | Owner |
| TC-LIVE-3 | FR-16 | Send link, video and text to WhatsApp and Facebook; find the size at which WhatsApp refuses a video | Arrives and opens; correct `LARGE_VIDEO_BYTES` if it isn't 100 MB | Owner |
| TC-LIVE-4 | G-1 | Count the taps from the YouTube and Facebook apps to "Saved" | First-run steps match what the apps show | Owner |
| TC-LIVE-5 | G-2 | `live-spike.yml` with public test links | Engine updates; details and one download per site, or a noted refusal by address | Manual run |

## 5. Release gate
1. All JVM, CI and Emulator cases green on the commit to be released.
2. Manual runs done on that commit, results in the phase report.
3. Owner cases done and ticked by the owner.
4. No open Blocker in `docs/lifecycle/status.md`.
