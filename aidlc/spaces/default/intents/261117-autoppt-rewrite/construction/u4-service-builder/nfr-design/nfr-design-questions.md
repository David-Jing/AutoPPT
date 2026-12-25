# NFR Design Questions: u4-service-builder

Unit U4 (kind `ui`). For a `ui` Unit this stage writes the performance design, the security design, the logical components and the traceability; scalability, reliability and observability designs are for service Units only. Most of U4's design follows what U2 and U3 already built, so Q1 lists it for you to confirm. Q2 to Q5 ask how U4's own pieces fit U2's background-work rule, which the documents leave open.

## Q1. What your documents already answer

1. **Background work.** Every slow task runs through U2's `BackgroundWork` on its own virtual thread, and its result reaches the view model on the Swing thread; at most one task of each kind runs at once, and a second request of the same kind is refused (U2 performance-design D1; `app/.../work/BackgroundWork.java`). U4 adds its own task kinds (for example the service save, the passage check, Check for updates, the clean-up runs inside the existing `RUN` kind).
2. **Readable code.** No interface-plus-registry designs: `MakeSlidesRun` keeps U3's `switch` on the layout kind with no default branch, and U4's editors are chosen the same way, by a `switch` on the slide type's `editor` value (U3 NFR Design Q3 B, Q10 A).
3. **One run object per run.** U2's `RunFactory` builds a fresh `MakeSlidesRun` for each Make slides, now with `SlidesCleanerPort` and the `deleteLastWeeks` value from `RunRequest` (U3 NFR Design; U4 functional-spec R24).
4. **View models without Swing.** Each U4 screen has a view model with no Swing type, built by Guice constructor injection and tested against fakes (U2 frontend-components; U4 NFR13.2).
5. **Security pieces stay where U2 put them.** `Redactor` for every log line and the support text, `PrivateFiles` for every local write, U2's log set-up; U4 adds no new security component (U2 NFR Design Q5 A; U4 NFR9.1, NFR11.1).
6. **No caches beyond U2's.** U4 keeps nothing in memory across runs except the schedule roles read once per session (functional-design ScheduleEditor) and U2's passage and template caches (U2 NFR Design Q4 A).

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Developer] Who owns the service while it is being edited?

`ServiceBuilder` holds the service: its date and rows. Editors change it on the Swing thread, while saving and Make slides read it off the Swing thread (U4 NFR2.1). Two threads reading one changing object is where bugs hide.

A. `ServiceBuilder` is used only on the Swing thread. A save or a run gets an unchangeable copy of the service (a Java `record` snapshot) made on the Swing thread, and works only on that copy. (Recommended: no locks, and each background task sees one consistent service.)
B. `ServiceBuilder` is safe to use from any thread, with its methods `synchronized`.
X. Other (please specify)

[Answer]: A

## Q3. [Developer] How does "one save at a time, then one more" work with U2's rule?

The service saves on every change, one save at a time, and changes made during a save are written by one more save right after it (U4 W5, NFR3.2). But U2's `BackgroundWork` refuses a second task of a kind that is running, so a change during a save would simply not be saved.

A. The main window's view model keeps a "changed since the last save started" flag. A change starts a save when none is running, otherwise only sets the flag. When a save ends, if the flag is set, it clears it and starts one more save with a fresh copy of the service. `BackgroundWork` does not change. (Recommended: a few lines in one view model, and U2's rule stays as it is.)
B. `ServiceStore` gets its own single background thread that always writes the newest copy it was given.
C. `BackgroundWork` gains a "queue one more" mode for the save kind.
X. Other (please specify)

[Answer]: A

## Q4. [Developer] How do passage checks work when several fields are left quickly?

A passage field is checked when it loses focus (U4 W4). An operator can leave several passage fields in a few seconds, and U2's rule allows one task of a kind at a time. A check result only counts for the field text it was made for (U4 R8).

