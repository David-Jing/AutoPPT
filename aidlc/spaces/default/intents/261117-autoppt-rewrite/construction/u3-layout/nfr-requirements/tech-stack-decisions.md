# Tech Stack Decisions: u3-layout

U3 adds no language, framework, service or bundled font; its one new library dependency is commonmark-java in `core` (Changed 2026-12-12, u3-layout nfr-requirements). It builds on the stack U2 already set (`construction/u2-first-slice/nfr-requirements/tech-stack-decisions.md`) and confirmed in `nfr-requirements-questions.md` Q1 (2026-12-12).

| Concern | Decision | Source |
|---|---|---|
| Language and build | Java 21, Gradle 9.x; U3's code is in the `core` module | Constraint C-T1; team.md |
| Dependency injection | Guice 7, constructor injection only; `core` uses only `jakarta.inject` annotations | C-T1; NFR14 |
| Markdown | commonmark-java 0.33.0, already in `gradle/libs.versions.toml` but not yet used by any module; U3 adds it as a new `implementation` dependency of `core`, and Code Generation updates `core/gradle.lockfile`. `TextBlockLayout` uses it for bold, italic, bullet and numbered lists, line breaks and links (Changed 2026-12-12, u3-layout nfr-requirements) | Design section 9; FR9.2 |
| Sentence boundaries | The JDK's `java.text.BreakIterator.getSentenceInstance(Locale.ENGLISH)`, as it is | Functional design Q13 B; BR5.1 |
| Capital titles | `String.toUpperCase(Locale.ROOT)`, so the computer's language setting never changes the result | BR6.1 |
| Text measurement | The existing `TextMeasurer` with the bundled TeX Gyre Adventor, the font chosen from `fonts.yaml`, kerning on | NFR15; design 7.4 |
| Random hymn backgrounds | A `java.util.random.RandomGenerator` passed to `HymnLayout`: the `RunFactory` provider in `AppModule`, which builds the layouts with `new` for each run, makes a new unseeded generator for each run and passes it in; tests pass a seeded one (Changed 2026-12-12, u3-layout nfr-requirements: was "given through Guice", which would share one generator across runs) | Q5 A; BR4.6 |
| Logging | SLF4J, as U2 set up; U3 logs only structure and keys (security NFR9.2) | Q4 A |
| Tests | JUnit Jupiter 6.x, as pinned in the version catalog, and AssertJ, as U2 uses, written test-first for every U3 rule; no new test library (Changed 2026-12-12, u3-layout nfr-requirements: was "JUnit 5") | team.md; NFR13 |

## Requirements this stack meets

| ID | How | Check |
|---|---|---|
| NFR13.1 | All U3 code is in `core`, under its 80% line-coverage floor | The build's coverage check |
| NFR14.1 | No change to the build's Spotless check | The build fails on a Spotless violation |
| NFR15.1 | No new font file | `checkBundledFonts` |
| NFR16.1 | commonmark-java and the JDK are free; commonmark-java is the one new `core` dependency (Changed 2026-12-12, u3-layout nfr-requirements) | The only new dependency in `core`'s lockfile is commonmark-java, and it is free |

## Alternatives considered

- **A library for sentence splitting** (for example an NLP sentence detector). Rejected: the developer chose the JDK's `BreakIterator` (Q13 B), and a new library would add size and a licence to check for no gain.
- **A seeded random source fixed per service, so Try again repeats the backgrounds.** Rejected: the developer chose a fresh pick on every run (Q16 A); the generator made for each run keeps that behaviour and still lets tests pass a seeded one (Q5 A; Changed 2026-12-12, u3-layout nfr-requirements).
