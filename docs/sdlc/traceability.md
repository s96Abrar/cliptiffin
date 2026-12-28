# Traceability: ClipTiffin v1

Plan 0.2, updated 2026-12-28. Change **Status** to Done only with a link to the passing test or report.

## Must requirements
| ID | Requirement | Screens | Steps | Tests | Status |
|---|---|---|---|---|---|
| FR-01 | Save from the Android share menu | S-02 | IP-05, IP-06, IP-07 | TC-LNK-1, TC-LNK-2, TC-SAVE-1, TC-SAVE-8, TC-SAVE-4, TC-SAVE-5 | Planned |
| FR-02 | Add by pasting a link | S-13 | IP-07 | TC-SAVE-6, TC-SAVE-7 | Planned |
| FR-03 | No duplicates | S-02 | IP-06 | TC-SAVE-2, TC-SAVE-3 | Planned |
| FR-04 | Resolve Facebook share links | S-02 | IP-07 | TC-RES-1, TC-RES-2, TC-RES-3, TC-RES-4, TC-RES-5, TC-RES-6 | Planned |
| FR-05 | Fill in details | S-01, S-03 | IP-07, IP-09 | TC-META-1, TC-META-2, TC-META-3, TC-META-5, TC-META-4 | Planned |
| FR-06 | Library | S-01 | IP-06, IP-08 | TC-LIB-1, TC-LIB-2, TC-LIB-3, TC-LIB-4 | Planned |
| FR-07 | Watch in the original app | S-03 | IP-08 | TC-OPEN-1, TC-OPEN-2 | Planned |
| FR-08 | Download video | S-03, S-05 | IP-09, IP-10, IP-11, IP-13 | TC-CMD-1, TC-CMD-2, TC-FILE-1, TC-FILE-2, TC-FILE-3, TC-FILE-4, TC-ENG-5 | Planned |
| FR-09 | Download audio | S-03 | IP-09, IP-10, IP-11 | TC-CMD-1, TC-ENG-5 | Planned |
| FR-10 | Reliable queue | S-03, S-06 | IP-09, IP-11, IP-13 | TC-ERR-1, TC-JOB-1, TC-JOB-2, TC-JOB-3, TC-JOB-4, TC-JOB-5, TC-JOB-6, TC-JOB-7, TC-JOB-8, TC-JOB-9, TC-JOB-10, TC-JOB-11, TC-JOB-12, TC-JOB-13 | Planned |
| FR-11 | Transcript from captions | S-03 | IP-15, IP-16 | TC-CAP-1, TC-CAP-2, TC-CAP-3 | Planned |
| FR-12 | Transcript from a free online service | S-03, S-12 | IP-17 | TC-TRN-1, TC-TRN-2, TC-TRN-3, TC-TRN-4, TC-TRN-5, TC-TRN-6, TC-TRN-7 | Planned |
| FR-13 | Read a transcript | S-04 | IP-16 | TC-RDR-1, TC-RDR-2 | Planned |
| FR-14 | Export a transcript | S-04 | IP-15, IP-16 | TC-EXP-1 | Planned |
| FR-15 | Play offline | S-07 | IP-14 | TC-PLY-1, TC-PLY-2, TC-PLY-3 | Planned |
| FR-16 | Share out | S-11 | IP-14 | TC-SHR-1, TC-SHR-2, TC-SHR-3, TC-LIVE-3 | Planned |
| FR-17 | Search | S-08 | IP-19 | TC-SRCH-1, TC-SRCH-2, TC-SRCH-3, TC-SRCH-4 | Planned |
| FR-18 | Delete | S-01, S-03 | IP-06, IP-08, IP-10 | TC-DEL-1, TC-DEL-2, TC-DEL-3, TC-DEL-4 | Planned |
| FR-19 | Update the engine | S-09 | IP-12, IP-20 | TC-ENG-1, TC-ENG-2, TC-ENG-3, TC-ENG-4 | Planned |
| FR-20 | Settings | S-09 | IP-20 | TC-SET-1, TC-SET-2, TC-SET-3, TC-SET-4 | Planned |
| FR-21 | First run | S-10 | IP-08 | TC-FST-1 | Planned |
| FR-22 | Paste or import a transcript | S-03, S-12 | IP-18 | TC-IMP-1, TC-IMP-2, TC-IMP-3 | Planned |
| FR-23 | Clean up storage | S-14 | IP-25 | TC-CLN-1, TC-CLN-2, TC-CLN-3, TC-CLN-4, TC-CLN-5, TC-CLN-6 | Planned |
| FR-24 | Watching status | S-01, S-02, S-03 | IP-06, IP-08 | TC-WCH-1, TC-WCH-2, TC-WCH-3, TC-WCH-4 | Planned |

## Non-functional
| ID | Steps | Evidence | Status |
|---|---|---|---|
| NFR-SEC-1 | IP-05, IP-09 | TC-SEC-1…3 | Planned |
| NFR-SEC-2 | IP-02 | TC-SEC-4, vibe check #4 and #10 | Planned |
| NFR-PRIV-1 | IP-17, IP-20 | TC-SEC-5, TC-SET-4 | Planned |
| NFR-UX-1 | IP-04, IP-21 | Screenshot tests, ui-states-audit | Planned |
| NFR-A11Y-1 | IP-04, IP-21 | TC-A11Y-1…4 | Planned |
| NFR-L10N-1 | IP-21 | TC-A11Y-5 | Planned |
| NFR-PERF-1 | IP-22 | TC-PERF-2, 3 | Planned |
| NFR-REL-1 | IP-06, IP-11 | TC-JOB-8, 9 | Planned |
| NFR-SIZE-1 | IP-01, IP-22 | CI size check | Planned |
| NFR-COMP-1 | IP-01 | SP-1 | Planned |
| NFR-LIC-1 | IP-24 | Release checklist | Planned |
