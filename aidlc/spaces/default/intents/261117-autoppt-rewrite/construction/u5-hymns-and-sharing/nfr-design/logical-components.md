# Logical Components: u5-hymns-and-sharing

The pieces U5 adds or changes, by module, and where the NFR design decisions apply. The app is one desktop program (no services, no infrastructure to deploy), so a "failure domain" here is one task, one row or one file: a failure in one never stops the others.

Inputs: U5 `performance-design.md` (D1 to D8), `security-design.md` (S1 to S9), `functional-spec.md`, `frontend-components.md`, `components.md` (`ShareHymn`, `HymnStore`, `ReloadAllHymns`, `HymnMigrator`, `LibrarySync`, `ServiceBuilder`, `SlideEditors`), `contract-summary.md`, U5 `security-requirements.md` (NFR13.1, NFR13.2), and `nfr-design-questions.md` (Q1 A, Q2 A).

## Components

| Component | Module | New or changed | Thread | Applies | Tests |
|---|---|---|---|---|---|
| `ShareHymn` | core | new | background (`HYMN_SHARE`) | D2, D4, D7, S4, S9, R6 to R10 | test-first |
| `HymnShareRequest`, `ShareOutcome` | core | new records | any (unchangeable) | D2 | through `ShareHymn` |
| `HymnIds` (the R7 id rule) | core | new | any | R7, S3 | test-first |
| `ReloadAllHymns` | core | new | background (`HYMN_RELOAD`) | D5, D7, R15 | test-first |
| `ServiceBuilder` | core | changed: the row's local edit (`hymnEdit`), changes and the badge (R1, R12), `clearHymnEdits()`, the edit applied in what a row hands the run (R4), "Type the lyrics." (R5) | Swing thread only | D4, D5, R1 to R5, R9, R12 | test-first |
| `RowSnapshot` | core | changed: carries the local edit | any | D2, S6 | through `ServiceBuilder` |
| `HymnStorePort` | core | changed: `save` and `create` return `Written` (path, bytes, SHA) instead of the SHA (Changed 2026-12-30, u5-hymns-and-sharing nfr-design review-01) | background | D4, S4 | fake in `testFixtures` changed |
| `Written` | core | new record | any (unchangeable) | D4 | through `ShareHymn` and `LibrarySync` |
| `LibrarySyncPort` | core | changed: `recordWritten(Written)`, `recordDeleted(path)` | background | D4, S6 | fake in `testFixtures` extended |
| `ServiceStore` | core | changed: reads and writes `hymnEdit` | background (`SERVICE_SAVE`) | S6 | test-after |
| `HymnStore` | library | new | background | D6, S2, S3, S4 | WireMock |
| `HymnFileWriter` | library | new | background | S5 | test-after, with the raw-bytes test |
| `LibrarySync` | library | changed: `recordWritten`, `recordDeleted` | background | D4, S6 | test-after |
| `TaskKind` | app | changed: `HYMN_SHARE`, `HYMN_RELOAD` | n/a | D1 | through the view models |
| `MainWindowViewModel` | app | changed: the hymn actions, D3's "a hymn action runs", D4's result rule, Reload's clearing | view model on the Swing thread | D2 to D5 | view model without Swing |
| `HymnEditor` and its view model (replacing U4's `HymnPicker`) | app | changed | Swing thread | R1 to R14, S8 | view model without Swing |
| `NewHymnDialog`, `HymnConfirmDialog`, `HymnProblemDialog` | app | new | Swing thread | S8 | view models without Swing where they have rules (New hymn's Add button) |
| `SettingsDialog` | app | changed: the Reload all hymns row | Swing thread | D5, S8 | view model without Swing |
| `ReloadProgressDialog`, `ReloadFailedDialog` | app | new | Swing thread | D5 | through the Settings view model |
| `AppModule` | app | changed: binds `HymnStorePort` to `HymnStore`, `ShareHymn`, `ReloadAllHymns` | n/a | Q1 A | the existing wiring test |
| `HymnMigrator` and the `migrateHymns` task | app (developer-only source set) | new | its own main thread | D8, S7, W9, M1 to M8 | test-after, on a small sample archive and a tiny database |

## Failure domains

| What fails | What it affects | What keeps working |
|---|---|---|
| A save, add or delete | That action only; its dialog shows; the row keeps its text (R10) | Editing every row; Make slides; other hymn actions after it ends |
| A late result for a removed or changed row | No row is touched; the copy still learns the change (D4) | Everything |
| Updating this computer's copy after a save | Only the copy; U2's start-up repairs an incomplete cache (S6) | The shared library already holds the change |
| Reload all hymns | Nothing changes (R15) | Every edit and the old copy |
| The migration on one PPT or slide | That PPT or slide, listed in the report (M8) | The other PPTs and hymns |

## Shared resources

- The shared library: written only by `HymnStore`, under `hymns/` (S3); read by U2's `LibrarySync` and the full download.
- This computer's copy of the library (`library/` under the app-data folder): written by `LibrarySync` only, now also by `recordWritten`, `recordDeleted` and the full download for Reload all hymns, under `LibrarySync`'s lock.
- `service.json`: written only by `ServiceStore` (U4), now with `hymnEdit`.
- The migration's output folder: written only by `HymnMigrator`; it reads the archive and the legacy database read only.

## Fakes for tests

Every port U5 uses has a hand-written fake in its module's `testFixtures`: U2's `FakeHymnStore` (already there for the reserved port; extended to return `Conflict` for a stale SHA or a taken id) and `FakeLibrarySync` (extended with `recordWritten`, `recordDeleted` and a full download that can fail). No mocking library (team.md).

## Sources

- [Q1 A] Background work, the Swing-thread service, one path for every change, `switch`-chosen editors, view models without Swing, no new security component.
- [Q2 A] The migration's reading rule (functional-spec W9 step 3).
- [scope] U5 functional design and NFR requirements; components.md; contracts C1, C2, C6, C9, C11.

## Assumptions & Open Questions

None.
