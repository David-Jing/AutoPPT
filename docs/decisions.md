# Decisions

Why AutoPPT is the way it is. Read this before changing anything, so a deliberate choice is not undone by accident. Each entry gives the decision, the reason, and what it rules out. What the app does is in `docs/requirements.md`; how it is built is in `docs/architecture.md`. This file does not repeat them.

David, the developer, decides scope and priority alone. A change to any decision below is his call.

## Product and behaviour

### Why the rewrite exists

- **Decision:** AutoPPT replaces a Python console app that was driven by a hand-edited `.ini` file. It is a desktop app that an operator with no technical background can use to build the Sunday PPT in under 10 minutes. The only slide added by hand is the Chinese Monthly Scripture picture.
- **Why:** the `.ini` file did not suit non-technical operators. That was the reason for the rewrite.
- **Rules out:** any feature that needs the operator to edit a file, type a code or understand a setting.

### Windows and macOS desktop, no cloud hosting, no installer

- **Decision:** the app runs on each operator's own computer: Windows x64, macOS Apple Silicon and macOS Intel. It ships as a zip holding a self-contained app with Java bundled. Nothing is installed. The only outside services are Google (Slides and Drive), GitHub (the shared library and release check) and the ESV Bible service.
- **Why:** a self-contained app that opens on double-click makes distribution easy and needs no server to run or pay for. The two platforms are David's own choice, not a church requirement.
- **Rules out:** a web app, a backend or any hosted service; `.msi`, `.dmg` or other installers (and so WiX); a paid service of any kind.

### The legacy app is a reference, not a specification

- **Decision:** the layout rules in the docs and the intended look of the reference PPTs define the right result. The legacy code's heuristics (pagination, line splitting, lyric clean-up) may be replaced.
- **Why:** the new app adds slide types the legacy app never had, and the reference PPTs contain manual mistakes that should not be copied.
- **Rules out:** changing a layout rule just to match legacy output, or copying a mistake from a reference PPT.

### One template, built fresh every week

- **Decision:** there is one output, built from the church's Regular template. Each service is built from the template and that week's inputs only; nothing carries over from earlier services or PPTs.
- **Why:** the Projected and Stream outputs are retired, and carrying state between weeks is a source of stale slides.
- **Rules out:** reviving other outputs, or pre-filling a new service from last week's PPT.

### No preview and no slide editing in the app

- **Decision:** after Make slides, the PPT opens in the browser for checking. The app has no preview, no slide editor and no presenter mode.
- **Why:** Google Slides already does all of this well, and building it again adds a lot of code for no gain.
- **Rules out:** a preview pane or in-app slide editing.

### Use Google Slides' own features where they fit

- **Decision:** formatting uses built-in Google Slides features wherever one meets a rule. Only the gaps get custom code. Verse numbers, numbered lists and bullets use Google's hanging indent only (the paragraph's start and first-line indents, with a tab after the number).
- **Why:** the built-ins render exactly as Slides shows them. The hanging indent passed its test on real slides.
- **Rules out:** a measured-spacing fallback, manual line breaks or padding spaces to line up continuation lines.

### Make slides is all or nothing

- **Decision:** every row is checked before the template is copied; any row problem stops the run with no PPT made. Any failure after the copy stops the run at once, moves the half-built copy to the Drive Trash and shows "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again. After a lost connection the copy stays marked in progress, and the next finished run moves it to the Trash. A failed run never touches last week's PPT.
- **Why:** a PPT with some rows missing or broken is worse than no PPT, because an operator may not notice the gap before Sunday. Try again is simple to explain.
- **Rules out:** finished PPTs with problem rows, a link to an incomplete PPT, partial retries of single rows, or recovery of duplicate slide ids. The template copy is never retried.

### Retry once, no pacing

- **Decision:** only clearing the speaker notes and writing a row are retried, once, after a short wait, when Google answers 429 or a 5xx. Writes are not paced.
- **Why:** a single retry covers the brief hiccups seen in practice. The app is not performance sensitive.
- **Rules out:** retry loops with back-off, a write-rate limiter, or retrying the template copy.

### Last week's PPT is deleted only by a clear rule

- **Decision:** "Delete last week's slides when I make new ones" is on unless the user turns it off. After a finished run, it moves the user's earlier PPTs made by the app to the Trash, never the one just made. Old PPTs are found by the app's own file property, not by their name.
- **Why:** operators otherwise pile up weekly copies. The file property keeps the clean-up away from files a person made or renamed.
- **Rules out:** finding PPTs by name, or trashing anything the app did not create.

