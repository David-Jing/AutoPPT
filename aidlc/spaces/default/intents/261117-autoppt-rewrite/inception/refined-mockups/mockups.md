# Refined Mockups: AutoPPT Rewrite

Inputs: `wireframes.md` and `user-flow.md` (the rough mockups), `stories.md` (user stories), `requirements.md`, `team-practices.md`, and `refined-mockups-questions.md` (Q1 to Q7). Each screen below says which stories it serves (US ids) and which requirements it follows (FR and NFR ids). Wording follows the project rules: "PPT" or "slides" for the output, and no "GitHub", "repo", "commit", "API" or "token" on any screen. The Swing and FlatLaf mapping is in `design-system-mapping.md`, the component behaviour in `interaction-spec.md`, and the accessibility checks in `accessibility-checklist.md`.

## Decided here (from Q1 to Q7)

- **Main window size (Q2):** opens at 1100 by 700 pixels, can be resized, has a minimum of 900 by 600, and remembers its last size and position between launches.
- **Progress view (Q3):** a dialog over the main window that blocks it until the run ends, then offers Open in browser, Copy link and Close.
- **Lyrics editor (Q4):** one text area holding the lyrics in sung order, parts separated by blank lines, with no headers, plus a small hint "Leave a blank line between parts." (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
- **Colour (Q5):** the theme's default accent colour. Every state is shown with both a symbol and a word as well as any colour. Warning, done and problem show as colour icons (an amber triangle, a green tick, a red cross), each with its own shape (functional-spec R33; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2).
- **States, patterns and wording (Q1):** as listed in the questions file and confirmed.
- **Escape (Q6):** Escape cancels or closes any dialog, except the no-connection screen M0b (does nothing), the new-version screen M0c (means Continue) and the connection-lost cover M2d (does nothing). The progress dialog ignores Escape during a run, and after the run Close is the default button and Escape closes it. First-start wizard steps are not dialogs: Escape does nothing there (Q7).
- **Wizard Escape (Q7):** on every first-start wizard step, including the sign-in-again step, Escape does nothing. The wizard is a full window: Back goes back, and closing the window quits the app.
- **Reload all hymns (Q7):** a Settings button that, after a confirmation with Cancel as the default and Escape cancelling, downloads every hymn into a temporary copy. Only when every hymn has arrived does it replace this computer's copy of the shared library and discard every unsaved hymn edit (including edits kept in the current service's rows). If it fails, nothing changes and the app says "Couldn't reload the hymns. Nothing was changed." It never changes the shared library (FR14.5).
- **Theme (Q6):** the theme applies at once when it is chosen in Settings. The parts the app keeps between showings, the connection cover, the editors kept for the slide types and the library download dialog, take the new theme before they next show (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). The start-up screen and the first-start wizard use the saved theme too, light when none is saved (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).
- **Hymn buttons (Q6):** Save for everyone and Discard my changes are enabled only when the hymn has edits. Delete for everyone is enabled when a shared hymn is chosen.
- **Row buttons (Q6):** Move up and Move down are visible buttons next to Add and Remove, as well as Alt+Up and Alt+Down.
- **Passage help (Q6):** a `?` help button replaces a hover tooltip, because a tooltip cannot be reached by keyboard.
- **Closing during start-up (Q6):** closing the window during the start-up check quits the app.
- **Extra screens (Q6):** "AutoPPT is already open", the sign-in-again step, and the result of Replace setup file.

## Proposed here (starting values, finalised in code)

- **Dialog and window sizes:** the sizes named in this file (start-up 420 by 240, confirmations 440 by 200, Settings 480 by 400, progress 520 by 420, wizard 560 by 420) are starting values; the list's width follows its rows, from 320 to 450 pixels (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback). They are finalised in code. The main window's 1100 by 700 start and 900 by 600 minimum are decided (Q2). The Edit all items dialog's 480 by 360 is decided too, not a starting value (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: the dialog's name).

## Conventions

