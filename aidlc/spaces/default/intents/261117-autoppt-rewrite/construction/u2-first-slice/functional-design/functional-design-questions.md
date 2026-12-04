# Functional Design Questions: u2-first-slice

Unit: U2 `u2-first-slice` (kind `ui`, size XL, the walking skeleton). Inputs: `unit-of-work.md`, `unit-of-work-story-map.md` (24 stories), the acceptance criteria of those stories, `requirements.md`, `components.md` (15 components in this Unit, some with a thin version), `contract-summary.md` (C1 to C11), `mockups.md` (M0 to M1, M8), and `high-level-design.md`.

This stage designs what U2 does, in words and tables, with no code. It writes `functional-spec.md` (the workflows and state machines), `frontend-components.md` (the screens U2 builds) and `traceability.json`. A `ui` Unit has no `entities.md` or `rules.md`; the rules sit in the functional spec. U2 owns these components: `Startup`, `ConnectionMonitor`, `HttpsConnectivityProbe`, `SingleInstanceGuard`, `SecretStore`, `Redactor`, `SetupService`, `GoogleAuth`, `TemplateReader`, `EsvClient`, `LibrarySync` (read-only), `Configuration`, `SlideWriter`, `UserSettings`, and the thin versions of `MakeSlidesRun`, `Paginator` and `PassageLayout`, plus the start-up and wizard screens in `ScreenViews`.

Please answer by editing this file: write the letter after each `[Answer]:`.

## Q1. What your documents already answer

Each line is the point, the answer, and where it comes from.

- **Start-up order and screens.** Every launch shows a start-up screen with the app name, the version and one status line: "Checking your internet connection…", then "Checking for updates…", then "Getting ready…". On first start the third line is skipped. With no connection it stops at the first line with Try again and Quit, re-checks every 5 seconds, and Escape does nothing. Source: FR1.1 to FR1.5 and mockups M0a to M0d.
- **Library refresh at start-up.** A 5-second timeout. If it fails, the app uses the cached copy and shows "Couldn't check for hymn updates". With no cached copy the main window does not open and the screen says "Couldn't get the shared hymn library. Check your connection and choose Try again." Source: FR1.4, AC1.1.3, AC1.1.4.
- **The wizard.** Four steps (setup file, your name, sign in with Google, shared library ready), a "Step n of 4" marker, Back and Next, a full window, Escape does nothing on any step, and closing the window quits. Step 1 checks the ESV key and the library token with one request each and names the failing part. Step 4 downloads the library with a progress bar and Finish stays off until it is done. Source: FR2.1 to FR2.8, mockups M1, Q7 of Refined Mockups.
- **Connection lost while open.** A cover with Try again and Quit, Escape does nothing, typed work stays, and it closes by itself when the connection returns. The wizard stays on the same step. Source: FR1.6, US1.3.
- **One copy only.** An operating-system file lock released when the process ends; a second launch shows "AutoPPT is already open" and exits. Source: FR3.10, mockup M8a.
- **Secrets.** `secrets.json` holds the keys and the refresh token, is written by temporary file then rename, is mode 0600 on macOS and limited to the current user on Windows. The Redactor removes every secret from the log and support text. Source: FR2.5, FR15.4, NFR9, NFR11, contract C8.
- **Configuration and template.** The configuration files live in the shared library and are read-only in the app. Template slides are found by a tag in the speaker notes. The template is the developer's v3 with id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E`. Source: FR13.1 to FR13.3, contracts C7 and C10.
- **The ports, failure kinds and time limits** (C1, C2) and the calls to the third-party services (C11) are settled and U2 follows them.
- **What U2 also delivers.** The initial `AutoPPTData` configuration files (`config/app.yaml`, `config/slide-types.yaml`, `config/presets/normal.yaml`, `config/presets/holy-communion.yaml`, `config/layout.yaml`, `config/fonts.yaml` and `README.md`), written to `/Users/david/Documents/AutoPPTData` by explicit path. Source: Delivery Planning Q6, and your later choice A.
- **Tests.** Test first for the paginator and other pure logic in `core`; implement then test for everything else; network clients against fakes. Source: team.md.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Architect] When does the wizard run, and where does it start?

Context: FR2.1 says the setup screens appear only on first start, or when the saved keys are missing or replaced. The app saves the keys after step 1 (FR2.5), the name after step 2, and the refresh token after step 3. A person can close the app between steps, so the saved state can be partly done.

