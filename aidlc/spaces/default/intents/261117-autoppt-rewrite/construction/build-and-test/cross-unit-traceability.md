# Cross-Unit Traceability

Final coverage check across Units U1 to U7, from `aidlc engine sensor-traceability --stage build-and-test` (run 2027-01-02). It reads every Unit's `code-generation/traceability.json` and the upstream requirements (`inception/requirements-analysis/requirements.md`) and stories (`inception/user-stories/stories.md`). The Units' `code-summary.md`, `unit-test-instructions.md` and `code-generation-plan.md` name the tests behind each target file.

## Verdict

**Pass.** 324 IDs traced: 112 functional requirements, 18 non-functional requirements and 194 acceptance criteria. Uncovered: none.

Three acceptance criteria are marked N/A in U2 as "delivered by" a later Unit, but that Unit does not list them in its own traceability file. Each one is built and tested, found by searching the code:

| ID | Marked in | Built and tested in | Evidence |
|---|---|---|---|
| AC1.3.3 (a hymn save that loses the connection ends with "The internet connection was lost") | U2 as U5's | U5 | `MainWindowViewModel` `hymn.connectionLost`; `MainWindowViewModelTest` line 2634; `HymnStoreTest` `ConnectionLost` case |
| AC13.1.2 (tags unique except the hymn background; placeholders kept) | U2 as U6's | U6 | `TemplateCheckerTest` (`aUsedTagOnTwoSlidesOrTwiceOnOneSlideIsAProblem`, `aSharedTagSlideWithoutAPlaceholderIsReportedOnceAndTheFirstSlideIsTheOneChecked`) |
| AC13.1.3 (every missing tag reported on an untagged template) | U2 as U6's | U6 | `TemplateCheckerTest` (`anUntaggedTemplateReportsEveryTagAndNoHymnBackground`) |

## Not applicable, with their reasons

| ID | Reason (as the Units recorded it) |
|---|---|
| AC12.7.3 | Removed 2026-12-06 (simplification): writes are not paced |
| AC18.1.2 | Removed 2026-12-06: no start-up time target |
| AC18.1.3 | Removed 2026-12-06: no library time target |
| AC18.3.1 | Measured by the developer on one operator's first full build after launch (NFR5) |
| AC18.3.2 | Reviewed by the developer after 4 Sundays of use (NFR6, NFR7) |
| NFR1.1 (U5), NFR5.1 (U4, U5) | Delivered by U4 / timed after launch |

The after-launch items are recorded in `build-and-test-summary.md` as N/A by the developer's answer Q4.

## Coverage by Unit

Number of IDs each Unit builds in a target file (an ID built by several Units counts for each):

| Unit | IDs |
|---|---|
| U1 u1-spikes | 3 |
| U2 u2-first-slice | 49 |
| U3 u3-layout | 41 |
| U4 u4-service-builder | 68 |
| U5 u5-hymns-and-sharing | 39 |
| U6 u6-template-check | 8 |
| U7 u7-packaging | 21 |

## Functional requirements

All 112 are covered through their acceptance criteria, except these, which Units build directly: FR13.1, FR13.2, FR13.4, FR13.5 and FR13.6 (U6, the template check) and FR17.1 (U1, the spikes).

| Group | IDs | Covered through |
|---|---|---|
| FR1 Start-up | FR1.1 to FR1.7 | AC1.1.1 to AC1.3.3 |
| FR2 Setup | FR2.1 to FR2.9 | AC2.1.1 to AC2.3.3 |
| FR3 Service | FR3.1 to FR3.10 | AC3.1.1 to AC3.5.3 |
| FR4 Passages | FR4.1 to FR4.4 | AC4.1.1 to AC4.2.3 |
| FR5 Layout | FR5.1 to FR5.12 | AC5.1.1 to AC5.7.4 |
| FR6 Hymn layout | FR6.1 to FR6.7 | AC6.1.1 to AC6.3.2 |
| FR7 Hymns | FR7.1 to FR7.10 | AC7.1.1 to AC7.6.3 |
| FR8 Hymn migration | FR8.1 to FR8.6 | AC8.1.1 to AC8.1.7 |
| FR9 Other slide kinds | FR9.1 to FR9.8 | AC9.1.1 to AC9.5.2 |
| FR10 Titles | FR10.1 to FR10.3 | AC10.1.1 to AC10.2.3 |
| FR11 Dates | FR11.1, FR11.2 | AC11.1.1, AC11.1.2 |
| FR12 Make slides | FR12.1 to FR12.8 | AC12.1.1 to AC12.7.3 |
| FR13 Template | FR13.1 to FR13.6 | U6 files; FR13.3 through AC13.2.1 to AC13.2.3 |
| FR14 Settings | FR14.1 to FR14.5 | AC14.1.1 to AC14.3.6 |
| FR15 Support | FR15.1 to FR15.7 | AC15.1.1 to AC15.4.2 |
| FR16 Distribution | FR16.1 to FR16.6 | AC16.1.1 to AC16.2.3 |
| FR17 Spikes | FR17.1, FR17.2 | U1 file; AC17.2.1 |

## Non-functional requirements

