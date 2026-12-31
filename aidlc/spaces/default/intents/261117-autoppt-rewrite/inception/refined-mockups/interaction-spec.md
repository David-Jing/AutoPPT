# Interaction Specification: AutoPPT Rewrite

Inputs: `wireframes.md` and `user-flow.md` (rough mockups), `mockups.md` (the screens), `stories.md`, `requirements.md`, `team-practices.md`, and `refined-mockups-questions.md` (Q1 to Q7). Components follow the format of the framework's component specification template. The Swing and FlatLaf classes are in `design-system-mapping.md`, and the accessibility checks are in `accessibility-checklist.md`.

## Global Rules

| Rule | Behaviour | Source |
|---|---|---|
| Window size | The main window opens at 1100 by 700 pixels, resizes freely, has a minimum of 900 by 600, and remembers its size and position between launches. | Q2 |
| Dialog sizes | The sizes in `mockups.md` are starting values, finalised in code. | Q6 |
| Modal dialogs | A dialog blocks the window behind it. Its default button has focus, and Enter presses it. | FR3.9, Q3 |
| Escape (one rule, decided) | Escape cancels or closes any dialog, except the no-connection screen (does nothing), the new-version screen (means Continue) and the connection-lost cover (does nothing). The progress dialog ignores Escape during a run, and after the run Close is the default button and Escape closes it. First-start wizard steps are not dialogs: Escape does nothing on every step, including sign in again. | Q6; Q7 |
| Theme | Choosing a theme in Settings applies at once. The saved theme is read before the first window shows, so the start-up screen and the first-start wizard use it too; they are light when no theme is saved (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The parts the app keeps between showings, the connection cover, the editors kept for the slide types and the library download dialog, take the new theme before they next show; the hymn picker keeps its search text and its undo (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). | Q6; FR14.1 |
| Closing during start-up | Closing the window during the start-up check quits the app. | Q6 |
| State words | Every state shows a symbol and a word as well as any colour. Warning, done and problem show as colour icons, an amber triangle, a green tick and a red cross, each with its own shape (functional-spec R33; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2). | Q5; NFR8 |
| Keyboard | Every control is reachable by Tab and Shift+Tab, Space toggles a check box or radio button, and Alt+Up and Alt+Down move the selected slide row. Undo and redo follow functional-spec R32: a run of typing ends when the selected row changes or another text field gets the focus; the date's text, the link address field and the wizard's name field have their own field undo; undoing New service brings a checked passage's warning back; and a schedule name typed and then deleted leaves no undo step (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). | NFR8; FR3.4 |
| Plain words | No screen says "GitHub", "repo", "commit", "API" or "token". | FR15.7 |
| Connection lost | A cover blocks the whole window and closes by itself when the connection returns. Typed work stays. The cover is application modal and belongs to the topmost open dialog (for example Settings during Check for updates, or the progress dialog), else to the main window, so it shows over that dialog and can be used while the dialog stays open; after a run stops for a lost connection it shows over the progress dialog (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). The bottom bar's sign-in status shows the amber dot and "No internet connection" until then (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4). | FR1.6 |

### Default button and Escape for each dialog

| Dialog | Default button (focused) | Escape | Source |
|---|---|---|---|
| Start-up: no connection (M0b) | Try again | Does nothing | FR1.3; the Escape rule (Q6) |
| Start-up: new version (M0c) | Continue | Means Continue | FR16.4; the Escape rule (Q6) |
| Start-up: library not available (M0d) | Try again | Closes the screen, which quits the app, as the Escape rule and the closing-during-start-up rule say | the Escape rule (Q6); the default button is proposed |
| Connection-lost cover (M2d) | Try again | Does nothing | FR1.6; the Escape rule (Q6) |
| Wizard steps (M1) | Step 1: Next. Step 2: Next. Step 3: Sign in with Google, then Next once sign-in succeeds; while the app waits for the browser, Cancel has focus and ends the wait (Changed 2026-12-05, S-01). Step 4: Finish. A default button that is off is not pressed by Enter; the first on button of the step is the default | Does nothing. Back goes back, and closing the window quits the app | Q7; the default button is proposed |
| Save, discard, delete confirmations (M7) | Cancel | Cancels | FR7.2; the Escape rule (Q6) |
| New service confirmation (M7) | Cancel | Cancels | Changed 2026-12-24, u4-service-builder functional-design, Q3 A |
| Hymn not saved (M7) | Check for updates | Closes | the Escape rule (Q6); the default button is proposed |
| Progress dialog (M4) | Close (off until the run ends) | Does nothing while a run goes, closes after it ends | Q6 |
| Error dialog (M5) | OK | Closes | the Escape rule (Q6) |
| Settings (M6) | Close | Closes | the Escape rule (Q6) |
| Reload all hymns confirmation (M7) | Cancel | Cancels | FR14.5; Q7 |
| Reload all hymns progress (M7) | Close (off until the download ends) | Does nothing | FR14.5; R-11 fix |
| Reload all hymns failure (M7) | OK | Closes | FR14.5; R-11 fix |
| New hymn (M3e) | Add hymn (off until a title and lyrics are typed) | Cancels | the Escape rule (Q6) |
| Edit all items (M3f) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up) | Done; the box has the focus when the dialog opens, and Enter in the box is a new line, so Enter presses Done only when the focus is not in the box. Tab in the box moves the focus to the buttons, Done first, then Cancel, and Shift+Tab moves it back, so a tab is never typed (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12; Done first: Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) | Cancels, changing nothing; the focus goes back to "Edit all…", as after Done, Cancel or the close button (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) | FR9.1; the Escape rule (Q6); the default button is proposed (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| AutoPPT is already open (M8a) | OK | Closes, then the second copy exits | Q6 |
| Sign in again (M8b) | Sign in with Google (also the initial focus); Next stays off until sign-in succeeds, then becomes the default | Does nothing (it is a wizard step) | Q7; the same as wizard step 3 (M1c); the default button is proposed |
| Replace setup file result (M8c) | OK | Closes | the Escape rule (Q6) |

A hymn confirmation, the conflict message and the other dialogs are modal. The start-up screens and the connection-lost cover are not closed by Escape, as the rule says. The cover is application modal, so it can be used while another dialog is open (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

## Component Specifications

### Slide list

| Field | Value |
|---|---|
| Component | Slide list |
| Description | The ordered rows of the service, on the left of the main window. |
| Category | navigation |

States:

| State | Description | Trigger |
|---|---|---|
| default | Rows in order, each with the green Done icon, the slide type's name (never the typed title) and, at the right, right aligned, the row's main setting (mockups M2) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). The green Done icon means the row does not keep Make slides off (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The setting shows at most 20 characters, then "…", and is cut shorter when the row is too narrow; a screen reader hears it whole (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). | A service is open |
| selected | One row highlighted with the accent colour and the `▶` mark. Its settings show on the right. | Click, or arrow keys |
| warning | The amber warning icon in place of the green Done icon; the reason shows in the settings panel, and a screen reader hears it with the row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). | A row cannot be made, or still needs something typed: a Catechism body, a quote, a sermon title or speaker, or a schedule name (mockups M2a) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). An Announcements or Supplications row with no item is not a warning (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). While any row is in this state, Make slides is off (Make slides button, below) |
| dragging | The row follows the pointer, with a line showing where it will drop. | Drag the row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: there is no drag handle) |
| empty | The text "(no rows)" and the add button. | A new service with no rows |
| locked | Greyed and not responding. | A modal dialog or the cover is open |