### Quitting during a run asks first

- **Decision:** quitting while slides are being made asks "Slides are being made. Quit anyway?" with Keep making slides as the default. Quitting anyway saves the service, stops the run and leaves the copy for the next finished run to trash.
- **Why:** an accidental close should not lose a run, but a deliberate one should still work.
- **Rules out:** blocking quit while a run is going, or quitting with no question.

### Internet is required

- **Decision:** the app needs the internet the whole time. With no connection it shows a stop screen with Try again and Quit, and a lost connection covers the main window until it comes back.
- **Why:** every part of the work (Google, ESV, the shared library) is online. An offline mode would be a second app to keep correct.
- **Rules out:** an offline mode or queued writes.

### One copy at a time

- **Decision:** only one copy of the app runs per user. A second copy shows "AutoPPT is already open" and exits.
- **Why:** two copies would write the same local files.
- **Rules out:** several windows or instances sharing the local files.

### Bible text from ESV, with accepted risks

- **Decision:** English Bible text comes from the ESV service, with one key shared by every user, and no "(ESV)" mark on the slides. Passage text is kept in memory for the session only.
- **Why:** ESV is the translation the church uses. The conditions of use ask for the mark and forbid sharing a key; David accepts both risks for fewer than 10 users. ESV also limits how many verses may be stored, so nothing is stored on disk.
- **Rules out:** a local Bible store for ESV text, or per-user ESV keys.

### Google sign-in as an unverified app with full Drive access

- **Decision:** users sign in with personal Gmail accounts to David's own free Google Cloud project, set to In production without verification. The app asks for the `presentations` and `drive` scopes.
- **Why:** `drive.file` cannot copy a template the app did not create. In Testing status refresh tokens expire after 7 days. Unverified apps are capped at 100 users, far above the group's size, and full verification needs a paid assessment.
- **Rules out:** narrowing to `drive.file` (unless the Picker fallback is built), or pursuing Google verification.

### Plain words on screen

- **Decision:** the UI, the guides in the zip and the fixed slide text never say "GitHub", "repo", "commit", "API" or "token". The output is always "PPT" or "slides", never "deck". `WordingTest` checks the message files and the zip guides; `SlideTextTest` checks the fixed slide text.
- **Why:** operators are not technical, and these words mean nothing to them.
- **Rules out:** technical error text on screen. Technical detail goes to the log and the support details only. Debug logging is turned on by a system property or environment variable, not by a control in the UI.

### Canadian wording style

- **Decision:** text in the app, the docs and the code uses Canadian spelling, as the code already does ("licence", "colour"), in plain, short sentences.
- **Why:** it is the church's and David's usage, and one style keeps the text consistent.
- **Rules out:** American spellings in new text, and jargon on screen.

### Chinese support is prepared, not built

- **Decision:** every UI string is in a resource bundle, configuration is list-shaped, and the Bible source is an interface (`BibleSource`). The Chinese UI, template and Bible text are not built.
- **Why:** Traditional Chinese support is planned for later, and these seams are cheap now and costly to add afterwards.
- **Rules out:** hard-coded UI strings, or removing the `BibleSource` interface as unused.

## Configuration

### AutoPPTData is the shared source of configuration and hymns

- **Decision:** slide types, presets, layout values, the font map, the template id, the PPT name and every hymn live in the separate private GitHub repository `AutoPPTData` (`config/` and `hymns/`). Each computer keeps a local cache and refreshes it at start-up and on Check for updates. Users never see GitHub.
- **Why:** every operator must build the same slides from the same settings and hymns, and David can change a setting for everyone without a new app release. A Git repository gives history and costs nothing.
- **Rules out:** settings or hymns stored only on one computer, a database server, or a second copy of the configuration inside the app.

### The template is a Google Slides file found by `autoppt:` tags

- **Decision:** the church template is a Google Slides file that David maintains. Each template slide is marked by an `autoppt:` tag in its speaker notes, and slide types in `slide-types.yaml` name the tag they use. The app reads boxes, fonts and placeholders from the template and clears every speaker note in the copy. The template and slide types are read-only in the app. `./gradlew :app:checkTemplate -PtemplateId=<id>` is David's check of a template against the configuration.
- **Why:** David can change the design in Google Slides without an app release, and tags stay stable when slides move.
- **Rules out:** finding template slides by position or title, or editing the template from the app. The template check treats unknown or unused tags as heads-ups, never as failures.

