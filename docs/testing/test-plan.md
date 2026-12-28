# Test plan: ClipTiffin v1

Version: 0.2   Status: In review   Last updated: 2026-12-28

## 1. Layers
| Layer | Tools | Runs | Network |
|---|---|---|---|
| Unit | JUnit 4, Truth, Turbine, coroutines-test | Every push | None |
| Component (Room, WorkManager, Compose, share intents) | Robolectric, work-testing, Compose test, MockWebServer | Every push | Local only |
| Screenshot | Roborazzi: light, dark, 200 % text, right-to-left | Every push | None |
| Device | Emulator on GitHub Actions: API 29, 36 and one 16 KB-page image | Nightly, and before release | Local test server |
| Live, engine | `scripts/live-check.sh`: same yt-dlp release and options, on a computer | Before release, and when a site breaks | Real sites |
| Live, app | Emulator on your computer, or a real phone | Before release | Real sites |

Live tests never run on pull requests: sites change and block shared CI addresses, so a red result would say nothing about the code.

### Is an online emulator better than a phone?
Yes for almost everything, and it is free. It can't settle one question.

| Option | Cost | Use it for |
|---|---|---|
| **Emulator on GitHub Actions** (recommended) | Free for public repositories | Every automated device test. The engine library includes an x86-64 build, so the real engine runs there |
| **Android Studio emulator on your computer** | Free | Trying the app yourself, and live downloads from your home connection |
| **Firebase Test Lab** | Free: 5 real-phone and 10 virtual runs a day | A check on real ARM phones before release |
| Firebase device streaming | Free: 30 minutes a month | Touching a real phone through the browser or Android Studio |

What it can't settle: YouTube and Facebook often refuse data-centre addresses, where online emulators live. A failed download there may be the address, not the app. So live downloads are checked from your own connection. (Firebase allowances come from search summaries.)

## 2. Rules
1. Write the test first, see it fail, then write the code.
2. Never edit a fixture or weaken an assertion to make a test pass. If a fixture looks wrong, stop and report it.
3. Use `FakeVideoEngine`, `FakeTranscriber`, `FakeClock`. No sleeping in tests; use virtual time.
4. A bug fix starts with a test that reproduces it.
5. Coverage gate: 90 % lines in `link`, `engine`, `transcript`, `jobs`; no gate for `ui`, which has screenshots.

## 3. Fixtures (`docs/testing/fixtures`, copied to `app/src/test/resources` by a Gradle task)
| File | Cases |
|---|---|
| `url-cases.json` | 25 accepted, 15 rejected |
| `error-cases.json` | 27 engine messages → code and retry policy |
| `title-cases.json` | 10 site titles → clean titles |
| `captions-rolling.vtt`, `captions-manual.srt`, `captions-auto.json3` + `.expected.json` | Repeated lines, Bangla text, tags, append events |
| `captions-corrupt.vtt` | Must give an empty list |
| `service-response.json` + `.expected.json` | Groq answer with a blank last line |
| `import-cases.json` | 11 pasted or imported texts |

The caption and error fixtures are hand-written to match the formats in yt-dlp's source. They are **not** captures from the live sites, though the caption rules were checked once against a real file. IP-09 and IP-15 add real captures; use a public-domain or Creative Commons video, because captions and lyrics are copyrighted.

## 4. Test cases
**F** marks a failure scenario.

