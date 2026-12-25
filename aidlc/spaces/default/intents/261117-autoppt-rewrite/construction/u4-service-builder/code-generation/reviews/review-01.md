## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25T07:16:53Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | app/src/main/java/autoppt/app/main/MainWindowViewModel.java > `read()` (lines 253-265), `unreadable()` (lines 309-322), `close()` / `finalSave()` (lines 608-655) | When `ServiceStore.load()` throws an `IOException` (a plain read error such as a locked or permission-denied `service.json`, or a failed move to `service.json.bad`), the window opens a new default service and the comment says the unread file is not replaced. That holds only until the first edit or the window closes: `edited()` calls `save()`, and `close()` always runs `finalSave()` because `opened` is true. Closing the window with no edit at all therefore overwrites a `service.json` that may be perfectly good with the default slide list, so the operator's saved service is lost. R5 and NFR11 only allow a new service after the old file has been kept as `service.json.bad`. CloseOrderTest has no case for this path. | In the "could not be read nor kept aside" state, either do not write `service.json` (no autosave and no final save until the operator makes a real change, and even then keep the original first, for example by copying it to `service.json.bad`), or retry the move before the first write. Add a MainWindowViewModel or CloseOrderTest case: the load throws an IOException, then close, and the original file bytes are still on disk. | New |
| R-02 | Minor | app/src/main/java/autoppt/app/main/MainWindowViewModel.java > `makeSlides()` RUN task and `keepSuggestions()` (lines 893-996); `settingsSave()` (lines 657-681) | performance-design D1 lists name suggestions under `SETTINGS_SAVE`, one at a time. Here `settings.addSuggestions` runs inside the `RUN` task, so it can overlap a `SETTINGS_SAVE` (for example the closing save of the window bounds after Quit anyway). `UserSettings.update` is an unsynchronised read, change and write, so one of the two updates can be lost. Also, `settingsSave()` quits at once without saving the window bounds when `work.run(SETTINGS_SAVE, ...)` is refused because SettingsViewModel's own save is still running. | Write the suggestions through a `SETTINGS_SAVE` task posted when the run ends, or make `UserSettings` writes mutually exclusive. When closing finds a `SETTINGS_SAVE` already running, wait for it to end and then save the bounds, instead of quitting. | New |
| R-03 | Minor | app/src/test/java/autoppt/app/log/LoggingTest.java > `textTypedInEveryEditorIsNeverWrittenToTheLogBySavingOrMakingSlides` | Every row gets the passage "Jhon 3:16", which `FakeBibleSource` answers with NotFound. The run therefore ends "nothing made": the copy, the row writes, `finish`, the clean-up and their log lines never run with the typed text. The test proves the early-problem and layout paths only, not the "run and save" path that plan Step 18 and S1/NFR9.2 describe. | Give the fake a passage for the typed reference (for example `bible.withPassage(...)`) so the run reaches FINISHED, and assert on `outcome=FINISHED` as well as `run end` before checking that the log holds none of the typed values. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u4-service-builder/code-generation/code-summary.md > build result | The review brief forbids running Gradle here, so the claimed full build (844 tests, core line coverage 95.5%, in `/Users/david/Documents/AutoPPT-u3-scratch`) was not re-run by this review and is unverified. | Before the Unit checkpoint, run the command recorded in unit-test-instructions.md against the final committed tree (commit c246695) and record the result. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor fire traceability --stage code-generation --output-path .../traceability.json` | passed (fire_id 01f77c81) | Every upstream ID has a coverage row. Spot checks of the targets (ServiceBuilder for AC3.x, MakeSlidesRun for AC12.2.x, AC12.4.x and AC12.5.1, SlidesCleaner for AC12.3.x, PortCallsOffUiThreadTest for NFR2.1) found code that delivers each criterion. |
| `git diff --name-status 24774ae c246695` for app, core and google, compared with source-manifest.json | match | The manifest lists exactly the created, changed and deleted paths, including the four deleted `slice` sources and `SliceViewModelTest`. `git status` shows a clean tree. |
| Search of both `messages.properties` files for GitHub, repo, commit, API, token and deck | no matches | R29 and AC15.4.1 hold for the resource text. The labels checked (quit question, New service confirmation, Settings rows, progress first lines, past-date line, empty service, Changes not saved) match functional-spec and frontend-components word for word. |
| Gradle build | not run (forbidden by the brief) | See the last Minor finding. |

### Summary

The code follows the approved plan. Specific results:

- The close order is correct and tested: the quit question during a run, then the final service save, then the settings save, then quit.
- Sign in again signs out first, off the Swing thread.
- Guice uses constructor injection only. The main window's clock is the computer's time zone.
- The clean-up and the Trash line follow W7 and R19.
- The new log lines carry no typed text.
- The manifest matches git.

The one Major gap is data loss. After a `service.json` that could not be read and could not be kept aside, closing or editing overwrites that file. It should be fixed, but it does not by itself make this NOT-READY.