- A box line `┌ ─ ┐` is a window or dialog. `[ Text ]` is a button, with `[ Text ]*` marking the default button. `[____]` is a text field. `▾` is a drop-down. `☑` and `☐` are check boxes, `(•)` and `( )` are radio buttons. A slide-list row has no drag handle: it is moved by dragging the row itself (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
- State symbols always come with a word: `✔ Done`, `⚠ Problem`, `– Skipped`, `⟳ In progress`, and `● Only on this computer`. In these text drawings `⚠` and `✔` stand for the app's colour icons: on screen a warning is an amber triangle, done a green tick, and a Problem row, a stopped run and an error a red cross (functional-spec R33; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2).
- Keyboard: every control is reachable by Tab, Shift+Tab goes back, Enter presses a dialog's default button (the main window has none), and Space toggles a check box or radio button (NFR8). Cmd+Z or Ctrl+Z undoes, and Cmd+Shift+Z or Ctrl+Y redoes (functional-spec R32) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback). A run of typing ends when the selected row changes or another text field gets the focus. The date's text, the link address field and the wizard's name field have their own field undo. Undoing New service brings a checked passage's warning back, and a schedule name typed and then deleted leaves no undo step (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

## M0. Start-up screen (stories US1.1, US1.2, US16.2; FR1, FR16)

Size (starting value): a small fixed-size window of 420 by 240 pixels, centred on the screen. The app name, the version and one status line always show.

Theme: the start-up screens use the theme saved in Settings, read before the first window shows; they are light when no theme is saved (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).

### M0a. Checking

```
┌ AutoPPT ────────────────────────────────┐
│                                         │
│                AutoPPT                  │
│              Version 1.0.0              │
│                                         │
│   Checking your internet connection…    │
│                                         │
└─────────────────────────────────────────┘
```

- The status line changes in this order: "Checking your internet connection…", "Checking for updates…", "Getting ready…". On first start, or when the saved keys are missing or replaced, "Getting ready…" is skipped and the library is loaded in wizard step 4 (FR1.4).
- No control takes focus while it checks. Closing the window during the check quits the app (Q6).

### M0b. No connection

```
┌ AutoPPT ────────────────────────────────┐
│                AutoPPT                  │
│              Version 1.0.0              │
│                                         │
│   ⚠ You're not connected to the         │
│     internet. Connect, then choose      │
│     Try again.                          │
│                                         │
│         [ Try again ]*   [ Quit ]       │
└─────────────────────────────────────────┘
```

- Try again is the default button and has focus. Escape does nothing. The app also re-checks by itself every 5 seconds (FR1.3).

### M0c. A new version is available

```
┌ AutoPPT ────────────────────────────────┐
│                AutoPPT                  │
│              Version 1.0.0              │
│                                         │
│   A new version of AutoPPT is           │
│   available (1.1.0)                     │
│                                         │
│       [ Download ]    [ Continue ]*     │
└─────────────────────────────────────────┘
```

- Continue is the default button and has focus. Escape means Continue. Download opens the zip for this computer in the web browser and the screen stays open (FR16.4).
- After Download is pressed, one more line shows under the message: "The new version is downloading in your web browser. To update, quit AutoPPT and follow README.txt in the new download." Download stays on (Changed 2026-12-31, u7-packaging nfr-design Q2 A; guide renamed (Changed 2027-01-01, u7-packaging code-generation, Step 13 feedback 1)).
- If the version check fails or times out, or the release is not newer, this screen does not appear and start-up carries on silently (FR16.5).

### M0d. Library not available

```
┌ AutoPPT ────────────────────────────────┐
│                AutoPPT                  │
│              Version 1.0.0              │
│                                         │
│   ⚠ Couldn't get the shared hymn        │
│     library. Check your connection      │
│     and choose Try again.               │
│                                         │
│         [ Try again ]*   [ Quit ]       │
└─────────────────────────────────────────┘
```

- This shows when the library cannot be refreshed and no cached copy exists. The main window does not open (FR1.4, AC1.1.4). When a cached copy exists, the app instead uses it, opens the main window and shows a one-line "Couldn't check for hymn updates" note in the bottom bar (FR1.4).

## M1. First-start wizard (stories US2.1 to US2.3; FR2)

Size (starting value): a fixed 560 by 420 pixel window, centred. One step per screen, with a "Step n of 4" marker at the top, Back at the bottom left of the button row, and Next (or Finish) at the right as the default button. Escape does nothing on any step (decided, Q7). Back goes back, and closing the window quits the app. The wizard uses the saved theme, like the start-up screen (M0); it is light when no theme is saved (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).

### M1a. Step 1 of 4: Setup file

```
┌ AutoPPT: Welcome ───────────────────────────────────────┐
│ Step 1 of 4   Setup file                                │
│                                                         │
│ ┌─────────────────────────────────────────────────────┐ │
│ │      Drop your setup file here    [ Browse… ]       │ │
│ └─────────────────────────────────────────────────────┘ │
│                                                         │
│ ✔ Scripture text is ready                               │
│ ✔ Shared library access is ready                        │
│                                                         │
│ [ Delete the setup file now ]                           │
│                                                         │
│                           [ Back ]off   [ Next ▸ ]*off  │
└─────────────────────────────────────────────────────────┘
```

- The two checks show only after a file is dropped in. A failed check shows `⚠` and names the part in plain words, for example "⚠ The scripture key doesn't work. Ask the developer for a new setup file." (AC2.1.3). Back is off on step 1, and Next is off until the file is accepted. "Delete the setup file now" shows only after the file is accepted.

### M1b. Step 2 of 4: Your name

```
┌ AutoPPT: Welcome ───────────────────────────────────────┐
│ Step 2 of 4   Your name                                 │
│                                                         │
│ What should we call you?                                │
│ [______________________]                                │
│ Used when you save a hymn for everyone.                 │
│                                                         │
│                           [ Back ]      [ Next ▸ ]*off  │
└─────────────────────────────────────────────────────────┘
```

- The name field has focus. Next is off until a name is typed (AC2.2.1).
- The hint under the field says only that the name is used for hymn saves, because the app has no greeting (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4).

### M1c. Step 3 of 4: Sign in with Google

```
┌ AutoPPT: Welcome ───────────────────────────────────────┐
│ Step 3 of 4   Sign in with Google                       │
│                                                         │
│ [ Sign in with Google ]*  (opens your web browser)      │
│ ⟳ Waiting for you to sign in in your browser… [ Cancel ]│
│   (while waiting; Sign in with Google and Back are off) │
│ ✔ Signed in as grace@example.com   (after sign-in)      │
│                                                         │
│                           [ Back ]      [ Next ▸ ]off   │
└─────────────────────────────────────────────────────────┘
```

- Sign in with Google has the initial focus and is the default button. Next stays off until sign-in succeeds, and then becomes the default button (decided, R-10 fix).
- While the app waits for the browser (at most 5 minutes), Sign in with Google and Back are off and a Cancel button (`wizard.signInCancel`) shows and takes focus. Cancel ends the wait at once and the step stays open with "⚠ If Google showed an error, ask the developer for a new setup file." (AC2.2.4; Changed 2026-12-05, review S-01).
- A failure caused by the setup file (`invalid_client`, `unauthorized_client` or `deleted_client` from Google) shows "⚠ This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." (AC2.2.3; Changed 2026-12-05, review S-01).
- If the person unticks Slides or Drive access on Google's screen, nothing is saved and the step shows "⚠ Please allow all the requested access and sign in again." (AC2.2.5; Changed 2026-12-05, review S-02).
- Sign in again (M8b) behaves the same way.

### M1d. Step 4 of 4: Shared library

```
┌ AutoPPT: Welcome ───────────────────────────────────────┐
│ Step 4 of 4   Shared library                            │
│                                                         │
│ Downloading the shared library…                         │
│ ▓▓▓▓▓▓░░░░░░░░░░  38%                                   │
│ ✔ Shared library is ready   (after the download)        │
│                                                         │
│                          [ Back ]     [ Finish ▸ ]*off  │
└─────────────────────────────────────────────────────────┘
```

- Finish is off until the download is done, then opens the main window (AC2.3.2).

## M2. Main window (stories US3.1 to US3.5, US4.1; FR3, FR4)

Size: opens at 1100 by 700 pixels, resizes freely down to 900 by 600, and remembers its size and position (Q2). The left list is as wide as its widest row (the name and its summary), at least 320 and at most 450 pixels, with no horizontal scroll bar, and the settings panel takes the rest. The right panel scrolls when a window is small. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback)

```
┌ AutoPPT ───────────────────────────────────────────────────────────────────────────────────┐
│ Sunday 22 Nov 2026 ▾                                [ New service ]  [ Make slides ▸ ]     │
├──────────────────────────────────────────┬─────────────────────────────────────────────────┤
│ ✔ Opening Passage              John 8:12 │ Hymn                                            │
│ ✔ Offering                     Ps 96:8-9 │                                                 │
│ ✔ Sunday Service Header   Sunday Service │ Choose a hymn                                   │
│ ✔ Monthly Scripture          Rom 8:13-14 │ [ Love Incarnate                            ▾ ] │
│ ✔ Chinese Monthly Scripture            ✎ │                                                 │
│ ✔ Announcements                      (5) │ Lyrics                ● Only on this computer   │
│ ✔ Catechism        Q. 1 What is the chi… │ ┌─────────────────────────────────────────────┐ │
│ ✔ Spiritual Wisdom           C. S. Lewis │ │ Love incarnate, Love divine …               │ │
│ ✔ Supplications                      (3) │ │                                             │ │
│ ✔ Worship Header                 Worship │ │ …                                           │ │
│▶✔ Hymn                    Love Incarnate │ │                                             │ │
│ ⚠ Hymn                                   │ │ …                                           │ │
│ ✔ Sermon           The Light of the Wor… │ └─────────────────────────────────────────────┘ │
│ ✔ Next Week's Schedule                   │ Leave a blank line between parts.               │
│                                          │                                                 │
│ [ + Add slide ▾ ] [ Remove ]             │ [ Discard my changes ] [ Save for everyone ]    │
│ [ Move up ] [ Move down ]                │ [ Delete for everyone ]                         │
├──────────────────────────────────────────┴─────────────────────────────────────────────────┤
│ Settings                                                           ● Signed in with Google │
└────────────────────────────────────────────────────────────────────────────────────────────┘
```

(M2 drawing changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: each row shows the green Done icon in place of `≡`, the slide type's name and its main setting at the right; the list is drawn wider so the settings fit. The drawing shows part of the default slide list. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: the bottom bar has Settings at the left and the sign-in status at the right, and no greeting. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the Monthly Scripture row is its own slide type, named "Monthly Scripture", with its passage at the right; it was a Bible Passage row. A Spiritual Wisdom row shows its quote's source at the right. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: a setting longer than 20 characters is cut there with "…", so the Catechism and Sermon rows show "Q. 1 What is the chi…" and "The Light of the Wor…" (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: the Catechism row shows the first line of its body, not its title). The drawing shows a service that is filled in; in a new service both Catechism, Spiritual Wisdom, Sermon and Next Week's Schedule rows show `⚠` until they are filled, and Make slides is off until then, M2a. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: the default slide list has a Supplications row right after Spiritual Wisdom, and an Announcements or Supplications row with no items shows `✔`.)

- **Top bar:** the service date first, at the left with its text left aligned (a drop-down date picker defaulting to the coming Sunday; the top bar has no greeting, Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4), then New service, and Make slides, which starts only with a click (or Space while it has the focus): the main window has no default button and no key makes slides (FR3.1, FR3.2; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback). The date picker is as wide as its widest date. Make slides is filled with the theme's accent colour, with white text, so it stands out: #2675bf in the light theme (4.80:1) and #4b6eaf in the dark theme (5.06:1). It is a little darker under the pointer and when pressed, looks like any other button while it is off, and is still not a default button. The text drawing cannot show the colour (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). While it has the focus, a 2 px ring in the theme's text colour surrounds the fill, in the light and the dark theme, so the focus shows clearly (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). There is no order or preset drop-down: a new service and New service both start from the one default slide list (FR3.3). (Changed 2026-12-04: the order drop-down was removed with the Holy Communion preset.)
- **Holy Communion:** its slides are not in the default list; the user adds them anywhere with "+ Add slide", as the static Holy Communion slide type (FR3.5, FR4.1).
- **Hymn lyrics:** the lyrics show as pasted, parts separated by a blank line, with no `[Verse 1]` or `[Chorus]` headers, and the hint under them reads "Leave a blank line between parts." (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
- **List rows:** the green Done icon (`✔`) when the row has no warning, or the amber warning icon (`⚠`) when it has one; then the slide type's name from the shared library, never the typed title; and at the right, right aligned, the row's main setting. The green tick means the row does not keep Make slides off (M2a) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). A passage row shows its passage as typed, a hymn row the hymn's title, Announcements and Supplications their item count "(5)", which counts only the items with text (an item that shows nothing on a slide is not counted; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), a Catechism row the first line of its body that shows something, as plain text, and nothing when the body shows nothing (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: it was the typed title), a header row its typed title, the Sermon row its sermon title, a Spiritual Wisdom row its quote's source (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), and Chinese Monthly Scripture `✎`; static and schedule rows show nothing there. A hymn row with no hymn shows only its warning icon. A row that cannot be made shows `⚠` and its plain reason in the right panel (FR3.6). The selected row is marked `▶` and highlighted with the theme accent plus the symbol. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) The name is always shown in full. The setting at the right shows at most 20 characters, then "…", and is cut shorter, with "…", when a row is too narrow for both; a screen reader and the support details get the whole setting, and the progress dialog cuts it the same way (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). On screen the setting is a muted grey from the theme, readable in the light and the dark theme (at least 4.5:1 on the list's background), and the name keeps its look; on the selected row both use the selection's text colour. The text drawing cannot show the grey. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8)
- **Bottom bar:** Settings at the left, then one note at a time: "Couldn't check for hymn updates" when the start-up refresh failed (FR1.4), or "⚠ Changes not saved" while the service can't be saved (Changed 2026-12-24, u4-service-builder functional-design, Q8 A). The note stays on one line in the room between Settings and the sign-in status; when it does not fit, it is cut with "…", and its tooltip shows its full text (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A Check for updates that works clears "Couldn't check for hymn updates"; the other start-up notes stay (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). Check for updates and its results are in Settings (M6). At the right end, right aligned, the sign-in status: a small colour dot and a line. In the drawing the dot is `●`; on screen it is a small green, amber or red dot painted by the app. Green with "Signed in with Google" (the wording U2's sign-in step already uses; the app does not ask Google for the account's address), amber with "No internet connection" while the connection is lost, and red with "Sign in again needed" after a run stopped because sign-in expired, until signing in again works. Amber wins while the connection is lost; when it returns, red shows again if sign-in is still needed. A screen reader reads the dot as "Signed in", "Offline" or "Sign in needed" (functional-spec R35). There is no greeting. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4)
- **A saved service that couldn't be opened:** when the window opens with a new service because the saved one could not be read, a small dialog titled "AutoPPT" says once "Your saved service couldn't be opened, so a new one was started." with OK as the only button and the default; Escape closes it, and it does not show again in that session. The line is never a bottom-bar note, so the start-up note stays there (functional-spec R5) (Added 2026-12-26, u4-service-builder code-generation, review-02 answers).
- **A date that has passed:** a saved service whose date is before today keeps the date, and a line under it says "This date has passed. Choose New service to start this week's service, or change the date." (Changed 2026-12-24, u4-service-builder functional-design, Q4 A).
- **New service** asks first, as M7 shows (Changed 2026-12-24, u4-service-builder functional-design, Q3 A).
- **Offering row:** the default slide list includes it (FR3.3).
- **Reorder:** drag the row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: there is no drag handle), use the visible Move up and Move down buttons, or select a row and press Alt+Up or Alt+Down (FR3.4; Q6). The buttons sit under the list beside Add and Remove, as in the layout below.

