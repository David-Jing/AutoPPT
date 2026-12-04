# NFR Requirements Questions: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). Inputs: `functional-spec.md` and `frontend-components.md` (U2's Functional Design), `requirements.md` (NFR1 to NFR18), `contract-summary.md` (C1 to C11, the time limits and failure kinds), `team.md`, and `high-level-design.md` sections 9 and 10.

This stage sets the measurable non-functional targets U2 must meet and records the technology choices it is built with. For a `ui` Unit it writes `performance-requirements.md`, `security-requirements.md`, `tech-stack-decisions.md` and `traceability.json`. Scalability, reliability and observability files are for `service` Units only; their points that apply to U2 go in these three files.

Please answer by editing this file: write the letter after each `[Answer]:`.

## Q1. What your documents already answer

Each line is the point, the answer, and where it comes from.

- **Start-up speed.** The main window opens within 10 seconds when every check answers normally. Source: NFR2.
- **Library speed.** A refresh of changed files takes at most 5 seconds; a first full download of 500 hymns at most 30 seconds (target), with 60 seconds as the failure limit. Source: NFR3 and contract C1.
- **Time limits for each call.** 5 s for the probe, the refresh and the update check; 10 s for an ESV call and the key and token checks; 30 s for each Google call; 5 minutes for sign-in. Source: contract C1.
- **Secrets.** Stored only in `secrets.json`, readable only by the user (0600 on macOS, an access list limited to the current user on Windows), no system keychain, written by temporary file then rename, and never in the log or support text. Source: NFR9, NFR11, FR2.5, FR15.4, design D25.
- **Network use.** Data goes only to Google, the shared library, the ESV service and the update check. No remote logging and no cloud hosting. Source: NFR10.
- **Google sign-in.** A Desktop OAuth client with a loopback redirect on `127.0.0.1`, scopes `presentations` and `drive`, the app set to In production without verification. Source: high-level-design.md section 10.
- **Keyboard and contrast.** Every screen is usable by keyboard alone, and text contrast is at least 4.5:1. Source: NFR8.
- **Stack.** Java 21, Gradle 9.x with the wrapper and a Java 21 toolchain, Swing with FlatLaf, Guice 7 with constructor injection only, Jackson for JSON and YAML, commonmark-java, SLF4J with Logback writing to a file only, `java.net.http`, the Google API clients for Slides and Drive, and `google-oauth-client-jetty`. Modules `core`, `google`, `esv`, `library`, `app`. Spotless with google-java-format; no Checkstyle. Source: design D1, section 9 and 9.1, team.md, constraint C-T1.
- **Tests.** An 80% line-coverage floor on `core`, network clients against fakes. Source: NFR13 and team.md.
- **Free only.** Only free services, libraries and fonts. Source: NFR16.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Architect] How are library versions chosen and kept?

Context: the build needs exact versions of FlatLaf, Guice, Jackson, the Google API clients, Logback and the test libraries. Guice 7.0.0 was tested on Java 21 with no warnings (design section 9.1). The release build (U7) must be repeatable.

A. Pin every direct dependency to an exact version in one Gradle version catalog (`gradle/libs.versions.toml`), with Guice at 7.0.0 and the newest stable release of each other library that supports Java 21 on the day U2's code is generated. Turn on Gradle dependency locking so the full set of versions is written to lock files and checked in. Upgrades are a deliberate change. (Recommended: one place to see versions, a repeatable build, and no surprise upgrades.)
B. Pin direct dependencies in the version catalog, without lock files. Simpler, but a transitive library can change between two builds.
C. Use version ranges (for example "latest 2.x"). Least upkeep, but a build can break without any change in the code.
X. Other (please specify)

[Answer]: A

## Q3. [Architect] Which test tools does U2 use?

Context: tests are written first for the pure logic in `core` and after the code elsewhere. Network clients are tested against fakes, the coverage floor is 80% on `core`, and the build fails below it (NFR13). Swing screens must be testable through their view models without a window.

A. JUnit 5 (Jupiter) for every test, AssertJ for assertions, no mocking library (hand-written fakes for every port, kept in each module's test sources and shared through a `testFixtures` source set), JaCoCo for coverage with the 80% line rule on `core` only, and the WireMock library to test the HTTP adapters in `google`, `esv` and `library` against recorded replies of contract C11. View models are tested without Swing. (Recommended: fakes match the contract tables exactly, and no real service is called in a test.)
B. As A, but with Mockito for the fakes. Less code for fakes, but a mock follows the test's expectations rather than the contract tables, so a fake can drift from the real service.
C. Only unit tests in `core`, and no tests for the adapters. Fewer tests, but the error mapping of C11 (which reply becomes which failure kind) would be untested.
X. Other (please specify)

[Answer]: A

## Q4. [DevSecOps] How is Google sign-in protected on the loopback?

Context: sign-in opens the system browser and waits for Google to send the user back to a small web server the app runs on `127.0.0.1` (design section 10). Another program on the same computer could try to send a forged answer to that address. The OAuth client secret of a Desktop client is not really secret, because it ships inside the app's setup file.

A. Use PKCE (a one-time code challenge, method S256) and a random `state` value for every sign-in, bind the loopback server only to `127.0.0.1` on a random free port, accept exactly one answer whose `state` matches, then close the server at once. The page shown in the browser after sign-in says only "You can close this window and return to AutoPPT." (Recommended: it is Google's recommended practice for desktop apps, and a forged answer is refused.)
B. Use the client library's default loopback flow with a fixed port and no PKCE. Simpler, but a fixed port can clash with another program, and without PKCE a stolen code can be exchanged.
X. Other (please specify)

[Answer]: A

## Q5. [DevSecOps] What is logged, and at what level?

Context: the log is a rolling local file (5 files of 1 MB) in the app-data folder and is never sent anywhere (FR15.1). Everything passes through the redactor first (FR15.4). It helps the developer when an operator sends support details. Passage text must never be logged.

A. INFO by default: start-up steps and their timing, each port call's name, result kind and duration, run start and end with the row results, and every failure with its error code and stack trace. No request or reply bodies, no passage or hymn text, no file contents and no names from the schedule. DEBUG can be turned on by the developer with a setting in `settings.json`, and still goes through the redactor and still omits bodies and text. (Recommended: enough to diagnose a problem from support details, with nothing private in the file.)
B. WARN and ERROR only. Smaller files, but a support report would show failures without the steps that led to them.
C. DEBUG with full request and reply bodies, after redaction. Most detail, but passage text would be logged, which FR5.11 and FR15.4 forbid.
X. Other (please specify)

[Answer]: A, with a tweak: DEBUG is switched on by a JVM system property or environment variable for the developer, not by a control in the UI (the UI shows no technical terms).

## Q6. [Architect] How is the 10-second start-up split?

Context: NFR2 gives 10 seconds for all start-up steps when each check answers normally. The time limits are failure limits (5 s probe, 5 s update check, 5 s refresh), so in the normal case each step must be much faster than its limit. U2 has to measure this to show NFR2 is met.

A. A budget for the normal case on a home connection: the single-copy lock and the window under 1 second, the probe under 1 second, the update check under 1 second, the refresh of changed files under 3 seconds, loading the keys and the configuration under 1 second, and opening the window under 1 second, so about 8 seconds in all with 2 seconds to spare. Each step's duration is written to the log at INFO (Q5), and a test with fakes checks that the code adds no more than 1 second beyond the fake replies. (Recommended: each step has a target that the log can confirm, and the total stays within NFR2.)
B. Only the total: 10 seconds, measured by hand on each operating system. Simpler, but a slow step is hard to find.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
