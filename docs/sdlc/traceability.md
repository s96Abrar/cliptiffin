# Traceability: ClipTiffin v1

Plan 0.3, updated 2026-12-30. Change **Status** to Done only with a link to the passing test or report.

## Must requirements
| ID | Requirement | Screens | Steps | Tests | Status |
|---|---|---|---|---|---|
| FR-01 | Save from the Android share menu | S-02 | P3.1, P3.6, P4.1 | TC-LNK-1, TC-LNK-2, TC-LNK-3, TC-SAVE-1, TC-SAVE-4, TC-SAVE-5, TC-SAVE-8 | Planned |
| FR-02 | Add by pasting a link | S-13 | P4.1, P4.2 | TC-SAVE-6, TC-SAVE-7, TC-SAVE-11 | Planned |
| FR-03 | No duplicates | S-02 | P3.1, P3.6, P4.1 | TC-SAVE-2, TC-SAVE-3, TC-SAVE-9, TC-SAVE-10 | Planned |
| FR-04 | Resolve Facebook share links | S-02 | P3.3, P3.6, P4.3, P5.6, P5.7 | TC-RES-1, TC-RES-2, TC-RES-3, TC-RES-4, TC-RES-5, TC-RES-6 | Planned |
| FR-05 | Fill in details | S-01, S-03 | P3.2, P4.3, P4.6, P5.4, P5.6 | TC-META-1, TC-META-2, TC-META-3, TC-META-4, TC-META-5, TC-META-6, TC-META-7 | Planned |
| FR-06 | Library | S-01 | P2.4, P3.9, P4.4 | TC-LIB-1, TC-LIB-2, TC-LIB-3, TC-LIB-4, TC-LIB-5 | Planned |
| FR-07 | Watch in the original app | S-01, S-03 | P4.6, P4.7 | TC-OPEN-1, TC-OPEN-2 | Planned |
| FR-08 | Download video | S-03, S-05 | P3.5, P5.1, P5.8, P6.1, P6.2, P6.6 | TC-CMD-1, TC-CMD-2, TC-CMD-3, TC-CMD-4, TC-FILE-1, TC-FILE-2, TC-FILE-3, TC-FILE-4, TC-ENG-5 | In test: [report](../testing/reports/phase-6.md) |
| FR-09 | Download audio | S-03 | P5.1, P6.1, P6.2, P6.6 | TC-CMD-1, TC-ENG-5 | In test: [report](../testing/reports/phase-6.md) |
| FR-10 | Reliable queue | S-03, S-06 | P2.2, P2.3, P3.8, P5.1, P6.3, P6.4, P6.5, P6.6, P6.7, P7.4, P8.3 | TC-ERR-1, TC-ERR-2, TC-JOB-1, TC-JOB-2, TC-JOB-3, TC-JOB-4, TC-JOB-5, TC-JOB-6, TC-JOB-7, TC-JOB-8, TC-JOB-9, TC-JOB-10, TC-JOB-11, TC-JOB-12, TC-JOB-13, TC-JOB-14, TC-JOB-15, TC-JOB-16, TC-JOB-17, TC-JOB-18, TC-JOB-19, TC-JOB-20 | In test: [report](../testing/reports/phase-6.md) |
| FR-11 | Transcript from captions | S-03 | P8.1, P8.3 | TC-CAP-1, TC-CAP-2, TC-CAP-3 | Built; [JVM passed](../testing/reports/phase-8.md), device jobs not run yet |
| FR-12 | Transcript from a free online service | S-03, S-12 | P8.4, P8.5, P8.6 | TC-TRN-1, TC-TRN-2, TC-TRN-3, TC-TRN-4, TC-TRN-5, TC-TRN-6, TC-TRN-7, TC-TRN-8 | Built; [JVM passed](../testing/reports/phase-8.md); Keystore test (TC-TRN-7) and device jobs not run, real Groq not asked (SP-3) |
| FR-13 | Read a transcript | S-04 | P3.8, P8.7 | TC-RDR-1, TC-RDR-2 | Built; [JVM passed](../testing/reports/phase-8.md), device jobs not run yet |
| FR-14 | Export a transcript | S-04 | P8.2, P8.7 | TC-EXP-1 | Built; [JVM passed](../testing/reports/phase-9.md), device jobs not run yet |
| FR-15 | Play offline | – (the phone's player) | P7.1, P7.2 | TC-PLY-1, TC-PLY-2, TC-PLY-3, TC-PLY-4 | Built; [JVM passed](../testing/reports/phase-7.md), device jobs not run since the player was removed |
| FR-16 | Share out | S-11 | P7.3, P7.4 | TC-SHR-1, TC-SHR-2, TC-SHR-3, TC-SHR-4, TC-SHR-5, TC-LIVE-3 | Built; [JVM passed](../testing/reports/phase-8.md), device jobs not run yet |
| FR-17 | Search | S-08 | P3.9, P8.8 | TC-SRCH-1, TC-SRCH-2, TC-SRCH-3, TC-SRCH-4 | Built; [JVM passed](../testing/reports/phase-8.md), device jobs not run yet |
| FR-18 | Delete | S-01, S-03 | P3.5, P3.6, P4.8, P6.4 | TC-DEL-1, TC-DEL-2, TC-DEL-3, TC-DEL-4, TC-DEL-5 | Built; [JVM passed](../testing/reports/phase-9.md), device jobs not run yet |
| FR-19 | Update the engine | S-06, S-09 | P5.2, P5.5, P5.8, P6.3, P6.7, P9.3 | TC-JOB-21, TC-JOB-22, TC-ENG-1, TC-ENG-2, TC-ENG-3, TC-ENG-4, TC-ENG-6, TC-ENG-7, TC-ENG-8, TC-ENG-9, TC-ENG-10 | Built; [JVM passed](../testing/reports/phase-9.md), device jobs not run yet |
| FR-20 | Settings | S-09 | P3.10, P9.3, P9.4, P9.5 | TC-SET-1, TC-SET-2, TC-SET-3, TC-SET-4, TC-SET-5, TC-SET-6, TC-SET-7, TC-SET-8 | Built; [JVM passed](../testing/reports/phase-9.md), device jobs not run yet |
| FR-21 | First run | S-10 | P4.9 | TC-FST-1, TC-FST-2 | Planned |
| FR-22 | Paste or import a transcript | S-03, S-12 | P8.2, P8.6 | TC-IMP-1, TC-IMP-2, TC-IMP-3 | Built; [JVM passed](../testing/reports/phase-8.md), device jobs not run yet |
| FR-23 | Clean up storage | S-03, S-14 | P3.8, P9.1, P9.2 | TC-CLN-1, TC-CLN-2, TC-CLN-3, TC-CLN-4, TC-CLN-5, TC-CLN-6, TC-CLN-7, TC-CLN-8 | Built; [JVM passed](../testing/reports/phase-9.md), device jobs not run yet |
| FR-24 | Watching status | S-01, S-02, S-03 | P2.4, P3.7, P4.1, P4.4, P4.6, P4.7, P7.1, P7.2 | TC-WCH-1, TC-WCH-2, TC-WCH-3, TC-WCH-4, TC-WCH-5, TC-WCH-6 | Planned |
| FR-25 | Rename a clip | S-02, S-03 | P3.6, P4.1, P4.6 | TC-REN-1, TC-REN-2 | Planned |
| FR-26 | Export and import the library | S-09 | P4.10 | TC-LEX-1, TC-LEX-2, TC-LEX-3, TC-LEX-4 | Planned |
| FR-27 | Select several clips | S-01 | P4.5 | TC-SEL-1, TC-SEL-2 | Planned |

## Non-functional
| ID | Steps | Evidence | Status |
|---|---|---|---|
| NFR-SEC-1 | P3.1, P3.3, P4.1, P4.10, P5.1, P5.2, P5.3, P5.4, P5.5, P5.7, P10.4 | TC-SEC-1…3, TC-SEC-7, TC-SEC-8, TC-ENG-8 | Built; [security review](../testing/reports/phase-10-security.md), [JVM passed](../testing/reports/phase-10.md); device runs of phase 10 pending |
| NFR-SEC-2 | P1.3, P1.4, P1.6, P10.4, P10.6 | TC-SEC-4, TC-SEC-9, TC-CI-2 | Built; [security review](../testing/reports/phase-10-security.md), [checks passed](../testing/reports/phase-10.md); release workflow never started |
| NFR-PRIV-1 | P1.4, P5.1, P8.4, P8.5, P9.4, P10.3 | TC-SEC-5, TC-SEC-6, TC-SET-4, TC-BAK-1 | Built; delete everything [JVM passed](../testing/reports/phase-9.md); hosts and log check (P10.3) written, [emulator result pending](../testing/reports/phase-10.md) |
| NFR-UX-1 | P1.5, P2.1, P2.2, P2.3, P2.4, P2.5, P4.11, P10.1 | TC-UI-1, TC-UI-2, TC-UI-5 | Built; [JVM passed](../testing/reports/phase-10.md), two sheets not pictured at 200 %; walk on the emulator pending |
| NFR-A11Y-1 | P2.1, P2.3, P2.5, P2.6, P10.1 | TC-A11Y-1…4, TC-A11Y-6 | Built; [JVM passed](../testing/reports/phase-10.md), two sheets not pictured at 200 %; TalkBack is an owner check |
| NFR-L10N-1 | P2.2, P2.6, P10.1 | TC-A11Y-5 | Built; right-to-left pictures, [JVM passed](../testing/reports/phase-10.md) |
| NFR-PERF-1 | P10.2 | TC-PERF-2, TC-PERF-3, TC-JOB-2 | Measurement written; [numbers pending](../testing/reports/phase-10.md); speed on a phone is an owner check |
| NFR-REL-1 | P1.2, P3.4, P5.4, P5.5, P6.4, P10.5 | TC-JOB-8, TC-JOB-9, TC-JOB-17, TC-JOB-19, TC-MIG-1, TC-REL-1, TC-REL-2 | Built; [JVM passed](../testing/reports/phase-10.md); update test on the emulator pending |
| NFR-SIZE-1 | P1.1, P1.6, P4.11 | TC-REL-3 | Planned |
| NFR-COMP-1 | P1.1, P1.7, P6.1 | TC-ENG-5 | Planned |
| NFR-LIC-1 | P9.5, P10.6 | TC-SET-6 | Built (P9.5); release check in P10.6 open; [JVM passed](../testing/reports/phase-9.md) |
