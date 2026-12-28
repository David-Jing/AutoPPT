# CI/CD Pipeline: u6-template-check

U6 adds no workflow, runner, step or secret (`infrastructure-design-questions.md` Q1 A, David's "All correct"). Its code is built and checked by U2's existing `.github/workflows/build.yml`, and released inside the app by U7's release work. The Check template command itself is run only by the developer, by hand, from the project.

Inputs: U6 `security-design.md` (S1 to S7, D1 to D4) and `logical-components.md`, `functional-spec.md`, `components.md`, `contract-summary.md`, U2 and U4 `cicd-pipeline.md`, team.md (Deployment, Testing Posture), today's `.github/workflows/build.yml` and `app/build.gradle.kts`, and `infrastructure-design-questions.md` (Q1 A). U6 is a `library` Unit, so it has no `performance-design.md`: its performance part (no time target, the reader's timeouts) is security-design D2 and needs nothing in CI.

## The build workflow (unchanged)

On every push to `main`, `build.yml` runs on `windows-2025`, `macos-15` and `macos-15-intel` with Java 21, each running `./gradlew build`. All three must pass.

## Stages and gates for U6

| Stage (inside `./gradlew build`) | What it checks for U6 | Gate |
|---|---|---|
| Dependency lock check | No lockfile changes: U6 adds no library | Fails on any unlocked change (NFR16.1) |
| Compile | `core`, `google` and `app` with U6's new and changed classes, and the new `checkTemplate` task definition in `app/build.gradle.kts` | Fails on an error |
| Spotless | google-java-format on every U6 file | Fails on a violation (NFR14.1) |
| Tests | U6's tests (below) | Fails on any failure |
| Coverage | 80% line coverage on `core`, which now includes `TemplateChecker` and the table of what each layout kind needs | Fails below 80% (NFR13.1) |
| Font check | `checkBundledFonts`; U6 adds no font | Fails on a new font file (NFR15.1) |

`checkTemplate` is not a dependency of `build` or `check`, so CI never runs it: it needs a real Google sign-in and a real template.

## U6's tests on the runners

- **`core`, test-first.** `TemplateChecker`'s rules (BR1.1 to BR4.2, BR5.4) against built template and configuration values; no I/O.
- **`google`, WireMock.** `viewersMayCopy` sends only the Drive `files.get` request; `PresentationReading` reads `anchor` and `cellPlaceholders`; existing reader tests unchanged.
- **`app`, against fakes.** The three program tests of security-design D3: no secret value or slide text in the report, the log or standard error (with one `java.util.logging` line); the temporary app-data folder whose files stay unchanged; the log file names with and without `autoppt.log.fileName`. They run with the `test` task's existing `autoppt.log.dir` (the build folder) and `java.awt.headless=true`, so no test writes into the user's app-data folder or opens a window. They call the program's run method and check its exit code, never `System.exit`.
- **Wording.** U2's existing wording test covers U6's new message keys; D4 adds the search for "deck".

## Verification command

The recorded Construction Verification Command, `./gradlew build`, is the same command CI runs, so U6's checkpoint check and CI agree.

## The developer's manual run

Before each template swap the developer runs `./gradlew :app:checkTemplate -PtemplateId=<the copy's id>` once on the real template copy, with AutoPPT set up and signed in on that computer (NFR13.1, functional-spec W1). Exit code 0 means passed; 1, problems found; 2, could not run (D1).

## Deployment, environments and rollback

Not changed by U6. A pushed version tag builds the zipped app for each platform and a draft release, which the developer publishes by hand; rollback marks an earlier release as latest (team.md Deployment; U7). The release zips start only the app's own main class, and the `checkTemplate` task exists only in the project, so operators cannot run the check (BR5.6).

## Secrets in CI

None. No U6 test needs a key, and the workflow has read-only repository permission and no secrets.

## Sources

- [Q1 A] No new workflow, runner, step or secret; the check never runs in CI; operators cannot run it; no cloud; local log only; the manual run.
- [scope] U6 NFR Design; U2 and U4 CI/CD pipelines; `build.yml`; `app/build.gradle.kts`; team.md.

## Assumptions & Open Questions

None.
