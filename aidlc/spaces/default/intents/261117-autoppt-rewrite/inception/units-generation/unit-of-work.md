# Units of Work: AutoPPT Rewrite

Inputs: `components.md` and `decisions.md` (Domain Design), `requirements.md`, `stories.md`, `intent-backlog.md`, `team-practices.md`, and `units-generation-questions.md` (Q1 to Q8). A Unit is a piece the developer builds, tests and merges as one piece. All Units end up in one zipped app image for each platform (FR16.1), so no Unit is deployed on its own. This file does not choose the build order or the critical path: Delivery Planning does.

## Units

| Unit ID | Directory | Kind | Size | Name |
|---|---|---|---|---|
| U1 | u1-spikes | spec | S | Spikes S1 to S3 |
| U2 | u2-first-slice | ui | XL | Thin first slice |
| U3 | u3-layout | library | L | Layout |
| U4 | u4-service-builder | ui | XL | Service builder |
| U5 | u5-hymns-and-sharing | ui | L | Hymns and sharing |
| U6 | u6-template-check | library | S | Template check |
| U7 | u7-packaging | packaging | M | Packaging |

## Unit Definitions

### U1 u1-spikes (spec, S)

Runs the three experiments and records pass or fail and the values they set. No app code.

- **Depends on:** u2-first-slice (an ordering edge only, so that the engine builds the runnable slice first; U1 needs no code from U2).
- **Responsibilities:**
  - Run S1 (text measurement against what Slides renders) and S3 (Google sign-in as an unverified app). S2 (the hanging indent with a superscript number and the source-line alignment) moved to U3, the only Unit that uses the hanging indent (Changed 2026-12-07, u1-spikes functional-design).
  - Record a pass or fail for each, and the values they set: the safety margin, the inner padding, and whether the fallback sign-in is used (FR17.1; US17.1). The S2 result is recorded by U3 (Changed 2026-12-07, u1-spikes functional-design; Changed 2026-12-12, u3-layout functional-design).
  - If a spike fails, record which documented fallback is used.
- **Boundaries:** Owns no component. Produces results and settings that U2 and U3 read.
- **Deployment model:** none (not shipped).
- **Complexity:** S.
- **Implementation notes and constraints:** Throwaway experiments. The recorded results are the product, not code. A failed spike changes U2 or U3, not this Unit.

### U2 u2-first-slice (ui, XL)

The running app end to end: build and checks, start-up, wizard, sign-in, template reader, one passage slide, read-only library and configuration.

