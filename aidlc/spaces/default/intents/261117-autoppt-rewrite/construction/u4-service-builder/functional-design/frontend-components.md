# Frontend Components: u4-service-builder

The screens and parts U4 builds in the `app` module, in Java Swing with FlatLaf. A **view model** holds a screen's state and talks to `core`, with no Swing in it, so a test can run it without a window. The workflows and rules behind these screens are in `functional-spec.md` (W1 to W9, R1 to R36; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4; R36: Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11), and the look of each screen is in `mockups.md` (M2 to M8).

Inputs: `functional-spec.md`, `mockups.md`, `interaction-spec.md`, `design-system-mapping.md`, `accessibility-checklist.md`, `components.md` (`ScreenViews`, `SlideEditors`), U2's `frontend-components.md`, and `functional-design-questions.md` (Q1 to Q5, Q8).

## Component hierarchy

```
MainWindow (M2)                         MainWindowViewModel
+-- TopBar                              date, New service, Make slides
|   +-- DatePicker, PastDateLine
+-- SlideList (left, 320 to 450 px)     SlideListViewModel
|   +-- RowRenderer (Done or Warning icon, name, main setting)
|   +-- AddSlideMenu, Remove, Move up, Move down
+-- EditorPanel (right, scrolls)        one editor at a time, by the type's editor
|   +-- PassageEditor (passage, reference-passage)
|   +-- HymnPicker (hymn, read-only)
|   +-- TextEditor (text-blocks)
|   |   +-- PasteSeveralDialog (Paste several...)
|   +-- CatechismEditor (catechism)
|   +-- QuoteEditor (quote)
|   +-- ScheduleEditor (schedule)
|   +-- HeaderEditor (header)
|   +-- SermonEditor (sermon)
|   +-- TitleOnlyEditor (title-only)
|   +-- StaticNote (static), GoneTypeNote (a type that is gone)
+-- BottomBar                           Settings, one note (left)
|   +-- SignInStatus (right end)        colour dot and line (R35)
+-- ConnectionCover (U2, application modal, over the topmost open window)
ProgressDialog (M4)                     ProgressViewModel (a RunListener)
ErrorDialog (M5)                        ErrorViewModel (from ErrorModel)
SettingsDialog (M6)                     SettingsViewModel
    +-- Check for updates, its line     the check runs in MainWindowViewModel (W8)
ConfirmDialog (M7: New service)         plain
QuitDuringRunDialog                     plain (Changed 2026-12-24, u4-service-builder nfr-design, Q6)
ReplaceSetupResultDialog (M8c)          plain
ServiceRecoveredDialog (M2, R5)         plain (Added 2026-12-26, u4-service-builder code-generation, review-02 answers)
SignInAgainStep (M8b, U2's wizard step) U2's WizardViewModel
LibraryDownloadDialog (W8 full download) a ProgressListener
```

<!-- Text fallback: the main window holds the top bar, the slide list on the left, the editor panel on the right with one editor for the selected row, and the bottom bar, with U2's connection cover over all of it, or over the topmost open dialog when one is open. The bottom bar has Settings and one note at the left, and the sign-in status (a colour dot and a line) at its right end. The text editor opens the Edit all items dialog (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: was Paste several items). The progress, error, Settings, New service confirmation, Replace setup file result and saved-service-recovered dialogs open over the main window (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers: the saved-service-recovered dialog added). Settings holds Check for updates and its result line, and the library download dialog opens over Settings. The sign-in-again step is U2's wizard step. -->

(Hierarchy changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: what RowRenderer shows, and the SermonEditor for the `sermon` editor. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: the bottom bar's SignInStatus, and Check for updates in Settings. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: the TextEditor's PasteSeveralDialog. Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: the ConnectionCover is application modal and belongs to the topmost open dialog.)

Every view model is built through Guice constructor injection, holds no Swing type, and is tested without a window. Background work (saving, passage checks, Make slides, Check for updates, Replace setup file, reading the schedule roles) runs off the Swing thread through U2's `BackgroundWork`, and each result is moved to the Swing thread by the view (contract C1, C3). U2's temporary `SliceWindow` and its view model, and U3's `S2Rows` with the `-Ps2Rows` option, are removed; the wizard's Finish and the sign-in-again step open `MainWindow`.

## Components

### MainWindow (M2)

| Field | Value |
|---|---|
| Purpose | The one window where the service is built and Make slides starts. |
| Size | Opens at the saved size and position, or 1100 by 700 centred; resizes freely; minimum 900 by 600; the size and position are saved on close (W1, W5). |
| State | the service (rows, date), the selected row, save state (Saved, Saving, Failing), the bottom-bar note, the sign-in status (signed in, offline, sign in needed; R35), whether a run or a check is going, and the last Check for updates line, which Settings shows (W8) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| Default button | None. Make slides starts only with a click, or Space while it has the focus; it has no keyboard shortcut (W6 step 1, R30). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) |

