# Infrastructure Specification: u2-first-slice

Unit U2 `u2-first-slice` (kind `ui`, the walking skeleton). AutoPPT is a desktop app with no server of its own, no installer, no code signing and no cloud hosting (team.md Deployment, C-T3, C-T4). This file says what runs where for U2: the operator's computer, the developer's Google Cloud project, the hosted services the app calls, and the build runners. The build workflow is in `cicd-pipeline.md`, and how problems are seen is in `monitoring-design.md`.

Inputs: U2's `performance-design.md`, `security-design.md` and `logical-components.md` (NFR Design), `tech-stack-decisions.md`, `functional-spec.md`, `components.md`, `contract-summary.md`, `high-level-design.md` (D8, D10 and the Google section), and `infrastructure-design-questions.md` (Q1 to Q5).

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| Compute model | The app runs only on the operator's computer, as a Java 21 desktop process (Swing with FlatLaf). In U2 it is started with `./gradlew :app:run`; the zipped self-contained app image is U7's | No server is needed: every service the app uses is hosted by someone else and free (NFR16.1) [Q1] |
| Supported systems | Windows 10 and 11 (x64), macOS 12 or later on Apple Silicon and Intel | NFR4.1 |
| Networking | Outbound HTTPS only, to the fixed addresses in the services table. The one inbound listener is the sign-in loopback server on `127.0.0.1`, random port, open only during a sign-in (at most 5 minutes) | security-design S4, S5 |
| Storage on the computer | The owner-only app-data folder (`AppDataLocation`): `secrets.json`, the settings, the lock file, `library/` (the cache, with `complete.json` written last) and `logs/` (5 x 1 MB). Passage text is never written to disk | security-design S1, S3; performance-design D4, D7 |
| Storage elsewhere | The PPTs are in each user's own Google Drive. Hymns and configuration are in the private AutoPPTData repository, read through the shared library service | high-level-design D8 [Q1] |
| Environments | One: the operator's computer. There is no staging; the legacy app stays usable until the new one has been used on 4 consecutive Sundays (team.md Deployment). The developer runs the same build locally | team.md Deployment |
| Secrets | The Google client ID and secret, the ESV key and the library token come from the setup file into `secrets.json`; the refresh token is added on sign-in. `secrets.json` is the only store: no system keychain is used (NFR9.1). None of them is in the repository or in CI | security-design S1 to S3 [Q5] |
| Infrastructure as code | None to provision: the only "infrastructure" files are the build workflow (`.github/workflows/build.yml`), the Dependabot file and the Gradle build. The Google project is set up by hand from `docs/google-setup.md` | [Q2] [Q5] |
| Resource sizing | A default JVM heap is enough for U2 (one passage slide, a 500-hymn cache under 10 MB). The launch options carry `-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash` | security-design S7 |
| Cost | Zero: free Google Cloud project, free ESV key, free shared library service, free GitHub Actions minutes for the repository | NFR16.1 |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| Google Cloud project (the developer's own) | Identity provider and API owner | Slides API and Drive API on. One OAuth client of type "Desktop app". Consent screen **External** and **In production, unverified**. Scopes `presentations` and `drive` | Spike S3 first publishes without homepage and privacy-policy links; only if the console refuses are they added on a free GitHub Pages site of the project owner (verified in Search Console, added as an authorized domain); a paid domain is the last resort and the only running cost (NFR16.1). Open question for S3 (Changed 2026-12-05, review R10-01). Users see Google's "Google hasn't verified this app" warning, showing Google's project or domain label rather than the name "AutoPPT", whenever they grant access (Changed 2026-12-05, review R10-02); the project is capped at 100 users for its life, well above fewer than 10. Refresh tokens do not expire after 7 days as they would in Testing. Spike S3 (U1) confirms this; if it fails, the `drive.file` plus Google Picker fallback applies, which is U2 rework (high-level-design D10 and the Google section) [Q5]. Lifetime rules: Google deletes the OAuth client after 6 months with no sign-ins or token use (weekly use keeps it active), and a user who signs in more than 100 times with the same client loses the oldest refresh token. A deleted client shows as `KeyRejected` at token refresh, and at sign-in as Google's own error page followed by `CANCELLED` (monitoring-design Alerts; changed 2026-12-05, verification of S-01) |
| Google Slides and Drive APIs | Slide writing, template copy, access check | Called through the Google API clients over `JdkHttpTransport`, the app's own transport on `java.net.http.HttpClient` (10 MB reply cap), with the time limits of `TimeLimits.standard()`. The template lives in one Drive folder shared as Viewer with every operator, with `copyRequiresWriterPermission=false` (Changed 2026-12-05, reviews S-03 and A-06) | Free quota; Slides allows 60 write requests a minute per user, so `WritePacer` keeps to 50 in any 60 s. `RateLimited`, `ServerBusy` and `TimedOut` are retried for `writeRow` and `clearNotes` only (performance-design D3; Changed 2026-12-05, review A-08) |
| ESV service | Passage text | Fixed HTTPS base address, key in the `Authorization: Token` header, 10 s limit | In-memory session cache of at most 500 verses (performance-design D4) |
| Shared library service | Hymns and configuration (AutoPPTData) | Fixed HTTPS base address, token in the `Authorization` header, listing then changed files only (at most 20, staged and swapped in together; more than 20 needs the full download), up to 4 downloads at a time; the full download is one tarball of the listed commit, whose redirect is followed by hand without `Authorization` to `codeload.github.com` only; refresh 5 s and full download 60 s limits; 10 MB reply cap, and 50 MB for the archive. The repository holds only `hymns/` and `config/` (Changed 2026-12-05, reviews S-04, S-05 and A-07, verification P-5, N-2 and N-3). The ESV service, update check and probe have the same 10 MB cap through a limiting `BodyHandler` | performance-design D5; contract C11 |
| Update check | Latest published version | One request, 5 s limit, any failure silent | functional-spec R4. In U2 it is a fake (NFR10.1); the real latest-release lookup comes with U7's releases |
| Connectivity endpoint | Internet check | One HTTPS request, 5 s limit; a captive portal counts as not connected | functional-spec R5 |
| GitHub Actions | Build and test | Three hosted runners, see `cicd-pipeline.md` | Needs no secrets [Q2] [Q3] |

No database, cache server, queue, search service, CDN, DNS record or load balancer is used.

## Shared Infrastructure

Every Unit ends up in one app image, so these resources are shared across Units. U2 creates each of them.

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| The Gradle build (five modules, version catalog, lock files, Spotless, JaCoCo rule on `core`) | U2 | U1, U3, U4, U5, U6, U7 | Changed only by a deliberate change: catalog, lock files and a full build (tech-stack-decisions Q2) |
| `.github/workflows/build.yml` and `.github/dependabot.yml` | U2 | Every Unit (every push and pull request); U7 adds the release workflow beside it | `contents: read`; no secrets [Q3] |
| The Google Cloud project and OAuth client | U2 (set up by the developer) | U4, U5, U6 (more Slides and Drive calls) | Client ID and secret only in each user's `secrets.json` [Q5] |
| The initial AutoPPTData configuration files (`app.yaml`, `slide-types.yaml` and the other files U2's slice reads) | U2 (written in Code Generation to `/Users/david/Documents/AutoPPTData` by explicit path, approved in the plan; the developer commits them in that repository) | U3, U4, U5, U6 | Each file carries a whole-number `schemaVersion` of 1 (NFR12.1). Read through the shared library service with the library token; the app writes hymns only from U5 on (Delivery Planning, choice A) |
| The app-data folder layout | U2 | U3 to U6 | Owner-only, written only through `PrivateFiles`; `secrets.json` only through `SecretStore` |

## Sources

- [Q1] No cloud hosting, where data lives, the outside services, CI, the build command, release and the log, as the documents already decided.
- [Q2] One build workflow on three runners.
- [Q3] Read-only workflow permissions, no secrets, actions pinned to commit SHAs.
- [Q5] The developer's own Google project, In production without verification (high-level-design D10).
- [scope] Requirement ids from U2's NFR files; contract ids from `contract-summary.md`.

## Assumptions & Open Questions

- [assumption] GitHub Actions minutes for the AutoPPT repository stay inside the free allowance; macOS runners count at a higher rate, and three runners per push is expected to stay within it for one developer.
- [assumption] The exact file list of the initial AutoPPTData configuration is fixed in U2's Code Generation plan, from the functional spec's default slide list (the one preset, `presets/normal.yaml`) and slide types.
- None otherwise.