| ID | Units |
|---|---|
| NFR1 Speed | U4, U5, U6 |
| NFR2 Responsiveness and time limits | U2, U4, U5, U7 |
| NFR3 Library sync | U2, U4, U5 |
| NFR4 Platforms | U2, U7 |
| NFR5 Ease of use | U4, U5 (after launch) |
| NFR6, NFR7 Sundays of use | through AC18.3.1, AC18.3.2 (after launch) |
| NFR8 Keyboard and contrast | U2, U4, U5, U7 |
| NFR9 Secrets and privacy | U1 to U7 |
| NFR10 Network | U1 to U7 |
| NFR11 Reliability | U2, U4, U5, U6, U7 |
| NFR12 File formats | U2, U3, U4, U5 |
| NFR13 Testing | U2 to U7 |
| NFR14 Code style | U2, U3, U6, U7 |
| NFR15 Fonts | U1, U2, U3, U6, U7 |
| NFR16 Licences and cost | U1, U2, U3, U6, U7 |
| NFR17 Releases | U7 |
| NFR18 Wording | U1 to U7 |

## Acceptance criteria

| Story group | IDs | Units |
|---|---|---|
| US1 Start-up | AC1.1.1 to AC1.1.6 | U2, U7 |
| | AC1.2.1 to AC1.3.2 | U2 |
| | AC1.3.3 | U5 (see above) |
| US2 Setup | AC2.1.1 to AC2.3.2 | U2 |
| | AC2.3.3 | U4 |
| US3 Service | AC3.1.1 | U3, U4 |
| | AC3.1.2 to AC3.5.1 | U4 |
| | AC3.5.2, AC3.5.3 | U2 |
| US4 Passages | AC4.1.1 to AC4.1.3 | U4 |
| | AC4.2.1, AC4.2.2 | U3 |
| | AC4.2.3 | U3, U4 |
| US5 Layout | AC5.1.1, AC5.2.2, AC5.5.2, AC5.7.1, AC5.7.4 | U4 |
| | AC5.1.2, AC5.1.3, AC5.2.1, AC5.2.3, AC5.3.1 to AC5.4.2, AC5.7.3 | U3 |
| | AC5.5.1 | U2, U4 |
| | AC5.6.1, AC5.6.2 | U2 |
| | AC5.7.2 | U3, U4 |
| US6 Hymn layout | AC6.1.1 to AC6.3.2 | U3 |
| US7 Hymns | AC7.1.1, AC7.6.1 | U4, U5 |
| | AC7.1.2 to AC7.5.3, AC7.6.2 | U5 |
| | AC7.6.3 | U2, U4, U5 |
| US8 Migration | AC8.1.1 to AC8.1.7 | U5 |
| US9 Other slide kinds | AC9.1.1, AC9.1.2 | U4 |
| | AC9.2.1 to AC9.2.3, AC9.3.2, AC9.4.1, AC9.5.1, AC9.5.2 | U3 |
| | AC9.3.1, AC9.4.2 | U3, U4 |
| US10 Titles | AC10.1.1, AC10.2.3 | U4 |
| | AC10.1.2, AC10.2.1, AC10.2.2 | U3 |
| US11 Dates | AC11.1.1 | U4 |
| | AC11.1.2 | U3, U4 |
| US12 Make slides | AC12.1.1, AC12.1.2, AC12.5.1 | U2, U4 |
| | AC12.2.1 to AC12.4.3, AC12.7.1, AC12.7.2 | U4 |
| | AC12.6.1 | U3 |
| | AC12.7.3 | N/A (removed) |
| US13 Template | AC13.1.1, AC13.2.1, AC13.2.2 | U2 |
| | AC13.1.2, AC13.1.3 | U6 (see above) |
| | AC13.2.3 | U3 |
| | AC13.3.1 to AC13.3.3 | U6 |
| US14 Settings | AC14.1.1 to AC14.2.1 | U4 |
| | AC14.3.1 to AC14.3.6 | U5 |
| US15 Support | AC15.1.1 to AC15.1.3, AC15.3.2 | U4 |
| | AC15.2.1, AC15.2.2 | U2 |
| | AC15.3.1, AC15.3.3 | U2, U4 |
| | AC15.4.1 | U2, U4, U5, U7 |
| | AC15.4.2 | U4, U5 |
| US16 Distribution | AC16.1.1 to AC16.2.3 | U7 |
| US17 Spikes | AC17.1.1, AC17.1.2 | U1 |
| | AC17.2.1 | U2 |
| US18 Quality | AC18.1.1 | U4 |
| | AC18.1.2, AC18.1.3 | N/A (removed) |
| | AC18.2.1, AC18.8.1 to AC18.9.2 | U7 |
| | AC18.3.1, AC18.3.2 | N/A (after launch) |
| | AC18.4.1, AC18.4.2, AC18.10.1 | U2, U4, U5, U7 |
| | AC18.5.1 to AC18.5.2, AC18.7.1, AC18.7.2 | U2 |
| | AC18.6.1, AC18.6.2 | U2, U4 |

## Findings for the approval question

- No uncovered ID.
- AC1.3.3, AC13.1.2 and AC13.1.3 are built but traced only as "delivered by" a later Unit (table above).
