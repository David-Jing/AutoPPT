# Infrastructure Design Questions: u6-template-check

Unit U6 (kind `library`) is the developer-only Check template command, the Gradle task `./gradlew :app:checkTemplate -PtemplateId=<id>`. It has no server, no cloud resource and nothing operators get, so this stage writes only `cicd-pipeline.md` (how U6's code is built and checked) and `traceability.json`. Inputs: U6's NFR Design (`security-design.md`, `logical-components.md`), `functional-spec.md`, `components.md`, `contract-summary.md`, U2's and U4's `cicd-pipeline.md`, team.md (Deployment, Testing Posture), today's `.github/workflows/build.yml` and `app/build.gradle.kts`.

Your documents already answer everything this stage needs, so there is one question: confirm the list below.

## Q1. What your documents already answer

1. **No new workflow and no change to it.** U6's code is built and checked by the existing `.github/workflows/build.yml`: on every push to `main`, on `windows-2025`, `macos-15` and `macos-15-intel`, with Java 21, each running `./gradlew build`; all three must pass. U6 adds no workflow, runner, step or secret. Source: U2 and U4 `cicd-pipeline.md`; team.md Deployment.
2. **What `./gradlew build` checks for U6.** The dependency lock check (no lockfile changes, since U6 adds no library), compile, Spotless, the tests, the 80% line-coverage floor on `core` (which `TemplateChecker` counts toward) and the bundled-font check. Source: U6 `tech-stack-decisions.md`; NFR13.1, NFR14.1, NFR16.1.
3. **The check itself never runs in CI.** `checkTemplate` is a separate task that `./gradlew build` does not run, since it needs your real Google sign-in and a real template. CI runs only its tests, which use the fakes and WireMock with no real Google call, in a temporary app-data folder. Source: U6 security-design D3; team.md Testing Posture.
4. **Operators cannot run the check.** The task and its main class live in the project's `app` module. The release zips (U7) may carry that class inside the app, but their launcher starts only the app's own main class, and the task exists only in the project, so operators never get a way to run the check. Source: U6 functional-spec (Settled in the design); BR5.6.
5. **No cloud and no new Google set-up.** The check uses the setup file and the Google sign-in AutoPPT already saved on this computer, and the Drive and Slides access the app already asks for; the Google project and the setup file do not change. Source: U6 security-design S4, S6; contract C11.
6. **Monitoring is the local log only.** The check writes `check-template.log` beside `autoppt.log` in the logs folder; nothing is sent anywhere. Source: U6 security-design S5; NFR10.1.
7. **Your manual run.** Before each template swap you run the check once on the real template copy (NFR13.1); release and rollback stay U7's. Source: U6 security-requirements NFR13.1; team.md Deployment.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A. David's words: "All correct"

## Consolidated Summary Confirmation

- Q1 A: no new workflow, runner, step or secret; the existing `build.yml` builds and checks U6 on the three runners with `./gradlew build`, with no lockfile changes and `TemplateChecker` under the `core` coverage floor; `checkTemplate` never runs in CI, only its tests against fakes and WireMock; operators cannot run the check; no cloud and no change to the Google project or the setup file; monitoring is the local `check-template.log` only; you run the check once by hand on the real template copy before each template swap, and release and rollback stay U7's.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