### Links and saving
| ID | FR | Case | Expected |
|---|---|---|---|
| TC-LNK-1 | FR-01 | Every row of `url-cases.json` | As listed |
| TC-LNK-2 F | FR-01 | 1 MB of random text | Answer in < 100 ms, no crash |
| TC-SAVE-1 | FR-01 | Share a valid link | One clip, `Saved`, metadata work queued |
| TC-SAVE-8 | FR-01 | After saving | No download job exists; sheet closes at 4 s, but not with TalkBack or an error |
| TC-SAVE-2 | FR-03 | Same video as short, shorts and watch links | One clip, `AlreadySaved`, `saved_at` updated |
| TC-SAVE-3 F | FR-03 | Same link saved 20 times in parallel | One clip, no exception |
| TC-SAVE-4 F | FR-01 | Offline | Saved; metadata waits |
| TC-SAVE-5 F | FR-01 | Share with no text extra, or an image | `NO_LINK`, no crash |
| TC-SAVE-6 | FR-02 | Paste and save; clipboard untouched until Paste is tapped | As stated |
| TC-SAVE-7 F | FR-02 | Bad link in the field | Error under field, text kept |
| TC-RES-1 | FR-04 | Share link → 302 → reel | Resolved, `fb:` key |
| TC-RES-2 | FR-04 | Redirect to login with `next=` | Resolved from `next` |
| TC-RES-3 F | FR-04 | Redirect loop | Stops at 5 hops, `LOGIN_REQUIRED` |
| TC-RES-4 F | FR-04 | Redirect to another host, or to `http:` | Stops, that host is never contacted |
| TC-RES-5 | FR-04 | Resolves to a clip already saved | Merged; files and jobs kept |
| TC-RES-6 F | FR-04 | Timeout | `OFFLINE`, retried, clip kept |
| TC-META-1 | FR-05 | Details arrive | Title, author, length, thumbnail stored |
| TC-META-2 F | FR-05 | Details without title or length | Clip shows "{Site} video"; no crash |
| TC-META-3 F | FR-05 | Thumbnail 404 | Details kept, placeholder shown |
| TC-META-5 | FR-05 | Every row of `title-cases.json` | As listed |
| TC-META-4 F | FR-05 | Clip deleted while details load | No clip reappears |

### Library and search
| ID | FR | Case | Expected |
|---|---|---|---|
| TC-LIB-1 | FR-06 | Tabs and filters combined | Right clips, newest first |
| TC-WCH-1 | FR-24 | Every pair of state and event in TRD §9A | As in the table |
| TC-WCH-2 | FR-24 | Open in YouTube, come back: yes, no answer | Watched; stays Watching; asked once |
| TC-WCH-3 F | FR-24 | App killed while YouTube is open | Watching is kept, no crash |
| TC-WCH-4 | FR-24 | Share a watched clip in again | Stays Watched, "Watch again" offered |
| TC-LIB-2 | FR-06 | Mark watched, Undo | Moves and returns to the same place |
| TC-LIB-3 | FR-06 | Three kinds of empty | Three different messages |
| TC-LIB-4 F | FR-06 | Process death with filters set | Restored |
| TC-OPEN-1 | FR-07 | App installed | Intent has right link and package |
| TC-OPEN-2 F | FR-07 | App missing, then no browser either | Browser; then Copy link |
| TC-SRCH-1 | FR-17 | Word in title, author, transcript | Found |
| TC-SRCH-2 | FR-17 | Bangla, Arabic, accented and partial words | Found |
| TC-SRCH-3 F | FR-17 | Input `"`, `*`, `OR`, `-`, `'` | No crash, treated as text |
| TC-SRCH-4 | FR-17 | Transcript replaced or clip deleted | Old words no longer match |
| TC-DEL-1 | FR-18 | Delete, Undo | Everything back |
| TC-DEL-2 | FR-18 | Delete, wait | Rows, files, thumbnail and search entry gone |
| TC-DEL-3 F | FR-18 | App killed during Undo time | Purged at next start |
| TC-DEL-4 F | FR-18 | File already gone from gallery | Slot clears, no crash |