A. The wizard runs whenever any of these is missing: a readable `secrets.json` with all five keys, a saved name, or a Google refresh token. It resumes at the first step whose data is missing (for example step 3 if the keys and name are saved and the token is not), with what was already saved kept. Step 4 always runs the download when the library cache is not complete (see Q3). (Recommended: nobody retypes what is saved, and a half-finished setup carries on where it stopped.)
B. The wizard always restarts at step 1 whenever any of the three is missing, and overwrites what was saved. Simpler, but a person who had finished step 3 has to redo it.
C. The wizard runs only when `secrets.json` is missing. A missing name or token is asked for later, in Settings. Fewer cases, but the start-up and Make slides would have to cope with a missing name or token, and FR2.1 does not allow it.
X. Other (please specify)

[Answer]: A

## Q3. [Architect] When is the library cache complete?

Context: FR1.4 needs to know whether "a cached copy exists", and says an interrupted first start leaves none. The refresh downloads only files whose version number changed, so the cache can be partial after an interruption. A half-downloaded cache must not be used as if it were complete, and one file that cannot be read must not discard the rest (FR7.10).

A. The cache is complete when a small marker file, written last and by temporary file then rename, names the library version it holds. The first download and every refresh write the marker only after every file has been stored. With no marker, the app counts it as "no cached copy", downloads everything again, and does not use the files. A refresh that is interrupted keeps the old marker and old files readable. (Recommended: one clear test for "complete", and an interrupted first start can never look finished.)
B. The cache counts as present when at least one configuration file and one hymn exist. Simpler, but an interrupted first download could look complete and leave the app with half a library.
C. Check every file against the list from the last listing on every start. Most careful, but it re-reads the whole cache at each start and does not fit the 10-second start-up goal for 500 hymns.
X. Other (please specify)

[Answer]: A

## Q4. [Designer] How does the one passage row get made in U2, before the main window exists?

Context: the main window with its slide list and editors is built in U4. But the walking skeleton's demo is "press Make slides on one Bible passage row and see a real PPT open" (Delivery Planning Q5). So U2 needs some way to enter a passage and press Make slides. After the wizard's step 4 "Finish opens the main window" (FR2.8).

A. U2 builds a minimal window, the "slice window", with a greeting ("Hi [name]"), one passage field with the `?` help button, a Make slides button, and a status line and result area that show the run's events and the PPT link (with a Copy link button). Finish in the wizard opens it. U4 replaces it with the real main window and removes it. It is marked temporary in the code and is not the final design. (Recommended: the demo works for real with the real wizard path, and nothing of the final main window is guessed.)
B. No window. U2 has a developer command (a `main` option) that runs one passage through the thin run, and the demo is run from a terminal. The wizard's Finish then only shows "Setup is done". Least code, but the demo does not go through the real screens, and the "Finish opens the main window" criterion (AC2.3.2) would be met only in U4.
C. Build the real main window in U2. It breaks the Unit boundary you approved (U4 owns the main window), and U2 is already the largest Unit.
X. Other (please specify)

[Answer]: A

## Q5. [Developer] What are the app-data folder and the files in it?

Context: `secrets.json`, the settings file, the library cache and the log all live in the operating system's app-data folder, so replacing the app folder keeps them (FR16.2). The service file comes in U4. Your documents say "the OS app-data folder" but not its name or layout.

A. A folder named `AutoPPT` in the app-data location of each system (`%APPDATA%\AutoPPT` on Windows, `~/Library/Application Support/AutoPPT` on macOS), holding `secrets.json`, `settings.json`, a `library` folder for the cache with its marker, and a `logs` folder. The log is a rolling file: up to 5 files of 1 MB each, the oldest removed first, and the name of each file starts with `autoppt`. (Recommended: one clear place, and the names match the contracts.)
B. As A, but the cache goes in the system's cache folder (`~/Library/Caches/AutoPPT` on macOS, `%LOCALAPPDATA%\AutoPPT\Cache` on Windows) so the system may clean it. A cleaned cache means a full download at the next start, which the requirements treat as a failure path, not a normal one.
X. Other (please specify)

[Answer]: A

## Q6. [Developer] What are the template tag names?

Context: the template v3 has 34 slides and none holds an `autoppt:` tag yet. You add them, and `slide-types.yaml` (which U2 writes) must hold the same names, so they have to be settled now. Contract C10 fixes the spelling: `autoppt:<kind>` or `autoppt:<kind> <name>`. The names for the slides that do not have a clear one are: slides 1 to 5 and 13 (title plus text layouts), and slides 6 to 12, 15 and 16 (static slides). The other tags follow the design document.

