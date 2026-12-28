# Logical Components: u6-template-check

Unit U6 (kind `library`). This file lists where each U6 part lives, which failure stays inside which part, and what the parts share with a running AutoPPT. The parts are designed in `security-design.md` (S1 to S7, D1 to D4). U6 is a developer-only program run by a Gradle task, with no server and no cloud resource, so there is no infrastructure to place; the boundaries are packages in the existing modules.

## Parts by package

The module direction holds: `core` depends on no other module (ADR-001).

| Package or module | Parts | Uses |
|---|---|---|
| `autoppt.core.check` | `TemplateChecker` (pure, BR1.1 to BR4.2, BR5.4) and its `CheckReport`, `Problem` and `Notice` types (D3) | `core` config and model types, `SettingsCheck`, `TextMeasurer.supports` |
| `autoppt.core.layout` | The table of what each layout kind needs and measures (BR2.1), beside the layouts (D3) | `LayoutKind` |
| `google` (U2) | `TemplateReaderPort.viewersMayCopy` and its Drive `files.get`; `Placeholder.anchor`; `TemplateSlide.cellPlaceholders`, read by `PresentationReading`; the same three facts in the `testFixtures` fakes (S6) | Google Slides and Drive APIs |
| `autoppt.app.check` | `CheckTemplateMain` (the start-up steps of S1 and S1a, the run order, the exit codes of D1, and the S7 fall-back if taken) and `CheckReportPrinter` (S2) | the app's Guice modules, `FileSecretStore`, `Configuration`, `TemplateReaderPort`, `TemplateChecker` |
| `autoppt.app.log` (U2) | `AutoPptLogConfigurator` gains `autoppt.log.fileName` (S5) | Logback |
| `app/build.gradle.kts` | The `checkTemplate` `JavaExec` task: its main class, `-PtemplateId` and `-PdevConfigDir` as system properties (`-PdevConfigDir` as `autoppt.dev.configDir`, as `:app:run` sets it), `autoppt.log.fileName=check-template` and the two no-dump options (S3, S5) | Gradle |

## Failure domains

| Part | What can fail | What the developer sees | Blast radius |
|---|---|---|---|
| `CheckTemplateMain`, start-up | No template id; the folders cannot be made | The BR5.1 line; or nothing printed, as `Main` does; exit 2 | This check only |
| `CheckTemplateMain`, start-up | AutoPPT was never set up on this computer, or there is no saved sign-in | The folders are made owner-only when missing, then "Open AutoPPT and sign in first." before the configuration is read; exit 2 (Q1 A; security-design S1a; Changed 2026-12-28, u6-template-check nfr-design, review-01) | This check only |
| `CheckTemplateMain`, start-up | The `-PdevConfigDir` folder cannot be used | Its one-line message naming the file, no dialog; exit 2 (S1 step 7) | This check only |
| `CheckTemplateMain`, start-up (S7 fall-back only) | AutoPPT is open | "Close AutoPPT first, then run the check again."; exit 2 | This check only; the app is untouched |
| Reading the configuration | A file cannot be read | One line naming the file; exit 2 (BR5.2) | This check only |
| `TemplateReader` | A Google read fails or times out (C2 kinds) | The BR5.3 line for the kind; nothing is retried or compared; exit 2 (D2) | This check only |
| `TemplateChecker` | Problems found | One line per problem, then heads-ups, then "Check template found N problems."; exit 1 | None: the report is the result |
| Anywhere | An unexpected error | "Check template stopped on an unexpected problem. See the log."; the log holds the class name only; exit 2 (S2) | This check only |

## Shared resources

| Resource | Shared with | Rule |
|---|---|---|
| The app-data folder: `secrets.json`, the setup file, `settings.json`, `service.json`, the library cache, `.autoppt-tmp-` files, `autoppt.lock` | A running AutoPPT | Read only; no lock taken, no stale-file clean-up (S1, S4); the folders are made only when missing (Q1 A). A library sync during a check is not prevented: a mixed read is accepted and the check is run again (Q2 A) |
| The logs folder | A running AutoPPT | Separate files: `check-template.log` and `check-template.%i.log` beside `autoppt.log` (S5) |
| The Google sign-in | A running AutoPPT | The refreshed access token stays in the check's memory; the refresh token is not rewritten (S4) |
| `TextMeasurer` and the bundled fonts | The layouts | Asked only which measurement fonts exist (BR3.3) |

## Sources

- [Q1] [Q2] David's answers in `nfr-design-questions.md` (both A).
- [scope] `security-design.md`; U6 `security-requirements.md`, `tech-stack-decisions.md` and `functional-spec.md`; `components.md` (ADR-001); U2's and U3's `logical-components.md`; contracts C1, C2 and C11.

## Assumptions & Open Questions

None.