### Downloads
| ID | FR | Case | Expected |
|---|---|---|---|
| TC-CMD-1 | FR-08, 09 | Options for each site, quality, audio, captions | Exact lists from TRD §8.2 |
| TC-CMD-2 | FR-08 | Quality above what exists | Falls back; real height stored |
| TC-ERR-1 | FR-10 | Every row of `error-cases.json` | As listed |
| TC-JOB-1 | FR-10 | Three jobs | One at a time, in order |
| TC-JOB-2 | FR-10 | Progress 0…100, unknown | Stored at most twice a second; never goes backwards |
| TC-JOB-3 | FR-10 | Cancel waiting, cancel running | `CANCELLED`, process stopped, work folder gone |
| TC-JOB-4 F | FR-10 | Cancel arrives just as it finishes | Never `DONE` after cancel; no orphan file |
| TC-JOB-5 F | FR-10 | Connection drops 3 times, then 4 | Finishes; `FAILED(OFFLINE)` |
| TC-JOB-6 F | FR-10 | Private video | `FAILED`, one attempt only |
| TC-JOB-7 F | FR-10 | First job fails | Second still runs |
| TC-JOB-8 F | FR-10 | Killed while `RUNNING` | Queued again and resumed |
| TC-JOB-9 F | FR-10 | Job added as the worker is finishing | Runs without another tap |
| TC-JOB-10 F | FR-10 | Foreground start refused | Carries on as normal work |
| TC-JOB-11 F | FR-10 | Wi-Fi only, then on mobile data | Waits; "Use mobile data" starts it |
| TC-JOB-12 F | FR-10 | Tap Video five times fast | One job |
| TC-JOB-13 F | FR-10 | Notifications refused | Download still works |
| TC-FILE-1 | FR-08 | Publish to gallery, and private | Right folder, type, name |
| TC-FILE-2 | FR-08 | Names: emoji, `/`, 300 characters, empty, Bangla, `..` | Safe, valid, unique |
| TC-FILE-3 F | FR-08 | Space runs out before, and during | `STORAGE_FULL`; no pending rows or leftovers |
| TC-FILE-4 F | FR-08 | Engine reports success but no file | `UNKNOWN`, not `DONE` |
| TC-ENG-1 | FR-19 | First use, 23 h, 25 h | Updates, doesn't, does |
| TC-ENG-2 F | FR-19 | Update fails with an engine present | Download goes on |
| TC-ENG-3 F | FR-19 | Site broke; update helps, or doesn't | Retries once and finishes; `EXTRACTOR_OUTDATED` |
| TC-ENG-4 F | FR-19 | Update asked for during a download | Waits its turn |
| TC-ENG-5 F | FR-08, 09 | Joining: normal, no sound track, damaged input | MP4 plays; saved without sound; `MERGE_FAILED` and no leftovers |

### Storage cleanup
| ID | FR | Case | Expected |
|---|---|---|---|
| TC-CLN-1 | FR-23 | Policy: rule off, 6 and 8 days, Keep, used 10 minutes ago, active job, not watched | Only the right files chosen |
| TC-CLN-2 | FR-23 | Remove all from watched clips | Files gone; links, text and status stay; freed size correct |
| TC-CLN-3 F | FR-23 | File already deleted elsewhere, or can't be deleted | Row dropped; error shown for that file and the rest continue |
| TC-CLN-4 F | FR-23 | Clean-up interrupted | Runs again safely, nothing half removed |
| TC-CLN-5 F | FR-23 | Old work folders and pending gallery rows | Cleared at start; an active job's folder is not |
| TC-CLN-6 F | FR-23 | Clock set far ahead, then back | Nothing removed when `watched_at` is in the future; at most what the rule allows |

### Transcripts
| ID | FR | Case | Expected |
|---|---|---|---|
| TC-CAP-1 | FR-11 | Caption fixtures | Exactly the expected files |
| TC-CAP-2 F | FR-11 | Corrupt, empty, wrong extension | Empty list, no exception |
| TC-CAP-3 | FR-11 | Human-made and automatic both exist | Human-made used |
| TC-TRN-1 | FR-12 | No captions, key set | Sound sent, `service-response.json` becomes the expected lines |
| TC-TRN-2 F | FR-12 | No key, or no consent | `SERVICE_KEY_NEEDED`; **no request leaves the phone** |
| TC-TRN-3 F | FR-12 | 401, 413, 429 with and without `Retry-After`, 500, web page instead of JSON, timeout | Codes as in TRD §9 |
| TC-TRN-4 F | FR-12 | Music only | `NO_SPEECH` |
| TC-TRN-5 F | FR-12 | 20:01 long; 25 MB file | `TOO_LONG`, nothing sent |
| TC-TRN-6 F | FR-12 | Cancel while sending; app killed | Request stopped, temporary sound file gone |
| TC-TRN-7 F | FR-12 | Key: saved, read back, replaced, removed; Keystore lost | Never in plain text on disk; lost key reads as "not set" |
| TC-IMP-1 | FR-22 | Every row of `import-cases.json` | As listed |
| TC-IMP-2 F | FR-22 | File over 2 MB; file no longer readable | `BAD_FILE`; old transcript kept |
| TC-IMP-3 | FR-22 | Import over an existing transcript | Asks first; search finds the new words only |
| TC-RDR-1 | FR-13 | Hide times, copy all, copy selection, search | As designed |
| TC-RDR-2 | FR-13 | Tap a line: stored, not stored | Plays from there; nothing |
| TC-EXP-1 | FR-14 | `.txt` and `.srt` | Exact text; `.srt` parses back to the same lines |