### M2a. Row warnings

```
│ ⚠ Hymn                                   │ ⚠ Choose a hymn                                 │
│ ⚠ Call to Worship              Jhon 3:16 │ ⚠ We couldn't find 'Jhon 3:16'                  │
```

(Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: a hymn row with no hymn shows only its warning icon and the type's name, and the second example is a Call to Worship row, because Sermon Passage is no longer a slide type.)

- A row that still needs something typed shows `⚠` in the list and a warning line in the right panel, the same way (FR3.6; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9):
  - a Catechism with an empty body: "⚠ Type the catechism.";
  - a Spiritual Wisdom row with an empty quote: "⚠ Type the quote." An empty source is fine;
  - a Sermon with an empty title or speaker: "⚠ Type the sermon title and speaker." An empty passage is fine and makes no passage slides;
  - Next Week's Schedule with every name empty: "⚠ Type at least one name." Only names under the template's current roles count (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
  A slide type that is gone, or a missing setting, still shows its own warning instead.
- An Announcements or Supplications row with no item that has text shows the green tick and makes no slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).
- A row shows the green tick only when no warning applies. So in a new service both Catechism, Spiritual Wisdom, Sermon and Next Week's Schedule rows show `⚠` until they are filled, as the hymn and passage rows do (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).
- Make slides is off while any row shows `⚠`. While it is off for that reason, its tooltip says "Fix the rows marked ⚠ first." It comes on as soon as the last warning goes, when a row has something to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). Make slides still checks every row again; its Problems are for what only the run finds, such as a passage not found when it is fetched, and then the other rows are Skipped and no PPT is made (FR3.6, FR12.3; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "Disable Make slides button as long as there's a "!" state").

```
[ New service ]  [ Make slides ▸ ]off
                 ┌──────────────────────────────┐
                 │ Fix the rows marked ⚠ first. │
                 └──────────────────────────────┘
```

