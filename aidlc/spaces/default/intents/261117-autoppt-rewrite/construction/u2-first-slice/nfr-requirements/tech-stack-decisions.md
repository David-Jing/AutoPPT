# Tech Stack Decisions: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). U2 creates the Gradle build that every later Unit adds to, so these choices hold for the whole app. This file stands alone: speed targets are in `performance-requirements.md`, and security in `security-requirements.md`.

Inputs: `requirements.md` (NFR4, NFR13 to NFR16), `team.md` (Code Style, Testing Posture, Deployment), `high-level-design.md` (D1, sections 9 and 9.1), `components.md` (the five modules and the ports), and `nfr-requirements-questions.md` (Q1 to Q3).

Each requirement carries its inception id with a sub-number.

## Language, build and modules

| Choice | Decision | Why |
|---|---|---|
| Language | Java 21 (LTS) | Design D1; Guice 7.0.0 runs on it with no warnings (design 9.1) |
| Build | Gradle 9.x with the Kotlin DSL, the wrapper pinned to one 9.x release, and a Java 21 toolchain | Design section 9; team.md |
| Modules | `core`, `google`, `esv`, `library`, `app`. `core` depends on none of the others; `google`, `esv` and `library` depend on `core`; `app` depends on all | Components.md ADR-001 (the one-way module direction) |
| UI | Swing with FlatLaf | Design D1 |
| Dependency injection | Guice 7.0.0, constructor injection only. `core` uses only `jakarta.inject` annotations | Constraint C-T1; design 9.1 |
| JSON and YAML | Jackson (with its YAML module), safe settings (security NFR9.14) | Design section 9 |
| Markdown | commonmark-java (used from U3 on; U2 reads only the hymn file front matter and blocks) | Design section 9 |
| HTTP | `java.net.http.HttpClient.sendAsync(...).get(limit)` for the ESV service, the shared library, the update check and the probe, with a connect timeout on the client, the same value in `HttpRequest.timeout`, and the request cancelled at the limit (performance NFR2.4 to NFR2.9). Google calls use the Google library's standard `NetHttpTransport`. Automatic redirects are off; the library archive's one redirect is followed by hand. TLS defaults (Changed 2026-12-06, standard HTTP transports) | Design section 9; HLD D27 |
| Archive | Apache Commons Compress, pinned in the version catalog: `TarArchiveInputStream` over the JDK's `GZIPInputStream` reads the library archive (security NFR9.18) (Changed 2026-12-06, simplification) | HLD D27: a maintained library instead of a hand-written reader |
| Google | The Google API clients for Slides and Drive, and the Google OAuth client library for the code exchange and token refresh only (with PKCE). The sign-in loopback is the app's own small server on the JDK's built-in HTTP server (`com.sun.net.httpserver`), not `google-oauth-client-jetty`'s receiver, so the app enforces the `state` check and the one-answer rule (security NFR9.10). No Jetty dependency. The Google clients use the Google library's standard `NetHttpTransport`, with connect and read timeouts set in the app's `HttpRequestInitializer` (Changed 2026-12-06, simplification) | Design section 9; review R-02; HLD D27 |
| Logging | SLF4J with Logback, one rolling file appender whose converter replaces known secret values (security NFR9.5), no console appender; `jul-to-slf4j` bridges `java.util.logging` into the same pipeline. The configuration is installed by a Logback `Configurator` registered as a service (`META-INF/services/ch.qos.logback.classic.spi.Configurator`), so it applies before the first logger exists (added 2026-12-05, review S-06; Changed 2026-12-06, simplification) | Design section 9; security NFR9.5 to NFR9.7 |
| Measuring font | TeX Gyre Adventor, bundled, loaded with `Font.createFont` | Design 9 and 7.4; NFR15 |

## Requirements this stack meets