### No hidden settings, no fallbacks

- **Decision:** every value a slide type needs is a required setting in AutoPPTData, with no default in the code. A setting is required only for the slide types it applies to. A missing one stops Make slides before anything is written, with "A setting is missing from the shared library. Ask the developer." The log names the file, slide type and key. Fixed numbers buried in layout rules become settings, and a value that may differ between slide types is set on each slide type.
- **Why:** David wants every value that shapes a slide to be visible and tunable, and a silent default hides mistakes.
- **Rules out:** `getOrDefault`-style fallbacks, constants for layout values, or one global setting where slide types may differ. New required keys reach AutoPPTData before or with the app that needs them.

### Shared file versions

- **Decision:** shared files (hymns and configuration) and the setup file carry a `schemaVersion`. A shared file is written with the lowest version that can hold its content. Unknown keys are kept and written back. A file too new for the app never replaces a readable cached copy; the user is told to get the new version.
- **Why:** operators update at different times, so an old app and a new app share one library. Neither may lock the other out or drop its data.
- **Rules out:** bumping the version of a file the app only touched, or dropping fields the app does not know.

## Platform, packaging and release

### Java 21, Swing, FlatLaf, Guice

- **Decision:** Java 21, Gradle 9 with the Kotlin DSL, Swing with FlatLaf, and Google Guice 7 with constructor injection only. `core` uses only `jakarta.inject` annotations.
- **Why:** David knows this stack well and it runs on both platforms. Java 21 rather than a later LTS because Guice 7 runs on it with no warnings or workarounds; on JDK 25 Guava and Guice print `sun.misc.Unsafe` warnings. Moving to a later Java waits for a Guice release that supports it; the fallback is Dagger 2 with the same module boundaries.
- **Rules out:** a web UI toolkit, JavaFX, field or method injection, method interception, or a Java upgrade ahead of Guice.

### Release zip layout

- **Decision:** a release holds one zip per computer: `AutoPPT-<version>-windows-x64.zip`, `AutoPPT-<version>-macos-arm64.zip` and `AutoPPT-<version>-macos-x64.zip`. Each unpacks to one `AutoPPT` folder holding only the app and that computer's `README.txt`. `licences.txt` sits inside the app. The zips are made by `./gradlew :app:packageRelease` from a `jpackage` app image.
- **Why:** an operator sees two things, the app and the guide. The guide travels with the zip because the Download button opens only the zip, never a web page. Settings and secrets live in the computer's app-data folder, so replacing the app keeps them.
- **Rules out:** extra files beside the app, or settings stored next to the app. The Intel zip is still built, though no operator uses an Intel Mac.

### Free ad-hoc Mac signature, no paid signing

- **Decision:** the Mac app carries only the free ad-hoc signature, checked with `codesign --verify --deep --strict` before zipping. Windows builds are unsigned. The `README.txt` guide explains the first-open warnings.
- **Why:** paid signing costs money every year, and the app must be free to run. Apple Silicon Macs need at least an ad-hoc signature to open the app after Open Anyway.
- **Rules out:** a paid Apple Developer or Windows code-signing certificate, or notarisation.

### The update check

- **Decision:** at start-up, under "Checking for updates…", the app makes one request with no key to AutoPPT's public latest-release address on GitHub. Only the latest published release counts, and "newer" means a higher major.minor.patch. The call shares the short start-up time limit `StartupTimeLimit.SHORT_CALL` with the connection check. A failure, a timeout or a release that is not newer shows nothing. A newer release shows "A new version of AutoPPT is available (x.y.z)" with Download and Continue. Download opens this computer's zip in the browser. The app never downloads, unpacks or replaces itself.
- **Why:** start-up must never wait long on an optional check. Drafts and pre-releases are invisible to that address, so David checks a release before anyone sees it. A self-updater needs signing and file replacement the app cannot safely do.
- **Rules out:** a separate time-limit number or a setting for the check, an error shown on failure, a self-updater, or links outside AutoPPT's own release downloads.

### Releases are drafts published by hand

- **Decision:** pushing a tag `vX.Y.Z` that matches `version=` in `gradle.properties` builds the three zips and creates a draft release. David checks the zips and one real PPT, then publishes it as Latest (see `docs/release-checklist.md`). Rollback means marking an earlier release as Latest or deleting the bad one.
- **Why:** users see the update prompt only after the check, because the latest-release address ignores drafts.
- **Rules out:** publishing automatically from CI, or tags that do not match the build's version.