(Drawing added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: the top bar's right end while a row shows `⚠`, with the tooltip under the pointer.)
- When no row shows `⚠` but no row has anything to make (the service has only Announcements or Supplications rows with no item that has text), Make slides is off too, and its tooltip says "Add something to make first." When a row shows `⚠`, "Fix the rows marked ⚠ first." wins. With no rows it is off as M2b says (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

```
[ New service ]  [ Make slides ▸ ]off
                 ┌───────────────────────────────┐
                 │ Add something to make first.  │
                 └───────────────────────────────┘
```

(Drawing added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the top bar's right end while no row has anything to make, with the tooltip under the pointer.)
- A row whose slide type was taken out of the shared library stays in the list with "⚠ This slide type is no longer available. Remove this row." (Changed 2026-12-24, u4-service-builder functional-design, Q7 A). The list names it "Slide no longer available" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).

### M2b. Empty service

```
│                                │ This service has no slides yet.                 │
│ (no rows)                      │ Choose New service to start from the usual      │
│ [ + Add slide ▾ ]              │ slides, or add slides one at a time with        │
│                                │ + Add slide.                                    │
```

- Make slides is off while the service has no rows (Changed 2026-12-24, u4-service-builder functional-design: the order choice was removed on 2026-12-04).

### M2c. No hymns yet

```
│ Hymn                           │ No hymns yet. Open Settings and choose          │
│                                │ Check for updates.                              │
│                                │ [ Love Incarnate                            ▾ ] │
```

- The hint is "No hymns yet. Open Settings and choose Check for updates.", because Check for updates is in Settings (M6) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the hint said to choose "Check for updates" or add one with "New hymn…"). U5 adds "New hymn…" to the picker.
- When Check for updates brings hymns, the picker's list fills and the hint goes, with no restart (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### M2d. Connection lost

```
┌ AutoPPT ─────────────────────────────────────────────────────────────────────────┐
│ Sunday 22 Nov 2026 ▾                                (the window sits behind)     │
│ ┌──────────────────────────────────────────────────────────────────────────────┐ │
│ │ ⚠ You're not connected to the internet. Connect, then choose Try again.      │ │
│ │                                          [ Try again ]*   [ Quit ]           │ │
│ └──────────────────────────────────────────────────────────────────────────────┘ │
│ Settings                                                ● No internet connection │
└──────────────────────────────────────────────────────────────────────────────────┘
```

(M2d drawing changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: the bottom bar behind the cover shows the amber dot and "No internet connection".)

- The cover blocks every control behind it. Try again is the default button and has focus. Escape does nothing. The cover closes by itself when the connection returns, and typed work stays (FR1.6).
- The cover is application modal and belongs to the topmost open dialog, for example Settings during Check for updates, or the progress dialog, else to the main window. So it shows over that dialog, and its Try again and Quit can be used while the dialog stays open. After a run stops for a lost connection, it shows over the progress dialog (M4c). After a theme switch it shows in the new theme (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- While the connection is lost, the bottom bar's right end shows an amber dot (`●` in the drawing) and "No internet connection", even when sign-in is also needed. When the connection returns, it shows the green dot and "Signed in with Google", or the red dot and "Sign in again needed" if sign-in is still needed (functional-spec R35; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4).

## M3. Editors for each slide type (stories US4.1, US4.2, US5.1 to US5.7, US9.1 to US9.5, US10.1, US10.2, US11.1)

Each editor fills the right panel. Every field has a visible label above it, and the first field has focus when its row is selected. A Title field takes up to 50 characters, and the Sermon's up to 120; typing stops at the limit, and a longer pasted title is cut there (FR4.5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). A row's warning shows as a `⚠` line in its editor, with the same words as in M2a.

### M3a. Opening Passage

```
│ Opening Passage                                                       │
│ Passage                                                               │
│ [ John 8:12                                                       ?]  │
│ The reference is added after the passage.                             │
```

- No title field (FR5.1).

### M3b. Offering

```
│ Offering                                                              │
│ Title                                                                 │
│ [ Offering                                                         ]  │
│ Passage                                                               │
│ [ Psalm 96:8-9                                                    ?]  │
```

- A title field with the default "Offering", written in capitals on every slide of the row, with each chapter's reference after the text (FR5.12, FR4.5; Changed 2026-12-08, u3-layout functional-design: the template heading is now a `{Title}` placeholder).

### M3c. Bible Passage

```
│ Monthly Scripture                                                     │
│ Title                                                                 │
│ [ Monthly Scripture                                                ]  │
│ Passage                                                               │
│ [ Romans 8:13-14                                                  ?]  │
```

- Every editor's heading is the slide type's name, never the typed title, as in the slide list (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). The drawing is the Monthly Scripture row: its heading is its slide type's name, "Monthly Scripture", and its title starts as the type's default title, "Monthly Scripture" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: it was a Bible Passage row titled "Monthly Scripture"). The field shows the title in title case, as the shared library writes it, and the slides show it in capitals (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the drawing showed "MONTHLY SCRIPTURE" in the field).
- Bible Passage rows, the Monthly Scripture row (its own slide type, laid out the same way; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), the two Bible Verse Memorization rows (this week and next week, each its own slide type and its own entry in "+ Add slide", laid out the same way; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) and the Prayer of Confession row (its own slide type, laid out the same way; Changed 2026-12-19, u3-layout code-generation, Step 15 Q19) have a title, shown in capitals on every slide of the row, and always end each chapter with its reference line. There is no "Show the reference after the passage" toggle (FR5.2; Changed 2026-12-08, u3-layout functional-design).
- Call to Worship rows (a reference-titled passage slide type, its own entry in "+ Add slide"; Changed 2026-12-24, u4-service-builder functional-design, Q11 A) show the passage field only, under their slide type's name; each chapter's slides are titled with its reference, with no reference line (FR5.2; Added 2026-12-08, u3-layout functional-design). The Sermon's passage slides are titled the same way; the Sermon has its own editor (M3i) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: Sermon Passage is no longer a slide type of its own):

```
│ Call to Worship                                                       │
│ Passage                                                               │
│ [ Psalm 25:1-10                                                   ?]  │
│ The slide title is the passage reference.                             │
```

- The `?` help button next to a passage field opens a small pop-up: "What works: Genesis 1:1-10, John 3:16, 18, Psalm 23; Romans 8:28. What doesn't: Chinese book names, other translations. Separate passages with a semicolon." (FR5.2). This replaces the hover tooltip that the requirement first described, because a tooltip cannot be reached by keyboard (decided, Q6). Keyboard users press the `?` button with Enter or Space, and Escape closes the pop-up.
- An error shows on the row's warning line, directly under the heading and above the first label, as every editor's warning does: "⚠ We couldn't find 'Jhon 3:16'" (FR5.10) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: David's "the "!" comment in each of the config are not consistently placed, some at the top, some at the bottom, let's make it consist"; it was under the field).
- The passage text is not shown in the editor, only the error line; long passages would fill the panel (Changed 2026-12-24, u4-service-builder functional-design, Q2 B).

### M3d. Chinese Monthly Scripture

```
│ Chinese Monthly Scripture                                             │
│ Title                                                                 │
│ [ 本月金句                                                         ]  │
│ This slide is made with an empty body. Add the Chinese verse picture  │
│ in Google Slides after making the slides.                             │
```

- There is no Title-only slide type (FR4.1, FR4.2; Changed 2026-12-08, u3-layout functional-design).

### M3e. Hymn

Shown in M2: the drop-down searches title, other titles and first line, with "New hymn…" as its last entry. The lyrics are one text area, parts separated by blank lines, with a small hint under it, "Leave a blank line between parts." (Q4; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6). The three buttons are Discard my changes, Save for everyone and Delete for everyone.

- **Button rules (decided, Q6):** Save for everyone and Discard my changes are on only when the hymn has edits. Delete for everyone is on when a shared hymn is chosen.
- **Built in two parts (2026-12-05, A-05):** U4 builds the drop-down and shows the chosen hymn's lyrics read-only, with no buttons and no "New hymn…" entry; U5 adds the editing, the three buttons and "New hymn…". With no hymns, U4's hint reads "No hymns yet. Open Settings and choose Check for updates." (Changed 2026-12-24, u4-service-builder functional-design; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). The picker keeps its search text and its undo after a theme switch, and its list fills again after Check for updates, so the hint goes once hymns have arrived (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

A hymn that has a local edit and a newer shared version shows a badge beside the lyrics, and keeps the local edit (FR7.8, AC7.6.2):

```
│ Lyrics     ● Only on this computer      ⚠ A newer shared version is available │
│ ┌─────────────────────────────────────────────────────────────────────────┐ │
│ │ Love incarnate, Love divine …   (your edit, kept)                       │ │
│ └─────────────────────────────────────────────────────────────────────────┘ │
│ Newer shared version (read only)                                            │
│ ┌─────────────────────────────────────────────────────────────────────────┐ │
│ │ Love incarnate, Love divine, …   (saved by someone else)                │ │
│ └─────────────────────────────────────────────────────────────────────────┘ │
│                                       [ Use my text on the newer version ]  │
```

- Changed 2026-12-05 (verification P-1): with the badge, the newer shared version shows read-only under the edit, and **Use my text on the newer version** (component id `hymn.useMyTextOnNewer`) appears. It keeps the typed text and bases the edit on the version shown, so the next Save for everyone (with its usual confirmation) replaces that version. The badge and the read-only copy then go away. It changes nothing in the shared library by itself. If someone else saves again before that save, the save is refused again with the same message (FR7.4, AC7.2.3).

"New hymn…" opens this dialog:

```
┌ New hymn ───────────────────────────────────────────────────┐
│ Title                                                       │
│ [ Love Incarnate                                        ]   │
│ Lyrics                                                      │
│ [ Paste the lyrics here. Leave a blank line between parts.] │
│                                                             │
│                                                             │
│                        [ Cancel ]      [ Add hymn ]*off     │
└─────────────────────────────────────────────────────────────┘
```

- Add hymn is off until a title and lyrics are typed, then it is the default button. Escape cancels. The lyrics split into blocks on blank lines, every line kept as written, and the id is made from the title (FR7.6; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).

### M3f. Announcements and Supplications

```
│ Announcements                                                         │
│ Title  [ Announcements                                            ]   │
│ ┌ Item 1 ─────────────────────────────────────────────────────────┐   │
│ │ [B] [I] [•] [1.] [Link]                       [↑] [↓] [Remove]  │   │
│ │ Youth retreat sign-up closes Friday.                            │   │
│ └─────────────────────────────────────────────────────────────────┘   │
│ [ + Add item ]  [ Edit all… ]                                         │
```

(Drawing changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: a button beside "+ Add item". Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: it is "Edit all…".)

"Edit all…" opens this dialog, holding the row's current items (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up):

```
┌ Edit all items ───────────────────────────────────────┐
│ Leave a blank line between items. Each part becomes   │
│ its own item.                                         │
│ ┌───────────────────────────────────────────────────┐ │
│ │ Youth retreat sign-up closes Friday.              │ │
│ │                                                   │ │
│ │ Choir practice moves to 10 am.                    │ │
│ │ Please bring your music.                          │ │
│ └───────────────────────────────────────────────────┘ │
│ A blank line starts a new item.                       │
│                           [ Cancel ]     [ Done ]*    │
└───────────────────────────────────────────────────────┘
```

- The dialog is 480 by 360 pixels (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
- The note sits above the box. The box opens holding the row's current items, one blank line between them, shown from the top; the app's Supplications numbers are not in it (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up). It takes pasted text as it is, has the focus when the dialog opens, and Enter in it is a new line. Tab in the box moves the focus to the buttons and Shift+Tab moves it back, so a tab is never typed in the box (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: Tab and Shift+Tab). Tab from the box goes to Done first, then Cancel, though Cancel is drawn on the left (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- Done splits the text at blank lines (one or more lines that are empty or hold only spaces, no-break, other Unicode and zero-width spaces included; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), trims each part of those characters and drops a part with no text. A single line break inside a part stays, so the drawing gives two items: "Youth retreat sign-up closes Friday." and "Choir practice moves to 10 am." with "Please bring your music." on its second line. The parts replace the row's whole item list, as one undo step. Done with the box as it opened changes nothing, and an empty or blank box removes every item (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up). Done with the box exactly as it opened changes nothing even when an item holds a blank line inside, so that item stays one item; only an edited box is split again. A grey note under the box says "A blank line starts a new item." (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers: David's "For the questions, go with your recommendations").
- Done is the default button; Enter presses it only when the focus is not in the box. Cancel, Escape and the window's close button close the dialog and change nothing (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the close button).
- However the dialog closes, by Done, Cancel, Escape or the close button, the focus goes back to the "Edit all…" button (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
- Supplications uses the same dialog; the items are numbered from 1 after Done (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up).

- The Title field shows the default title "Announcements" as the shared library writes it, in title case; the slides show it in capitals (FR4.5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the drawing showed "ANNOUNCEMENTS" in the field).
- Supplications uses the same editor with its own default title (FR4.2, FR9.1). Its items are numbered 1, 2, 3 by the app, because its slide type's `numberedItems` is true, so its boxes have no Numbered list button and the operator types no numbers (Changed 2026-12-24, u4-service-builder functional-design, Q9 A). A box with no text stays in the editor as it is, but gets no number and no slide, so the numbers on the slides start at 1 and have no gaps (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). A box has text only when it shows something on a slide: one of only spaces, invisible characters, emphasis marks with no words, a line `---`, a lone `>` or `#`, or a link with no words has none, and is not counted in the row's item count in the list. A numbered item keeps its number whatever it starts with: before a list the number is on a line of its own, on the same slide as the list, and before a quote or a heading it is on the same line as the first text (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- Each box shows the Markdown markers as typed; the buttons write them (Changed 2026-12-24, u4-service-builder functional-design, Q1 A).
- Each item starts its own slide with the row's title and never shares a slide with another item; a long item continues on more slides with the same title (FR9.3; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
- A row with no item that has text shows no warning and makes no slides (FR9.1; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). When every row is such a row, Make slides is off with the tooltip "Add something to make first." (M2a; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

### M3g. Catechism

```
│ Catechism                                                             │
│ Title  [ THE WESTMINSTER SHORTER CATECHISM Q&A #71                ]   │
│ Body   [B] [I] [•] [1.] [Link]                                        │
│        [ Q71: What is required in the seventh commandment? …      ]   │
```

- The title in the drawing has 41 characters; the 50-character limit leaves room for titles such as "THE WESTMINSTER SHORTER CATECHISM Q&A #85" (FR4.5; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).
- While the body is empty, a line under the heading says "⚠ Type the catechism." (FR3.6; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

### M3h. Spiritual Wisdom

```
│ Spiritual Wisdom                                                      │
│ Title   [ Spiritual Wisdom and Profound Sayings                    ]  │
│ Quote   [B] [I] [•] [1.] [Link]                                       │
│         [ several paragraphs …                                     ]  │
│ Source  [ Imitation of Christ by Thomas Kempis                     ]  │
```

- The Title field shows the default title "Spiritual Wisdom and Profound Sayings" in title case, as the shared library writes it; the slides show it in capitals (FR4.5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: the drawing showed it in capitals in the field).
- While the quote is empty, a line under the heading says "⚠ Type the quote." An empty source is fine (FR3.6; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

### M3i. Header and Sermon

```
│ Sermon                                                                │
│ ⚠ Type the sermon title and speaker.                                  │
│ Title    [                    ]     Speaker  [                    ]   │
│ Passage                                                               │
│ [ John 3:1-21                                                     ?]  │
```

(M3i drawing changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9: the title and speaker in the drawing are empty, so the row's warning line shows. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: the line is under the heading, as in every editor; it was under the passage field.)

- The Sermon is one slide type with a title, a speaker and a passage (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: it replaces the Sermon Header and Sermon Passage types). It makes the Sermon Header slide, with the sermon title and the speaker and no date (FR4.3; Changed 2026-12-08, u3-layout functional-design), then the passage slides, each chapter's slides titled with its reference and no reference line, as in M3c.
- The passage field has the same `?` help and the same check as every passage field. An empty passage field is allowed: it makes no passage slides and shows no warning (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). An empty title or speaker is not: the warning line under the heading says "⚠ Type the sermon title and speaker." (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: it was under the passage field) (FR3.6; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).
- The Header has the title only, and its date fills in automatically. The Sunday Service Header's title starts as "Sunday Service" and the Worship Header's as "Worship"; the slides show them in capitals (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).

### M3j. Next Week's Schedule

```
│ Next Week's Schedule                                                  │
│ Date: Sunday 29 Nov 2026 (set from the service date)                  │
│ Speaker      [                  ]   Leader       [                  ] │
│ Accompanist  [                  ]   Audio        [                  ] │
│ Streaming    [                  ]   Announcer    [                  ] │
│ Usher        [                  ]   Offering     [                  ] │
│ Welcome      [                  ]                                     │
│ One field for each role in the template. An empty field prints N/A.   │
```

- Each field is a plain text field, with no drop-down and no suggested names (FR10.1, FR10.2). The roles follow the template, so a new role adds a field with no code change. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: each field was an editable drop-down that suggested names used before.)
- While every field is empty, a line under the heading says "⚠ Type at least one name." One name is enough; the other empty fields print N/A (FR3.6, FR10.3; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

### M3k. Static

```
│ Lord's Prayer                                                         │
│ This slide is copied as-is.                                           │
```

- Static slides are the Lord's Prayer, the Creed, Holy Communion, the Doxology and the Benediction. The Offering is not static (FR4.2).

## M4. Make-slides progress dialog (stories US12.1 to US12.5; FR12)

A modal dialog over the main window, 520 by 420 pixels as a starting value. It blocks the window behind it until the run ends (Q3). The dialog ignores Escape during a run. After the run, Close is the default button and Escape closes it (decided, Q6). A row is Skipped after a stopped run, and when another row is a Problem (FR12.3; Changed 2026-12-24, u4-service-builder functional-design). Each row is named as the slide list names it: the slide type's name, never the typed title, and beside it the row's main setting, for example "Hymn  Love Incarnate" or "Sermon  The Light of the World". A row too long for one line wraps onto the next. A row with no main setting shows its name only, and so does Chinese Monthly Scripture. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the drawings below name rows this way, and the Sermon Passage rows are now the Sermon row.)

### M4a. A run in progress

(Changed 2026-12-24, u4-service-builder functional-design: every row is checked before anything is made, so a run with a Problem row makes no PPT, as M4e shows; several rows can be In progress at once.)

```
┌ Making your slides ─────────────────────────────────────────┐
│ ✔ Done          Opening Passage                   John 8:12 │
│ ✔ Done          Offering                          Ps 96:8-9 │
│ ⟳ In progress   Sermon                The Light of the Wor… │
│ ⟳ In progress   Chinese Monthly Scripture                   │
│ ⟳ In progress   Hymn                         Love Incarnate │
│   Waiting       Next Week's Schedule                        │
│ ▓▓▓▓▓░░░░░░░░░  2 of 6 rows finished                        │
│                                                             │
│ [ Open in browser ]off  [ Copy link ]off      [ Close ]*off │
└─────────────────────────────────────────────────────────────┘
```

- While the run goes, the buttons are off, and Escape does nothing.
- Every row has a state column of one fixed width: the colour icon of Done or Problem, or the text symbol of the other states in a cell as large as an icon (empty for Waiting), then the word. So the words Waiting, In progress, Done, Problem and Skipped all start at the same place (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: no To do in Google Slides state), as the drawings show (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- After the state column each row reads like the slide list (M2): the row's name at the left in the normal text colour, and its main setting at the right edge of the first line, right aligned, in the slide list's muted grey and cut at 20 characters with "…", as "The Light of the Wor…" shows; a row with no setting shows its name alone. The name is never cut and wraps when the dialog is narrow. A Problem row's reason goes on its own line under the name. A screen reader hears the state, the name and the full setting. The drawing cannot show the grey (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25: David's "Can we use the same slide order formatting, for example, with the left-right alignment, coloring (grey for config), and showed config in the Making your slides window, so it is similarly formatted as the left slide window in the main UI?").

### M4b. A finished run

(Changed 2026-12-24, u4-service-builder functional-design: a finished run with a PPT has every row Done. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: the Chinese Monthly Scripture row is Done too, with no line under it; it was To do in Google Slides with "add the Chinese verse picture to slide N", and the reminder is now only in its slide's speaker notes.)

```
┌ Making your slides ─────────────────────────────────────────┐
│ ✔ Done          Opening Passage                   John 8:12 │
│ ✔ Done          Offering                          Ps 96:8-9 │
│ ✔ Done          Sermon                The Light of the Wor… │
│ ✔ Done          Chinese Monthly Scripture                   │
│ ✔ Done          Hymn                         Love Incarnate │
│ ✔ Done          Next Week's Schedule                        │
│ ▓▓▓▓▓▓▓▓▓▓▓▓▓▓  6 of 6 rows finished                        │
│                                                             │
│ ⚠ Last week's slides ('Sunday Worship …') were moved to     │
│   the Trash. You can restore them from there for 30 days.   │
│                                                             │
│ [ Open in browser ]   [ Copy link ]            [ Close ]*   │
└─────────────────────────────────────────────────────────────┘
```

- The count reads "6 of 6 rows finished", the buttons turn on, Close is the default button, and the PPT opens in the default browser (FR12.1).
- The notice lines under the count stand 12 px below it, each starts with the amber warning icon, and a line that wraps continues under its first word, not under the icon; the screen reader hears only the words (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23: David's "let's add a gap in the "Making your slide" window between the progress bar and the deletion notice, let's also add a "!" emote prefix, if easy make the deletion notice hanging on line 2+").
- When "Delete last week's slides" is on, last week's PPT is moved to the Trash and the line above shows (FR12.4). When that fails, it says "Last week's slides couldn't be moved to the Trash." When an unfinished PPT from an earlier run can't be moved to the Trash, it says "An unfinished PPT from an earlier run couldn't be moved to the Trash. It will be tried again next time." (Changed 2026-12-24, u4-service-builder functional-design).

### M4c. A stopped run

```
┌ Making your slides ─────────────────────────────────────────┐
│ ✔ Done          Opening Passage                   John 8:12 │
│ ✔ Done          Offering                          Ps 96:8-9 │
│ – Skipped       Monthly Scripture               Rom 8:13-14 │
│ – Skipped       Hymn                         Love Incarnate │
│ – Skipped       Next Week's Schedule                        │
│ ▓▓▓▓▓▓░░░░░░░░  2 of 5 rows finished                        │
│                                                             │
│ ⚠ The run stopped: The internet connection was lost.        │
│                                                             │
│ [ Copy details for support ]  [ Open log folder ]           │
│ [ Open in browser ]off  [ Copy link ]off      [ Close ]*    │
└─────────────────────────────────────────────────────────────┘
```

- The run stopped because it could not go on. The rows not yet done show Skipped (FR12.3). Open in browser and Copy link are off, because the PPT is incomplete. Close is on and the default button. Copy details for support and Open log folder are there, as for any runtime problem (FR15.2; Changed 2026-12-24, u4-service-builder functional-design).
- After a lost connection the copy stays in Drive marked in progress, and nothing is said about it (AC12.4.2). The connection cover (M2d) then shows over this dialog, and its Try again and Quit can be used while the dialog stays open (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). After any other stop after the copy, a line reads "The unfinished PPT was moved to the Trash." when that worked, and nothing is said when it did not (FR12.5; Changed 2026-12-24, u4-service-builder functional-design: the requirements win over the earlier lines about a copy left in Drive and about last week's slides). Last week's PPT is never deleted by a stopped run (FR12.4).
- A stop that offers Try again (FR12.3) shows a Try again button, and a sign-in stop shows Sign in again (Changed 2026-12-24, u4-service-builder functional-design).
- Other stop reasons use the same layout with their own first line: "⚠ The run stopped: Please sign in with Google again.", "⚠ The run stopped: Your Google Drive is full.", and the template message below.
- The first line is not at the top: it sits 12 px under the bar and its count, with the red cross, above any other notice line such as "The unfinished PPT was moved to the Trash.", which follows 5 px below it. Every notice in M4b to M4f has this one place, and nothing is above the rows (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24: David's "I see the error notices are placed on the top, while the deletion notice is placed on the bottom, can keep that consistent and choose one spot only?").

### M4d. Template not shared

```
│ ⚠ The run stopped: Ask the developer to share the slide template    │
│   with your Google account and allow copying.                       │
```

- This is the reason shown under the bar of a stopped run when the template cannot be copied (FR12.6) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24: it was at the top). All rows show Skipped, and nothing is left in Drive.

### M4e. No slides made because a row had a problem

(Added 2026-12-24, u4-service-builder functional-design, Q5 A.)

```
┌ Making your slides ─────────────────────────────────────────┐
│ – Skipped       Opening Passage                   John 8:12 │
│ ⚠ Problem       Call to Worship                   Jhon 3:16 │
│                 We couldn't find 'Jhon 3:16'                │
│ – Skipped       Hymn                         Love Incarnate │
│ – Skipped       Next Week's Schedule                        │
│ ▓▓▓▓▓▓▓▓▓▓▓▓▓▓  4 of 4 rows finished                        │
│                                                             │
│ ⚠ No slides were made. Fix the rows marked Problem, then    │
│   choose Make slides again.                                 │
│                                                             │
│ [ Open in browser ]off  [ Copy link ]off      [ Close ]*    │
└─────────────────────────────────────────────────────────────┘
```

- Every row was checked first: each row that can't be made shows Problem with its reason, the rows that checked out fine show Skipped, and nothing is made in Drive (FR12.3). The layout is the stopped run's. Nothing is said about last week's slides, which are not touched.
- A Problem row's reason goes on the next line when the name, the setting and the reason do not fit on one; the example is a Call to Worship row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5: the example was a Sermon Passage row).

### M4f. Nothing to make

(Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12.)

```
┌ Making your slides ─────────────────────────────────────────┐
│ ✔ Done          Announcements                               │
│ ✔ Done          Supplications                               │
│ ▓▓▓▓▓▓▓▓▓▓▓▓▓▓  2 of 2 rows finished                        │
│                                                             │
│ Nothing to make: every row is empty.                        │
│                                                             │
│ [ Open in browser ]off  [ Copy link ]off      [ Close ]*    │
└─────────────────────────────────────────────────────────────┘
```

- Make slides is off while no row has anything to make (M2a), so this shows only if a run starts anyway. The run makes no PPT: it copies no template, writes nothing, moves nothing to the Trash, does not clean up last week's PPT, and opens nothing. Every row shows Done. The first line has no icon, because nothing went wrong. Open in browser and Copy link are off and no link shows; Close is on and the default button; there is no Try again (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
- The rows' main settings (their item counts, functional-spec R11) are left out of this drawing (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

## M5. Error dialog (story US15.1; FR15)

```
┌ Something went wrong ───────────────────────────────────────┐
│ ⚠ We couldn't reach the shared library.                     │
│ Check your internet connection and try again.               │
│                                                             │
│ [ Copy details for support ]  [ Open log folder ]  [ OK ]* │
└─────────────────────────────────────────────────────────────┘
```

- OK is the default button, and Escape closes the dialog. A lost connection reads "The internet connection was lost" (FR15.6). "Copy details for support" copies the version, operating system, Java version, error code, exception class name and the affected row, with every secret removed, and no exception message or stack trace (FR15.3, FR15.4; Changed 2026-12-24, u4-service-builder functional-design: the stack trace was removed by the 2026-12-06 simplification). The affected row is named as the slide list names it, with its main setting in brackets, for example "Hymn (Love Incarnate)" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
- It opens for a runtime problem outside a run, for example the first time the service can't be saved: "⚠ Your changes couldn't be saved on this computer. Check that the disk has free space. What you typed stays in the window." (Changed 2026-12-24, u4-service-builder functional-design, Q8 A).

## M6. Settings (stories US14.1, US14.2, US14.3; FR14)

```
┌ Settings ───────────────────────────────────────────────────┐
│ ☑ Delete last week's slides when I make new ones            │
│                                                             │
│ Your name   [ Grace                                     ]   │
│                                                             │
│ Theme       (•) Light    ( ) Dark                           │
│                                                             │
│ [ Check for updates ]  Hymns are up to date.                │
│                                                             │
│ [ Replace setup file ]     [ Sign out of Google ]           │
│                                                             │
│ [ Reload all hymns ]                                        │
│ Downloads every hymn again. Unsaved hymn changes are lost.  │
│                                                             │
│ ─────────────────────────────────────────────────────────── │
│ AutoPPT 1.0.0                                  [ Close ]*   │
└─────────────────────────────────────────────────────────────┘
```

- A modal dialog, 480 by 400 pixels as a starting value. There is no language selector in the first version (FR13.6). A changed name is saved when Settings closes, and hymn saves use it later (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4). Changing the theme applies at once (decided, Q6). Escape closes the dialog (Q6).
- **Check for updates** (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4): the button refreshes the shared library (FR7.8), and its result shows on the line next to it. While the check runs, the button is off and the line says "Checking for updates…". Then it says "Hymns are up to date.", "A newer version of AutoPPT is needed…", "Ask the developer for a new setup file.", "The internet connection was lost" (with the connection cover) or "Couldn't check for hymn updates". When the full download is needed, its progress dialog opens over Settings. Closing Settings does not stop a check; a check that ends while Settings is closed leaves its line for the next time Settings opens. The drawing shows the line after a check that worked. The start-up note "Couldn't check for hymn updates" still shows in the main window's bottom bar (M2).
- Replace setup file and Sign out of Google lead to the screens in M8. Reload all hymns opens the confirmation in M7 (FR14.5; Q7). The size is now 480 by 400 as a starting value, to fit the extra button and its line.

## M7. Hymn confirmations and the conflict message (stories US7.2, US7.3, US7.5, US14.3)

Each confirmation is a modal dialog, 440 by 200 pixels as a starting value, with Cancel as the default button and Escape cancelling (Q1, Q6; FR7.2). New service, from the main window's top bar, asks the same way (Added 2026-12-24, u4-service-builder functional-design, Q3 A):

```
┌ Start a new service? ───────────────────────────────────────┐
│ Everything typed in this service will be cleared.           │
│                                                             │
│                       [ Cancel ]*   [ New service ]         │
└─────────────────────────────────────────────────────────────┘
```

```
┌ Save for everyone? ─────────────────────────────────────────┐
│ Save your changes to 'Love Incarnate' for everyone?         │
│ Everyone will see your version the next time they check     │
│ for updates.                                                │
│                       [ Cancel ]*   [ Save for everyone ]   │
└─────────────────────────────────────────────────────────────┘
┌ Discard my changes? ────────────────────────────────────────┐
│ Discard your changes to 'Love Incarnate'?                   │
│ Your unsaved edits on this computer will be lost, and the   │
│ shared version will be used again. This can't be undone.    │
│                       [ Cancel ]*   [ Discard my changes ]  │
└─────────────────────────────────────────────────────────────┘
┌ Delete for everyone? ───────────────────────────────────────┐
│ Delete 'Love Incarnate' for everyone?                       │
│ It will be removed from the shared library for all users.   │
│ You can't undo this. A service already using the hymn keeps │
│ its lyrics.                                                 │
│                       [ Cancel ]*   [ Delete for everyone ] │
└─────────────────────────────────────────────────────────────┘
┌ Hymn not saved ─────────────────────────────────────────────┐
│ ⚠ Someone else saved this hymn first. Choose Check for      │
│   updates to see their version, then choose Use my text on  │
│   the newer version, or Discard my changes.                 │
│                       [ Check for updates ]*   [ Close ]    │
└─────────────────────────────────────────────────────────────┘
┌ Reload all hymns? ──────────────────────────────────────────┐
│ Replace every hymn on this computer with the shared         │
│ version? Changes you haven't saved for everyone will be     │
│ lost.                                                       │
│                       [ Cancel ]*   [ Reload all hymns ]    │
└─────────────────────────────────────────────────────────────┘
```

- Hymn not saved (changed 2026-12-05, verification P-1 and P-1b): Check for updates refreshes the library and returns to the hymn, which then shows the newer version and Use my text on the newer version (M3e). The same dialog has two other texts. For a new hymn whose title is taken: "Someone else added a hymn with this title first. Choose Check for updates, then Save for everyone again to add yours as a separate hymn." For a refused delete: "Someone else changed this hymn first. Choose Check for updates to see their version, then delete it again if you still want to."
- Confirming Reload all hymns opens the Reload progress dialog below, and a failure opens the failure message below it.

```
┌ Reloading the hymns ────────────────────────────────────────┐
│ Downloading every hymn from the shared library…             │
│ ▓▓▓▓▓▓░░░░░░░░░░  38%                                       │
│                                                             │
│                                                [ Close ]off │
└─────────────────────────────────────────────────────────────┘
┌ Reload all hymns ───────────────────────────────────────────┐
│ ⚠ Couldn't reload the hymns. Nothing was changed.           │
│                                                             │
│                                          [ OK ]*            │
└─────────────────────────────────────────────────────────────┘
```

- The hymns download into a temporary copy. Only when every hymn has arrived does the app replace the local copy and clear the unsaved edits. The progress dialog is blocking like the Make slides progress: Escape does nothing and Close is off. On failure, including a lost connection, nothing changes: every hymn and unsaved edit stays as it was. The failure message has OK as the default, and Escape closes it (decided, R-11 fix; FR14.5). The sizes are starting values.
- The Reload all hymns confirmation opens from Settings (M6), with Cancel as the default button and Escape cancelling (Q7; FR14.5). The question text is exactly as shown. Confirming downloads every hymn into a temporary copy. Only when every hymn has arrived are the local copy of the shared library and every unsaved hymn edit, including edits kept in the current service's rows, replaced and discarded. It never changes the shared library. Settings stays open behind it.
- The hymn name in each confirmation is the real hymn title. The conflict message shows after a refused save or delete, and the typed text stays in the row (FR7.4, FR7.7).

## M8. Second copy, sign in again, and replace setup file (stories US3.5, US14.1, US15.3, US2.3; FR3.10, FR14.2, FR15.5, FR2.9)

### M8a. AutoPPT is already open

```
┌ AutoPPT ────────────────────────────────────────────────────┐
│ AutoPPT is already open.                                    │
│                                                             │
│                                          [ OK ]*            │
└─────────────────────────────────────────────────────────────┘
```

- This shows when a second copy is launched. OK is the only button and the default. Enter and Escape both close it, and then the second copy exits (decided, Q6; FR3.10). The first copy is not changed. The size is a starting value (360 by 140).

### M8b. Sign in again

After "Sign out of Google", or after a Google sign-in that is no longer valid, the app returns to the wizard's sign-in step (M1c) with this line above the button:

```
┌ AutoPPT: Welcome ───────────────────────────────────────┐
│ Step 3 of 4   Sign in with Google                       │
│                                                         │
│ ⚠ Please sign in with Google again.                     │
│ [ Sign in with Google ]*  (opens your web browser)      │
│                                                         │
│                           [ Back ]off   [ Next ▸ ]off   │
└─────────────────────────────────────────────────────────┘
```

- Escape does nothing on this step, as on every wizard step (decided, Q7). The wizard shows only this step, because the setup file and name are already saved. It matches step 3 (M1c): Sign in with Google has the initial focus and is the default button, and Next stays off until sign-in succeeds, then becomes the default; after that the app returns to the main window with the service as it was (decided, Q6; FR14.2, FR15.5). A run that was stopped by a sign-in failure is stopped as in M4c ("⚠ The run stopped: Please sign in with Google again.").

### M8c. Replace setup file result

After the user picks a new setup file in Settings, the new file goes through the step 1 checks (M1a) and the result shows in a small dialog:

```
┌ Replace setup file ─────────────────────────────────────────┐
│ ✔ Setup file replaced.                                      │
│                                          [ OK ]*            │
└─────────────────────────────────────────────────────────────┘
┌ Replace setup file ─────────────────────────────────────────┐
│ ⚠ The scripture key doesn't work. Ask the developer for a   │
│   new setup file.                                           │
│                                          [ OK ]*            │
└─────────────────────────────────────────────────────────────┘
```

- On success the text is "Setup file replaced". On failure the dialog shows the plain reason from the step 1 checks, such as the part that failed, and the old setup file stays in use (decided, Q6; FR2.9, FR2.4). OK is the default button and Escape closes it.

## Responsive behaviour (window size only)

- The app is a desktop window with no phone or tablet layout (wireframes.md; design document D1). The main window's smallest size is 900 by 600. At that size the list is still as wide as its widest row, at most 450 pixels, the right panel scrolls vertically, and no control is hidden (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback). Dialogs keep their starting sizes, which are finalised in code, and centre over the main window.

## Assumptions & Open Questions

- None open on Escape. The wizard rule is decided (Q7): on every first-start wizard step, including the sign-in-again step, Escape does nothing.
- None open. The Reload all hymns download and failure states are decided (R-11 fix): temporary copy first, blocking progress, and "Couldn't reload the hymns. Nothing was changed." on failure.