- **Top bar:** the date picker at the left, then New service and Make slides at the right. Make slides is off when the service has no rows, while a run goes, while any row shows a warning, and while no row has anything to make (R16). While it is off because a row shows a warning, its tooltip says "Fix the rows marked ⚠ first."; it comes on as soon as the last warning goes (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). While it is off because the service has rows but none has anything to make (only Announcements or Supplications rows with no item that has text), its tooltip says "Add something to make first."; when a row also warns, "Fix the rows marked ⚠ first." wins (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). There is no greeting.
- **Make slides:** filled with the theme's accent colour (FlatLaf's `Component.accentColor`) with white text, so it stands out: #2675bf at 4.80:1 in the light theme and #4b6eaf at 5.06:1 in the dark theme. Its hover and pressed shades are a little darker, so the text stays readable. While it is off it looks like any other button that is off. It changes at once with the theme, and it is still not a default button (R25, R30). (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) While it has the focus, a 2 px ring in the theme's text colour (FlatLaf's `Label.foreground`) surrounds the fill, in the light and the dark theme, so the focus shows clearly (R25) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- **Date picker:** a `JSpinner` with a date model showing "Sunday 22 Nov 2026" (day name, day, short month, year), its text left aligned, and still left aligned after a theme change (FlatLaf's `Spinner.editorAlignment` set to leading; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3). It is as wide as the widest date it can show (the widest day name, day and month), so its text never scrolls sideways (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback; left aligned: Step 20 feedback 2). Under it, the past-date line of R7 when the date is before today.
- **Undo and redo:** the platform's keys (Cmd+Z and Cmd+Shift+Z on macOS, Ctrl+Z and Ctrl+Y on Windows) undo and redo the typing in a focused text field, and anywhere else the last change to the service (R32). There is no menu or button for them. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback) A run of typing ends when the selected row changes or another text field gets the focus, so typing on two visits to a field is two steps. The date picker's text field has its own undo; with nothing typed in it to undo, the keys go on to the service's undo, which also takes back a date changed with the arrows (R32) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- **New service:** opens the ConfirmDialog (R3).
- **Scrolling:** only up and down, anywhere in the app. No scroll pane shows a horizontal scroll bar: the editor panel, every text box in an editor (items, Catechism body, quote, hymn lyrics), the slide list, the Edit all items dialog's box and the progress dialog's rows. The editor panel's content and the progress dialog's rows are always as wide as the part that shows (`WidthFollowingPanel`), so making the window narrower makes the editor narrower too and its text boxes wrap again at the new width, as making it wider does; nothing in an editor keeps a width that stops it shrinking. The window's minimum stays 900 by 600 (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21: David's "In the right edit panels, disable all horizontal scrolling; in general, only vertical scrolling is allowed").
- **Row warning line:** every editor shows the row's ⚠ warning line (R9) in one place, directly under the heading and before the first label, 12 px from each; with no warning it takes no space. A text box's own warning about its Markdown stays under that box (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: David's "the "!" comment in each of the config are not consistently placed, some at the top, some at the bottom, let's make it consist").
- **Editor spacing:** every editor (passage, reference-passage, sermon, header, title-only, catechism, quote, text-blocks, schedule, hymn, static, and a row whose type is gone) has the same vertical spacing, from the shared `EditorParts` helpers only: 12 px from the heading to the first label or line, and from one field group (label, field, notes), line of text, button row, item box or line of schedule roles to the next; 4 px from a label to its field and from a field to its grey note or ⚠ warning line. A hidden part, such as a warning line with no warning, takes no space, so the heading-to-first-label gap is 12 px in every editor. No editor adds space of its own; the horizontal layout is unchanged (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 29: David's "The gap between the slide name and the input is inconsistent between the slide types, can we fix that? As well, any other gaps between slide configs should be consistent.").
- **Bottom bar:** at the left, the Settings button, then one note at a time: the start-up note (W1 step 6) or "Changes not saved" with the amber warning icon (R13, R33), the last one winning until it goes away. The note stays on one line and takes the room between Settings and the SignInStatus; when it does not fit, it is cut with "…", and its tooltip holds its full text (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). A Check for updates that works clears the start-up note "Couldn't check for hymn updates"; the other start-up notes stay (W8 step 6) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). Check for updates and its results are in Settings (W8), not here. "Your saved service couldn't be opened, so a new one was started." is never a bottom-bar note: it shows once in the ServiceRecoveredDialog, so the start-up note stays (R5) (Changed 2026-12-26, u4-service-builder code-generation, review-02 answers). At its right end, right aligned, the SignInStatus (R35): a small colour dot painted by the app, and a line beside it. Green with "Signed in with Google" when signed in; amber with "No internet connection" while the connection is lost; red with "Sign in again needed" after a run stopped because sign-in expired, until signing in again works. Amber wins while the connection is lost; when it returns, red shows again if sign-in is still needed. A screen reader reads the dot as "Signed in", "Offline" or "Sign in needed"; these words and the three lines are screen text in `messages.properties`. There is no greeting. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4)
- **Status icons:** every status line on the app's screens, and every slide-list row, shows a colour icon in place of its symbol (R33): an amber triangle (Warning), a green tick (Done) or a red cross (Problem), painted by the app at the line's font size. The words Warning, Done and Problem are screen text in `messages.properties`. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2; slide-list rows and the words: Step 20 feedback 3)
- **Empty service:** the list shows "(no rows)" and the panel "This service has no slides yet. Choose New service to start from the usual slides, or add slides one at a time with + Add slide." (corner sweep).
- **While a modal dialog or the cover shows,** nothing behind it takes input. The cover is application modal and belongs to the topmost open dialog (for example Settings during Check for updates, or the progress dialog after a run stopped for a lost connection), else to the main window, so it shows over that dialog and its Try again and Quit can be used while the dialog stays open (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
- **After a theme switch,** the parts kept between showings, the cover, the editor panel's kept parts and the LibraryDownloadDialog, take the new theme before they next show (R25) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### SlideList and RowRenderer

| Field | Value |
|---|---|
| Purpose | The service's rows in list order, the order the slides are made in. |
| Row shows | The green Done icon when the row has no warning, or the amber Warning icon when it has one (R9, R33); the green tick means the row does not keep Make slides off with a warning (R16) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: Make slides is still off when no row has anything to make); an Announcements or Supplications row with no item that has text shows the green tick (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11); the row's name, always in full; and, at the right, right aligned, its main setting, at most 20 characters, a longer one cut there with "…", and cut shorter still with "…" when the row is too narrow for both (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). The name keeps its look. The setting is drawn in a muted grey taken from the FlatLaf theme, readable in the light and the dark theme, with at least 4.5:1 contrast on the list's background; on a selected row the name and the setting both use the selection's text colour (R11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). A screen reader hears the name, the full setting, never cut (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9), and "Warning" with the reason when there is one. The selected row is highlighted with the theme's accent and marked `▶`. A row is moved by dragging the row itself; it has no drag handle. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) |
| Keyboard | Up and Down select; Alt+Up and Alt+Down move; Delete removes; Enter moves focus to the editor; the undo and redo keys undo and redo the last change to the service (R32). |
| Width | As wide as its widest row (the name and its summary), at least as wide as a sample row with the status icon, the longest slide type `name` and the 20-character setting "1 Corinthians 13:4-7", drawn by the list's own renderer, and never under 320 pixels; at most 450 pixels (half the smallest window), or the least width when that is wider; with no horizontal scroll bar (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: the least width was 320). It scrolls up and down. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) In a row wider than that, the name is never cut; only the setting at the right is cut with "…" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). |