### Dependencies are locked, licences allowlisted, actions pinned

- **Decision:** every module has a Gradle lock file and the build fails on an unlocked change. `:app:checkLicense` fails on a runtime library whose licence is not in `app/src/release/allowed-licences.json`. Only TeX Gyre Adventor and its licence are bundled as fonts, checked by `:core:checkBundledFonts`. GitHub Actions are pinned to commit hashes; Dependabot moves the pins weekly. A `dependency-submission` job sends the libraries to GitHub's dependency graph on each push to `main`, so Dependabot security alerts can see them. The alerts arrive by e-mail and block nothing. Dependabot security update pull requests stay off.
- **Why:** builds stay reproducible, every shipped library stays free to use, and a library upgrade is always a deliberate change to the version catalogue and lock files.
- **Rules out:** floating versions, unpinned actions, a paid or copyleft-incompatible library, a font the app does not need, or automatic library upgrades.

### No branch protection

- **Decision:** `main` has no protection rule. Small changes are committed straight to `main` and checked by the CI build after the push; a red build is fixed before the next change. Bigger changes go on a short-lived branch and are squash-merged after a green pull-request build. David pushes `main` himself.
- **Why:** there is one developer, so a protection rule only adds friction.
- **Rules out:** adding branch protection or required reviews without David asking.

## Architecture and libraries

### Five modules, one direction

- **Decision:** the modules are `core`, `google`, `esv`, `library` and `app`. `core` owns an interface (a port) for every outside service and has no network or Swing code. `google`, `esv` and `library` implement the ports, and `app` wires everything with Guice. Dependencies run one way only.
- **Why:** the rules sit in `core`, where they are tested with fakes and counted by the coverage floor. Gradle does not allow circular project dependencies.
- **Rules out:** network or Swing code in `core`, or `core` calling another module directly.

### Rules live in `core`

- **Decision:** the Make slides run, the layouts and paginator, the template check rules, the hymn save rules and the reset of local hymn edits all live in `core`.
- **Why:** these are where a mistake costs an operator a PPT or a hymn edit, so they must be unit tested without Swing or a network.
- **Rules out:** moving business rules into view models, dialogs or adapters.

### Code a reader can follow top to bottom

- **Decision:** the layout kind is one `LayoutKind` enum, and `MakeSlidesRun` picks a layout with a `switch` over it that has no default branch. Small files and near-empty packages were merged; a reader follows Make slides from the button to Google in a handful of files.
- **Why:** David finds interface-plus-map designs overbuilt and wants code he can read top to bottom. The compiler flags a missing kind.
- **Rules out:** plugin registries, strategy maps, extra layers that only forward calls, or a `default` branch on the layout switch.

### Blocking work off the Swing thread

- **Decision:** every network and file call runs on a virtual thread, and its result comes back on the Swing thread. The UI shows progress, and the button that started a task is disabled while it runs.
- **Why:** a frozen window looks like a crash to an operator.
- **Rules out:** port calls on the Swing thread (a test checks this).

### Standard HTTP with plain time limits

- **Decision:** HTTP uses Google's `NetHttpTransport` and the JDK `HttpClient` with ordinary connect and read timeouts. JDK calls also end at a whole-call limit. Failures map to a fixed set of failure kinds, and the operation that failed picks the message.
- **Why:** the limits exist only so a dead connection does not wait forever. The failure kinds keep messages such as "Your Google Drive is full".
- **Rules out:** a custom transport, reply-size caps, a shared deadline framework, or collapsing the failure kinds.

### Measured layout with bundled fonts

- **Decision:** the app measures text with AWT using fonts bundled with it, so it knows where lines wrap and how many fit on a slide. The template may use only fonts the app can measure; Century Gothic is measured with TeX Gyre Adventor. Slides are split into the fewest pages, then balanced as evenly as possible, and a reference or source line never starts a slide on its own when a line of text can go with it.
- **Why:** slides must not overflow or look lopsided, with no touch-up needed in most weeks.
- **Rules out:** fonts in the template that the app cannot measure, or a fixed lines-per-slide count.

### Hymn text is written as sung

- **Decision:** hymn files hold the lyrics in sung order, repeats written out. There is no "(x2)" collapse and no merging of short blocks.
- **Why:** hymn editors can now edit a hymn directly, so the app should not second-guess what they wrote.
- **Rules out:** automatic repeat detection or lyric clean-up that changes what the editor wrote.

