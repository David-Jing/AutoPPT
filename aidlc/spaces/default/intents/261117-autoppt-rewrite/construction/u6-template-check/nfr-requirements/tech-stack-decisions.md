# Tech Stack Decisions: u6-template-check

U6 adds no new library. It uses the stack U2 set up and U3 and U4 extended (U2, U3 and U4 `tech-stack-decisions.md`).

Inputs: team.md Code Style and Testing Posture, U4 `tech-stack-decisions.md`, U6 `functional-spec.md` (Settled in the design), `contract-summary.md` (C1, C11), and `nfr-requirements-questions.md` (Q1 A, Q2 A).

| Concern | Decision | Source |
|---|---|---|
| Language and build | Java 21, Gradle 9.x; `TemplateChecker` and the table of what each layout kind needs in `core`, the three reader additions in `google`, the program and its task in `app` | C-T1; team.md; components.md; U6 functional-spec |
| Running the check | A Gradle `JavaExec` task, `checkTemplate`, in `app/build.gradle.kts`, with its own main class; `-PtemplateId` and `-PdevConfigDir` passed as system properties on that task alone, and the two no-dump JVM options of `:app:run` | U6 functional-spec; Q1 A; NFR9.3 |
| Dependency injection | Guice 7, constructor injection only, with the app's own modules; `core` uses only `jakarta.inject` annotations | C-T1; NFR14 |
| Reading the template | The Google Slides and Drive clients U2 already uses, behind `TemplateReaderPort` (`read`, and the new `viewersMayCopy`) | Contract C1, C11 |
| Measurement fonts | U3's `TextMeasurer.supports`, so the check and the layouts agree on which measurement fonts the app bundles (BR3.3) | U6 rules BR3.3 |
| Logging | SLF4J and Logback through U2's `AutoPptLogConfigurator`, which gains a file-name system property set only on the `checkTemplate` task, so the check writes `check-template.log` and `check-template.%i.log` in the logs folder; every line through the `Redactor` (Changed 2026-12-26, u6-template-check nfr-requirements, review-01) | NFR9.1, NFR9.5 |
| Tests | JUnit Jupiter 6.x and AssertJ; hand-written fakes in `testFixtures`; WireMock for the reader's new read; JaCoCo for the 80% floor on `core`; no mocking library | team.md; NFR13.1 |

## Requirements this stack meets

| ID | How | Check |
|---|---|---|
| NFR14.1 | No change to the build's Spotless check; Java 21 and Guice constructor injection only | The build fails on a Spotless violation |
| NFR15.1 | No new font file | `checkBundledFonts` |
| NFR16.1 | No new dependency; everything named above is free and already in the build | No lockfile gains a new library |

## Alternatives considered

- **A button in Settings, or a command-line option of the packaged app.** Rejected at Functional Design (Q1 A): a Gradle task keeps the check out of the app operators get.
- **The app's single-copy lock for the check too.** Not taken (Q1 A): the check only reads the app's files, so it can run beside the app; the lock stays the fall-back if Code Generation finds a problem (NFR11.1).
- **A measured time target.** Rejected (Q2 A): the read timeouts already end a slow check with a plain line.

## Sources

- [Q1 A] Running beside AutoPPT; no lock unless Code Generation finds a problem.
- [Q2 A] No time target.
- [scope] U2, U3 and U4 tech-stack decisions; team.md; U6 functional-spec.md.

## Assumptions & Open Questions

None.