Row names: the slide type's `name` from `slide-types.yaml`, never the typed title ("Bible Passage", "Monthly Scripture", "Call to Worship", "Sermon", "Next Week's Schedule", "Lord's Prayer") (R11; Monthly Scripture: Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). A row whose type has no `name` is "Unnamed slide", and a row whose type is gone is "Slide no longer available", each with its warning (R6, R11). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)

Summaries: the row's main setting, right aligned at the right of the row: the passage field as typed for a passage or reference-passage row ("John 8:12"), the hymn's title for a hymn row ("Love Incarnate"), the number of items that have text (R15) in brackets for Announcements and Supplications ("(5)"; Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: every item was counted), the first line of the body that shows something, as plain text, for a Catechism row (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: it was the typed title), the typed title for a header row, the sermon title for the Sermon row, the quote's source for the Spiritual Wisdom row (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), `✎` for Chinese Monthly Scripture, and nothing for static and schedule rows. A hymn row with no hymn shows nothing there, only its warning icon (R11). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) The list shows at most 20 characters of a summary, then "…"; the progress dialog shows it the same way (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25), and its screen reader and the support details have it whole (R11, R17, R26) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

AddSlideMenu: a `JPopupMenu` of the slide types that have a `name`, by that name, in `slide-types.yaml` order, Call to Worship and the Sermon each its own entry (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3), and the static types in a "Static slide" submenu (R11). Drag and drop through a `TransferHandler`, showing a line where the row will drop.

### PassageEditor (M3a to M3c)