### Hymn storage and "first save wins"

- **Decision:** each hymn is one Markdown file `hymns/<id>.md` in AutoPPTData. Saves, adds and deletes go through GitHub's contents interface with the SHA the edit was based on, so the first save wins and a later save based on an older copy is refused. A refused edit is kept beside the newer shared version; after Check for updates the user can choose Use my text on the newer version or Discard my changes. A successful save drops the local edit. Unsaved edits are kept with the service. The app writes only under `hymns/`. Reset all local hymn edits, in Settings, downloads every hymn again and drops every unsaved edit only when the whole download succeeds.
- **Why:** a handful of trusted editors rarely clash, and a clear refusal is easy to explain. Merging is not worth building.
- **Rules out:** sending the cache's current SHA, moving the base SHA forward on refresh, silent overwrites, merging concurrent edits, or restoring older hymn versions in the app.

### One-time hymn migration stays apart

- **Decision:** the tool that made the first hymn files from the archive of past PPTs lives in its own `migration` source set, off the app's runtime classpath. It wrote files to a local folder for David to review and commit by hand; it never wrote to the shared library. The migration is done and will not run again.
- **Why:** the PowerPoint reader library is large and only the developer needed it, and a bad run must not reach operators.
- **Rules out:** putting migration libraries on the app's classpath, or connecting the tool to the hymn-saving code.

## Security and privacy

### Secrets in one user-only file

- **Decision:** the developer gives each user a setup file with every key (the shared ESV key, the shared-library token and the Google client). The app imports it into `secrets.json` in the app-data folder, together with the user's Google refresh token. `SecretStore` is its only writer. On macOS the folders are `0700` and the files `0600`; on Windows they keep the profile's normal permissions. No OS keychain is used.
- **Why:** users are trusted and fewer than 10, and a keychain adds platform code for little gain. Windows administrators keeping access is an accepted risk.
- **Rules out:** a second writer of `secrets.json`, secrets in the repo, CI or settings files, or keychain code.

### Secrets never in logs, and never read by AI agents

- **Decision:** the log removes every known secret value (from the setup file, `secrets.json` and tokens as obtained). Exceptions are logged as code, kind and class names only. There is no remote logging; errors are shown to the user, who contacts the developer. An AI agent working on AutoPPT never reads `secrets.json`, the setup file or any other file holding secret values. To find a secret, give David one command to run in his own terminal that prints only file names and line numbers, never the values.
- **Why:** a leaked setup file stays usable until David revokes its keys, because none of them expire.
- **Rules out:** logging request bodies, headers or row text; pattern-based redaction in place of known values; a remote log service; an agent opening a secret file "just to check".

### Trusted users, happy path

- **Decision:** all users are trusted and the app is not performance sensitive. What the code protects against is ordinary data loss, UI freezes, Google-account mistakes, tokens in logs, writes outside the cache, duplicate PPTs and layout errors.
- **Why:** fewer than 10 operators known to David. Defences against hostile users cost code that never pays off.
- **Rules out:** hardening against attacks by users, rare races or slow paths.

### Shared-library token limits are an accepted risk

- **Decision:** the shared-library token is a fine-grained token limited to `AutoPPTData` with read and write access to contents, with no expiry. It can write anywhere in that repository, not only `hymns/`. Git history is the undo for a bad write, but not a guaranteed one, and David backs the repository up locally now and then.
- **Why:** GitHub cannot limit a token to one folder, and branch protection on a private repository needs a paid plan.
- **Rules out:** treating Git history as a guaranteed backup.

## Testing and quality

### Tests against fakes, never real services

- **Decision:** network clients are tested against WireMock on `127.0.0.1` or hand-written fakes. No test calls a real service, opens a window or calls `System.exit`, and no mocking library is used. Tests run headless. Real services are used only in hand checks.
- **Why:** the suite must pass on three CI machines with no keys and no network.
- **Rules out:** tests with real keys or real addresses, or adding Mockito or a similar library.

### Coverage floor on `core` only, test-first for pure logic

- **Decision:** `core` must keep at least 80% line coverage, checked in the build. There is no floor on the UI or the adapters. Pure logic in `core` is written test-first; other code is written first and then tested. Tests are compact: thorough layout tests, and a success plus the main failures for each adapter and view model.
- **Why:** the rules that decide the slides live in `core`; a floor elsewhere would push tests of little value.
- **Rules out:** lowering the floor, source-guard tests, or large test suites for adapters.

