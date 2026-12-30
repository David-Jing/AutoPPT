# Tech Stack Decisions: u5-hymns-and-sharing

The app adds no new library in U5. It uses the stack U2 set up and U3 and U4 extended (U2, U3 and U4 `tech-stack-decisions.md`). The one-time migration tool adds two developer-only libraries that never reach the app zip.

Inputs: team.md Code Style and Testing Posture, U2 and U4 `tech-stack-decisions.md`, U5 `functional-spec.md` (W9, M1 to M8), `contract-summary.md` (C6, C11), `gradle/libs.versions.toml`, and `nfr-requirements-questions.md` (Q1 A and the "Decided without asking" list, confirmed "Looks correct").

| Concern | Decision | Source |
|---|---|---|
| Language and build | Java 21, Gradle 9.x; U5's rules (`ShareHymn`, `ReloadAllHymns`, the id rule, the local edit in `ServiceBuilder`) are in `core`, `HymnStore` and the `LibrarySync` additions in `library`, the screens and the migration task in `app` | C-T1; team.md; components.md |
| UI | Swing with FlatLaf Light and Dark; the new lines use the theme's colours, and the dot and icons are painted as U4's are | Design D1; Q1 A |
| Dependency injection | Guice 7, constructor injection only; `core` uses only `jakarta.inject` annotations | C-T1; NFR14 |
| Hymn front matter | Jackson YAML (`jackson-dataformat-yaml`), already in the build, writing the front matter from an ordered tree so unknown keys keep their order | Contract C6; NFR12.1; Q1 A |
| Shared-library writes | The JDK's `java.net.http.HttpClient`, as U2's `LibrarySync` uses, for the file service's create, update and delete calls with a 30-second limit | Contract C11; NFR3.1; Q1 A |
| Reload all hymns | U2's full download in `LibrarySync` (Apache Commons Compress, already in the build) | Contract C1; NFR3.2 |
| Migration: reading PPTs | Apache POI (`poi-ooxml`, Apache 2.0), reading each slide's title and text in the PPTs FR8.1 names (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A) | FR8.1, FR8.3, FR8.4; "Decided without asking" |
| Migration: the legacy database | The SQLite JDBC driver (`org.xerial:sqlite-jdbc`, Apache 2.0), reading `HymnDatabase.db` read-only | FR8.5; "Decided without asking" |
| Where the migration libraries live | A developer-only source set and configuration in `app`, used only by the `migrateHymns` task, like Check template; the app's runtime classpath and its zip do not include them | NFR15, NFR16; "Decided without asking" |
| Logging | SLF4J through U2's set-up, with the U5 rules of security NFR9.2 | Q1 A |
| Tests | JUnit Jupiter 6.x and AssertJ; hand-written fakes in `testFixtures`; WireMock for `HymnStore` (already in the build); JaCoCo for the 80% floor on `core`; a small sample archive of three Sunday folders and a tiny SQLite file as test resources for the migration; no mocking library | team.md; U2 test tools; NFR13.1, NFR13.2 |

## Requirements this stack meets

| ID | How | Check |
|---|---|---|
| NFR14.1 | No change to the build's Spotless check; Java 21 and Guice constructor injection only | The build fails on a Spotless violation |
| NFR15.1 | No new font file, and no new file in the app zip from the migration libraries | `checkBundledFonts`, and Gradle's dependency list of the app's runtime classpath shows no POI or SQLite library; U7's licence and dependency check re-checks the app image later (Changed 2026-12-29, u5 nfr-requirements review-01 minors) |
| NFR16.1 | Every library named above is free (Apache 2.0, MIT or the JDK); the app's runtime gains no new library | The app's runtime dependency list is unchanged; the two migration libraries appear only in the developer-only configuration |

## Alternatives considered

- **Reading the PPTs as zipped XML by hand.** Rejected: POI already handles the slide, text and paragraph structure the migration's block rule (M3) depends on, and it runs only on the developer's Mac.
- **Exporting the legacy database to text by hand first.** Rejected: the SQLite driver reads it directly, so the fallback (M6) needs no manual step.
- **A Git library for saves.** Rejected (design §8.3): one file-service call per save is enough, and no git tooling is needed.
- **Putting the migration in its own Gradle module.** Rejected: a developer-only source set in `app`, like Check template, is less build set-up and keeps the libraries out of the app the same way.

## Sources

- [Q1 A] The stack and test tools stand; the app adds no new library.
- "Decided without asking" in `nfr-requirements-questions.md`: the migration's libraries in a developer-only part of the build; the test split.
- [scope] U2, U3 and U4 tech-stack decisions; team.md; `gradle/libs.versions.toml`.

## Assumptions & Open Questions

- [assumption] The current releases of `poi-ooxml` and `sqlite-jdbc` support Java 21; their versions are pinned in `gradle/libs.versions.toml` in Code Generation.
- None otherwise.
