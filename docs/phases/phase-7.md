# Phase 7 build sheet: Watch and share

Branch `phase-7-watch-share`. Needs phases 1 to 6. Rules are in TRD §9A and §10, looks in the brief (S-01, S-03, S-11).

The phase is built. Its first build had a player of its own (S-07); on 2026-12-29 the owner decided against any player or play control in the app, and it was removed (`CLAUDE.md` rule 18).

`M` = `app/src/main/java/app/cliptiffin`, `T` = `app/src/test/java/app/cliptiffin`, `A` = `app/src/androidTest/java/app/cliptiffin`.

## What is where
| Part | Files |
|---|---|
| Open in the phone's player (P7.1) | `M/share/OpenFile.kt`, `M/watch/PlayFile.kt`, `FinishedPrompt.opening` |
| Play from library, clip and notification (P7.2) | `ClipScreen`, `LibraryScreen`, `ContinueCard`, `ClipTiffinRoot` (`Outside.play`), `MainActivity` (`Opening.Play`) |
| Share out (P7.3) | `M/share/ShareOut.kt`, `M/ui/shareout/`, `res/xml/file_paths.xml`, FileProvider in the manifest |
| Get it, then share (P7.4) | `JobRepository`, `JobRunner`, `DownloadNews`, `AndroidQueueNotifier` |

## Traps
- Playing and sharing never start from `MainActivity` itself, only through `MainActivity.playing` and `MainActivity.sharing`. Don't give `MainActivity` new extras.
- "Play" in a notification opens the clip's page first and then the phone's player, so the way back leads to the clip.
- On the clip page take the clip's id from `container.movedClips.current(id)`.
- `FileProvider` remembers the folders of the first test that asked: JVM tests call `forgetProviderFolders()`.
- No app is named and there is no chooser for "Play": Android's own question has "Always".

## Decisions
1. **No player and no play controls in the app.** Stored files open in the phone's player.
2. **No resume.** The app can't know where another app stopped. `clip.position_ms` stays in the database, the export and merging; nothing writes it.
3. **Watching** as for YouTube and Facebook: the clip becomes Watching, and on return the Finished card asks.
4. **An app that doesn't start:** status, `last_opened_at` and an older question are as before.
5. **Copy on S-11** only for the link.
6. **The size hint** names no size and no limit. `LARGE_VIDEO_BYTES` stays an unmeasured placeholder until TC-LIVE-3.
7. **A clip asked for twice:** "Get video, then share" on a running download adds the Share offer to it.

## Security, privacy, performance
| Point | Shown by |
|---|---|
| FileProvider: two folders, not exported | `ShareOutTest`, `checkManifest` |
| Read permission for one file; no writing; no title or link with a file that is opened | `OpenFileTest`, `ShareOutTest`, `OpenFileDeviceTest`, `ShareOutDeviceTest` |
| Another app can't start playing or sharing | `MainActivityTest`, `TC-SEC-4` |
| Immutable `PendingIntent`s with a number only; no title or buttons on a locked screen | `AndroidQueueNotifierTest` |
| The link has no marks of who shared it; Link comes first | `ShareOutTest`, `ShareViewModelTest` |
| Files are looked at off the main thread | `ShareOut.addressToRead` |

## Device tests
API 29 and 36. `A/share/OpenFileDeviceTest` (TC-PLY-1, 3, 4) and `ShareOutDeviceTest` use `OtherAppActivity`, which is in the test's APK and in Java. `config/min-device-tests.txt` is 29. TC-PLY-2 is a JVM test: an emulator may well have a player.

## For later phases
- **Phase 8:** `ShareKind.TEXT` in `ShareOut.intent` and `transcripts` in its constructor; Read and Share in the notification of a transcript.
- **Phase 9:** the clean-up may rely on `last_used_at`: playing and sharing set it.

**Owner checks, phase 7** (never ticked by an agent)
- [ ] TC-LIVE-3: send a link and a video to WhatsApp and Facebook. Find the size at which WhatsApp refuses a video, and note it.
- [ ] Play a video and an audio file: Android asks which app; choose VLC and "Always". Come back: the app asks "Finished watching?".
