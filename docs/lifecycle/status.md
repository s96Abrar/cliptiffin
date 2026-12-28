# Lifecycle status: ClipTiffin 1.0 (native Android, no backend)

Updated: 2026-12-28   Phase: 2 finished, version 0.2 waiting for approval   Next step: IP-01

| Area | State | File |
|---|---|---|
| Market scan | 0.2; store listings read through search summaries only | `docs/product/market-analysis.md` |
| Customer research | **Skipped**: personal project. Positioning is a marked draft | `docs/product/positioning.md` |
| PRD, TRD, App flow, Design brief, Plan | 0.2, in review | `docs/sdlc/` |
| Licences | 0.2 | `docs/legal/licences.md` |
| Test plan and fixtures | 0.2, in review; fixtures checked | `docs/testing/` |
| Code | Not started | – |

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

## Still open
| # | Question | Recommended |
|---|---|---|
| D-1 | New name | ClipTiffin, `app.cliptiffin` |
| D-9 | Public or private repository | Public: free emulator runs |
| D-10 | Which phone will you use it on? | 64-bit with Android 10 or later is required |

## Skill phases that don't apply
| Phase | Why |
|---|---|
| Row-level security, authorization harness, server rate limits | No server or accounts |
| WAF, origin lockdown, DDoS plan | Nothing hosted |
| Certificate pinning | No first-party host |
| Optimistic restore | No sign-in. Cold start is still measured (TC-PERF-2) |
| Data protection | Applies in part: inventory, deletion, and Groq as a vendor |

## Open risks
R-1 to R-6 in the PRD. Settle first: spikes SP-1, SP-2 and SP-3 in step IP-03.

## When to recheck
| Event | Do |
|---|---|
| A site stops working | Settings → Download engine → Check now; then the live checks |
| Groq changes its free allowance | ADR-9; FR-36 |
| New dependency or host | TRD §2.1 and §4, `licences.md`, TC-SEC-5 |
| New screen | App flow, Design brief, `ui-states-audit` |
| Database change | Migration and TC-MIG-1 |
| Google announces sideloading rules for your country | Market analysis §5 |
