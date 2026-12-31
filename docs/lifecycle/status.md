# Lifecycle status: ClipTiffin 1.0 (native Android, no backend)

Updated: 2026-12-31   Phase: 11 finished   Next step: the owner approves 1.0.0 (`docs/release/release-plan.md` §9)

**1.0.0-rc.1 is out as a pre-release since 2026-12-31, and 1.0.0 waits for the owner's approval.** What is out stands on the [Releases page](https://github.com/s96Abrar/cliptiffin/releases). A test app comes from the "Preview APK" workflow.

| Area | State | File |
|---|---|---|
| Market scan | 0.2; store listings read through search summaries only | `docs/product/market-analysis.md` |
| Customer research | **Skipped**: personal project. Positioning is a marked draft | `docs/product/positioning.md` |
| Critique of plan 0.2 | Done: 66 findings, all ruled on | `docs/lifecycle/critique-review.md` |
| PRD, TRD, App flow, Design brief, Plan | 0.3 | `docs/sdlc/` |
| Licences | 0.4; made by a script from what is shipped. Some sources couldn't be reached and are listed there | `docs/legal/licences.md` |
| Test plan and fixtures | 0.3; fixtures checked by script | `docs/testing/` |
| Release plan | 0.5 | `docs/release/release-plan.md` |
| Code | All eleven phases built; preview app only | `app/` |

## Phases
| Phase | Prepared | Built | Tested | Merged |
|---|---|---|---|---|
| 1 Foundation | done | done | [report](../testing/reports/phase-1.md) | with its pull request |
| 2 Design system | done | done | [report](../testing/reports/phase-2.md) | with its pull request |
| 3 Data core | done | done | [report](../testing/reports/phase-3.md) | with its pull request |
| 4 Save and library | done | done | [report](../testing/reports/phase-4.md) | with its pull request |
| 5 Engine | done | done | [report](../testing/reports/phase-5.md) | with its pull request |
| 6 Downloads | done | done | [report](../testing/reports/phase-6.md) | with its pull request |
| 7 Watch and share | done | done | [report](../testing/reports/phase-7.md) | with its pull request |
| 8 Transcripts | done | done | [report](../testing/reports/phase-8.md) | with its pull request |
| 9 Storage and settings | done | done | [report](../testing/reports/phase-9.md) | with its pull request |
| 10 Hardening | done; security review done | done | [report](../testing/reports/phase-10.md) | with its pull request |
| 11 Cards, floating bar, 1.0.0-rc.1 prepared | done | done | [report](../testing/reports/phase-11.md) | with its pull request |

## Decided on 2026-12-28
| # | Decision |
|---|---|
| D-2 | No Google Play for now. Personal use, free tools and services only |
| D-3 | Kotlin |
| D-4 | Online transcripts instead of a model on the phone |
| D-5 | Emulator, online where possible |
| D-6 | Sharing in only saves the link; downloading happens later from the clip |
| D-7 | Status: Not watched, Watching, Watched |
| D-8 | Storage cleanup is in v1 |

The rulings on the critique, and their reasons, are in `critique-review.md`. Technical decisions are in TRD §14.

## Decided on 2026-12-29
| # | Decision |
|---|---|
| D-12 | No player and no play controls in the app. Stored files open in the phone's player (VLC or the system's). The player built in phase 7 was removed |

## Decided on 2026-12-30
| # | Decision |
|---|---|
| D-13 | The library shows cards of one size, and the bar at the bottom floats and shows the page blurred |
| D-14 | The owner makes the key and approves every release. The workflow makes the tag (2026-12-31, at the owner's wish; before that the owner made it) |

## Decided when the owner created the repository
| # | Decision |
|---|---|
| D-1 | Name ClipTiffin, app id `app.cliptiffin` |
| D-9 | Public repository |

## Still open
| # | Question | Recommended | Needed before |
|---|---|---|---|
| D-10 | Which phone will you use it on? | 64-bit with Android 10 or later is required | Phase 1 owner check |
| D-11 | Which languages do your clips have? | – | SP-3 in phase 8 |

## Owner checks
Only the owner ticks these. All of them in plain words on one page: `docs/testing/owner-checks.md`.
On 2026-12-31 the owner said that all of them are done. The boxes stay for the owner to tick.
- [ ] Phase 1: branch protection, Dependabot and secret scanning switched on; first preview app installed
- [ ] Phase 2: screenshots looked at
- [ ] Phase 4: used with real links; TC-LIVE-4 and SP-2 (Facebook share links)
- [ ] Phase 5: titles, pictures and lengths appear from home
- [ ] Phase 6: real downloads, screen off, Wi-Fi lost
- [ ] Phase 7: TC-LIVE-3, which also settles the WhatsApp size limit (100 MB is a placeholder)
- [ ] Phase 8: SP-3 and TC-LIVE-2
- [ ] Phase 9: protect one clip, clean-up after 7 days
- [ ] Phase 10: TC-A11Y-4, TC-PERF-1, TC-PERF-2, TC-PERF-3, TC-LIVE-1; decide on a release, then TC-REL-4

## Skill phases that don't apply
| Phase | Why |
|---|---|
| Row-level security, authorization harness, server rate limits | No server or accounts |
| WAF, origin lockdown, DDoS plan | Nothing hosted |
| Certificate pinning | No first-party host |
| Optimistic restore | No sign-in. Cold start is still measured (TC-PERF-2) |
| Data protection | Applies in part: inventory, deletion, and Groq as a vendor |

## Open risks
R-1 to R-8 in the PRD. Settled by spikes: SP-1 in P5.8 and P6.1, SP-2 in phase 4, SP-3 in phase 8. Facebook may refuse GitHub's addresses, so its live checks may only work from home.

## When to recheck
| Event | Do |
|---|---|
| A site stops working | Settings → Download engine → Check now; then the live checks |
| Groq changes its free allowance | ADR-9; FR-36 |
| New dependency or host | TRD §2.1 and §4, `config/allowed-hosts.txt`, `licences.md`, TC-SEC-5 |
| New screen | App flow, Design brief, screenshots, `ui-states-audit` |
| Database change | Owner's agreement, migration and TC-MIG-1 |
| Certificate list over 90 days old at a release | New `cacert.pem`, `scripts/check_cacert.py` |
| Google announces sideloading rules for your country | Market analysis §5 |
