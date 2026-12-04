# Infrastructure Design Questions: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). Inputs: U2's `performance-design.md`, `security-design.md` and `logical-components.md` (NFR Design), `tech-stack-decisions.md` (NFR Requirements), `functional-spec.md` (Functional Design), `components.md`, `contract-summary.md`, and `team.md` (Deployment).

AutoPPT is a desktop app with no server of its own, so this stage is small. For U2 it writes `infrastructure-specification.md` (what runs where: the user's computer, the Google project, the hosted services, the build runners), `monitoring-design.md` (how the developer sees problems without any remote telemetry), `cicd-pipeline.md` (the build workflow U2 creates) and `traceability.json`. The release workflow (tag, zips, draft release) is U7's and is only named here.

Please answer by editing this file: write the letter after each `[Answer]:`.

## Q1. What your documents already answer

Each line is the point, the answer, and where it comes from.

- **No cloud hosting.** The app runs only on the operator's computer. There is no installer, no code signing and no server. Source: team.md Deployment, C-T3, C-T4.
- **Where data lives.** `secrets.json`, the settings, the library cache and the logs are in the owner-only app-data folder; the slides are in the user's Google Drive; hymns and configuration are in the shared library service (AutoPPTData). Source: security-design S1, components.md.
- **Outside services.** Google Slides and Drive, the ESV service, the shared library service, the update check and the connectivity endpoint, each at a fixed HTTPS address, all free. Source: security-design S5, NFR16.1.
- **CI.** GitHub Actions on Windows x64, macOS Apple Silicon and macOS Intel runners, Java 21 and Gradle 9.x; every push to `main` runs build and tests. Source: team.md Deployment, NFR4.1.
- **What the build runs.** `./gradlew build`: compile, Spotless check, tests, JaCoCo with the 80% rule on `core`, and the dependency lock check, with no real service called. Source: tech-stack-decisions "Build checks", NFR13.2.
- **Release.** A pushed version tag builds the zips and a draft release that is published by hand; rollback is marking an earlier release as latest. This is U7's work. Source: team.md Deployment.
- **Logs.** One rolling file `logs/autoppt.log` (5 x 1 MB), redacted, with per-step start-up timing. Source: security-design S3, performance-design.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Pipeline] How is the build workflow set up?

Context: U2 creates the first workflow, and every later Unit relies on it. Topic branches merge by squash (team.md), so a check before the merge is useful.

A. One workflow file, `.github/workflows/build.yml`, run on every push to `main`, on pull requests to `main`, and by hand. A matrix of three runners (Windows x64, macOS Apple Silicon, macOS Intel; the exact runner labels are checked when the file is written), each with Temurin Java 21 through `actions/setup-java` and Gradle through `gradle/actions/setup-gradle` (which also checks the Gradle wrapper and caches downloads). Each runs `./gradlew build` and, when it fails, uploads the test and coverage reports. All three must pass; one failing runner does not cancel the others. (Recommended: the same command the developer runs locally, on every system the app supports, with a check before each squash merge.)
B. The same, but only on pushes to `main`. Fewer runs, but a broken topic branch is found only after the merge.
C. One Linux runner only. Fastest, but the Windows and macOS file-permission code (S1) would never be tested in CI.
X. Other (please specify)

[Answer]: A

## Q3. [DevSecOps] How is the workflow kept safe?

Context: the build needs no secrets, because every test uses fakes (NFR13.2). Third-party actions run with the workflow's permissions.

A. The workflow has `permissions: contents: read` only and uses no repository secrets. Every action is pinned to a full commit SHA with its version in a comment, and Dependabot proposes updates for the actions only (library upgrades stay deliberate, as tech-stack-decisions Q2 says). Pull requests from forks get no secrets (the GitHub default). (Recommended: least privilege, and a changed action cannot slip in unseen.)
B. Pin actions to their major version tags (for example `@v4`). Simpler to read, but a tag can be moved.
X. Other (please specify)

[Answer]: A

## Q4. [Operations] How does the developer see problems in use?

Context: the app has no server and sends no data except to the services it uses. Operators are a few people at one church.

A. No remote telemetry and no crash reporting service. The sources are the local log file, the "Copy details for support" text (error code, failure kind, class names, no secrets), and the start-up timing lines, which the operator sends to the developer when asked. CI status on GitHub covers the build. `monitoring-design.md` lists what to look for in a log (each error code, slow start-up steps over budget, retries) instead of alerts and dashboards. (Recommended: nothing leaves the operator's computer, and it costs nothing.)
B. Add a free crash-reporting service. Problems are seen sooner, but data about the operator's computer leaves it, and the redaction would have to cover a second path.
X. Other (please specify)

[Answer]: A

## Q5. [Platform] How is the Google project set up for the first slice?

Context: the Google client ID and secret come from the setup file (components.md SecretStore). The scopes are `presentations` and `drive` (security-design S4); `drive` is a restricted scope, and spike S3 (U1) checks Google's verification path. A Google project in "Testing" status issues refresh tokens that stop working after 7 days.

A. The developer's own free Google Cloud project with the Slides and Drive APIs on and one OAuth client of type "Desktop app". For the first slice the consent screen stays in "Testing", with the developer and the operators added as test users; a refresh token that stops working after 7 days is handled as a normal sign-in failure (the wizard asks to sign in again). Moving to "In production" and verification is decided by S3 in U1. The steps are written down in `docs/google-setup.md` in the app repo, and the client ID and secret are never put in the repo or CI. (Recommended: the slice can run now, and the verification question stays with the spike that owns it.)
B. Move the project to "In production" now, unverified. Refresh tokens last longer, but users see Google's "unverified app" warning and a 100-user cap applies.
X. Other (please specify)

[Answer]: B — this matches the approved design (high-level-design.md section 10, decision D10): the developer's own free Google Cloud project with the Slides and Drive APIs and one Desktop OAuth client, consent screen External and set to In production without verification (one-time unverified-app warning, 100-user lifetime cap, well above fewer than 10 users), so refresh tokens do not expire after 7 days. Spike S3 confirms this; if it fails, the documented drive.file plus Google Picker fallback applies. The steps go in docs/google-setup.md; the client ID and secret are never in the repo or CI.

## Consolidated Summary Confirmation

- Q1 A: no cloud hosting; data in the owner-only app-data folder, Google Drive and the shared library; fixed HTTPS services; GitHub Actions on three runners; `./gradlew build` with no real service; release and rollback are U7's; one redacted rolling log.
- Q2 A: one `.github/workflows/build.yml` on push and pull request to `main` and by hand, a three-runner matrix (Windows x64, macOS Apple Silicon, macOS Intel) with Temurin 21 and `gradle/actions/setup-gradle`, `./gradlew build`, reports uploaded on failure, all three must pass, no fail-fast.
- Q3 A: `permissions: contents: read`, no repository secrets, actions pinned to full commit SHAs, Dependabot for actions only.
- Q4 A: no remote telemetry or crash service; the local log, "Copy details for support" and start-up timing lines, plus CI status; `monitoring-design.md` lists what to look for in a log.
- Q5 B: the developer's own free Google Cloud project, Slides and Drive APIs, one Desktop OAuth client, consent screen External and In production without verification (one-time unverified-app warning, 100-user cap), so refresh tokens do not expire after 7 days (design D10). S3 confirms it; if it fails, the `drive.file` plus Google Picker fallback applies. Steps in `docs/google-setup.md`; client ID and secret never in the repo or CI.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
