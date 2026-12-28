# PRD: ClipTiffin v1

Version: 0.2   Status: In review   Owner: Project owner   Last updated: 2026-12-28
Depends on: market-analysis 0.1, positioning 0.1 (draft)
Changelog: 0.2 new name; online transcripts replace on-device speech; watching status; storage cleanup; emulator testing · 0.1 first version

## 1. Problem
You find reels and videos when you cannot watch them. Saving them scatters them across apps, and getting the file, sound or words means finding another tool. (Source: project brief.)

## 2. Goals and non-goals
| ID | Goal | Target | Measured by |
|---|---|---|---|
| G-1 | Saving is instant | Share tap → "Saved" in ≤ 1 s, offline too | TC-PERF-1 |
| G-2 | Downloads work | ≥ 9 of 10 public test links succeed for each platform | TC-LIVE-1, run before each release |
| G-3 | Every clip with speech gets words | Captions, or the free service | TC-LIVE-2 |
| G-5 | It costs nothing to run | Free services and tools only | Review at release |
| G-4 | Nothing leaves the phone unasked | No requests except to the video sites, GitHub (engine) and, after you agree, Groq (transcripts) | TC-SEC-5 |

Non-goals: beating YTDLnis on formats; accounts, sync, analytics or ads; publishing on Google Play.

## 3. Users
One role: the phone's owner. There are no accounts, admins or server.

## 4. Jobs
- **J-1** When I see a clip at the wrong moment, I want to put it aside in one tap, so I can watch it later.
- **J-2** When I have time, I want to see what I saved and watch it in its own app or offline.
- **J-3** When a clip is useful, I want its video, sound or words, so I can keep or reuse them.
- **J-4** When a clip suits someone, I want to send it to WhatsApp, Facebook or elsewhere.
- **J-5** When I remember something that was said, I want to find the clip by those words.

## 5. Functional requirements

### Must (v1.0)
| ID | Requirement | Job | Acceptance criteria |
|---|---|---|---|
| FR-01 | Save from the Android share menu | J-1 | Given a YouTube or Facebook link shared from any app, when I pick ClipTiffin, then the link is saved as Not watched and a small sheet confirms it. Nothing is downloaded. The sheet closes by itself after 4 s. Works offline. |
| FR-02 | Add by pasting a link | J-1 | Given a link typed or pasted in Add, when I confirm, then it behaves as FR-01. The clipboard is read only when I tap Paste. |
| FR-03 | No duplicates | J-1 | Given a clip already saved, when I share it again in any link form, then no second copy is made, it moves to the top, and the sheet says "Already saved". |
| FR-04 | Resolve Facebook share links | J-1 | Given `facebook.com/share/…` or `fb.watch/…`, when online, then the real video link is found. If it cannot be, the clip stays and still opens in Facebook. |
| FR-05 | Fill in details | J-2 | Given a saved clip, when online, then a clean title, author, length and thumbnail appear without my doing anything. If that fails, the clip stays usable. |
| FR-06 | Library | J-2 | I can switch between Not watched, Watching, Watched and All, and filter by platform and by what is stored. |
| FR-07 | Watch in the original app | J-2 | When I tap Open in YouTube/Facebook, that app opens at the clip, or the browser does if the app is missing. |
| FR-08 | Download video | J-3 | For YouTube I can choose Best (1080p), 720p, 480p or Data saver; for Facebook, Better or Smaller. The result plays in the phone's gallery. If my choice does not exist, the next lower one is used and shown. |
| FR-09 | Download audio | J-3 | The result is an `.m4a` file named after the clip. |
| FR-10 | Reliable queue | J-3 | I see progress, can cancel and retry, and a dropped connection or closed app resumes instead of starting over. One notification covers the queue. |
| FR-11 | Transcript from captions | J-3 | Given a clip with captions, then the transcript uses them, preferring human-made over automatic. No repeated lines. |
| FR-12 | Transcript from a free online service | J-3 | Given a clip of up to 20 minutes without captions, when I have added my free key and agreed once, then the sound is sent and the text comes back. Temporary sound files are removed. Without a key, everything else still works. |
| FR-13 | Read a transcript | J-3 | I can read with or without times, search within it, copy all or a selection, and tap a line to play from there if the clip is downloaded. |
| FR-14 | Export a transcript | J-3 | I can save or share `.txt` and `.srt`. |
| FR-15 | Play offline | J-2 | Downloaded video and audio play in the app in flight mode and resume where I stopped. |
| FR-16 | Share out | J-4 | I can share the link **or the downloaded file**, and the audio or transcript. WhatsApp and Facebook show first when installed; "More" opens the system menu. |
| FR-17 | Search | J-5 | A word from a title, author or transcript finds the clip, in Latin and non-Latin scripts. |
| FR-18 | Delete | J-2 | Deleting a clip offers Undo. I can remove a stored file and keep the clip. Before deleting files, the app says how much space is freed. |
| FR-19 | Update the engine | J-3 | The app updates its download engine by itself, at most once a day, and once more when a site breaks. I can also do it in Settings. |
| FR-20 | Settings | – | Video quality, Wi-Fi only, show in gallery, theme, transcript language, transcript key, engine version. |
| FR-21 | First run | J-1 | One screen shows how to share to ClipTiffin and carries the personal-use notice. No permission is asked for here. |
| FR-22 | Paste or import a transcript | J-3 | Given text copied from any website, or a `.txt`, `.srt` or `.vtt` file, when I add it to a clip, then it becomes that clip's transcript, with times when the file has them. |
| FR-23 | Clean up storage | J-2 | I see what downloads take, largest first, and can remove files one by one or all from watched clips. I can turn on "remove files 7 days after watching". Links and transcripts are never removed, and files marked Keep are skipped. |
| FR-24 | Watching status | J-2 | Each clip is Not watched, Watching or Watched. Opening it moves it to Watching. Finishing it in the app, or saying so on return from YouTube or Facebook, moves it to Watched. I can set any status by hand, with Undo. |

