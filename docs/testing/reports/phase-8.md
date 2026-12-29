# Phase 8 test report: Transcripts and search

Date: 2026-12-29. Branch `phase-8-transcripts`, on the final phase 7.

## What ran
| Run | Result |
|---|---|
| `check assembleRelease assembleDebugAndroidTest` at the end | Passed. 794 JVM tests, 0 failed. Device tests compiled, not run here. Release APK (unsigned) 24.2 MB |
| Pictures recorded again and looked at | Text help, Add text, reader, search, text lines, the clip page with the finished card (both phases 7 and 8 changed it). New: the reader of a Facebook clip. The reader now shows YouTube clips with time pills, as the app does; the words line up with and without pills |
| The box with Video, Audio and Text at widths of 380, 328 and 288 dp, normal and 130 % text (a throwaway picture) | "Finish setup" and "Check Groq code" wrap and are whole |
| `GroqTranscriptServiceTest` in a loop beside 8 busy processes | Before the fix 3 of 40 runs failed, after it 0 of 100 |
| Code broken on purpose | See below |

`config/min-device-tests.txt` stays 35: there are 36 device tests, and the live one skips itself.

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | High | The sound was sent to Groq a second time, without a word, after the app was killed, Android stopped the work, or Wi-Fi was lost while the answer was waited for | Fixed: a note beside the sound once it has gone out; the job then ends with "Couldn't write this one down" (TRD §9.1) |
| 2 | Medium | A tap on a recent search showed the results but left the field empty, without the clear button | Fixed |
| 3 | Medium | Search and find fields with words in them had the cursor before the words, also after turning the phone | Fixed |
| 4 | Medium | TalkBack had no words for the picture of the reader | Fixed: "Play" or "Watch in …" |
| 5 | Low | Search and find fields were only as tall as their text (under 48 dp), and the search field had no name once typed in | Fixed |
| 6 | Low | "Paste the text myself" and "Pick a file" were narrower than the main button | Fixed |
| 7 | Low | "Groq's data terms", "Recent searches" and "Nothing for …" stood beside the edge of the text around them | Fixed |
| 8 | Low | A time of an hour or more (or large text) pushed that line's words to the right of the others | Fixed: one width for all times |
| 9 | Low | A text removed while finding in it: the first Back did nothing | Fixed |
| 10 | Low | After Android closed the app, the find field kept its word but nothing was marked | Fixed |
| 11 | Low | "Save as" after Android had closed the app behind the file picker left an empty file, without a message | Fixed |
| 12 | Low | A full phone could crash the app on "Agree" | Fixed: says it went wrong, stores nothing |
| 13 | Low | Search results and messages could lie behind the keyboard | Fixed (`imePadding`); no test, a computer has no keyboard |
| 14 | Test | `TC-TRN-3`, "a cut upload", failed now and then | Fixed, see below |
| 15 | Test | Nothing noticed when quotes and stars were left in a search | Test added |
| 16 | Test | The walk waited for "Add text", which is also the menu entry's text | It waits for the sheet's sentence |

## TC-TRN-3
Two races in the test, none in the app. The server counts a request only after it has cut the line (fixed while building). And 8 MB fit into the buffers of the two ends: on a busy computer all of it was "sent" before the server cut, and then "Couldn't write this one down" is the right answer. The test now sends 23 MB.

## Broken on purpose
Seen red: a job overwrites the owner's text; the sound stays after a job; a sent sound sent again; redirects followed; a very long text copied; the import limit gone; the code stored before "Agree"; cursor at the start. One stayed green (quotes and stars kept in a search) and has a test now.

## Checked, nothing found
By reading, with the tests that exist: no log calls at all; the code is in its own file, sealed, and only its last 4 characters reach a screen; "Copy details" gets the host and the HTTP number only; exports and backups don't hold it; the paste field keeps nothing in the saved state; an empty, binary or unreadable file and a picker without a file change nothing; a cancelled "Save as" does nothing.

## Open
- "Save as" on a full phone says it failed but may leave half a file.
- `SearchViewModelTest` `TC-SRCH-3` failed once during building with an exception left over from an earlier test. Not seen in any run since; the cause was not found.

## Emulators, first run (`4db8868`)
34 of 35 passed on API 36, API 29 and 16 KB pages, among them the key store, sound out of a stored file, search to the line and the text help. The walk stopped on all three: the new search field moved the list down, and the clip it pressed stood behind the bar at the bottom. It now takes the first clip.

## Fixed after the test
- Medium: a full phone while the app stores something in the background (such as "Add text") ended the app. It now says "That couldn’t be saved. Your phone may be full." and goes on; other mistakes still end it. Test: `PhoneFullTest`.
- Medium: on a phone, the top of the search page and of the reader stood under the clock. Seen on the real screens; the computer's pictures have no status bar. Both now leave room, and the emulator tests check it (`assertBelowClock`).

## Not tested
- All device tests, among them `KeystoreCipherTest`, `TextFlowTest` and the walk: no emulator here. The two text flows and the walk were read through only.
- TalkBack itself, also the order in which it reads the reader's bar and lines.
- A real keyboard: that results stay above it, and that typing Bangla in the two changed fields behaves as before.
- Groq, YouTube and Facebook: not contacted on purpose.

## Owner checks
Those of `docs/phases/phase-8.md`, none ticked.
