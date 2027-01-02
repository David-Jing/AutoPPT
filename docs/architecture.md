# AutoPPT architecture

How AutoPPT is built, for whoever changes the code next. What the app does is in [requirements](requirements.md); why it is built this way is in [decisions](decisions.md). The commands are in [AGENTS.md](../AGENTS.md).

AutoPPT is a Java 21 Swing desktop app for Windows x64 and macOS (Apple Silicon and Intel). The operator builds a service (a list of rows, one per slide type) and presses **Make slides**. The app copies a Google Slides template into the operator's Drive, fills it from Bible passages (ESV), hymns and settings (the shared library, the `AutoPPTData` GitHub repository), and opens the result.

## Modules and dependency direction

Five Gradle modules, listed in `settings.gradle.kts`:

| Module | Holds | Depends on |
|---|---|---|
| `core` | All rules: configuration, layout and pagination, the service, the Make slides run, start-up, setup, hymn sharing, the template check, local files, secrets, logging safety. Owns every port (interface) to the outside. | no other module; only `jakarta.inject`, SLF4J API, Jackson (JSON and YAML) and commonmark |
| `google` | Google sign-in, Slides and Drive, the connectivity probe. | `core` (api) |
| `esv` | The ESV passage client. | `core` (api) |
| `library` | The shared library: cache, refresh, full download, hymn writes, and the update check against GitHub releases. | `core` (api) |
| `app` | The Swing screens, view models, Guice wiring, logging set-up, `Main` and the template check command. | all four |

```mermaid
graph TD
  app --> google
  app --> esv
  app --> library
  app --> core
  google --> core
  esv --> core
  library --> core
```

Rules that keep this shape:

- `core` never imports `google`, `esv`, `library` or `app`, and has no Swing, no Guice and no HTTP client. It uses only `jakarta.inject` annotations.
- `google`, `esv` and `library` never depend on each other. Each implements ports from `autoppt.core.ports` and converts every failure into a `PortFailure`.
- Only `app` knows all modules; `app/src/main/java/autoppt/app/AppModule.java` binds ports to adapters.
- A new outside service means a new port in `core/src/main/java/autoppt/core/ports/`, an adapter in the module for that service, and a binding in `AppModule`.

Ports and where they are implemented:

| Port (`autoppt.core.ports`) | Implementation |
|---|---|
| `ConnectivityProbe` | `google/.../HttpsConnectivityProbe` |
| `GoogleAuthPort` | `google/.../GoogleAuth` |
| `TemplateReaderPort` | `google/.../TemplateReader` |
| `TemplateCopyPort`, `SlideWriterPort` | `google/.../SlideWriter` (one singleton for both) |
| `SlidesCleanerPort` | `google/.../SlidesCleaner` |
| `BibleSource` | `esv/.../EsvClient` |
| `LibrarySyncPort` | `library/.../LibrarySync` |
| `HymnStorePort` | `library/.../HymnStore` |
| `ReleaseCheckerPort` | `library/.../ReleaseChecker` |

`PortFailure` is the only exception that crosses a port. Its `Kind` is one of `ConnectionLost`, `TimedOut`, `SignInExpired`, `KeyRejected`, `RateLimited`, `ServerBusy`, `NotFound`, `AccessDenied`, `Conflict`, `DriveFull`, `Malformed`, `NeedsAppUpdate`, `TooLarge` and `Unexpected`, with a stable code. Its message never holds a reply body, a secret or typed text.

## Packages and key classes

Paths below are under `<module>/src/main/java/autoppt/<module>/`.

### core

| Package | Key classes |
|---|---|
| `config` | `Configuration` reads the five configuration files from the cache or the developer's folder into a `ConfigurationSnapshot`. `AppConfig`, `SlideType`, `Preset`/`PresetRow`, `LayoutSettings`, `FontMap`/`FontMetrics` hold each file's values. `LayoutKind` and `EditorKind` map the strings of `slide-types.yaml`. `SettingsCheck` finds settings a run needs but lacks. `SafeParsing` is the one safe JSON and YAML mapper. `SchemaVersionReader` checks `schemaVersion`. `DevConfigFolder` is the developer's override. |
| `layout` | `PassageLayout`, `HymnLayout`, `TextBlockLayout` and `SimpleSlideLayout` turn one row into a `PlannedRow`. `Paginator` places measured blocks on slides. `TextMeasurer` measures text with the bundled font. `Titles` fits titles. `ChapterReferences` builds reference lines. `KindNeeds` lists the placeholders each layout kind needs. `SlideText` holds fixed slide text. `LayoutException` is a row that cannot be laid out. |
| `run` | `MakeSlidesRun` runs Make slides. `RunRequest` is its input, `RunListener` receives row events, `RunOutcome` is the end. `MissingContent` is the shared rule for "this row still needs text". `SupportFacts` is the run's part of the support details. |
| `service` | `ServiceBuilder` is the service being built (Swing thread only). `ServiceSnapshot`/`RowSnapshot` are immutable copies for saves and runs. `ServiceStore` reads and writes `service.json`. `LocalHymnEdit`, `HymnCopy` and `HymnRowState` are a hymn row's local edit and what it shows. `AddSlideMenu` builds "+ Add slide". |
| `startup` | `Startup` runs the start-up flow and returns a `StartupResult`. `SavedData`/`SavedDataReader` say which wizard step is missing. `StartupStatus`, `StartupNote`, `StartupTimeLimit`. |
| `setup` | `SetupService` checks a setup file (ESV key and library token) and saves its keys. |
| `secrets` | `SecretStore`/`FileSecretStore` own `secrets.json`. `SetupKeys` (five values) and `Secrets` (plus the Google refresh token). |
| `settings` | `UserSettings` owns `settings.json`. |
| `hymns` | `ShareHymn` (Save for everyone, Add hymn, Delete for everyone), `ResetHymnEdits`, `HymnLyrics` (split typed lyrics into blocks), `HymnIds`. |
| `check` | `TemplateChecker` compares template and configuration; `CheckReport`, `Problem`, `Notice`. |
| `model` | The records that cross ports: `TemplateInfo`, `TemplateSlide`, `Placeholder`, `Passage`, `Verse`, `Hymn`, `PlannedRow`, `PlannedSlide`, `StyledRange`, `SlidesFile`, `ReleaseInfo`, `Version` and others. |
| `files` | `AppDataLocation` (the app-data folder and its file names), `PrivateFiles` (owner-only folders, atomic writes), `PlatformPermissions`. |
| `log` | `Redactor`, `RedactorHolder`, `SafeThrowableFormatter`, `LogRef`. |
| `errors` | `ErrorModel` builds the error dialog's texts and "Copy details for support". |
| `time` | `RetryOnce`, `Sleeper`, `MonotonicClock` (all injected so tests control time). |
| `update` | `ReleaseChoice` decides what the latest release means for this computer; `Platform` names the three zips. |
| `dates` | `ServiceDates`, `ServiceDate`: the coming Sunday and date formats. |
| (root) | `Messages` reads `core/src/main/resources/autoppt/core/messages.properties`. |

