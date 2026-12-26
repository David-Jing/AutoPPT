# Frontend Components: u2-first-slice

The screens and parts U2 builds in the `app` module, in Java Swing with FlatLaf. A **view model** is the part of a screen that holds its state and talks to `core`, with no Swing in it, so a test can run it without a window. This file stands alone: the workflows and rules behind these screens are in `functional-spec.md`, and the look of each screen is in `mockups.md` (M0, M1, M8, M2d).

Inputs: `functional-spec.md`, `mockups.md`, `interaction-spec.md`, `design-system-mapping.md`, `accessibility-checklist.md`, `components.md` (`ScreenViews`), and `functional-design-questions.md` (Q2, Q4, Q5).

## Component hierarchy

```
App (Main, builds the injector once)
 ├─ SingleInstanceGuard            (no screen; shows the M8a message)
 ├─ StartupScreen (JFrame/JDialog, 420 x 240)   view model: StartupViewModel
 │    ├─ StatusLine
 │    └─ TryAgainQuitButtons
 ├─ WizardWindow (JFrame, 560 x 420, CardLayout)  view model: WizardViewModel
 │    ├─ StepMarker ("Step n of 4")
 │    ├─ SetupFileStep      (drop zone, Browse, two check lines, delete offer)
 │    ├─ NameStep           (name field)
 │    ├─ SignInStep         (Sign in with Google, signed-in line)
 │    ├─ LibraryStep        (progress bar, ready line)
 │    └─ BackNextFinishRow
 ├─ ConnectionCover (application modal, over the topmost window)  view model: CoverViewModel
 └─ SliceWindow (temporary, JFrame)               view model: SliceViewModel
      ├─ GreetingLabel ("Hi [name]")
      ├─ PassageField + HelpButton ("?")
      ├─ MakeSlidesButton
      └─ RunStatusArea (row line, link, Copy link, notices)
```

Every view model lives in `core` or in `app` without Swing types, and is built through Guice constructor injection. Views are built on the Swing thread through `Provider<View>`. Background work runs off the Swing thread, and every event is moved to the Swing thread by the view (contract C3).

## Components

### StartupScreen (M0)

| Field | Value |
|---|---|
| Purpose | Shows what the app is doing from launch to the first real screen |
| Size | A small fixed window, 420 by 240 pixels as a starting value, centred |
| State | One of: Checking connection, No connection, Checking updates, Downloading the library, Getting ready, Library not available, Update required (functional-spec SM1) |
| Props from the view model | The app name, the version, the status line, whether Try again and Quit show |
| Events out | Try again, Quit, window closed |

- The app name, the version and one status line always show. No control takes focus while it checks. Closing the window quits the app.
- **No connection:** the text "You're not connected to the internet. Connect, then choose Try again." with Try again (the default button, with focus) and Quit. Escape does nothing. The app re-checks every 5 seconds.
- **Downloading the library:** "Checking for updates…" with a progress bar, after an interrupted first start (the keys, name and sign-in are saved, the cache has no marker).
- **Library not available:** "Couldn't get the shared hymn library. Check your connection and choose Try again." with Try again (default) and Quit. Try again runs the full download again. Escape closes the screen, which quits the app.
- **Update required:** "This version of AutoPPT can't read the shared library. Ask the developer for the new version." with Quit (default). Escape quits.
- **A note** after a refresh that fell back to the cache shows in the slice window's status area (for example "Couldn't check for hymn updates").
- The new-version state belongs to U7. U2 reserves the state in the view model and does not draw it.

### WizardWindow (M1, M8b)

| Field | Value |
|---|---|
| Purpose | First-start setup, one step on each screen |
| Size | A fixed full window, 560 by 420 pixels as a starting value, centred. It is a `JFrame`, not a dialog. |
| State | The current step (1 to 4), each step's values, and the next-button state |
| Events out | Next, Back, Finish, window closed |