A. Use these names, and add them to the template as written:
   - slide 0: `autoppt:opening-passage`; slide 14: `autoppt:offering`; slide 17: `autoppt:schedule`; slides 18 to 33: `autoppt:hymn-background` on each;
   - slides 1 to 5 and 13: `autoppt:title-text 1`, `autoppt:title-text 2`, `autoppt:title-text 3`, `autoppt:title-text 4`, `autoppt:title-text 5`, and `autoppt:title-text 13`, numbered by slide position, until you rename them;
   - static slides, from the design document's table (each slide has its own tag, so tags stay unique): slides 6 and 7 `autoppt:static lords-prayer 1` and `autoppt:static lords-prayer 2`; slides 8 to 10 `autoppt:static holy-communion 1`, `2` and `3` (8 is the heading); slides 11 and 12 `autoppt:static creed 1` and `2`; slide 15 `autoppt:static doxology`; slide 16 `autoppt:static benediction`. The first real run reads the slide titles, and any name that does not match is corrected then.
   (Recommended: numbered layout names are neutral and tell you which slide each tag marks, and you can rename them later by changing the tag and `slide-types.yaml` together.)
B. You give the names. Tell me them here, and I will use exactly those.
X. Other (please specify)

[Answer]: A

## Q7. [Developer] What are the two presets?

Context: choosing an order fills the list with that preset's default rows (FR3.3), and U2 writes `presets/normal.yaml` and `presets/holy-communion.yaml`. Your documents give only part of it: the Normal order includes Opening Passage, Chinese Monthly Scripture, the catechism rows, Spiritual Wisdom and the Offering, and the example in the design document shows the order of one service. The Holy Communion order is not described.

A. Use the order of the design document's example service for Normal: Opening Passage, Sunday Service Header, Monthly Scripture, Chinese Monthly Scripture, Announcements, Catechism, Spiritual Wisdom, Worship Header, Hymn, Next Week's Schedule, and add the Offering. For Holy Communion use the same rows with the Holy Communion static slides added after the sermon rows. I mark both as provisional in the files, and you correct the order in `AutoPPTData` later (the files are read-only in the app, but you edit them directly). (Recommended: it gets the files written now, and the correct order is a data change, not a code change.)
B. You give the two orders. Tell me them here, row by row, and I will write exactly those.
X. Other (please specify)

[Answer]: X. Other (please specify): take both orders from real sources, marked provisional in the files. Normal (from the 27 Sep and 4 Oct 2026 PPTs): Opening Passage, Sunday Service Header, Monthly Scripture, Chinese Monthly Scripture, Announcements, Bible Verse Memorization (this week), Catechism (this week), Bible Verse Memorization (next week), Catechism (next week), Spiritual Wisdom, Worship Header, Call to Worship (passage), Lord's Prayer (static), Hymn, Hymn, Prayer of Confession (passage), Apostles' Creed (static), Sermon Header, Sermon Passage, Hymn, Offering, Hymn, Doxology (static), Benediction (static), Next Week's Schedule. Holy Communion (the legacy app's ordering preset 1, GlobalProperties [1]): Opening Passage, Worship Header, Hymn, Sermon Header, Sermon Passage, Hymn, Holy Communion (static slides 8 to 10), Offering, Hymn, Doxology, Benediction, Next Week's Schedule, Monthly Scripture, Announcements, Bible Verse Memorization (next week), Catechism (next week). Where the Holy Communion static slides sit in that order is provisional (the legacy preset 1 omitted them); the developer confirms it later, as a data change in AutoPPTData.

## Q8. [Developer] What go in `layout.yaml` and `fonts.yaml` before the spikes are done?

Context: `layout.yaml` holds the verse gap, the safety margin, the "N/A" text and the source-line indent, and spike S1 sets the numbers. `fonts.yaml` maps each template font to its measurement font (requirements NFR15: Century Gothic is the only font in placeholder boxes, measured with TeX Gyre Adventor). The spikes run by hand before Construction, but you may not have the results when U2 writes the files.

A. If the spike results exist when U2's code is generated, they are used. If not, `layout.yaml` carries clearly marked provisional values (verse gap 0, safety margin 0, indent 0, "N/A") and a comment line saying S1 has not set them, and B3 (U3) replaces them. `fonts.yaml` maps Century Gothic regular to TeX Gyre Adventor regular and Century Gothic bold to TeX Gyre Adventor bold, and nothing else. (Recommended: the files exist and the app reads them, and no invented number looks like a measured one.)
B. U2 does not write `layout.yaml` until the spikes are recorded. Cleaner, but the first slice would then have no layout values to read.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
