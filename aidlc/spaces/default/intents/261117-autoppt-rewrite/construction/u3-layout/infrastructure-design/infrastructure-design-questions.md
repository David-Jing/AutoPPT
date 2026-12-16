# Infrastructure Design Questions: u3-layout

Unit U3 `u3-layout` (kind `library`) is pure layout logic in the `core` module. It has no server, no cloud resource and no screen, so for this kind the stage writes only `cicd-pipeline.md` (how U3's code is built and checked) and `traceability.json`. Inputs: U3's `security-design.md` and `logical-components.md` (NFR Design), `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `functional-spec.md` (Functional Design), `components.md`, `contract-summary.md`, U2's `cicd-pipeline.md`, `team.md` (Testing Posture, Deployment) and today's `.github/workflows/build.yml`.

Your documents and today's build already settle everything this stage covers, so there is one question: please check the list.

Please answer by editing this file: write the letter after the `[Answer]:`.

## Q1. What your documents already answer

Each line is the point, the answer, and where it comes from.

1. **No new workflow and no change to it.** U3's code is built and checked by U2's existing `.github/workflows/build.yml`: on every push and pull request to `main` and by hand, on the three runners `windows-2025`, `macos-15` and `macos-15-intel`, with Temurin Java 21, each running `./gradlew build`, all three must pass. U3 adds no workflow, no runner, no step and no secret. Source: U2 cicd-pipeline.md "The build workflow"; team.md Deployment.
2. **What `./gradlew build` checks for U3.** The dependency lock check (with `core/gradle.lockfile` updated for commonmark-java 0.33.0), compile, Spotless with google-java-format, the tests, the 80% line-coverage floor on `core` (JaCoCo), and the bundled-font check, which passes with no new font. Source: U3 security-design.md D7, D8; NFR14.1, NFR15.1, NFR16.1; core/build.gradle.kts.
3. **Text measurement on every system.** `core`'s layout tests run on all three runners, so the same expected line breaks on each show that measurement agrees across Windows and both kinds of Mac; `TextMeasurer` already measures with a fixed setting (anti-aliased, fractional widths) that does not depend on the screen. Source: U3 security-requirements.md NFR4 note; TextMeasurer.java.
4. **The long-layout test.** The 100-slide service test has its own 60-second JUnit timeout as a guard against a loop, well inside the job's 30-minute limit; it is not a speed target. Source: U3 security-design.md D5; NFR13.4.
5. **No real service in CI.** U3's tests call no network service; the `google` writer tests (the speaker note, bullets last, title size, top shift) check the recorded Google requests against fakes, as U2's writer tests do. Source: U3 security-design.md "How `SlideWriter` writes D6"; team.md Testing Posture.
6. **Verification command.** The recorded command for this work, `./gradlew build`, is the same command CI runs, so the U3 checkpoint's check and CI agree. Source: aidlc-state.md Construction Verification Command.
7. **Release and rollback** (a pushed version tag builds the zips and a draft release, published by hand; rollback is marking an earlier release as latest) are U7's and are not changed by U3. Source: team.md Deployment.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- **Q1 A, no new workflow.** U3's code is built and checked by U2's existing `.github/workflows/build.yml` (push and pull request to `main` and by hand; `windows-2025`, `macos-15`, `macos-15-intel`; Temurin Java 21; `./gradlew build`; all three must pass). U3 adds no workflow, runner, step or secret.
- **Q1 A, what the build checks for U3.** The dependency lock check (with `core/gradle.lockfile` updated for commonmark-java 0.33.0), compile, Spotless, the tests, the 80% line floor on `core` and the bundled-font check, which passes with no new font.
- **Q1 A, measurement on every system.** `core`'s layout tests run on all three runners; `TextMeasurer` already measures with a fixed setting that does not depend on the screen.
- **Q1 A, the long-layout test.** The 100-slide test has its own 60-second timeout as a guard against a loop, inside the job's 30-minute limit; it is not a speed target.
- **Q1 A, no real service in CI.** U3's tests call no network service; the `google` writer tests check the recorded Google requests against fakes.
- **Q1 A, verification command.** `./gradlew build` is both the recorded verification command and what CI runs.
- **Q1 A, release and rollback** stay U7's and are not changed by U3.
- **Files this stage writes:** `cicd-pipeline.md` and `traceability.json`, because U3's kind is `library`.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
