# Phase 3 test report: Data core

Date: 2026-12-29. Branch `phase-3-data-core`: the Phase 3 commit plus the fixes below. Testing was cut short to save usage; see "Not tested".

## What ran
| Run | Result |
|---|---|
| `check` on the Phase 3 commit, before any change (run by the orchestrator) | Passed |
| `check assembleDebugAndroidTest`, after the fixes | Passed. 198 JVM tests, 0 failed. Device tests compiled, not run |
| Code broken on purpose, 27 ways, one at a time | 17 turned a test red at once. 10 did not; tests were added and 9 of those then turned red. The tenth is redundant code (below) |
| Hostile link and search inputs, private file names with `%`, `#`, `?` | One crash and the defects below; file names round-trip |
| Search of main code for logging calls | None |
| GitHub jobs | First run (`789ce4a`): `check` and `release-build` succeeded; `device` failed on `TC_DEL_4`, because the test finished a gallery item without writing to it. Test corrected, `TC_FILE_2_nothing_written` added. The corrected test then found a real fault: Android answers the deletion of an item that is gone already with SecurityException, and the app took that for "can't delete". Fixed in `GalleryTarget.delete`. The merge needs all three green on the last commit |

The survivors were: `contains` for the Facebook hosts, no trash entry for a removed file, search text left after a transcript was removed, retry of a running job, mobile data on an ended job, jobs not cancelled on delete, the limit of five recent searches (reading, writing) and the 999-value limit (the test database accepts far more, so the new test counts the values). All now have tests.

Still survives: removing `deleted_at IS NULL` from `SearchDao.matches`. `itemsById` filters deleted clips again, so nothing wrong is shown; only the 100-hit limit would count them.

The orchestrator also fixed the device test `TC_DEL_4` (it finished an item without writing to it; the app code was right), added `TC_FILE_2_nothing_written` and raised `config/min-device-tests.txt` to 5. Both compile here; not run here.

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | High | A NUL character in the search text crashed the search (`malformed MATCH expression`). In a transcript it would also give a wrong matching line | Fixed. `DataEdgeTest` |
| 2 | Medium | A non-breaking or other Unicode space after a link made it "unsupported site" | Fixed. `LinkParserTest` |
| 3 | Medium | Asking for a failed or cancelled job again dropped its unfinished output without putting it in `file_trash` | Fixed. `DataEdgeTest` |
| 4 | Low | Retry and "queue outdated jobs again" could queue a job of a deleted clip during the Undo time | Fixed. `DataEdgeTest` |
| 5 | Low | A long title cut to 160 bytes could skip a letter and keep later ones | Fixed. `FileNamesTest` |
| 6 | Low | `^` in search text meant "first word" to the search table | Fixed. `DataEdgeTest` |
| 7 | Medium | Arabic with vowel marks is cut at every mark: `محمد` does not find `مُحَمَّد`. `FTS_TOKENCHARS` has Indian scripts only, and the table's marks are part of the frozen schema | Fixed on the owner's request: `searchable` strips the marks from the index and the typed words. No schema change |
| 8 | Low | A Bangla full stop `।`, an Arabic `،` or `۔`, or a zero-width space directly after a link gives "not a video". TRD §6.1 lists the characters to drop | Open. Needs a TRD change |
| 9 | Low | A link with a user name or port on a supported host is accepted; `originalUrl` keeps them and is what opens outside. The canonical address is clean | Open. Decide before "Open in Facebook" |
| 10 | Low | Undo of a status change sets `watched_at` to now, so clean-up's "only from now on" no longer protects that file. `restoreWatch` in TRD §5 carries only the state | Open |
| 11 | Low | After the clock was set ahead and back, failed details are not retried by themselves until that time comes. Pull to refresh still works | Open |

## Notes for later phases
- `ClipRepository.delete` cancels jobs only in the database. Phase 6 must also stop the running one.
- `emptyTrash` deletes whatever address the trash holds. A private file name can be used again, so if the process dies between a delete and the removal of its trash row, `StartupRecovery` must empty the trash before any download makes a file.
- One delete that throws (not just returns false) would stop `emptyTrash` for the other files.

## Not tested
- Anything on a device: `GalleryTarget`, the older SQLite of Android 10, process death.
- Screenshots were only compared by `check`; this phase shows nothing new.
- No new attack on the resolver, two saves at once or save against purge beyond the existing tests; no line by line comparison of every signature with TRD §5 and the plan (the main classes were read, `VideoEngine` and the core types were not); `WorkDirs` and `WatchRules` were not broken on purpose.

## Owner checks (not ticked)
None in this phase.