Behaviour: arrow keys move the selection. The visible Move up and Move down buttons, next to Add and Remove, and Alt+Up and Alt+Down all move the selected row up or down (decided, Q6). Delete or the Remove button removes it from this service only, and Enter moves focus to the settings panel. "+ Add slide" opens a menu of the slide types, and any type can be added more than once (FR3.4, FR3.5).

Accessibility: keyboard entry point is the list. The selected row is shown by highlight and the `▶` mark, not by colour alone.

### Settings panel

| Field | Value |
|---|---|
| Component | Settings panel |
| Description | The editor for the selected row, on the right of the main window. |
| Category | input |

Behaviour: it shows the editor for the row's type (mockups.md M3). It scrolls when the window is small. Its first field takes focus when a row is selected by the keyboard, and keeps focus where it is when a row is selected by the pointer. Edits are saved locally as they are typed (FR3.7).

### Passage field

| Field | Value |
|---|---|
| Component | Passage field |
| Description | A text field for one or more references, used by the Opening Passage, the Offering and every Bible Passage. |
| Category | input |

States: default; focus (accent outline); error (`⚠` and "We couldn't find 'Jhon 3:16'" under the field); disabled (greyed while a run is going or the cover shows).

Behaviour: separate passages with a semicolon only. The `?` help button opens a pop-up with what works and what does not (FR5.2). It replaces a hover tooltip, because a tooltip cannot be reached by keyboard (decided, Q6). A check of the reference happens when the field loses focus and again when slides are made. An empty field shows a warning on the row (FR5.10). The pop-up closes with Escape or by clicking away.

