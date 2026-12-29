# Phase 1 test report: Foundation

Tested commit: `6b1c70d`, plus the workflow-check fix committed with this report. Date: 2026-12-29 (UTC). No emulator on the test machine.

## Results
| What | How | Result |
|---|---|---|
| Clean build: `check`, `assembleRelease`, `assemblePreview`, `assembleDebug`, `assembleDebugAndroidTest` | Build folders removed, build cache off, `--rerun-tasks`; the downloaded dependencies were kept | Passed. 12 JVM tests, 0 skipped |
| TC-CON-1 contracts | Phase 1 part of TRD §5 compared by eye | Identical |
| Changed screenshot fails `check` | Light picture replaced by the dark one | Failed as it should, then restored |
| Forbidden pattern fails `check` | Added a `println` | Failed as it should, then removed |
| TC-CI-2 wrong dependency hash | One SHA-256 set to zeros | Build stopped at verification, then restored |
| TC-CI-3 workflow check | Self-test and real files | Passed after the fix of defect 1 |
| Shallow clone | `--depth 1` clone | Build stops with the version code message |
| Empty device test results | `run_device_tests.sh --count` on an empty folder | Fails as it should |
| TC-REL-3 release APK | `check_release_apk.sh` | 20,571,629 bytes, arm64 only, unsigned. The same script rejects the preview APK |
| Preview APK | `aapt2`, `apksigner`, `pack_preview.sh` | `app.cliptiffin.preview`, label "ClipTiffin Preview", version 0.1.0 (10), arm64 only, v2 signature with the certificate of `config/preview.p12`, not debuggable |
| Preview APK permissions and components | Compiled manifest by eye | Only the allow-listed permissions; exported: `MainActivity` and three library components guarded by system permissions |
| TC-SEC-4, TC-BAK-1 | `check_manifest.py` in `check`; preview APK by eye | `allowBackup` false, both backup rule files present, cleartext off |
| Network security config | Compiled preview APK | System certificates only, no cleartext. User certificates only in the debug source set |
| Run note and branch name in the summary | Backticks, `$( )`, HTML, a long Bangla note | Stays inside the code block, nothing runs, long note cut cleanly |
| Screenshots | `placeholder-light.png`, `placeholder-dark.png` | Readable, name and version centred. The mockups have no placeholder screen |
| GitHub jobs | `check`, `release-build`, `device` on `6b1c70d` (reported by the orchestrator) | All three succeeded. Not run on the commit of this report |

## Security review of the workflows
- Every action is pinned to a commit; all three workflows are read-only and use no secrets; no `pull_request_target`; checkout keeps no credentials.
- The run note and branch name reach scripts only through `env`.
- The Gradle cache is written only on `main`, and the preview build uses none. The emulator snapshot cache is scoped by GitHub to its branch.
- Failure reports and device reports are public artifacts. Today they can hold only invented data. Later phases must keep it so (SEC-5).
- The release build type has no signing config, so the public preview key can't sign it.

## Defects
| # | Severity | Defect | State |
|---|---|---|---|
| 1 | Medium | `check_workflows.py` accepted extra top-level permissions after a blank or comment line under `contents: read` | Fixed, with two bad examples in `scripts/tests/workflows.json` |
| 2 | Low | The same script looks for untrusted values only in `run:` blocks, not in `script:` inputs of actions, and not for `toJSON(github)`. No current workflow does either | Open |
| 3 | Low | `check_manifest.py` doesn't compare intent filters, so a new filter on an exported activity would pass. TRD §11.1 asks for components only | Open, for P4.1 |

## Not tested
- Anything on an emulator or phone by the tester: no emulator here.
- `device` failing with a minimum of 99 (done-when of P1.6): not seen.
- The preview workflow itself: not run.
- A dependency download from an empty Gradle cache.

## Owner checks (open)
- [ ] Branch protection for `main`
- [ ] Preview workflow run, app installed on the phone, name and version shown
- [ ] Dependabot security updates and secret scanning switched on