- **Depends on:** none. It is a root and the first runnable Unit. It does not wait for the spikes, because S3 (sign-in) has a documented fallback.
- **Responsibilities:**
  - The Gradle build with five modules, Spotless, the 80% line-coverage gate on `core` and CI (US18.7).
  - Start-up, the internet check, the connection-lost cover and the single-copy lock (FR1, FR3.10).
  - The wizard: setup file, name and Google sign-in (FR2), with `SecretStore`, `Redactor` and `GoogleAuth`; the name is kept in `UserSettings`.
  - A read-only shared library and configuration: download, cache, refresh and schema checks (`LibrarySync`, `Configuration`).
  - The template reader and the ESV client, and a thin Make slides run that writes one Bible passage row into a real PPT (`MakeSlidesRun`, `SlideWriter`, thin `PassageLayout` and `Paginator`) (FR17.2).
  - **The initial `AutoPPTData` configuration files**, committed to the `AutoPPTData` repository (added at Delivery Planning Q6, by the developer): `config/app.yaml` (with the template v3 id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E`), `config/slide-types.yaml`, `config/presets/normal.yaml` (the one default slide list), `config/layout.yaml` (the spike results fill its values), `config/fonts.yaml` and a developer note. They follow contract C7 (`contract-summary.md`). U2 does not write `config/presets/holy-communion.yaml`: the Holy Communion preset was dropped on 2026-12-04, and its slides stay as the static `holy-communion` slide type. This is a deliverable of U2, not a component.
- **Boundaries:** Everything needed to start the app, sign in and make one passage slide, and the initial `AutoPPTData` configuration files. Does not make hymn, text or service-builder screens, and does not edit hymns. U2 writes to a second repository (`AutoPPTData`), which must join the work before U2's Code Generation (`aidlc engine intent add-repo`).
- **Deployment model:** embedded in the one app image for each platform.
- **Complexity:** XL.
- **Implementation notes and constraints:** The largest Unit. Real services only, with no stand-in files. `Paginator` and `PassageLayout` have thin versions here that U3 completes, and `MakeSlidesRun` has a thin version that U4 completes. The Unit is complete when a real PPT is made end to end. The developer still adds the `autoppt:` tags to the template, supplies a real setup file, and sets the Google client to In production (external-dependency-map.md).

### U3 u3-layout (library, L)

The full paginator and the passage, hymn, text-block and simple slide layouts, with date rules.

- **Depends on:** u1-spikes, u2-first-slice.
- **Responsibilities:**
  - The full `Paginator` with the bundled measuring font and balanced splitting (FR5.7), using the values set by U1.
  - Spike S2 (the hanging indent with a superscript verse number and the source-line alignment): U3 builds the real hanging indent with a tab after the number, and the first real Make slides run with a long passage is the test, judged by the developer; its result is recorded; if it fails, it is recorded as a fail and U3's Code Generation waits for the developer's decision, with no spacing fallback (Changed 2026-12-12, u3-layout functional-design) (FR17.1, FR5.8) (Changed 2026-12-08, u3-layout functional-design; was "run before the full `PassageLayout` is built", Changed 2026-12-07).
  - `PassageLayout` (V1 to V7, the Opening Passage, Offering, Bible Passage and reference-titled passage rows), `HymnLayout` (H1 to H3, H5, H6, backgrounds; H4 removed), `TextBlockLayout` (T1 to T3, CommonMark, plain-text numbering) and `SimpleSlideLayout` (headers, Sermon Header, schedule, static, Chinese Monthly Scripture), with every title in capitals (Changed 2026-12-08, u3-layout functional-design: Title-only removed).
  - `ServiceDates`: the coming Sunday, raised ordinals and next week's date.
- **Boundaries:** Pure layout logic in `core`. Does not call Google or the screens.
- **Deployment model:** embedded in the one app image for each platform.
- **Complexity:** L.
- **Implementation notes and constraints:** Test-first for the paginator and other pure logic (team.md). Network clients are tested against fakes.

### U4 u4-service-builder (ui, XL)

The service, its rows and editors for passage and text slide types, Settings, the error dialog, and the full Make slides run with progress and clean-up.

- **Depends on:** u2-first-slice, u3-layout.
- **Responsibilities:**
  - The service: a new service and New service start from the one default slide list (no order or preset choice, and no preset in the service file; changed 2026-12-04), rows, reorder, autosave and the row warnings (`ServiceBuilder`, `ServiceStore`).
  - The main window, the progress dialog, the error dialog and Settings (name, theme, clean-up, replace setup file, sign out, version), added to `ScreenViews`.
  - The editors for passage (with a title field, or passage only for reference-titled passage rows, and no reference toggle), text blocks, quote, schedule, header and title-only (Chinese Monthly Scripture) slide types (`SlideEditors`) (Changed 2026-12-08, u3-layout functional-design). The text block and quote editors show the unsupported-formatting warning of FR9.2 while the user types; Make slides shows none (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8).
  - **A read-only hymn picker** for hymn rows: the searchable dropdown and the chosen hymn's lyrics shown, with no editing or saving (US7.1 search part). The developer's decision, 2026-12-05, review A-05.
  - **A test subset of about 5 hymns**, hand-picked by the developer from the archive of past services and committed to `AutoPPTData` before B5, so a full service with hymn rows can be made in the U4 demo (2026-12-05, A-05). U5's migration later replaces them with the reviewed full set.
  - The full Make slides run: stop and finish rules, retries and write pacing, the template access check, last week's PPT and half-built PPT clean-up through `leftoversInProgress` (`MakeSlidesRun`, `SlidesCleaner`).
  - `ErrorModel`: plain messages, support details and the local log.
- **Boundaries:** Owns the service and the Make slides rules. Picks hymns read-only; does not edit or save hymns, and does not build the update check.
- **Deployment model:** embedded in the one app image for each platform.
- **Complexity:** XL.
- **Implementation notes and constraints:** The second largest Unit. `MakeSlidesRun` is completed here, so its stop, finish and clean-up rules are tested against fakes in `core`.

### U5 u5-hymns-and-sharing (ui, L)

The hymn editor, saving, adding and deleting hymns, Reload all hymns, and the one-time migration.

- **Depends on:** u2-first-slice, u4-service-builder.
- **Responsibilities:**
  - The hymn editor, added to U4's read-only picker, with one lyrics box holding the lyrics in sung order, blocks separated by blank lines (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6), and its confirmations: edit, save, discard, delete and New hymn, with the first-save-wins rule based on the row's `basedOnSha` (`ShareHymn` in core, `HymnStore`; changed 2026-12-05, reviews A-01 and A-05). Unknown front-matter keys are written back unchanged (A-02).
  - Reload all hymns: the download and swap steps added to `LibrarySync`, the all-or-nothing rule in `ReloadAllHymns`, and its Settings button and confirmations.
  - The local hymn edits, the clearing rule in `ServiceBuilder`, and the newer-version badge.
  - The one-time hymn migration (`HymnMigrator`, a developer tool run on the developer's Mac; changed 2026-12-04): it reads every PPT of the archive of past services (`/Users/david/Library/CloudStorage/OneDrive-Personal/FCNABC/Sunday Service`, one folder per Sunday since 2020) except the Stream, Projected and Announcements files and the `~$` lock files (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A), finds hymns by a title ending in "(n/N)" rather than by slide position, groups consecutive slides with the same title, writes the blocks in sung order separated by blank lines, a repeated block written out again, with no block headers and no arrangement (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6), keeps lyrics as written, lets the newest PPT win, and falls back to the legacy `HymnDatabase.db` only for hymns in no PPT it reads (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A). It writes the proposed `hymns/*.md` files and a review report to a local folder and never writes to the shared library; the developer commits the reviewed files (FR8.1 to FR8.6).
- **Boundaries:** Owns hymn writing and Reload all hymns. Reading the library stays in U2. The migration tool does not use `HymnStore` and never writes to the shared library.
- **Deployment model:** embedded in the one app image for each platform.
- **Complexity:** L.
- **Implementation notes and constraints:** `LibrarySync` is owned by U2. This Unit only adds the two Reload steps behind the existing library port.

### U6 u6-template-check (library, S)

The developer-only Check template command.

- **Depends on:** u2-first-slice, u3-layout and u4-service-builder (Changed 2026-12-28, u6-template-check code-generation, design corrections: it said u2-first-slice only).
- **Responsibilities:**
  - The developer-only Check template command: tags, placeholders, hymn backgrounds and measurement fonts (`TemplateChecker`; FR13.4, FR13.5).
- **Boundaries:** Owns the template-checking rules only.
- **Deployment model:** embedded in the one app image for each platform.
- **Complexity:** S.
- **Implementation notes and constraints:** A small Unit. From U2 it uses the template reader, `Configuration`, `GoogleAuth`, `FileSecretStore` and the logging set-up; from U3 the layouts and `TextMeasurer`, beside which its table of what each layout kind needs sits (BR2.1, BR3.3); from U4 Make slides' settings check as U4 changed it (BR4.1). (Changed 2026-12-28, u6-template-check code-generation, design corrections: it said the template reader and the configuration from U2 only.)

### U7 u7-packaging (packaging, M)

Release builds, the update check and its screen, licences, and the first-run guide.

- **Depends on:** u2-first-slice.
- **Responsibilities:**
  - The update check and its start-up screen (`ReleaseChecker`; FR16.3 to FR16.5), added to `ScreenViews`.
  - The tagged release build for Windows x64, macOS Apple Silicon and macOS Intel as a draft release (FR16.1, NFR17).
  - The bundled-font licence files, the licence and dependency check, and the first-run guide (FR16.6, NFR15, NFR16).
  - The release manual check of one real PPT built in Google Drive.
- **Boundaries:** Owns release and distribution. Contains no layout or service logic.
- **Deployment model:** embedded in the one app image for each platform.
- **Complexity:** M.
- **Implementation notes and constraints:** The package build needs the app as it stands when tagged, but its own code and tests need only U2.

## Component Ownership

Each of the 33 components (32 plus `ShareHymn`, changed 2026-12-05, verification P-3) has one owning Unit, which completes it. Another Unit may build a thin version first or add its own screens. The component list is in `components.md`.

| Component | Owning Unit | Note |
|---|---|---|
| Startup | U2 u2-first-slice | - |
| ConnectionMonitor | U2 u2-first-slice | - |
| HttpsConnectivityProbe | U2 u2-first-slice | - |
| SingleInstanceGuard | U2 u2-first-slice | - |
| SecretStore | U2 u2-first-slice | - |
| Redactor | U2 u2-first-slice | - |
| SetupService | U2 u2-first-slice | - |
| GoogleAuth | U2 u2-first-slice | - |
| TemplateReader | U2 u2-first-slice | - |
| EsvClient | U2 u2-first-slice | - |
| LibrarySync | U2 u2-first-slice | read-only in U2; U5 adds the download and swap steps for Reload all hymns |
| Configuration | U2 u2-first-slice | - |
| SlideWriter | U2 u2-first-slice | - |
| UserSettings | U2 u2-first-slice | U2 holds the name; U4 adds the other settings and their screen |
| MakeSlidesRun | U4 u4-service-builder | thin version for one passage row in U2 |
| Paginator | U3 u3-layout | thin version in U2 |
| PassageLayout | U3 u3-layout | thin version in U2 |
| ScreenViews | U2 u2-first-slice | U4, U5 and U7 add their own screens |
| HymnLayout | U3 u3-layout | - |
| TextBlockLayout | U3 u3-layout | - |
| SimpleSlideLayout | U3 u3-layout | - |
| ServiceDates | U3 u3-layout | - |
| ServiceBuilder | U4 u4-service-builder | U5 adds the clearing of local hymn edits |
| ServiceStore | U4 u4-service-builder | - |
| ErrorModel | U4 u4-service-builder | - |
| SlidesCleaner | U4 u4-service-builder | - |
| SlideEditors | U4 u4-service-builder | U4 builds the read-only hymn picker; U5 adds hymn editing and saving (2026-12-05, A-05) |
| ShareHymn | U5 u5-hymns-and-sharing | added 2026-12-05 (A-01) |
| HymnStore | U5 u5-hymns-and-sharing | - |
| ReloadAllHymns | U5 u5-hymns-and-sharing | - |
| HymnMigrator | U5 u5-hymns-and-sharing | - |
| TemplateChecker | U6 u6-template-check | - |
| ReleaseChecker | U7 u7-packaging | - |

## Sources

- [Q2] The Units follow the backlog by capability, with the thin first slice as U2 (units-generation-questions.md).
- [Q3] U2 holds the build, start-up, wizard, sign-in, template reader, ESV client, a thin Make slides run and the read-only library and configuration.
- [Q4] The spikes are U1, of kind `spec`. The owner later removed the edge from U2 to U1, so U2 is the first runnable Unit and only U3 waits for the spikes.
- [Q5] U3 to U7 are the five Units after the first slice.
- [Q7] The Unit kinds and the story assignment are the answers to Q7.
- [Delivery Planning Q6] The initial `AutoPPTData` configuration files are a deliverable of U2 (added after approval of this stage, with the developer's approval).
- [Q8] The Unit that first builds `ScreenViews` or `SlideEditors` owns it, and later Units add their screens.

## Assumptions & Open Questions

- [assumption] `UserSettings` is owned by U2 because the wizard's name step needs it. Q3 did not list it, and Q5 puts the other settings in U4. U4 adds those to the same component.
- [assumption] `ErrorModel` is owned by U4 as Q5 says. U2 shows its own plain messages in the wizard and start-up screens and uses `Redactor` for the log.
- [assumption] `MakeSlidesRun`, `Paginator` and `PassageLayout` have thin versions in U2 and are completed by U4 and U3. Each is one component with one owning Unit, as the catalogue requires.
- [assumption] The kind of U2 is `ui` and U1 is `spec`, as Q7 says. U1 has no code, so its Construction design documents are short.
- None otherwise.

Unit count: 7 (U1 to U7).