| Field | Value |
|---|---|
| Used by | `passage` (Opening Passage, Bible Passage, Monthly Scripture (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), Bible Verse Memorization, Bible Verse Memorization (Next Week), Prayer of Confession, Offering) and `reference-passage` (Call to Worship) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback; Sermon Passage removed: Step 20 feedback 3, the Sermon has its own editor) |
| Fields | For `passage`: Title (R10; up to 50 characters, the type's `titleMaxLength`, Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9; not for the Opening Passage, known by its tag `autoppt:opening-passage`). For `reference-passage`: no Title. Then Passage, with the `?` help button. The panel's heading is the type's name for every editor, never the typed title (R11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) |
| Notes under the field | Opening Passage: "The reference is added after the passage." Reference-titled passage: "The slide title is the passage reference." |
| Validation | Empty: "⚠ Choose a passage". After a check (W4): "⚠ We couldn't find '[piece]'" or the too-long message, on the row's warning line under the heading, as in every editor (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: David's "the "!" comment in each of the config are not consistently placed, some at the top, some at the bottom, let's make it consist"; it was under the passage field). No passage text is shown (Q2 B). |

- The `?` button is reached by Tab and opens with Enter or Space a pop-up: "What works: Genesis 1:1-10, John 3:16, 18, Psalm 23; Romans 8:28. What doesn't: Chinese book names, other translations. Separate passages with a semicolon." Escape or a click away closes it, and focus goes back to the `?` button (AC5.2.2).
- The check runs when the field loses focus (W4). The Offering's title starts as "Offering" (AC5.7.2).

### HymnPicker (M3e, read-only in U4)

| Field | Value |
|---|---|
| Fields | "Choose a hymn": an editable, filtering `JComboBox` of the shared hymns; "Lyrics": a read-only text area with a scroll bar |
| Search | Typing filters by title, other titles (`aliases`) and first line, ignoring case and surrounding spaces (AC7.1.1). |
| Lyrics | The chosen hymn's blocks, each line as written, a blank line between blocks. Nothing can be typed in them. |
| States | no hymn ("⚠ Choose a hymn"); a hymn chosen; the hymn gone from the library (its copy shown, with "This hymn is no longer in the shared library. Its lyrics are kept for this service.", R12); no hymns in the library ("No hymns yet. Open Settings and choose Check for updates."; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5) |

There are no Discard my changes, Save for everyone or Delete for everyone buttons and no "New hymn…" entry in U4; U5 adds them beside this picker.

The drop-down follows the library: after a Check for updates that brings hymns, its list is filled again, and "No hymns yet…" goes away (W8 step 4). After a theme switch the search field keeps its text, its undo and its component name (`hymn.search`), although the new look gives the combo box a new editor field (R25) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

### TextEditor (M3f)

| Field | Value |
|---|---|
| Used by | `text-blocks`: Announcements and Supplications (several items). The Catechism has its own editor (CatechismEditor, Q13). |
| Fields | Title (R10; up to 50 characters; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9); one box per item, each with Bold, Italic, Bullet list, Numbered list, Link, and for several items Up, Down and Remove; "+ Add item" under the last item, and "Edit all…" beside it (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: was "Paste several…"), which opens the PasteSeveralDialog (R36) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| Box | A plain text area that shows the Markdown markers as typed (Q1 A). Pasted text goes in exactly as it is. In its toolbar, the Bold button's "B" is drawn bold and the Italic button's "I" italic, in the button's own font and size, also after a theme switch; the other buttons are plain (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 28: David's "For all the textbox, if easy to do, can we make the "I" for italic actually be italicized? Likewise B for bold."). The Catechism body and the quote use the same box. |

The buttons write markers into the box (Q1 A):

| Button | What it writes |
|---|---|
| Bold | `**` before and after the selected words; with no selection, `****` with the cursor in the middle |
| Italic | `*` before and after the selection, the same way |
| Bullet list | `- ` at the start of each selected line (the cursor's line when nothing is selected) |
| Numbered list | `1. `, `2. `, `3. ` at the start of the selected lines, counting from 1; lines that already start with a number are renumbered, so pressing it again after moving lines renumbers them (FR9.6) |
| Link | Asks "Web address" in a small dialog (OK the default, Escape cancels), then writes `[selected words](address)`; an empty address writes nothing. The address field has its own undo and redo (R32; Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |

- **No items:** a row with no item that has text shows no warning; it makes no slides (R9, R15) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). When every row of the service is such a row, Make slides is off with the tooltip "Add something to make first." (R16) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
- Every Enter is a new line on the slide, and a blank line starts a new paragraph (U3 Q9). Underline is not offered.
- **The warning** (U3 Q8 B): under the box, "⚠ Some of this can't be shown on the slides and will appear as plain text." shows while the box holds anything the layout writes as plain text: a heading (`#`), a block quote (`>`), a code block or inline code, HTML, an image, a line that starts and ends with `|` (a pasted table), or two or more bold or italic marks in a row left unpaired in a box that has words, such as `a ** b`, `a *** b` or `Name: ______` (a single `*` or `_`, as in "5 * 3" or "snake_case", does not count) (AC9.1.2) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30: the unpaired marks). A link, bold or italic part with nothing to see, such as `[](example)`, `[ ](x)` or `** **`, a horizontal line (`---`, or `***` alone on a line), which the slides leave out (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: a horizontal line had the plain-text line), and unpaired marks in a box with no words, such as `**`, `__` or `****` alone (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers: they had the plain-text line; whether the box has words is decided for the whole box, so a line of only marks in a box with words keeps the plain-text line), shows "⚠ Some of this won't show on the slides." instead, by the same rule as the empty checks (R9, R15); a box with both kinds shows only the plain-text line (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30: David's "Can we improve the empty rendering detection?"). It goes away as soon as the text no longer has one. The line is a warning in the editor only: Make slides shows no warning, it does not keep Make slides off, and the slide list shows no ⚠ for it.
- For a type with `numberedItems: true` (Supplications), the app numbers the items (functional-spec R15, Q9 A): each box shows "Item 1", "Item 2" above it, has no Numbered list button, and the user types no numbers. "+ Add item" adds an empty box after the last and gives it focus; Up and Down move an item, and the item labels renumber. A box with no text stays in the editor as it is, with its label, and is saved; it gets no number and no slide, so the numbers on the slides start at 1 and have no gaps (R15) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).