### Style and build gate

- **Decision:** Spotless with google-java-format is enforced in the build; there is no Checkstyle. `./gradlew build` runs compile, Spotless, the lock check, tests, the coverage floor, the font check, the licence check and the migration tests on Windows x64, macOS Apple Silicon and macOS Intel.
- **Why:** one command is the whole gate, and it is the same locally and in CI.
- **Rules out:** a second style tool, or checks that run only in CI.

### One real PPT before each release

- **Decision:** before each release David makes one real PPT in Google Drive with the release zip.
- **Why:** fakes cannot show how Google Slides renders the text.
- **Rules out:** publishing a release tested only by the automated suite.

## Working rules for changes

### Happy path first, no overbuilding

- **Decision:** build the normal path simply. Drop obscure edge cases when they cost real code, and accept a rare slightly-off result (for example, a hymn of 10 or more slides is measured with the counter "(9/9)" and may run slightly wider). Reviews block only on correctness bugs on the normal path, not on hardening, rare races or speed.
- **Why:** David would rather have code he can read than code that covers cases nobody meets.
- **Rules out:** defensive layers, speculative options or refactors nobody asked for. Before a simplification, check what it removes and what users would see change.

### Who decides what

- **Decision:** an agent decides low-level design itself (code structure, threading, tests, wiring). Anything with a functional, behavioural or user-visible effect goes to David first, with a recommendation.
- **Why:** David owns the product; the agent owns the plumbing.
- **Rules out:** changing on-screen text, slide output, settings or behaviour on an agent's own judgement.

### Commits and builds

- **Decision:** each commit is small and follows a green `./gradlew build` of the same state, including Spotless. The build and the commit are chained so a failed build blocks the commit. David pushes `main`.
- **Why:** with no branch protection, a green build before each commit keeps `main` usable.
- **Rules out:** committing before the build finishes, or pushing `main` without David.

### Keep AutoPPTData in step

- **Decision:** when a test copy of a configuration file under `core/src/test/resources/autopptdata/config/` changes, the same change goes to `AutoPPTData/config/`, and new required keys are pushed before or with the app that needs them.
- **Why:** otherwise Make slides stops for every user with "A setting is missing from the shared library".
- **Rules out:** shipping an app that needs a key the shared library does not have yet.

## Known gaps and open questions

- **Template check font scope.** The template check asks for a measurement font for every font used anywhere in a placeholder box on a tagged slide, while Make slides measures only the font where each placeholder starts. If it ever reports a font that sits only in an empty line, switch it to the placeholder's own font. David has not decided.
- **Setup file kept out of Git.** Neither repository has an ignore rule for setup files. The setup file has no fixed extension, AutoPPT's `.gitignore` has no such entry, and AutoPPTData has no `.gitignore`. Never commit a setup file; adding an ignore rule needs a fixed name or extension first.
- **Log-failure paths in Make slides.** Two paths in `MakeSlidesRun` that run only when writing a log line throws are left as they are on purpose.
- **Blank line that only just fits.** On the next real run, check one Bible passage slide and one Spiritual Wisdom slide where the blank line above the reference or source line only just fits; the line must stay inside the box.
- **Network capture.** No capture has confirmed that a start-up and one Make slides run reach only Google, GitHub and ESV. Adapter tests check the addresses.
- **Contrast.** Apart from a few measured colours (the muted greys, the accent and the ⊕ button), the service builder and hymn screens have not been measured for 4.5:1 contrast, and none of them in the dark theme. The start-up, setup and error screens were checked in the light theme, and the new-version screen in both themes.
- **Intel Mac zip.** The Intel zip is built but has never been opened on an Intel Mac, so its first open, version display and update in place are untested.
- **Developer-only checks.** The template check has not been run against the real template or beside an open AutoPPT. GitHub's real answer to two saves of one hymn (first save wins) has been tested only against a fake.
- **Hand checks not ticked.** Importing a real setup file by drag and drop and by Browse, several failure cases (a failure after the copy, a slow template, a full Drive, no template access, an expired sign-in, an interrupted first download) and a full Windows pass are covered by automated tests but not by hand.
- **After launch.** The 10-minute goal is checked by timing one operator's first full build. The legacy app is retired after operators have used AutoPPT for 4 consecutive Sundays with no touch-up needed.