### google

`GoogleAuth` (PKCE sign-in through `LoopbackReceiver`, token refresh; singleton), `GoogleClients` (the Slides and Drive clients and the one way every call runs), `GoogleFailures` (maps errors to failure kinds by reason, not just status), `TemplateReader` and `PresentationReading` (tags, placeholders, resolved fonts and anchoring, schedule roles, hymn backgrounds), `SlideWriter` (copy, clear notes, write rows, finish, mark, trash), `DerivedIds` (object ids fixed before the batch, so the batch's later requests can name the new slide and shapes; the same row always gets the same ids, so a retry of a batch that already went through fails with `_400_ID_NOT_UNIQUE` instead of making the slides twice), `SlidesCleaner` (find and trash earlier PPTs), `HttpsConnectivityProbe`, `GoogleEndpoints`, `BrowserOpener`, `PortFailureCarrier`.

### esv

`EsvClient` (one request per passage, error mapping, partial-passage detection, Psalm 119 heading removal) and `EsvEndpoints`.

### library

`LibrarySync` (cache, refresh, full download, swap), `FileService` (requests and error mapping for the GitHub file service), `ArchiveExtractor` (reads the tar.gz), `CacheMarker` (`library/complete.json`), `LibraryPaths` (which paths are kept), `ProgressBody`, `HymnFile` and `HymnFileWriter` (the hymn file format), `HymnStore` (PUT and DELETE of one hymn), `ReleaseChecker` (update check), `LibraryEndpoints`.

### app

| Package | Key classes |
|---|---|
| (root) | `Main`, `StartupOrder`, `AppModule`, `ScreenFlow` (which window shows when), `SingleInstanceGuard`, `AppInfo` (the version). |
| `work` | `BackgroundWork`, `VirtualThreadBackgroundWork`, `TaskKind`, `UiThread`. |
| `startup` | `StartupViewModel`, `StartupScreen`, `AppSavedDataReader`. |
| `wizard` | `WizardViewModel`, `WizardWindow`, `WizardKeyboard`. |
| `main` | `MainWindowViewModel` (the only caller of `ServiceBuilder`), `MainWindow`, `SlideList`, `RowRenderer`, `UndoHistory`, `WindowPlace`. |
| `editor` | `EditorPanel` picks one editor per row by `EditorKind`: `PassageEditor`, `SermonEditor`, `HymnEditor`, `TextEditor`, `CatechismEditor`, `QuoteEditor`, `ScheduleEditor`, `HeaderEditor`, `TitleOnlyEditor`, `StaticNote`, `GoneTypeNote`. `EditorView` is what the view model says to show. Helpers: `TextBox`, `TextMarkers`, `TextWarning`, `Items`, `PastedItems`, `HymnSearch`, `ScheduleRolesViewModel`. |
| `run` | `RunFactory` (the interface that makes a `MakeSlidesRun` per run; its `@Provides` method in `AppModule` wires the layouts), `ToUi` (moves run events to the UI thread), `ProgressViewModel`, `ProgressLines`. |
| `settings` | `SettingsViewModel`, `UpdateChecks`, `HymnResets`. |
| `connection`, `cover` | `ConnectionMonitor` (5-second probe loop), `CoverViewModel`, `ConnectionCover` (shown when offline: an application-modal dialog of its own, owned by the topmost modal window, not the frame's glass pane, which would leave an open dialog such as Settings uncovered). |
| `dialogs` | Every dialog (`ErrorDialog`, `ProgressDialog`, `SettingsDialog`, hymn dialogs, download dialogs, confirmations). `Dialogs` holds what they share. |
| `error` | `ErrorViewModel`. |
| `ui` | `Themes`, `UiText` (reads `app/src/main/resources/autoppt/app/messages.properties`), small Swing parts (`StatusLine`, `StatusIcon`, `CutLabel`, `AccentButton`, `FieldUndo`, `OrderedFocus`, `WidthFollowingPanel` and others) and pure helpers (`Contrast`, `Widths`, `Dates`). |
| `log` | `AutoPptLogConfigurator`, `RedactingMessageConverter`, `SafeThrowableConverter`, `SafeUncaughtExceptionHandler`. |
| `check` | `CheckTemplateMain`, `CheckReportPrinter`. |

## Dependency injection

One Guice injector, built once in `Main` from `AppModule`. Constructor injection only, with `jakarta.inject.Inject`.

- `Main` builds the objects that must exist before anything logs or uses a key and passes them into `AppModule`: `AppDataLocation`, `PrivateFiles`, the `Redactor`, the loaded `SecretStore`, the `UiThread` and the optional `DevConfigFolder`.
- `AppModule` binds ports to adapters and the fixed production endpoints (`GoogleEndpoints.production()`, `EsvEndpoints.production()`, `LibraryEndpoints.production()`). No address comes from user input; tests pass their own endpoints.
- Singletons where state is shared: `GoogleAuth` (cached token, waiting sign-in), `SlideWriter` (the copy made ready by `TemplateCopyPort` is the one `SlideWriterPort` writes), `LibrarySync`, `HymnStore`, `EsvClient`, `TemplateReader`, the probe, `MainWindowViewModel`, `SettingsViewModel`, `ScheduleRolesViewModel`, `ServiceStore`, `UserSettings`, `ErrorModel`, `SetupService`, `Startup`.
- `Configuration` is not a singleton: it reads the developer's folder when one is set, otherwise the library cache.
- `RunFactory` makes a new `MakeSlidesRun` with new layouts for each run, so each run gets a fresh, unseeded random generator for hymn backgrounds.
- `CheckTemplateMain` builds the same injector.
- `AppModuleTest` builds every view model from the production bindings; `GoogleWiringTest` checks the shared singletons.

## Threading model

- Swing code and every view model run on the Swing event thread. View models see it as `UiThread` (`UiThread.swing()` in the app), so tests give their own thread and need no Swing.
- Every port call and every file read or write runs off the Swing thread through `BackgroundWork`. `VirtualThreadBackgroundWork` starts each task on its own virtual thread. The result, the failure and each event a task sends with `toUi` are posted back to the UI thread. `SwingWorker` is not used.
- At most one task of each `TaskKind` runs at once; a second one is refused. The kind is freed before the end is posted, so a listener can start the next task of the same kind (for example Try again).
- A task that throws something other than `PortFailure` is logged safely and reported as `Unexpected` with the code `TASK_<KIND>_UNEXPECTED`.
- Data handed to a background task is immutable: `ServiceSnapshot`, `HymnShareRequest`, `ConfigurationSnapshot`.
- `MakeSlidesRun` also has a process-wide guard, so a second run while one goes ends at once.
- `LibrarySync` fetches refreshed files up to 4 at a time on virtual threads.
- `PortCallsOffUiThreadTest` (with `UiThreadGuard`) fails if any port, `UserSettings` or `ServiceStore` call happens on the UI thread.

## Start-up sequence

`app/.../Main.java`, in this order:

1. Set a silent default uncaught-exception handler, so nothing reaches the console.
2. `StartupOrder.prepare`: put the one `Redactor` in `RedactorHolder`, create the owner-only app-data, `library/` and `logs/` folders, and only then create the first logger (Logback would otherwise make `logs/` with ordinary access). If the folders cannot be made the app exits with nothing written. The logging uncaught-exception handler replaces the silent one.
3. Take the single-copy lock (`SingleInstanceGuard`, an OS file lock on `autoppt.lock`). A second copy shows "AutoPPT is already open" and exits.
4. Delete stale temporary files (only now that the lock is held).
5. Load `secrets.json`, which registers every value with the redactor before any key is used.
6. Install the `java.util.logging` bridge.
7. Open the developer's configuration folder if `autoppt.dev.configDir` is set. A problem shows a message and exits.
8. Build the injector, read the saved theme (`StartupOrder.startTheme`, light if none), then on the Swing thread apply the theme and call `ScreenFlow.start()`.

`ScreenFlow` shows the start-up screen and runs `StartupViewModel`, which runs `core`'s `Startup.run` as one `STARTUP` task. The phases (`StartupViewModel.Phase`):

```mermaid
flowchart TD
  A[Checking connection] -->|no| NC[No connection: recheck every 5 s]
  NC --> A
  A -->|yes| B[Checking for updates: ReleaseChecker]
  B -->|newer release| NV[New version: Download or Continue]
  NV -->|Continue| C
  B -->|none or failed| C{Saved data complete?}
  C -->|keys, name or sign-in missing| W[Wizard at first missing step]
  C -->|no complete cache| D[Full download]
  C -->|complete cache| R[Refresh]
  R -->|more than 20 changed files| D2[Full download over the cache]
  R --> G
  D2 --> G
  D -->|failed| LNA[Library not available: Try again]
  D -->|needs app update| UR[Update required]
  D --> G[Getting ready: read configuration]
  G -->|configuration unreadable| UR
  G --> M[Main window]
```

- The connection check (`HttpsConnectivityProbe`) asks `https://www.google.com/generate_204` and expects 204; a captive portal counts as not connected. It and the update check share `StartupTimeLimit.SHORT_CALL`.
- The update check (`ReleaseChecker`) fetches the latest release of the app repository with no key and keeps only download links under the repository's release address. A failed update check is silent.
- A failed refresh, or a failed full download over a complete cache, opens with the old cache and a note in the main window's bottom bar. A refresh that finds a too-new file adds a "newer version needed" note. A `KeyRejected` refresh adds "new setup file needed".
- The wizard (`WizardViewModel`) has four steps: 1 the setup file, 2 the name, 3 Google sign-in, 4 the library download. `SavedData.firstMissingStep` picks where it opens. The same view model runs the sign-in-again variant from the main window.
- After start-up opens a window, `ScreenFlow` starts `ConnectionMonitor` (a `CONNECTION_MONITOR` task that probes every 5 seconds). A lost connection shows the `ConnectionCover` over whichever window is open.
- Every way of quitting from the main window (close button, Cmd+Q through the macOS quit handler, Quit on the cover) goes through the main window's closing steps, so the service and the window place are saved first.

## The Make slides run

`MainWindowViewModel` freezes the service into a `RunRequest` (template id, service date, rows, the delete-last-week setting from `UserSettings`), asks `RunFactory` for a run over the current `ConfigurationSnapshot`, and starts it as a `RUN` task. `ToUi` posts each row event to `ProgressViewModel`. The run itself is `core/.../run/MakeSlidesRun.java`:

```mermaid
sequenceDiagram
  participant Run as MakeSlidesRun
  participant Reader as TemplateReader
  participant ESV as EsvClient
  participant Layout as Layouts
  participant Writer as SlideWriter
  participant Cleaner as SlidesCleaner
  Run->>Reader: checkAccess, read template
  Run->>Run: mark rows that cannot be made, SettingsCheck
  loop each row in order
    Run->>ESV: fetch passage (if any)
    Run->>Layout: lay out row into PlannedRow
  end
  alt any row is a Problem
    Run-->>Run: other rows Skipped, nothing written
  else every row planned
    Run->>Writer: copyTemplate (marked in-progress)
    Run->>Writer: clearNotes
    loop each row
      Run->>Writer: writeRow (one batchUpdate)
    end
    Run->>Writer: finish, markFinished (marked slides)
    Run->>Cleaner: trash last week's PPT (if on), trash in-progress leftovers
  end
```

1. **Read the template.** `TemplateReaderPort.checkAccess` (can it be read and copied, never cached) then `read`: every slide's `autoppt:` tags from its speaker notes, the placeholders (`{Title}`, `{Text}`, `{Date}` and schedule-role keys) with box size, resolved font, line spacing and vertical anchoring, the schedule roles and the `autoppt:hymn-background` pool. Inherited styles are resolved up the placeholder parent chain (slide, layout, master), as the Slides API leaves them unset.
2. **Early problems.** A row whose slide type is gone or has no name, a hymn row with no hymn, a passage row with an empty passage, and missing content (`MissingContent`) are Problems.
3. **Settings check.** `SettingsCheck` runs once before any passage is fetched. A missing setting or an unknown layout kind stops the run with "A setting is missing from the shared library. Ask the developer."
4. **Plan every row in list order.** Fetch the passage through `BibleSource`, then lay out with the layout for the row's `LayoutKind`. Any Problem means all or nothing: the rows that checked out are Skipped and no PPT is made. If every row checks out but none has slides, the run ends with no PPT.
5. **Write.** Only now is anything written to Drive:
   - `copyTemplate`: Drive `files.copy` with the name from `app.yaml`'s `pptName` (`{date}` as `yyyy-MM-dd`) and the app property `autoppt = in-progress`. Never retried.
   - `clearNotes`: one `batchUpdate` emptying every speaker-notes shape, so tags never reach Presenter View. The writer keeps the slides as read before clearing.
   - `writeRow` per row: one atomic `batchUpdate` with a `duplicateObject` per planned slide (object ids from `DerivedIds`), `replaceAllText` scoped to the new slide, title size, moved `{Text}` box, text and paragraph styles and bullets. Planned speaker notes are written after the batch.
   - `finish`: one `batchUpdate` that orders the written slides and deletes the original template slides. It sends one `updateSlidesPosition` per slide, because a request naming several slides must list them in their current order. `markFinished` sets `autoppt = slides`.
   - `clearNotes` and `writeRow` go through `RetryOnce`: one more try after `RateLimited` or `ServerBusy`, waiting the server's hint capped at 5 s, or 2 s.
6. **Failure after the copy.** The run stops and moves the copy to the Trash (`trashCopy`, never a delete), except on `ConnectionLost`, which leaves the copy marked in progress. `SignInExpired` and `DriveFull` keep their own message (`MakeSlidesRun.afterCopy`); every other failure, a refused key included, says "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again.
7. **Clean-up after a finished run.** When the delete-last-week setting is on, `SlidesCleaner.mostRecentEarlier` finds the newest earlier file the user owns marked `autoppt = slides` and trashes it. Then every leftover marked `in-progress` is trashed. A clean-up failure only adds a line; it never changes the outcome.

The template tags are described in `TemplateChecker` and `PresentationReading`: `autoppt:<kind>` or `autoppt:<kind> <name>`, unique except `autoppt:hymn-background`, which marks the pool of hymn backgrounds by index.

## Layout, pagination and font measuring

- Each layout takes a row, its slide type's tag and settings, the `TemplateInfo` and (for passages) the fetched `Passage` pieces, and returns a `PlannedRow`: `PlannedSlide`s naming the template tag to duplicate, the text for each placeholder, `StyledRange`s, an optional small title size, and notes. Layouts never call a port.
- `PassageLayout`: each piece and each chapter starts a slide. Each verse is one paragraph with a raised number and a hanging indent set by `verseTextStart` or the widest number plus `verseNumberGap`/`wideVerseNumberGap` spaces. A `passage` row ends each chapter with a right-aligned reference line; a `reference-passage` row is titled with the reference instead.
- `HymnLayout`: blocks in file order; a line too wide is split at punctuation between `hymnSplitFrom` and `hymnSplitTo`, else near the middle. Titles get " (n/N)"; the title is measured with " (N/N)", and the layout is worked out again whenever the page count outgrows the counter it was measured with (a 2-line title can add a page). All of one hymn's slides share one background, picked at random from those not yet used in this run.
- `TextBlockLayout`: announcements, supplications, catechism and quotes, from Markdown (commonmark) with bold, italic, lists and links.
- `SimpleSlideLayout`: headers with the date, the Sermon Header, the schedule, title-only and static slides. (The Offering is a passage type.)
- `Titles`: one line at the template size, else the box size times the type's `titleSmallScale` (rounded down), on one line or on two as Slides wraps it; one too long for two lines is cut with "…". It reports whether the title takes two lines at that size, which is when `HymnLayout` moves `{Text}` down.
- `Paginator`: fills pages with whole measured blocks (which fixes the fewest page count), splits a block taller than a page at a line, keeps a keep-with-previous block (a reference or source line) with the block before it, then balances the pages by the smallest sum of squared line counts.
- `TextMeasurer`: measures with `java.awt.Font` and one fixed `FontRenderContext` (no transform, anti-aliased, fractional widths) using the bundled TeX Gyre Adventor regular and bold (`core/src/main/resources/fonts/`, with its GUST licence), which stands in for Century Gothic. `fonts.yaml` maps each template font to its measurement font and gives `lineHeight` (a multiple of the font size) and `widthScale`. The usable width is the box width less `sideInset` on each side; the usable height is the box height less `safetyMargin`; a line is `lineHeight` times the font size times the placeholder's line spacing from the template. The fixed context makes line breaks the same on every computer and OS; the layout tests pass with the same expected breaks on all three CI runners. Never measure through a window's `Graphics`, which depends on the screen.
- No layout value has a fallback. A value a row needs but the configuration lacks stops the run at the settings check, and a template fact that is missing is a `LayoutException` with a reason.
- [Layout calibration](layout-calibration.md) explains each value and how to tune it.

## Configuration

The five configuration files live in `AutoPPTData/config/` and arrive with the shared library. The app only reads them. A test copy lives in `core/src/test/resources/autopptdata/config/`; `AutoPptDataFilesTest` parses it, so keep the two copies identical.

| File | Holds |
|---|---|
| `app.yaml` | `templates`: a list of `{id, language, presentationId}` (`presentationId` defaults to `id`); the app uses the English (`en`) template's `presentationId`. `pptName`: the name of each PPT made, with `{date}`. |
| `slide-types.yaml` | `types`: one entry per slide type, in "+ Add slide" order. `key` (identity, stored in presets and `service.json`), `name`, `tag` or ordered `tags`, `layoutKind`, `editor`, `defaultTitle`, and per type as needed `hasTitle` (every type whose layout kind is not `static` or `schedule`: whether its slide has a `{Title}` and its row a Title field; `false` only on a `passage` type, reported by `SettingsCheck` on any other kind), `titleMaxLength`, `titleSmallScale`, `numberedItems`, `passageTag`. Several types may share a tag. |
| `presets/normal.yaml` | `rows`: the default service, each a slide-type key and an optional title. The only preset read. A row with an unknown key is skipped. |
| `layout.yaml` | Global layout values in points: `verseGap`, `blockGap`, `paragraphGap`, `safetyMargin`, `sideInset`, `referenceRightIndent`, `verseTextStart`, `verseNumberScale`, `verseNumberGap`, `wideVerseNumberGap`, `hymnSplitFrom`, `hymnSplitTo`, `emptyRoleText`. `sourceIndent` is not read but kept for older app versions. |
| `fonts.yaml` | `fonts`: template font to measurement font. `metrics`: `lineHeight` and `widthScale` per template font. |

Rules:

- Every file starts with a whole-number `schemaVersion` (today 1), checked by `SchemaVersionReader`. A higher version than the app knows is `NeedsAppUpdate`; a missing, non-whole or unparsable one, or a file over 1 MB, is `Malformed`. Unknown keys are ignored. Adding an optional key keeps the version; removing, renaming or changing the meaning of a key raises it, together with an app release.
- Two levels of "required". The structure is checked when the files are read at start-up: the lists, each template's `id` and `language`, each type's `key`, tag and `layoutKind`, and each preset row's `type`. A failure there is `Malformed` and shows the update-required screen. Every other value is optional when read and checked by `SettingsCheck` at Make slides, only for the slide types the service uses. A value that is present but out of range (for example `verseNumberScale` above 1, or `hymnSplitFrom` above `hymnSplitTo`) fails the read as `CONFIG_BAD_LAYOUT`, which also shows the update-required screen. So a new required key must be in `AutoPPTData` before or together with the app release that needs it, or Make slides stops with "A setting is missing from the shared library".
- The cache never replaces a readable file with a too-new one. A too-new or unreadable configuration file with no readable cached copy blocks start-up with the update-required screen.
- **Developer override.** `./gradlew :app:run -PdevConfigDir=<folder>` sets the JVM property `autoppt.dev.configDir` (on the `run` and `checkTemplate` tasks only, never in the packaged app). `DevConfigFolder` then reads all five files from that folder, laid out like `config/`, on every start. One WARN line in the log names the folder. Everything else (hymns, sign-in, download) still comes from the library.

## Shared library: download, cache and hymns

The shared library is a GitHub repository (owner and name from the setup file's `libraryRepository`, read with the setup file's `libraryToken`, branch `main`) holding `hymns/` and `config/`. `LibraryEndpoints.production()` points at `https://api.github.com/` and the archive origin `https://codeload.github.com`.

- **Listing:** the branch's latest commit, then its tree, so a refresh and a full download come from one snapshot.
- **Refresh (each start and Check for updates):** compare the listing with the per-file SHAs in `library/complete.json`. Up to 20 changed files are fetched, 4 at a time, into `library/.staging/`. More than 20 means a full download.
- **Full download:** one tar.gz of the commit. The redirect is followed by hand, without the `Authorization` header and only to the archive origin. `ArchiveExtractor` strips the single top folder and keeps only `hymns/<id>.md` and the `.yaml`/`.yml` files under `config/`, with safe names (no links, no `..`); anything else is skipped (`LibraryPaths`). Progress is by bytes read. Five-minute limit, no size cap.
- **Swap:** when every file has arrived, the marker is renamed to `complete.json.swapping`, staged files are moved in, a new marker is written, and the `.swapping` file is deleted. A start that finds `.swapping`, no marker, or a file whose SHA does not match the marker treats the cache as not complete.
- **GitHub replies.** GitHub answers 404, not 403, when a token cannot see a private repository, so a 404 on the listing, the archive or the token check is `KeyRejected` ("new setup file needed"). A 404 for one file while the listing works skips that file (`FileService.Missing.NOT_FOUND`). On a hymn write, 409 is `Conflict`, a 422 on an add is `Conflict` (the id already exists: someone added it first), a 404 on a save is `Conflict` (the file was deleted since it was read), a 404 on a delete counts as success (the hymn is already gone), and a 404 on an add is `Unexpected`.
- **Timeouts:** 10 s to connect, then a whole-call limit: 5 minutes for listings and downloads, 5 s for the token check, and 30 s for a hymn write (`HymnStore`).
- **Hymn files** (`hymns/<id>.md`, read by `HymnFile`, written by `HymnFileWriter`): YAML front matter between `---` lines (`schemaVersion`, `id`, `title`, `language`, `aliases`, optional `updated` and `updatedBy`; unknown keys are kept in order and written back), then the lyrics in sung order, blocks separated by blank lines. UTF-8, BOM and CRLF tolerated. A bad or too-new hymn is skipped and reported; the rest load. `HymnFileWriter` writes every string value in double quotes and keeps no YAML comments, so the first app save of a hand-edited file shows quoting changes and drops its comments.
- **Writes** (`HymnStore`): one `PUT` or `DELETE` on `hymns/<id>.md`, with no retry. First save wins: the request sends the SHA it was based on, and a stale one is `Conflict`. After a write, `ShareHymn` records the returned file in the local cache through `LibrarySyncPort`, so no refetch is needed. It records the exact bytes sent (`Written.content`), never a file rebuilt from the `Hymn`: the cache checks each file against its Git blob SHA, and one mismatch makes the whole cache not complete. `ResetHymnEdits` runs a full download and the caller clears every local hymn edit on success.

## Data on disk

The app-data folder (`AppDataLocation`) is `%APPDATA%\AutoPPT` on Windows and `~/Library/Application Support/AutoPPT` on macOS. On macOS folders are `rwx------` and files `rw-------`; on Windows files keep the profile's inherited permissions. Every write goes through `PrivateFiles`: an owner-only temporary file in the same folder, forced to disk, then moved over the target, so a failed write (for example a full disk) keeps the old file.

| Path | Format | Owner |
|---|---|---|
| `secrets.json` | JSON: `googleClientId`, `googleClientSecret`, `esvKey`, `libraryToken`, `libraryRepository`, and `googleRefreshToken` once signed in. No `schemaVersion`. Unknown keys kept. | `FileSecretStore` only |
| `settings.json` | JSON: `userName`, `theme` (`light` or `dark`), `deleteLastWeeks`, `windowBounds`. No `schemaVersion`. Unknown keys kept; a missing or unreadable value reads as its default. | `UserSettings` |
| `service.json` | JSON: `serviceDate` and `rows`, each `{id, type, settings}`; `type` is a slide-type key. Unknown keys kept at every level; a wrong-typed known value is dropped on load and logged without its value. An unreadable file is deleted, a new service starts, and the app says so once. | `ServiceStore` |
| `library/` | The cache: `config/`, `hymns/`, `complete.json` (commit, tree, counts and a SHA per file), `.staging/` during a download. | `LibrarySync` |
| `logs/` | `autoppt.log` and up to 4 older files of 1 MB each; `check-template.log` for the template check. | Logback via `AutoPptLogConfigurator` |
| `autoppt.lock` | Empty; an OS file lock held while the app runs. | `SingleInstanceGuard` |

The setup file the developer hands to each operator is YAML with `schemaVersion` and the five keys of `SetupKeys`. `SetupService` reads it (at most 1 MB), registers every value with the redactor, checks the ESV key and the library token, and only then saves the keys. Hymn files and configuration files carry `schemaVersion`; local files do not.

## External services and how tests fake them

| Service | Adapter | Notes | In tests |
|---|---|---|---|
| Google OAuth | `GoogleAuth`, `LoopbackReceiver` | Browser sign-in with PKCE (S256) and `state`, a loopback server on `127.0.0.1` at a random port, a 5-minute wait. Both required scopes must be granted, each compared exactly; extra scopes are not refused. Tokens are registered with the redactor on receipt. | `FakeGoogleServer` (WireMock) in `google` tests; `FakeGoogleAuth` in `core` testFixtures |
| Google Slides and Drive | `TemplateReader`, `SlideWriter`, `SlidesCleaner` over `GoogleClients` | Google library transport with its own retries and redirects off; the run decides what to retry. Only files the user owns (`'me' in owners`) are listed for clean-up. | `FakeGoogleServer` and `SlidesFixtures`; `FakeGoogleSlides`, `FakeSlidesCleaner`. The standard transport has no `PATCH`, so Drive `files.update` (mark, trash) goes as `POST` with `X-HTTP-Method-Override: PATCH`; stubs must match that. |
| Connectivity | `HttpsConnectivityProbe` | `generate_204`, redirects not followed, never throws. | WireMock; `FakeConnectivityProbe` |
| ESV API | `EsvClient` | `https://api.esv.org/v3/passage/text/`, key in `Authorization: Token`, 10 s limit. Over 500 verses, a whole book, or a partial reply is `TooLarge`. | WireMock in `EsvClientTest`; `FakeBibleSource` |
| Shared library (GitHub contents and archive) | `LibrarySync`, `FileService`, `HymnStore` | As described above. | WireMock and `TestArchive` in `library` tests; `FakeLibrarySync`, `FakeHymnStore` |
| GitHub releases (update check) | `ReleaseChecker` | `https://api.github.com/repos/David-Jing/AutoPPT/releases/latest`, no key, short limit. `ReleaseChoice` picks this computer's zip. | WireMock in `ReleaseCheckerTest`; `ScriptedReleaseChecker` |

The fakes in `core/src/testFixtures/java/autoppt/core/fakes/` take a `FailureScript` to throw chosen failures on the next calls. `FakeServiceStore` is there too. `CountingPrivateFiles` and `FailingPrivateFiles` (in `core/src/testFixtures/java/autoppt/core/files/`) cover local files, and `ConfigFiles` (in `core/src/testFixtures/java/autoppt/core/testing/`) writes a small valid configuration into a test cache.

## Errors and logging

- **Failure flow.** Adapters map every error to a `PortFailure` kind and code. Codes name the call and the status or rule, for example `ESV_PASSAGE_PARTIAL`, `DRIVE_COPY`, `CONFIG_FIELD_MISSING` or `TASK_RUN_UNEXPECTED`, never a reply body. View models turn kinds into plain messages from the message bundles. `ErrorModel` builds the error dialog and "Copy details for support" from fixed fields only (app version, OS, Java version, code, exception class, the affected row and its reference), all passed through the redactor.
- **Logging set-up.** `AutoPptLogConfigurator` configures Logback in code (registered in `app/src/main/resources/META-INF/services/ch.qos.logback.classic.spi.Configurator`; there is no `logback.xml`). One rolling file appender, no console appender, Logback's own status silenced. `autoppt.*` loggers at INFO (DEBUG when `autoppt.log.level` or `AUTOPPT_LOG_LEVEL` says so), everything else at WARN. `java.util.logging` is bridged in. `autoppt.log.dir` moves the log folder (the tests use it).
- **Line format.** Short lines of an area, an event and `key=value` pairs, for example `startup refresh failed code=... kind=...` or `run clean leftovers=2 trashed=2`.
- **Never logged:** secrets (keys, tokens, auth codes, the PKCE verifier, the client secret), exception messages, reply bodies, passage text, lyrics, hymn titles, user names and Drive file names. `RedactingMessageConverter` removes every registered secret from each message. `SafeThrowableConverter` writes only codes, kinds, class names and stack frames. Typed text that is logged (a passage reference as typed, the canonical reference) goes through `LogRef`: control characters removed, redacted, cut to 100 characters, quoted.
- **Crashes.** `SafeUncaughtExceptionHandler` logs the safe text of any uncaught exception on any thread. The JVM runs with `-XX:-HeapDumpOnOutOfMemoryError -XX:-CreateCoredumpOnCrash`, so no dump can hold secrets.

## UI structure

- **View models hold the rules; Swing views only draw.** Each screen has a view model with no Swing in it (`StartupViewModel`, `WizardViewModel`, `MainWindowViewModel`, `SettingsViewModel`, `ProgressViewModel`, `CoverViewModel`, `ErrorViewModel`, `NewHymnViewModel`, `ScheduleRolesViewModel`). It exposes an immutable `State` and tells a `Listener`; the view renders the whole state each time. Keyboard order and default buttons are also worked out without Swing (`WizardKeyboard`, `OrderedFocus`), so they are tested headless.
- **`ScreenFlow`** owns which window is open: start-up screen, then the wizard or the main window; sign-in-again from the main window and back; the settings, error and progress dialogs; and the connection cover.
- **Main window.** `MainWindow` has the `SlideList` on the left and the `EditorPanel` on the right. `MainWindowViewModel` is the only caller of `ServiceBuilder`; it saves the service in the background after each change (`SERVICE_SAVE`) and keeps undo and redo in memory (`UndoHistory`).
- **Themes.** FlatLaf Light or Dark (`Themes`), chosen in Settings and saved in `settings.json`. Screens use FlatLaf's own colours, never their own.
- **Text.** Every text shown comes from `app/src/main/resources/autoppt/app/messages.properties` (through `UiText`) or `core/src/main/resources/autoppt/core/messages.properties` (through `Messages`, for text `core` produces). There is no language selector. `WordingTest` fails if any UI text says "GitHub", "repo", "commit", "API", "token" or "deck".

## The template check

A developer-only command: `./gradlew :app:checkTemplate -PtemplateId=<id> [-PdevConfigDir=<folder>]`. `CheckTemplateMain` uses the same injector as `Main`, with overrides, but its own start: it checks for a sign-in before reading the configuration, does not use `StartupOrder`, takes no single-copy lock, deletes no temporary file and opens no window, so it can run beside the app. It needs AutoPPT set up and signed in on that computer. Without `-PdevConfigDir` it reads this computer's copy of the shared library as last synced and downloads nothing, so after pushing a configuration change open AutoPPT or choose Check for updates first. It reads the template with `TemplateReader` (and whether viewers may copy it), then `TemplateChecker` compares it with the configuration: tags, the placeholders each layout kind needs (`KindNeeds`), the hymn title's anchoring, fonts against `fonts.yaml`, the settings and sharing. `CheckReportPrinter` prints each problem, then heads-ups (unknown or unused tags never fail the check), then the result. Exit code 0 passed, 1 problems, 2 could not run; `./gradlew` itself ends with 1 on either failure, so read the report's last line. It logs to its own `logs/check-template.log` (the `checkTemplate` task sets the base name), so its lines never mix with the app's and its rollover never renames the app's `autoppt.log` files.

## Testing

- **Layers.**
  - `core`: plain JUnit 6 (Jupiter) and AssertJ unit tests over the fakes. This is where the rules are tested.
  - `google`, `esv`, `library`: adapter tests against WireMock servers, with endpoints pointed at them.
  - `app`: view-model tests with `CallingThreadBackgroundWork` (tasks run at once on the calling thread) or `TestUiThread` (a named thread standing in for Swing), plus headless Swing tests of views and layouts. Tests run with `java.awt.headless=true` and log into `build/test-logs`.
- **Keyboard checks.** A new screen or dialog gets tests for four things: its Tab order, its initial focus, its default button (or none), and where the focus goes when it closes. Heading levels, regions and screen-reader announcements are not checked.
- **testFixtures.** Each module applies `java-test-fixtures`; the shared fakes are in `core/src/testFixtures` and other modules use `testImplementation(testFixtures(project(":core")))`.
- **Coverage floor.** `core` must keep at least 80% line coverage (`:core:jacocoTestCoverageVerification`, part of `check`). Other modules have no floor. JaCoCo XML and HTML reports are made after each test task.
- **Spotless.** google-java-format on every `src/**/*.java`. `./gradlew spotlessApply` fixes formatting. `gradle.properties` exports the `jdk.compiler` packages it needs.
- **Dependency locking.** Every configuration is locked (`gradle.lockfile` per module, `settings-gradle.lockfile`). After changing `gradle/libs.versions.toml`, refresh every module's lock file with the command in `AGENTS.md` (each module's `dependencies` task with `--write-locks --no-configuration-cache`; the bare `dependencies` task doesn't reach the modules) and commit the lock files. A Guava constraint keeps one Guava version everywhere.
- **Licence check.** `:app:checkLicense` (part of `check`) fails when a runtime library has no licence listed in `app/src/release/allowed-licences.json`. A library passes when any one of its licences is listed. EPL 2.0 is there for Logback (EPL 2.0 or LGPL 2.1) and Public Domain for Guice's `aopalliance`. The font's GUST licence is not listed because the font is not a library; `checkBundledFonts` covers it. `generateLicenseReport` writes `licences.txt`, which goes into each release. These tasks opt out of the configuration cache.
- **Font check.** `:core:checkBundledFonts` fails if the fonts folder holds anything but the two TeX Gyre Adventor files and their licence.
- **How to add a test.** Put it in the same module and package as the class under test. In `core`, use the fakes from testFixtures and inject `Sleeper` and `MonotonicClock` so nothing waits. For an adapter, start a WireMock server and build the adapter with endpoints pointing at it. For a view model, use `CallingThreadBackgroundWork` and fakes; never touch the real app-data folder (use `AppDataLocation.at(tempDir)`). A new port call from a view model should be covered by `PortCallsOffUiThreadTest`. To check that no test calls a real service, search the test source sets for `https?://` addresses other than `127.0.0.1`, `localhost`, `*.test` and `example.*`: each hit must be a value, a scope string or a comment, never a call. Run `./gradlew build` before committing.

## Build, CI and release

- **Build.** The root `build.gradle.kts` applies to every module: `java-library`, `java-test-fixtures`, `jacoco`, Spotless, the Java 21 toolchain (foojay resolver), UTF-8, `--release 21`, locking, JUnit Platform. Versions are in `gradle/libs.versions.toml`. The Gradle build cache and configuration cache are on. `./gradlew build` is the one verification command, locally and in CI.
- **Version.** The one version is `version=` in `gradle.properties`. The `app` build's own `versionFile` task writes it into `autoppt/app/version.properties`, which `AppInfo` reads (filling it in through `processResources` broke the configuration cache); `-Pversion=<x.y.z>` overrides it for one build.
- **`.github/workflows/build.yml`.** On push and pull request to `main`, and by hand: `./gradlew build` on `windows-2025`, `macos-15` and `macos-15-intel` (pinned images, `fail-fast: false`, 30-minute limit). Reports are uploaded on failure. A newer push to a pull request cancels the older run. Actions are pinned by commit SHA. Permissions are read-only except the `dependency-submission` job, which runs only on a push to `main`, sends the resolved Gradle dependencies to GitHub's dependency graph (so Dependabot security alerts can see them), and blocks nothing.
- **`.github/workflows/release.yml`.** On a `v*.*.*` tag: `check-tag` fails unless the tag is `v` plus the `gradle.properties` version; then each of the three runners runs `./gradlew build` and `./gradlew :app:packageRelease` and uploads its zip; then `draft-release`, the only job that can write, creates a draft release with the three zips. The developer checks and publishes it by hand, following the [release checklist](release-checklist.md). Until it is published no app sees it.
- **`packageRelease`.** Defined in `app/build.gradle.kts`, not part of `build`, and refuses to run except on Windows x64 or a Mac. It runs `installDist` and `generateLicenseReport`, then `jpackage` from the Java 21 toolchain as an app image with a bundled runtime and `licences.txt` inside, adds `app/src/release/guides/<platform>.txt` as `README.txt`, and zips it as `app/build/release/AutoPPT-<version>-<platform>.zip` (`windows-x64`, `macos-arm64`, `macos-x64`).
- **Signing.** On a Mac the app gets a free ad-hoc signature (`codesign --force --deep --sign -`) and `codesign --verify --deep --strict` fails the task if it does not hold. The Mac zip is made with `ditto` to keep the signature and drop extended attributes. Windows builds are not signed.
- **Dependabot.** `.github/dependabot.yml` updates the pinned GitHub Actions weekly. Library updates are deliberate edits to the version catalogue and lock files, so the Gradle ecosystem is not listed; security alerts come from the dependency graph.

## Common changes

- **A new slide type of an existing kind** needs only a `slide-types.yaml` entry, with `hasTitle` unless its layout kind is `static` or `schedule` (in `core/src/test/resources/autopptdata/config/` and in AutoPPTData), its `autoppt:` tag in the template, and a passing `checkTemplate`. Slide-type keys are saved in `service.json`, so never reuse or rename a key.
- **Two fixed tags.** `PresentationReading` reads the template before it has any configuration and finds two things by a tag written in the code: the hymn-background pool (`autoppt:hymn-background`) and the schedule roles (`autoppt:schedule`). Every other tag comes only from `slide-types.yaml`. Don't rename these two in the template or the configuration; see `docs/decisions.md`.
- **A new layout or editor kind.** The compiler flags the `switch`es on `LayoutKind` or `EditorKind` in `MakeSlidesRun`, `SimpleSlideLayout`, `KindNeeds`, `SettingsCheck`, `ServiceBuilder`, `MissingContent` and `EditorPanel`. It does not flag the `==`, `equals` and filter checks in `PassageLayout`, `TextBlockLayout`, `TemplateChecker`, `EditorView`, `PassageEditor` and `MainWindowViewModel`: read those by hand.
- **UI wording** lives in the two `messages.properties` files (`core` for the run's messages, `app` for the screens and the template check). They are read with `MessageFormat`, so an apostrophe is written `''`. Some messages are also quoted in tests (for example "Couldn't make the slides" in `MakeSlidesRunTest`, `ProgressViewModelTest` and `MainWindowViewModelTest`), so search the tests when changing a message.
- **Release notes.** The release workflow creates the draft with a title only, and `ReleaseInfo` has no notes field; the new-version screen shows only the version.