### Watch, share, settings
| ID | FR | Case | Expected |
|---|---|---|---|
| TC-PLY-1 | FR-15 | Leave and return; rotate | Resumes within 2 s |
| TC-PLY-2 F | FR-15 | File missing or damaged | "This file is gone", **Get it again** |
| TC-PLY-3 | FR-15 | Past 90 % | Marked watched, Undo offered |
| TC-SHR-1 | FR-16 | Each kind, gallery on and off | Right type, readable by the other app |
| TC-SHR-2 F | FR-16 | WhatsApp removed meanwhile | System menu |
| TC-SHR-3 F | FR-16 | Transcript over 50,000 characters | Sent as a file, no crash |
| TC-SET-1 | FR-20 | Each setting | Survives restart and takes effect |
| TC-SET-2 F | FR-20 | Settings file damaged | Defaults, no crash |
| TC-SET-3 | FR-20 | Storage figures | Match the files |
| TC-SET-4 | FR-20 | Delete everything | Nothing left, including during a download |
| TC-FST-1 | FR-21 | First run; share before first run | Shown once; share works |

### Quality
| ID | NFR | Case | Expected |
|---|---|---|---|
| TC-SEC-1 F | SEC-1 | Lookalike hosts and userinfo tricks | Rejected (in `url-cases.json`) |
| TC-SEC-2 F | SEC-1 | Text containing `--exec`, quotes, newlines | Never reaches the command |
| TC-SEC-3 F | SEC-1 | Hostile extras sent to the share activity | Ignored |
| TC-SEC-4 | SEC-2 | Merged manifest | Two exported components, no cleartext, expected permissions |
| TC-SEC-5 | PRIV-1 | Proxy a full session on a device | Only hosts in TRD §4; Groq only after consent; the key only in that header |
| TC-SEC-6 | PRIV-1 | Release build log during a session | No links, titles or text |
| TC-A11Y-1 | A11Y-1 | Contrast of every token pair | As in design brief §5 |
| TC-A11Y-2 | A11Y-1 | Touch targets | ≥ 48 dp |
| TC-A11Y-3 | A11Y-1 | 200 % text on all screens | Nothing cut off |
| TC-A11Y-4 | A11Y-1 | TalkBack through save, get text, share | Finished without looking |
| TC-A11Y-5 | L10N-1 | Pseudo-locales, long and right-to-left | Nothing cut off or unmirrored |
| TC-PERF-1 | G-1 | Share → saved, 20 runs | 95 % within 1 s |
| TC-PERF-2 | PERF-1 | Cold start | ≤ 1.5 s |
| TC-PERF-3 | PERF-1 | 1,000 clips with transcripts | Smooth scroll; search ≤ 200 ms |
| TC-MIG-1 | REL-1 | Every database version to the latest | Data kept |

### Live
| ID | Goal | Case | Expected |
|---|---|---|---|
| TC-LIVE-1 | G-2 | 10 public YouTube and 10 public Facebook links, chosen by you, video and audio | ≥ 9 of 10 each |
| TC-LIVE-2 | G-3 | 5 with captions, 5 without | Text for every one with speech; free allowance left noted |
| TC-LIVE-3 | FR-16 | Send link, video and text to WhatsApp and Facebook | Arrives and opens |

## 5. Release gate
All automated tests green; live goals met from your own connection; no open Blocker; Should-fix items listed in `docs/lifecycle/status.md`.