- A "Step n of 4" marker sits at the top, Back at the bottom left and Next (or Finish) at the right. **Escape does nothing on any step, and closing the window quits the app.**
- Next is the default button on steps 1, 2 and 4 when it is on. On step 3, **Sign in with Google** has the initial focus and is the default button, and Next stays off until sign-in succeeds, then becomes the default (Refined Mockups R-10).
- Step 1 (setup file): drop zone and Browse; two check lines show only after a file is dropped in: "✔ Scripture text is ready" and "✔ Shared library access is ready", or on failure "⚠ The scripture key doesn't work. Ask the developer for a new setup file." and "⚠ Shared library access doesn't work. Ask the developer for a new setup file." (mockup M1a); Back is off; Next is off until the file is accepted; "Delete the setup file now" shows after the file is accepted. With the keys already saved, the step opens with both lines ticked.
- Step 2 (name): the name field has focus; Next is off until a name is typed.
- Step 3 (sign in): the button opens the browser; while waiting, the button and Back are off, "Waiting for you to sign in in your browser…" shows (at most 5 minutes), and a **Cancel** button is on and has the focus (component id `wizard.signInCancel`); Cancel ends the wait at once. "Signed in with Google" shows after success; a failure caused by the setup file shows "⚠ This setup file doesn't work with Google sign-in. Ask the developer for a new setup file."; a cancelled or timed-out wait shows "If Google showed an error, ask the developer for a new setup file."; unticked access shows "⚠ Please allow all the requested access and sign in again." (Changed 2026-12-05, reviews S-01 and S-02.) The tab order while waiting is Cancel only.
- Step 4 (library) has three states. **Downloading:** "Downloading the shared library…" with a progress bar; Back and Finish are off. **Failed:** the message for the failure kind (functional-spec SM2) and a Try again button, which is the default and has the focus; Back is on. **Ready:** "Shared library is ready"; Finish is the default, has the focus, and opens the slice window.
- The sign-in-again variant (M8b) shows only step 3 with "⚠ Please sign in with Google again." above the button, because the keys and name are saved. In U2 the slice window's Sign in again button opens it after an expired sign-in, and a successful sign-in returns to the slice window. U4 also opens it from Settings.

### ConnectionCover (M2d)

| Field | Value |
|---|---|
| Purpose | Blocks the window when the connection is lost, and clears by itself |
| Content | The same message as the no-connection screen, with Try again (default) and Quit |
| Behaviour | An application-modal dialog that belongs to the topmost open dialog, else to the window (the wizard, or the main window that replaced the slice window), so it covers that dialog too and its Try again and Quit can be used while the dialog stays open (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes; this also changes the component tree above, which said "modal, over the whole frame"). Nothing behind it takes input. Escape does nothing. It appears within 5 seconds of a lost connection, re-checks every 5 seconds, closes by itself when the connection returns, and the window is as it was. |

### SliceWindow (temporary; Q4)

| Field | Value |
|---|---|
| Purpose | Lets the first slice make one real PPT from one passage. U4 replaces it with the real main window and removes it. |
| Size | About 640 by 360 pixels, centred. Not designed in the Refined Mockups. |
| State | Idle, Running, Finished, Stopped |
| Events out | Make slides pressed, Copy link pressed |