| Id | Requirement | How it is checked |
|---|---|---|
| NFR4.1 | The code runs on Windows 10 and 11 (x64) and macOS 12 or later on Apple Silicon and Intel: no system-specific code except the app-data folder location and the macOS file modes, each behind one small class (Changed 2026-12-06, simplification). | The build and tests run on the three CI runners `windows-2025`, `macos-15` and `macos-15-intel` (team.md) |
| NFR13.1 | The build fails when line coverage on `core` is below 80% (JaCoCo). There is no floor on the other modules. | Lower a test and see the build fail |
| NFR13.2 | Network clients are tested against fakes, and no test calls a real service. Each adapter has a few representative tests: one successful request, its main credentials failure and one representative service failure (Changed 2026-12-06, simplification). | A test run with the network blocked passes |
| NFR13.3 | Tests are written first for the paginator and other pure logic in `core` (U2's thin `Paginator` and `PassageLayout` included), and after the code elsewhere (team.md). | Code review of the commit order in each topic branch |
| NFR14.1 | Spotless with google-java-format is enforced in the build, and the build fails on a violation. There is no Checkstyle. | Break the format and see the build fail |
| NFR15.1 | The only bundled font is TeX Gyre Adventor, and its licence file ships next to it. U2 bundles it; the zip check is U7's. | A build check lists the font files |
| NFR16.1 | Every library is free and open source, and every service is free. | A dependency list in the build report |

## Library versions (Q2)

- Every direct dependency is pinned to an exact version in one Gradle version catalog, `gradle/libs.versions.toml`.
- Guice is pinned at 7.0.0. Every other library, Apache Commons Compress included, uses its newest stable release that supports Java 21 on the day it is added (Changed 2026-12-06, simplification).
- **Gradle dependency locking** is on, so the full set of versions, including transitive ones, is written to lock files that are checked in. A build with a different set fails.
- An upgrade is a deliberate change: change the catalog, refresh the lock files, run the full build.

## Test tools (Q3)

| Tool | Use |
|---|---|
| JUnit Jupiter (6.x, the line after JUnit 5, as pinned in the version catalog; noted 2026-12-05 from the U2 design review's build-stack check) | Every test |
| AssertJ | Assertions |
| No mocking library | Every port has a hand-written fake that behaves as the contract C1, C2 and C11 tables say. Fakes live in each module's `testFixtures` source set and are shared with the modules that use them |
| JaCoCo | Coverage, with the 80% line rule on `core` only |
| WireMock | A few representative tests per HTTP adapter in `google`, `esv` and `library`: one successful request, its main credentials failure and one representative service failure (NFR13.2). No matrix of every error reply, no delayed replies and no size cases (Changed 2026-12-06, simplification) |
| View models | Tested without Swing, against fakes of the ports they use: the successful transition and one failure that keeps what was typed (Changed 2026-12-06, simplification) |

## Build checks

`./gradlew build` (the recorded verification command) runs, for every module: compile, Spotless check, tests, JaCoCo with the `core` rule, and the dependency lock check. It does not call any real service. There are no source-scan tests: rules such as "only `SecretStore` writes `secrets.json`" (security NFR9.3) are checked by code review (Changed 2026-12-06, simplification).

## Sources

- [Q1] The stack from design D1, sections 9 and 9.1, team.md and constraint C-T1.
- [Q2] One version catalog, exact versions, dependency lock files, Guice 7.0.0.
- [Q3] JUnit 5, AssertJ, hand-written fakes, JaCoCo and WireMock.
- [review R-02, R-03 of iteration 1] The app's own loopback server and the logging bridge, as the developer decided.
- [simplification 2026-12-06] The developer's approved simplification (HLD D27): `NetHttpTransport` for Google, plain `java.net.http` elsewhere, Apache Commons Compress for the archive, a few representative adapter tests, no source scans.
- [scope] Module names and the module direction from `components.md`.

## Assumptions & Open Questions

- [assumption] WireMock is used in-process from the tests (no separate server), so tests need no setup beyond the build.
- [assumption] The exact Gradle 9.x release and every library version except Guice are chosen on the day they are added, as Q2 says. They are recorded in the version catalog and the lock files, not here.
- None otherwise.
