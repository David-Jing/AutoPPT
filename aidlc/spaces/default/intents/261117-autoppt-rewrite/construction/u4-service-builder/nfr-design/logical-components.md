# Logical Components: u4-service-builder

The pieces U4 adds or changes, by module, and where the NFR design decisions apply. The app is one desktop program (no services, no infrastructure to deploy), so a "failure domain" here is one task or one file: a failure in one never stops the others.

Inputs: U4 `performance-design.md` (D1 to D8), `security-design.md` (S1 to S8), `functional-spec.md`, `frontend-components.md`, `components.md`, `contract-summary.md`, U4 `security-requirements.md` (NFR13.1, NFR13.2), and `nfr-design-questions.md` (Q1 to Q5).

## Components

| Component | Module | New or changed | Thread | Applies | Tests |
|---|---|---|---|---|---|
| `ServiceBuilder` | core | new | Swing thread only (D2) | D2, D5, R9 to R15 | test-first |
| `ServiceSnapshot`, `RowSnapshot` | core | new records | any (unchangeable) | D2 | through `ServiceBuilder` |
| `ServiceStore` | core | new | background (`SERVICE_SAVE`, `SERVICE_LOAD`) | S3 | test-after |
| `UserSettings` | core | changed: theme, option, window bounds (no name suggestions, R27; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) | background (`SETTINGS_SAVE`, `LOAD`) | S3 | test-after |
| `ErrorModel` | core | new | any | S2, R26, R28 | test-first |
| `MakeSlidesRun` | core | changed: early Problems, clean-up, Trash line, support facts, time line | background (`RUN`) | D6, D7, S2, R19, R22, R24 | test-first for the new rules |
| `RunRequest`, `RunOutcome` | core | changed records (`deleteLastWeeks`; `support`) | any | C3 | through `MakeSlidesRun` |
| `SupportFacts` | core | new record | any | C3, S2 | through `MakeSlidesRun` |
| `SlideType`, `Configuration`, `SettingsCheck` | core | changed: `name`, `numberedItems`, the `sermon` and `catechism` editors, and `passageTag`, required and checked like `tag` for the `sermon` editor only (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) | any | S4 | test-first (pure checks) |
| `Titles`, `SimpleSlideLayout` | core | changed: the Sermon Header slide by the `sermon` editor; the Sermon's passage slides on its `passageTag` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) | any | functional-spec (Q12, R34) | test-first |
| `SlidesCleanerPort` | core | exists (U2 reserved it) | background | S6 | fake in `testFixtures` |
| `SlidesCleaner` | google | new | background (`RUN`) | S6 | WireMock |
| `TaskKind` | app | changed: six new kinds | n/a | D1 | through the view models |
| `MainWindow` and `MainWindowViewModel` | app | new; the only caller of `ServiceBuilder` | view model on the Swing thread | D3, D4, D5 | view model without Swing |
| Editors (Passage, Hymn picker, Text, Catechism, Quote, Schedule, Header, Sermon, Title-only, notes; Sermon added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) | app | new; call `MainWindowViewModel` | Swing thread | D5, S5 (Link) | view models without Swing where they have rules (Link, Text warning, Schedule) |
| `ProgressDialog` and `ProgressViewModel` | app | new; a `RunListener` | Swing thread | D8 | view model without Swing |
| `ErrorDialog`, `SettingsDialog`, `ConfirmDialog`, `ReplaceSetupResultDialog`, `LibraryDownloadDialog` | app | new | Swing thread | S7 | view models without Swing |
| `RunFactory`, `AppModule` | app | changed: `SlidesCleanerPort` and `MonotonicClock` passed to `MakeSlidesRun`, the new view models | n/a | D6, D7 | the existing wiring test |
| The run-event forwarder (`ToUi`) | app | moved from `slice` to `app/run`, otherwise unchanged | background to Swing | D8 | through `ProgressViewModel` |
| `ScreenFlow` | app | changed: during a `RUN`, quit first asks (QuitDuringRunDialog, R31); quit runs after the final saves (D3, closing) (Changed 2026-12-24, u4-service-builder nfr-design, Q6) | Swing thread | D3 | view model test of the close order, with and without a running `RUN` |
| `SliceWindow`, `SliceViewModel`, `S2Rows` | app | removed (after `ToUi` moves out) | n/a | functional-spec Scope | their tests removed |

## Failure domains

| What fails | What it affects | What keeps working |
|---|---|---|
| A service save | Only that save; the bottom-bar line shows (R13) | Editing; the last good file |
| A settings save | Only that setting; the error dialog shows | Everything else |
| A passage check | Only that row's warning | The other rows; Make slides checks again |
| Check for updates | The hymn list stays as it was | Editing, Make slides |
| A run | That run only (stopped or no slides) | The service as typed |
| The clean-up | Only its lines in the notices | The finished PPT |
| Reading the schedule roles | The schedule editor shows Try again | Every other editor |

## Shared resources

- The app-data folder (Changed 2026-12-25, u4-service-builder code-generation, review-01: no `service.json.bad`): `service.json`, `settings.json`, written only by `ServiceStore` and `UserSettings` through `PrivateFiles`.
- The ESV service: one `PASSAGE_CHECK` at a time from the editor (D4), plus the run's own fetches; the run and a check may overlap, which stays well inside the service's limits.
- Google Drive and Slides: only the `RUN` task (and `SCHEDULE_ROLES` once) calls them.

## Fakes for tests

Every port U4 uses has a hand-written fake in its module's `testFixtures`: U2's existing fakes, including the `FakeSlidesCleaner` U2 already wrote for the reserved `SlidesCleanerPort` (extended only if a test needs more), plus a new in-memory `ServiceStore` fake for the view-model tests. No mocking library (team.md) (Changed 2026-12-24, u4-service-builder infrastructure-design, review-01: `FakeSlidesCleaner` already exists).

## Sources

- [Q1 A] to [Q5 A] in `nfr-design-questions.md`.
- [scope] U4 functional design and NFR requirements; components.md; contracts C1, C3, C9, C11.

## Assumptions & Open Questions

None.