- **Greeting:** "Hi [name]", using the saved name.
- **Passage field:** one text field with a visible label above it ("Passage") and a `?` help button that opens a pop-up listing what works ("Genesis 1:1-10", "John 3:16, 18", "Psalm 23; Romans 8:28") and what does not (Chinese book names, other translations). It is a button and not a hover tip, so the keyboard can reach it (FR5.2). An empty field shows the warning "Choose a passage", and a passage the service cannot find shows "We couldn't find '…'" under the field.
- **Make slides:** the default button. It is off while a run is in progress.
- **Run status area:** one line for the row with a symbol and a word (`⟳ In progress`, `✔ Done`, `⚠ Problem` with its plain reason, `– Skipped`), the link to the PPT with a Copy link button once the run finished with a slide, and any notices (for example the run's stop message, or a note from start-up). When a run stops because the Google sign-in expired, it shows "⚠ Please sign in with Google again." and a **Sign in again** button. When the run ends with "Couldn't make the slides. Try again. If it keeps happening, contact the developer." or "Ask the developer for a new setup file.", it shows a **Try again** button, which is the same as pressing Make slides with what is in the field now; the tab order ends Copy link, Sign in again, Try again (Changed 2026-12-06, all or nothing). The area is a plain text region and not the progress dialog, which is U4's.
- On a finished run with a slide the PPT opens in the default browser. A run where no row produced a slide opens nothing and shows the row's reason. A run that stops after the copy shows the row as Skipped, the stop's message and no link; nothing opens (Changed 2026-12-06, all or nothing: the "incomplete" link is removed).
- While a run goes, Make slides is off. When it ends, the focus returns to the passage field.
- Escape does nothing in the slice window. Closing the window quits the app.

## Interaction flows

| Flow | Steps |
|---|---|
| Launch | Start-up screen shows its lines in order; then the wizard (if needed) or the slice window |
| No connection at launch | The start-up screen stops at the first line, re-checks every 5 seconds, carries on by itself when the connection returns |
| First start | Step 1 setup file, step 2 name, step 3 sign in, step 4 library, Finish opens the slice window |
| Half-finished setup | The wizard opens at the first step whose data is missing (Q2) |
| Connection lost in the wizard | The cover shows, the step and typed values stay, the cover closes by itself |
| Make one slide | Type a passage, press Make slides, watch the status line, the PPT opens in the browser, copy the link |

## Form validation

| Field | Rule | Message |
|---|---|---|
| Setup file | Must parse, carry a `schemaVersion` the app knows, and pass both checks | "⚠ The scripture key doesn't work. Ask the developer for a new setup file." or "⚠ Shared library access doesn't work. Ask the developer for a new setup file." |
| Name | Not empty after trimming | Next stays off; no message is needed |
| Passage | Not empty; split on a semicolon only; each piece sent as one query | "Choose a passage"; "We couldn't find '…'" |

## Keyboard, focus and accessibility

The four checks of the accessibility checklist (tab order, initial focus, default button, focus return) apply to each screen. U2's values:

| Screen | Tab order | Initial focus | Default button | Focus returns to |
|---|---|---|---|---|
| Start-up: checking | none | none | none | not applicable |
| Start-up: no connection | Try again, then Quit | Try again | Try again (Escape does nothing) | not applicable |
| Start-up: library not available | Try again, then Quit | Try again | Try again (Escape quits) | not applicable |
| Wizard step 1 | Browse, Delete the setup file now, Back, Next | Browse | Next, once on (Escape does nothing) | not applicable |
| Wizard step 2 | Name field, Back, Next | Name field | Next, once on (Escape does nothing) | not applicable |
| Wizard step 3 | Sign in with Google, Back, Next | Sign in with Google | Sign in with Google, then Next once sign-in succeeds (Escape does nothing) | not applicable |
| Wizard step 4, downloading | none (Back and Finish off) | the progress area | none (Escape does nothing) | not applicable |
| Wizard step 4, failed | Try again, Back | Try again | Try again (Escape does nothing) | not applicable |
| Wizard step 4, ready | Back, Finish | Finish | Finish (Escape does nothing) | the slice window |
| Start-up: update required | Quit | Quit | Quit (Escape quits) | not applicable |
| Connection cover | Try again, then Quit | Try again | Try again (Escape does nothing) | the control that had focus before the cover |
| AutoPPT is already open | OK | OK | OK (Enter and Escape close it) | not applicable; the second copy exits |
| Slice window | Passage field, `?`, Make slides, Copy link, Sign in again (when shown) | The passage field | Make slides | the control that opened a pop-up; the passage field after a run |

Every field has a visible label above it, and a state is always shown with a symbol and a word as well as any colour. Text contrast is at least 4.5:1 (functional-spec R13). U2 ships the light theme only and is checked in it, so AC18.4.2 is only partly covered here; the dark theme and its contrast check are U4's.

## Text and wording

All UI text is in resource files (`ResourceBundle`) and there is no language selector (FR13.6). The text never says "GitHub", "repo", "commit", "API" or "token", and the output is always "PPT" or "slides", never "deck" (FR15.7, NFR18). The setup file is called "Setup file".

## Sources

- [Q2] The wizard resumes at the first step whose data is missing.
- [Q4] The temporary slice window.
- [Q5] The app-data folder, used for the cache and the log.
- [scope] Screens, sizes and wording follow `mockups.md` M0, M1, M2d and M8, and the checks follow `accessibility-checklist.md`.

## Assumptions & Open Questions

- [assumption] The slice window's size (640 by 360) and layout are working values. They are not in the Refined Mockups and are replaced by U4's main window.
- [assumption] The Make slides button in the slice window is the default button, as it is in the main window (M2).
- [assumption] The theme is the look-and-feel's default in U2. FlatLaf light is used, and dark arrives with Settings (U4).
- None otherwise.