### Should (v1.1)
| ID | Requirement |
|---|---|
| FR-30 | Collections |
| FR-31 | Reminders ("tonight", "this weekend", custom) |
| FR-32 | Notes on a clip |
| FR-33 | Backup and restore the library as a file (without media) |
| FR-34 | Select several clips at once |
| FR-36 | Supadata as a second transcript service |
| FR-35 | Keep audio playing with the screen off |

### Could (v1.2+)
| ID | Requirement |
|---|---|
| FR-40 | Instagram and TikTok |
| FR-41 | Playlists |
| FR-42 | AI summary using your own API key |
| FR-43 | Private posts by signing in |
| FR-44 | Home-screen widget, picture-in-picture |
| FR-45 | Translate a transcript |

## 6. Non-functional requirements
| ID | Category | Requirement | Verified by |
|---|---|---|---|
| NFR-SEC-1 | Security | Only allow-listed hosts reach the engine; shared text can never add engine options | TC-SEC-1…3 |
| NFR-SEC-2 | Security | HTTPS only; no secrets in the app | TC-SEC-4, vibe check #4 and #10 |
| NFR-PRIV-1 | Privacy | No analytics or accounts; sound is sent to a service only after consent; the app deletes everything it stored on request | TC-SEC-5, TC-SET-4 |
| NFR-UX-1 | UX | Each screen handles its applicable states from the ten in the design brief | Screenshot tests, ui-states-audit |
| NFR-A11Y-1 | Accessibility | Contrast 4.5:1 for text, targets ≥ 48 dp, usable at 200 % text size and with TalkBack | TC-A11Y-1…4 |
| NFR-L10N-1 | Language | All text in string resources; right-to-left layout works | TC-A11Y-5 |
| NFR-PERF-1 | Performance | Cold start ≤ 1.5 s on a mid-range phone; 1,000-clip library scrolls smoothly | TC-PERF-2, 3 |
| NFR-REL-1 | Reliability | No lost clips or stuck downloads after the system kills the app | TC-JOB-8, 9 |
| NFR-SIZE-1 | Size | arm64 APK ≤ 35 MB (the engine alone is about 15 MB) | CI size check |
| NFR-COMP-1 | Compatibility | Android 10+ (API 29), 64-bit; behaviour on 16 KB-page phones known | SP-1 |
| NFR-LIC-1 | Licence | GPL-3.0 with third-party notices (`docs/legal/licences.md`) | Release checklist |

## 7. Assumptions
- **ASSUMPTION** Phone only; tablets work but are not specially designed.
- **ASSUMPTION** English interface at first.
- Personal use, free tools and services only, no Google Play for now. (Your decisions, 2026-12-28)

## 8. Risks
| ID | Risk | Likelihood | Response |
|---|---|---|---|
| R-1 | YouTube or Facebook change something and downloads break | Certain, repeatedly | FR-19; saving, library and opening the original keep working without the engine |
| R-2 | Facebook refuses links without sign-in | Likely for some posts | Honest message; "Open in Facebook" remains |
| R-3 | Joining video and sound without ffmpeg fails on some phones | Low | SP-1 early; add ffmpeg if needed (TRD §8.4) |
| R-4 | The free transcript service cuts its limits or closes | Likely in time | Behind one interface; captions and paste or import don't depend on it |
| R-5 | The wrapper library goes quiet (last release Nov 2025) | Possible | Kept behind one interface so it can be replaced |
| R-6 | Platform terms or copyright complaint | Low for personal use | Not on Play; personal-use notice; no ad-blocking or DRM features |

## 9. Decisions needed from you
See `docs/lifecycle/status.md`.
