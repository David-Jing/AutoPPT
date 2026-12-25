# Tech Stack Decisions: u4-service-builder

U4 adds no new library. It uses the stack U2 set up and U3 extended (U2 and U3 `tech-stack-decisions.md`).

Inputs: team.md Code Style and Testing Posture, U2 and U3 `tech-stack-decisions.md`, U4 `functional-spec.md`, `contract-summary.md`, and `nfr-requirements-questions.md` (Q1 A, Q2 A).

| Concern | Decision | Source |
|---|---|---|
| Language and build | Java 21, Gradle 9.x; U4's rules are in `core`, `SlidesCleaner` in `google`, the screens in `app` | C-T1; team.md; components.md |
| UI | Swing with FlatLaf: FlatLaf Light and FlatLaf Dark for the two themes, switched at once with `FlatLaf.updateUI()` | Design D1; FR14.1; Q1 A |
| Dependency injection | Guice 7, constructor injection only; `core` uses only `jakarta.inject` annotations | C-T1; NFR14 |
| Service and settings files | Jackson, as U2's `UserSettings` uses, reading into a JSON tree so unknown keys are kept (contract C9) | Contract C9; Q1 A |
| Markdown warning | commonmark-java, already in `core` (U3), parsing the editor's text to find what the slides can't show | U3 tech stack; frontend-components.md TextEditor |
| Date picker | Swing's `JSpinner` with a `SpinnerDateModel` | frontend-components.md Assumptions |
| Clipboard and opening files | The JDK's `java.awt.Toolkit` clipboard and `java.awt.Desktop` (open the log folder, open the PPT in the browser) | FR12.1; FR15.2 |
| Drive clean-up | The Google Drive client U2 already uses, behind the new `SlidesCleanerPort` | Contract C11; components.md |
| Logging | SLF4J through U2's set-up, with the U4 rules of security NFR9.2 | Q1 A |
| Tests | JUnit Jupiter 6.x and AssertJ; hand-written fakes in `testFixtures`; WireMock for `SlidesCleaner`; JaCoCo for the 80% floor on `core`; no mocking library | team.md; U2 test tools; Q1 A, Q2 A |

## Requirements this stack meets

| ID | How | Check |
|---|---|---|
| NFR14.1 | No change to the build's Spotless check; Java 21 and Guice constructor injection only | The build fails on a Spotless violation |
| NFR15.1 | No new font file | `checkBundledFonts` |
| NFR16.1 | No new dependency; everything named above is free and already in the build | No lockfile gains a new library |

## Alternatives considered

- **A styled text editor** (`JTextPane` with hidden Markdown). Rejected at Functional Design (Q1 A): a plain text area keeps pasting simple.
- **A date-picker library.** Rejected: `JSpinner` is in the JDK and needs no new dependency.
- **An automated contrast test.** Rejected (Q3 A): the FlatLaf themes already meet 4.5:1 for normal text, and a check by hand is less code.

## Sources

- [Q1 A] The stack and test tools stand.
- [Q2 A] Test-first for U4's pure rules.
- [scope] U2 and U3 tech-stack decisions; team.md.

## Assumptions & Open Questions

None.