### PasteSeveralDialog (M3f)

(Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: David's "A bulk add feature for announcements and supplications?")

| Field | Value |
|---|---|
(Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: David's "can we change `Paste several` to more of a bulk editer". The dialog is now "Edit all items": it opens holding the row's items and Done replaces them. The class is still `PasteItemsDialog`, and the section keeps its name so references to it stay valid.)

| Field | Value |
|---|---|
| Opened by | "Edit all…" beside "+ Add item" in the TextEditor, for Announcements and Supplications (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: was "Paste several…") |
| Kind | A modal `JDialog` over the main window, titled "Edit all items", 480 by 360 (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the size is settled; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: the title) |
| Note | Above the box: "Leave a blank line between items. Each part becomes its own item." Under the box, 4 px below it, a grey note in the editors' muted grey: "A blank line starts a new item." (`paste.blankLineNote`) (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers) |
| Box | A multi-line `JTextArea` in a scroll pane, with the focus. It opens holding the row's items with text, one blank line between them, shown from the top with the cursor at the start; the app's Supplications numbers are not in it (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: it opened empty). Enter in the box is a new line; it never presses a button. Tab goes from the box to Done first, then to Cancel, and Shift+Tab goes back from Cancel to Done and from Done to the box, so a tab is never typed (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12 and Step 20 review fixes). Pasted text goes in as it is. |
| Buttons | Done and Cancel. Done is the default button (Enter presses it when the focus is on a button, not in the box) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: was Add). |
| Done | Splits the box's text at blank lines (one or more lines that are empty or hold only spaces, no-break, other Unicode and zero-width spaces included), strips those characters from each part's ends, and drops a part with no text (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: only ordinary spaces counted). A single line break inside a part stays. The parts replace the row's whole item list, in order, as one undo step, and the dialog closes. Done with the box as it was filled changes nothing and makes no undo step, and the box is not split, so an item with a blank line inside stays one item (`PastedItems.edited`; Changed 2026-12-26, u4-service-builder code-generation, review-03 answers); an empty or blank box removes every item (R36) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: the parts were added after the existing items, and an empty box added nothing). |
| Cancel, Escape and the close button | Close the dialog and change nothing (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the window's close button added). |
| Focus after it closes | However it closes, by Done, Cancel, Escape or the window's close button, the focus goes back to the "Edit all…" button (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20). |

After Done, the editor shows the new item list; for Supplications the item labels number from 1 (R15) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20).

A mouse wheel or trackpad swipe over a text box in an editor (an item's box, the Catechism body, the quote, the hymn's lyrics) that shows no scroll bar of its own scrolls the editor; a box that shows its own scroll bar scrolls itself (`EditorParts.scrollBox`) (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20).

### CatechismEditor (M3g)

Used by a type whose editor is `catechism` (Q13). Title (R10; up to 50 characters, so "THE WESTMINSTER SHORTER CATECHISM Q&A #85" fits; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) and Body: one TextEditor box with the same Bold, Italic, Bullet list, Numbered list and Link buttons and the same warning, and no "+ Add item", Up, Down or Remove, because a Catechism row has exactly one catechism. The default slide list has two Catechism rows, this week and next week, each with its own title and body (FR9.4). `numberedItems` does not apply. While the body is empty, the line under the heading says "⚠ Type the catechism." (R9) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

### QuoteEditor (M3h)

Title (default "Spiritual Wisdom and Profound Sayings", shown in capitals on the slides; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8; up to 50 characters, Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9), Quote (one TextEditor box with the same buttons and warning), and Source, a one-line field. The source line is written by the layout with "— " in front (AC9.4.2); the user types the source only. While the quote is empty, the line under the heading says "⚠ Type the quote."; an empty source gives no warning (R9) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