### Hymn picker and lyrics area

| Field | Value |
|---|---|
| Component | Hymn picker and lyrics area |
| Description | A searchable drop-down of shared hymns, and one text area for the lyrics. |
| Category | input |

States: default; empty (no hymns yet, with a hint); edited (the lyrics differ from the shared copy, shown as `● Only on this computer`); newer shared version available (a badge `⚠ A newer shared version is available` beside the lyrics, with the local edit kept, FR7.8; the newer version shows read-only under the edit with a **Use my text on the newer version** button, which keeps the typed text and bases the edit on the version shown, then removes the badge; changed 2026-12-05, verification P-1); disabled.

Behaviour: typing in the drop-down filters by title, other titles and first line. "New hymn…" is the last entry and opens the New hymn dialog (a title field and a lyrics area, with Cancel and Add hymn). The lyrics area is one text area holding the lyrics in sung order, parts separated by blank lines, with no headers, and a small hint under it, "Leave a blank line between parts." (Q4; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6). The three buttons are Discard my changes, Save for everyone and Delete for everyone, and each opens its confirmation (M7). Save for everyone and Discard my changes are on only when the hymn has edits. Delete for everyone is on when a shared hymn is chosen (decided, Q6). Edits stay with the service row and survive closing the app, and "New service" clears them (FR7.1, FR7.8). After a theme switch the picker keeps its search text and its undo, and after Check for updates its list fills again, so "No hymns yet…" goes once hymns have arrived (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### Text block editor

| Field | Value |
|---|---|
| Component | Text block editor |
| Description | An ordered list of text blocks with simple formatting, used by Announcements, Supplications, Catechism and Spiritual Wisdom. |
| Category | input |

Behaviour: each block has the buttons Bold, Italic, Bullet list, Numbered list and Link, plus Up, Down and Remove for the block. "+ Add item" adds a block and gives it focus. Formatting is stored as CommonMark, and each block is a plain text box that shows the markers: the buttons write them (`**` for bold, `*` for italic, `- ` and `1. ` at the start of lines, `[words](address)` for a link), and pasted text goes in as it is (Changed 2026-12-24, u4-service-builder functional-design, Q1 A). Underline is not offered. Text the slides can't show is written to the slide as plain text, and a `⚠` warning under the box says so while the user types (FR9.1, FR9.2). The Catechism and Spiritual Wisdom editors use one block with the same buttons. In Announcements and Supplications, each block starts its own slide and never shares a slide with another block (FR9.3; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). A Catechism or quote left without text warns, in the list and on a line under the editor's heading, and keeps Make slides off: "⚠ Type the catechism." for an empty Catechism body, and "⚠ Type the quote." for an empty quote; an empty quote source is fine (FR3.6; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). An Announcements or Supplications row with no block that has text shows no warning and makes no slides (FR9.1; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).

In Announcements and Supplications, "Edit all…" beside "+ Add item" opens the Edit all items dialog (mockups M3f): a note, "Leave a blank line between items. Each part becomes its own item.", above a multi-line box that opens holding the row's current items, one blank line between them, with Done and Cancel (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up). A grey note under the box says "A blank line starts a new item.", and Done with the box exactly as it opened changes nothing, so an item with a blank line inside stays one item (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers). Done splits the text at blank lines (one or more lines that are empty or hold only spaces, no-break, other Unicode and zero-width spaces included; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), trims each part of those characters, drops a part with no text, keeps single line breaks inside a part, and replaces the row's whole list of blocks with the parts as one undo step. Done with the box as it opened changes nothing, and an empty or blank box removes every block (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up). Cancel, Escape and the window's close button change nothing (FR9.1; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). The dialog is 480 by 360. Tab in the box moves the focus to the buttons, Done first, then Cancel (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), and Shift+Tab moves it back, so a tab is never typed in the box. However the dialog closes, the focus goes back to the "Edit all…" button (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

In Supplications, a block with no text stays in the editor as it is, but gets no number and no slide, so the numbers on the slides start at 1 with no gaps (FR9.3; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

A block has text only when it shows something on a slide. A block of only spaces (no-break and other Unicode spaces too), invisible characters, emphasis marks with no words, a line `---`, a lone `>` or `#`, or a link with no words has no text: it makes no slide, takes no number and is not counted in the slide list's item count, and a row of only such blocks is like an empty row. A numbered block keeps its number whatever it starts with: before a list the number is on a line of its own, on the same slide as the list, and before a quote, a heading or code it is on the same line as the first text (FR9.3; Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### Schedule name field

| Field | Value |
|---|---|
| Component | Schedule name field |
| Description | A plain one-line text field for a role's name, with no drop-down. |
| Category | input |

Behaviour: one for each role in the template, labelled with the template's own text. It suggests no names. An empty field prints "N/A" in the PPT (FR10.1 to FR10.3). When every field is empty, the row warns "⚠ Type at least one name." and keeps Make slides off; only names under the template's current roles count (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A name typed and then deleted leaves the row as it was, with no undo step (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) (FR3.6; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: it was an editable drop-down that suggested names used before.)

### Confirmation dialog

| Field | Value |
|---|---|
| Component | Confirmation dialog |
| Description | A modal question before a hymn action runs. |
| Category | feedback |

Behaviour: a title, a sentence naming the hymn and the effect, and two buttons. Cancel is the default button and has focus, and Escape cancels. Cancel changes nothing. Confirming runs the action, and if someone else changed the hymn first, the conflict message shows (FR7.2, FR7.4).

### Make slides button

(Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11.)

| Field | Value |
|---|---|
| Component | Make slides button |
| Description | The button at the right of the main window's top bar that starts a run (mockups M2). It is not a default button, and no key starts it; Space presses it while it has the focus. |
| Category | input |

States:

| State | Description | Trigger |
|---|---|---|
| on | Filled with the theme's accent colour, with white text. While it has the focus, a 2 px ring in the theme's text colour surrounds the fill, in the light and the dark theme (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). | The service has rows, no run goes, no row shows a warning, and a row has something to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| off, a warning | Looks like any other button that is off. Its tooltip says "Fix the rows marked ⚠ first." | Any row shows a warning (slide list, warning state); this wins over nothing to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| off, nothing to make | Looks like any other button that is off. Its tooltip says "Add something to make first." | The service has rows and none shows a warning, but none has anything to make: every row is an Announcements or Supplications row with no item that has text (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| off, no rows | Looks like any other button that is off. | The service has no rows (mockups M2b) |
| off, a run | Looks like any other button that is off. | A run goes (FR3.9) |

Behaviour: it comes on as soon as the last warning goes, when a row has something to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). In a new service, the rows that warn until they are filled keep it off. The run still checks every row; its Problems are for what only the run finds, such as a passage not found when it is fetched (FR3.6, FR12.3). This replaces the earlier rule that a warning never turned Make slides off.

### Progress row

| Field | Value |
|---|---|
| Component | Progress row |
| Description | One row of the progress dialog, with a status symbol, a word and the row's name as the slide list shows it: the slide type's name and, beside it, the row's main setting, for example "Hymn  Love Incarnate" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). |
| Category | feedback |

States: waiting (no symbol, grey word "Waiting"), In progress `⟳`, Done (a green tick icon), Problem (a red cross icon) with a plain reason, Skipped `–` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2). The Chinese Monthly Scripture row of a finished run ends Done like any other made row, with no line under it; the reminder to add its picture is in that slide's speaker notes (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27 follow-up: it was To do in Google Slides `✎` with the slide number). The symbol sits in a state column of one fixed width, the icon or text symbol in a cell as large as an icon (empty for Waiting), so every row's word starts at the same place (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). An Announcements or Supplications row with no item that has text makes no slides and shows Done (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).

Behaviour: a row is In progress from when work on it begins, before its passage is fetched and it is laid out, until it ends, so the view shows activity from the start; because every row is checked before anything is made, the rows that checked out fine stay In progress until each is written, and a row that ends Problem or Skipped shows In progress first (Changed 2026-12-19, u3-layout code-generation, Step 11 Q14; was: one row is In progress at a time). The count is the rows no longer waiting or in progress, over all rows. A run STOPS when the connection is lost, sign-in fails, the template copy fails (including the template not being shared, FR12.6) or the Drive is full, and the rows not yet done show Skipped. When a row is a Problem, the rows that checked out fine show Skipped and no PPT is made (Changed 2026-12-19, u3-layout code-generation, Step 11 Q11). A run makes a PPT only when every row is Done, the Chinese Monthly Scripture row included (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27 follow-up) (FR12.3; Changed 2026-12-24, u4-service-builder functional-design: was "when every row was attempted"); when a row is a Problem the first line is "⚠ No slides were made. Fix the rows marked Problem, then choose Make slides again." (Q5 A). A run that starts with nothing to make (every row checked out, none has anything to make) makes no PPT, copies, writes, moves and opens nothing, shows every row Done and the first line "Nothing to make: every row is empty." with no Open link (mockups M4f; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). Try again, when a row shows a warning by then, closes the dialog and starts no run; the row's `⚠` and Make slides' tooltip say why (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). After a stopped run, Open in browser and Copy link are off, Close is on and the default button, and the dialog says what happened to the half-built PPT (FR12.5). Escape is ignored during a run and closes the dialog after it (decided, Q6).

### Connection cover

| Field | Value |
|---|---|
| Component | Connection cover |
| Description | An application-modal message that blocks the whole window, and any open dialog, while there is no internet (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). |
| Category | feedback |

Behaviour: it appears within 5 seconds of a lost connection, shows the same message as start-up, and re-checks every 5 seconds. Try again re-checks at once. Quit closes the app. Escape does nothing. When the connection returns, the cover closes by itself and the window is as it was, with the wizard on the same step (FR1.6). It belongs to the topmost open dialog (for example Settings during Check for updates, or the progress dialog), else to the main window, so it shows over that dialog and its Try again and Quit can be used while the dialog stays open; after a run stops for a lost connection it shows over the progress dialog. After a theme switch it shows in the new theme (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### Sign-in status

(Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.)

| Field | Value |
|---|---|
| Component | Sign-in status |
| Description | A small colour dot and a line at the right end of the main window's bottom bar, right aligned (mockups M2). |
| Category | feedback |

States: signed in (a green dot and "Signed in with Google"); offline (an amber dot and "No internet connection"); sign in needed (a red dot and "Sign in again needed").

Behaviour: it shows signed in when the user is signed in with Google. It shows offline while the connection is lost. It shows sign in needed after a run stopped because sign-in expired, until signing in again works. While the connection is lost, offline wins over sign in needed; when the connection returns, sign in needed shows again if it still applies. The dot is painted by the app with fixed colours, the same on macOS and Windows and in both themes. The bottom bar's other note stays at the left, after Settings (functional-spec R35). That note stays on one line in the room between Settings and the sign-in status; when it does not fit, it is cut with "…", and its tooltip shows its full text (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

Accessibility: the dot is read out as "Signed in", "Offline" or "Sign in needed", and the line always gives the state in words, so the state never depends on colour alone. It is not a Tab stop.

### Check for updates in Settings

(Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.)

| Field | Value |
|---|---|
| Component | Check for updates button and its result line |
| Description | A button in Settings that refreshes the shared library, with a line next to it for the result (mockups M6). |
| Category | input |

States: ready (the button on, the line showing the last result or empty); checking (the button off, the line "Checking for updates…"); done (the button on, the line "Hymns are up to date.", "A newer version of AutoPPT is needed…", "Ask the developer for a new setup file.", "The internet connection was lost" or "Couldn't check for hymn updates").

Behaviour: the check runs in the main window, not in Settings, so closing Settings does not stop it. When the full download is needed, its progress dialog opens over Settings. A check that ends while Settings is closed leaves its line for the next time Settings opens. The main window's bottom bar shows none of these lines; its start-up note "Couldn't check for hymn updates" stays there (FR1.4, FR7.8; functional-spec W8).

### Start-up screen

| Field | Value |
|---|---|
| Component | Start-up screen |
| Description | A small window shown on every launch with the app name, the version and one status line. |
| Category | feedback |

States: checking (the three status lines in order); no connection (M0b); new version available (M0c); library not available (M0d).

Behaviour: the version check has a short time limit, the same as the other start-up network calls, and a failure or reaching that limit carries on silently (Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit). The whole start-up should finish within 10 seconds when every check answers normally (NFR2). Download opens the browser and the screen stays open. The screen uses the saved theme, light when none is saved (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).

### Wizard step

| Field | Value |
|---|---|
| Component | Wizard step |
| Description | One of four screens of the first-start setup. |
| Category | navigation |

Behaviour: a "Step n of 4" marker, Back at the left and Next or Finish at the right. Next is off until the step is done. Back keeps what was typed. A lost connection shows the connection cover and the wizard stays on the same step (FR2.2, FR1.6).

## Interaction Flows

| Flow | Steps | Source |
|---|---|---|
| Make a PPT | Fill in rows until no row shows `⚠` and Make slides comes on, press Make slides, the progress dialog blocks the window, the PPT opens in the browser when the run ends, press Close. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) | US12.1, US12.2, US3.3 |
| Edit all items | In Announcements or Supplications, choose Edit all…, see the row's items in the box, paste or edit them with a blank line between them, and press Done; the row's items are the parts, and the focus is back on Edit all…. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the focus; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: Edit all) | US9.1 |
| Save a hymn | Edit the lyrics, choose Save for everyone, confirm, and see it saved or see the conflict message. | US7.2 |
| Delete a hymn | Choose Delete for everyone, confirm, and see it removed or see the conflict message. | US7.5 |
| Recover from no internet | See the cover, connect, and the cover closes by itself. | US1.3 |
| Reload all hymns | Open Settings, choose Reload all hymns, confirm (Cancel is the default and Escape cancels), and the hymns download into a temporary copy under a blocking progress dialog. When every hymn has arrived, the local copy is replaced and unsaved hymn edits are discarded. On failure nothing changes and "Couldn't reload the hymns. Nothing was changed." shows. The shared library is never changed. | US14.3 |
| Replace the setup file | Open Settings, choose Replace setup file, and the new file goes through the step 1 checks. | US2.3, US14.1 |
| Check for updates | Open Settings, choose Check for updates, and see "Checking for updates…" next to the button, then the result there. Hymn rows follow the shared versions. Close Settings. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) | US7.6, US14.1 |

## Responsive Behaviour

The app is a desktop window only. The main window shrinks to 900 by 600, where the list stays as wide as its widest row (320 to 450 pixels, never scrolled sideways) and the right panel scrolls (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback). Dialogs keep fixed sizes (mockups.md).

## Assumptions & Open Questions

None.