A. One task kind for passage checks. A field left while a check runs is remembered (only the latest text per row), and the next check starts when the running one ends. A result is shown only if that row's field still holds the text it was made for. (Recommended: one call to the scripture service at a time, which stays well inside its 60-a-minute limit, and the rule for stale results is one text comparison.)
B. Each check runs as its own task with no one-at-a-time limit, and stale results are dropped the same way.
C. No check when the field loses focus; passages are checked only at Make slides.
X. Other (please specify)

[Answer]: A

## Q5. [Developer] How do the screens learn that the service changed?

A row's warning, summary and name change when its editor changes it, when Check for updates brings new hymns, and when a passage check ends (U4 R9, R12, W4, W8).

A. Only the main window's view model calls `ServiceBuilder`. After each call it refreshes what it shows (the list, the warnings, the editor), so `ServiceBuilder` needs no listeners. Editors call the main window's view model, not `ServiceBuilder` directly. (Recommended: one path for every change, read top to bottom, with no event wiring.)
B. `ServiceBuilder` sends a "changed" event to listeners, and each screen that cares listens.
X. Other (please specify)

[Answer]: A

## Q6. [Designer] What happens when the app is closed while Make slides runs? (follow-up from the review, R-02)

The progress dialog blocks the main window during a run, but the app can still be quit (for example Cmd+Q on macOS, or closing from the taskbar). Today quitting stops every background task at once. The documents don't say what the operator gets if they quit mid-run. The service itself is always saved first (performance-design D3).

A. Quit at once, as today: the run stops where it is. A copy already made stays in Drive marked in progress and is moved to the Trash by the next finished run (FR12.5), and last week's PPT is never touched. No question is asked. (Recommended: nothing extra to build, and the clean-up rule already covers the half-built copy.)
B. Ask first: "Slides are being made. Quit anyway?" with Keep making slides as the default; quitting then stops the run as in A.
X. Other (please specify)

[Answer]: B. David: "A but let's also have the prompt asking confirmation as mention in B". Quitting during a run first asks "Slides are being made. Quit anyway?" with Keep making slides as the default; choosing to quit then stops the run as in A (the copy stays marked in progress for the next finished run to move to the Trash, last week's PPT is untouched, the service is saved first).

## Consolidated Summary Confirmation

- Q1 A: all six settled points stand: slow work runs through U2's `BackgroundWork`, one task of each kind at a time, with U4 adding its own task kinds (the clean-up runs inside `RUN`); `switch` statements, not registries, for layouts and editors; a fresh `MakeSlidesRun` per run from `RunFactory`, with `SlidesCleanerPort` and `deleteLastWeeks`; view models with no Swing types, tested against fakes; `Redactor`, `PrivateFiles` and U2's log set-up, with no new security component; no new caches beyond the schedule roles read once per session and U2's caches.
- Q2 A: `ServiceBuilder` is used only on the Swing thread; a save or a run works on an unchangeable copy of the service (a `record` snapshot) made on the Swing thread.
- Q3 A: the main window's view model keeps a "changed since the last save started" flag; a change starts a save when none runs, otherwise sets the flag; when a save ends with the flag set, it clears it and starts one more save with a fresh copy. `BackgroundWork` does not change.
- Q4 A: one task kind for passage checks; a field left while a check runs is remembered (only the latest text per row) and checked when the running one ends; a result is shown only if that row's field still holds the text it was made for.
- Q5 A: only the main window's view model calls `ServiceBuilder` and refreshes the list, warnings and editor after each call; editors call that view model, and `ServiceBuilder` has no listeners.
- Q6 B (David: "A but let's also have the prompt asking confirmation as mention in B"): quitting the app while Make slides runs first asks "Slides are being made. Quit anyway?" with Keep making slides as the default (Escape keeps making slides); Quit anyway saves the service and settings, then stops the run as in A: a copy already made stays in Drive marked in progress for the next finished run to move to the Trash, and last week's PPT is not touched.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