### ScheduleEditor (M3j)

| Field | Value |
|---|---|
| Date line | "Date: Sunday 29 Nov 2026 (set from the service date)", the Sunday after the service date (FR10.2, `ServiceDates`) |
| Fields | One plain one-line text field (`JTextField`) per role in the template, labelled with the template's own left-column text, in template order (AC10.1.1). There is no drop-down and no name suggestion (R27). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) |
| Note | "One field for each role in the template. An empty field prints N/A." |
| Validation | While every role field is empty, the line under the heading says "⚠ Type at least one name." (R9). One name is enough; the other empty fields print N/A. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) Once the roles are read, the editor hands them to the main window's view model, and only the names saved under the template's roles count, so a row whose only names are for roles the template no longer has warns too (R9) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). |
| Typing | A name typed into a field and then deleted leaves the row as it was: no empty name is saved, and it makes no undo step (R32) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). |
| Loading | The roles come from `TemplateReaderPort.read`, read once per session off the Swing thread, starting as soon as the main window opens, so a schedule row opened later shows its fields at once (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 22: David's "Can we also preload the Next Week Schedule as well"; the read started on the first schedule row shown). A schedule row opened while that read still runs says "Getting the roles from the slide template…" and shows its fields when it ends. A failed read at opening shows nothing and raises no cover; the next schedule row shown reads again. A failure while a schedule row is shown, or waits, shows "Couldn't get the roles from the slide template." with Try again; a lost connection then shows the cover. |

A name saved for a role that is no longer in the template is kept in the row and handed to the run, which uses only the template's roles, for the slide and for "Type at least one name." (R22) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes: and for the warning).

### HeaderEditor (M3i)

Title (R10; up to 50 characters; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). The Sunday Service and Worship headers have a title only, and a note: "The date is filled in from the service date." The Sunday Service Header's title starts as "Sunday Service" and the Worship Header's as "Worship"; the slides show them in capitals (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).

### SermonEditor (M3i)

(Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: it replaces the Sermon Header's use of HeaderEditor, and the Sermon Passage's use of PassageEditor.)

| Field | Value |
|---|---|
| Used by | `sermon` (the Sermon) |
| Fields | Title (R10; up to 120 characters, the type's `titleMaxLength`), Speaker (a one-line field), and Passage, with the `?` help button (the same pop-up as PassageEditor). No date (AC4.2.3, R34). |
| Validation | The passage field is checked when it loses focus, like every passage field (W4): "⚠ We couldn't find '[piece]'" or the too-long message, on the row's warning line under the heading (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: it was under the passage field). An empty passage field shows no warning: it makes no passage slides (R34). No passage text is shown (Q2 B). While the title or the speaker is empty, the warning line under the heading says "⚠ Type the sermon title and speaker." (R9, R34) (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) |

### TitleOnlyEditor (M3d)

Title (default 本月金句) and the note "This slide is made with an empty body. Add the Chinese verse picture in Google Slides after making the slides." (AC11.1.1).

### StaticNote (M3k) and GoneTypeNote

StaticNote: the type's name and "This slide is copied as it is and has no settings." GoneTypeNote: "⚠ This slide type is no longer available. Remove this row." and a Remove button (R6).

### ProgressDialog (M4)

| Field | Value |
|---|---|
| Purpose | Shows a Make slides run row by row. Modal over the main window. |
| Size | 520 by 420 as a starting value; the row list scrolls. |
| View model | `ProgressViewModel` implements `RunListener`; it keeps each row's state and the outcome, and holds no run rules (contract C3). |
| Rows | Symbol, word, the row's name and, for Problem, the reason (R17). There is no To do state: the Chinese Monthly Scripture row of a finished run is Done like any other made row, with no line under it, and its reminder is only in its slide's speaker notes (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: David's "Let's also remove the "add the Chinese verse picture to slide #" text in the Making your slides window after generation"). Done shows the green tick icon and Problem the red cross icon (R33). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2) After the state column the row is laid out like the slide list (SlideList and RowRenderer): the row's name, the slide type's name, at the left in the normal text colour, never cut and wrapping when the dialog is narrow; and its main setting, the same summary the slide list shows, at the right edge of the first line, right aligned, in the slide list's muted grey (at least 4.5:1 on the dialog's background) and cut at 20 characters with "…", the cut and the grey coming from the same helper as the slide list's (`SettingText`). A row with no setting shows its name alone. A Problem row's reason goes on its own line under the name, in the normal colour. A screen reader hears the state word, the name and the full setting, then the reason or instruction (R11, R17) (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25: David's "Can we use the same slide order formatting, for example, with the left-right alignment, coloring (grey for config), and showed config in the Making your slides window"; the setting followed the name in one wrapping text, never cut). The symbol and the word sit in a state column of one fixed width: the colour icon of Done or Problem, or the text symbol of the other states in a cell as large as an icon (empty for Waiting), so the words of Waiting, In progress, Done, Problem and Skipped rows start at the same place (R17) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). |
| Count | A bar and "[n] of [N] rows finished". |
| First line | none while running; "No slides were made. Fix the rows marked Problem, then choose Make slides again." (R18) and "The run stopped: [message]" (R19), each with the red cross icon (R33). (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2) "Nothing to make: every row is empty." for a run with nothing to make, with no icon; every row shows Done, Open in browser and Copy link stay off, and no link shows (R37) (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). It is not at the top: it sits under the bar and its count, first in the block of notices, above the summary lines, with its text wrapping beside its icon like theirs. The block stands 12 px below the count when it holds any line, with 5 px between lines, and is hidden when it holds none; nothing is above the rows (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24: David's "I see the error notices are placed on the top, while the deletion notice is placed on the bottom, can keep that consistent and choose one spot only?"). |
| Summary lines | `RunOutcome.notices` as the run wrote them, except, after a stop, the first notice, which is the stop's message and shows only in the first line: the clean-up lines (W7) and "The unfinished PPT was moved to the Trash." (R19); the dialog adds none of its own (R21). They stand 12 px below the bar and its count, only when there is one. Each starts with the amber warning icon (R33), whatever symbol its text starts with, and its text wraps beside the icon, so lines 2 and later start under its first word; the icon adds nothing for a screen reader (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23: David's "let's add a gap in the "Making your slide" window between the progress bar and the deletion notice, let's also add a "!" emote prefix, if easy make the deletion notice hanging on line 2+") |
| Buttons | Open in browser, Copy link, Copy details for support (a stopped run), Open log folder (a stopped run), Try again (whenever the outcome offers it, R20; it closes the dialog and starts no run while a row shows a warning, and the row's ⚠ and Make slides' tooltip say why; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12), Sign in again (a sign-in stop), Close. A run with nothing to make shows only Close on, with Open in browser and Copy link off (R37; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| Keyboard | During the run Escape does nothing and Close is off; after it Close is the default and Escape closes. |

Copy link puts the link on the clipboard and says "Link copied" beside the button. Copy details for support builds the support text of R26 from `RunOutcome.support` through `ErrorModel`.

### ServiceRecoveredDialog (M2)

(Added 2026-12-26, u4-service-builder code-generation, review-02 answers: David's "Yes to both recommendations".)

A small modal dialog titled "AutoPPT", 440 by 160 pixels, over the main window as it opens, when the saved service could not be opened and a new one was started (R5): the line "Your saved service couldn't be opened, so a new one was started." and one button, OK, which is the default and has the focus; Escape closes it. `MainWindowViewModel` asks for it at most once in a session, after the window shows the new service, and never puts the line in the bottom bar.

### ErrorDialog (M5)

A modal dialog from `ErrorModel` (R28): a plain summary with `⚠`, a line saying what to try, and Copy details for support, Open log folder and OK (the default; Escape closes it). Copy details puts the support text of R26 on the clipboard; Open log folder opens the `logs` folder in the system's file browser.

### SettingsDialog (M6)

| Control | Behaviour |
|---|---|
| ☑ Delete last week's slides when I make new ones | Saved when it changes (W9). On at first. |
| Your name | Saved when Settings closes, and hymn saves use it later; an empty name keeps the saved name (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4). |
| Theme: (•) Light ( ) Dark | Applies at once to every open window and is saved (R25). |
| Check for updates | Starts the check, which runs in `MainWindowViewModel` (W8). The button is off while a check runs. The line next to it says "Checking for updates…", then the result: "Hymns are up to date." (the one success line, whether or not hymns changed; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), "A newer version of AutoPPT is needed…", "Ask the developer for a new setup file.", "The internet connection was lost" or "Couldn't check for hymn updates". The LibraryDownloadDialog opens over Settings. Each time Settings opens, the result line starts empty, or says "Checking for updates…" while a check still runs (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up); a check's result shows only if the check ends while that Settings window is open (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: a check that ended while Settings was closed left its line for the next opening). (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| Replace setup file | A file chooser, then the checks, then ReplaceSetupResultDialog (W9 step 5). |
| Sign out of Google | Signs out, closes Settings and opens the sign-in-again step (W9 step 6). |
| AutoPPT [version] | At the bottom, left (AC14.2.1). |
| Close | The default button; Escape closes. |

There is no Reload all hymns button and no language selector in U4 (U5 adds the button; FR13.6). The dialog is 480 by 440 as a starting value until U5 adds its button (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: was 360, before the Check for updates row). The update line it shows is the last one of this session: a check that ended while Settings was closed, or one that ended while it was open, shows the next time it opens.

### ConfirmDialog (M7, New service)

"Start a new service?" titled, the text "Everything typed in this service will be cleared.", and Cancel (the default, with focus) and New service. Escape cancels (R3).

### QuitDuringRunDialog

(Added 2026-12-24, u4-service-builder nfr-design, Q6.) Shown when the app is quit while Make slides runs (R31): the text "Slides are being made. Quit anyway?", and Keep making slides (the default, with focus) and Quit anyway. Escape keeps making slides. A modal dialog over whichever window is in front, 440 by 160 as a starting value.

### ReplaceSetupResultDialog (M8c)

"✔ Setup file replaced." or "⚠ [the plain reason from the checks]", for example "⚠ The scripture key doesn't work. Ask the developer for a new setup file.", with OK as the default; Escape closes it.

### LibraryDownloadDialog

Shown only when Check for updates needs the full download (W8), modal over Settings while it is open, otherwise over the main window (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4): "Downloading the shared library…" with a progress bar by bytes read and no buttons; Escape does nothing. It closes when the download ends, and when the connection is lost; the cover then shows over Settings, or over the main window (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). Its words and bar are kept from one download to the next and take the theme in use before it shows (R25) (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).

## Interaction flows

| Flow | Steps |
|---|---|
| Build the week's service | Open the app (the service as left, or a new one); change the date if the past-date line shows, or choose New service and confirm; select each row and fill it in; fix the rows marked ⚠ in the list, and Make slides comes on when none is left; press Make slides. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| Add several announcements | Select the Announcements or Supplications row; Edit all…; the box holds the row's items; paste or edit the items with a blank line between them; Done; the focus is back on Edit all…. (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12: the focus; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: Edit all) |
| Make slides | Make slides; the progress dialog shows each row; a finished run opens the PPT in the browser; Close. |
| Fix a Problem | The dialog says no slides were made; Close; fix the rows marked Problem; Make slides again. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| A stopped run | The dialog says why; Try again or Sign in again when offered, otherwise Close. |
| Check for updates | Settings; Check for updates; the line next to the button says checking, then the result; hymn rows follow the shared versions; Close. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| Settings | Settings; change the option, name or theme; Check for updates, Replace setup file or Sign out when needed; Close. (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| See the sign-in status | Look at the right end of the bottom bar: green "Signed in with Google", amber "No internet connection" or red "Sign in again needed" (R35). (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |

## Keyboard and focus

| Screen | Tab order | First focus | Default button | Escape |
|---|---|---|---|---|
| Main window | top bar (date, New service, Make slides), slide list, list buttons, editor fields, bottom bar (Settings; the sign-in status is a line, not a Tab stop; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) | the slide list | none (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) | nothing |
| Editor | its fields top to bottom, each box's buttons before the box | the first field when a row is chosen by keyboard | none (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) | closes an open `?` pop-up |
| Progress dialog | its enabled buttons | Close once on | Close | nothing during a run, closes after |
| Error dialog | Copy details, Open log folder, OK | OK | OK | closes |
| Settings | the option, Your name, Theme, Check for updates (skipped while it is off), Replace setup file, Sign out of Google, Close (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) | the option | Close | closes |
| New service confirmation | Cancel, New service | Cancel | Cancel | cancels |
| Link address dialog | the field, OK, Cancel | the field | OK | cancels |
| Edit all items (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: was Paste several items, and Add is now Done) | the box, Done, Cancel (Tab in the box moves to Done; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11), and Shift+Tab from the buttons back to the box; a tab is never typed in the box (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) | the box | Done, pressed by Enter only when the focus is on a button; Enter in the box is a new line | cancels; however the dialog closes, the focus goes back to "Edit all…" (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |

Every field has a visible label above it, and every state shows a symbol or a colour icon with its own shape, and a word, as well as any colour (NFR8, R33; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2). Text contrast is at least 4.5:1 in the light and the dark theme, Make slides' white text on the accent colour included (R25; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9).

## Text and wording

All text in this file is the screen's text and goes in the app's resource files (FR13.6). None of it says "GitHub", "repo", "commit", "API", "token" or "deck" (R29). The slide-type names for the list and the "+ Add slide" menu come from each type's `name` in `slide-types.yaml`, which the developer keeps (R11, Q10 A).

## Assumptions & Open Questions

- [assumption] The date picker is a `JSpinner` with a date model (design-system-mapping.md left it "decided when coding").
- [assumption] The dialog sizes are starting values, finalised in code (mockups.md), except the Edit all items dialog (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: was Paste several items), which is 480 by 360 (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
- The other assumptions (the Sermon Header's tag rules, numbers typed in a Supplications item, the names for a row the app cannot name, and the "Signed in with Google" line of the sign-in status) are in `functional-spec.md`.
- None otherwise.
