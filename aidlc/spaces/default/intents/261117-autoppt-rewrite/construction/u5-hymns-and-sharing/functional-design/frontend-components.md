# Frontend Components: u5-hymns-and-sharing

The screens U5 adds or changes, for the workflows and rules in `functional-spec.md` (W1 to W8, R1 to R18). They follow the Refined Mockups M3e, M6 and M7 (`mockups.md`, `interaction-spec.md`), U4's `frontend-components.md` (HymnPicker, SettingsDialog, ConfirmDialog) and the answers to this stage's questions (Q1 to Q3). Every component keeps U4's spacing scale (12 px between groups, 4 px within), puts the row's warning line under the heading, never scrolls sideways and narrows with the window, as every editor does. The sizes are starting values. The migration tool (W9) has no screen.

## Component hierarchy

```mermaid
graph TD
  MainWindow --> SlideEditors
  SlideEditors --> HymnEditor
  HymnEditor --> HymnSearchBox["Choose a hymn (drop-down, U4)"]
  HymnEditor --> LyricsBox
  HymnEditor --> NewerVersionPanel
  HymnEditor --> HymnButtons
  HymnEditor --> ActionLine
  HymnEditor --> NewHymnDialog
  HymnEditor --> HymnConfirmDialog
  HymnEditor --> HymnProblemDialog
  MainWindow --> SettingsDialog
  SettingsDialog --> ReloadAllHymnsRow
  ReloadAllHymnsRow --> HymnConfirmDialog
  ReloadAllHymnsRow --> ReloadProgressDialog
  ReloadAllHymnsRow --> ReloadFailedDialog
```

<!-- Text fallback: the main window's SlideEditors holds the HymnEditor, which has U4's drop-down, the lyrics box, the newer-version panel, the three hymn buttons and the action line, and opens the New hymn dialog, the hymn confirmations and the Hymn not saved / Hymn not deleted dialog. Settings gains the Reload all hymns row, which opens its confirmation, its progress dialog and its failure message. -->

## Components

### HymnEditor (M3e, replacing U4's read-only HymnPicker)

| Field | Value |
|---|---|
| Fields | U4's "Choose a hymn" drop-down, which lists only hymns, with the "⊕" button (New hymn…) right beside it on the same row (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1); "Lyrics" (its label alone); the lyrics box with the hint "Leave a blank line between parts." under it; the newer-version panel; the buttons Discard my changes, Save for everyone, Delete for everyone; the messages under them (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4) |
| Messages | Every message about the hymn sits under the three buttons, each on its own line, 4 pixels apart (the editors' spacing within a group), in this order, each shown only while it applies: the action line; "● Not saved for everyone yet" (the mark); "⚠ A newer shared version is available" (the badge); "This hymn is no longer in the shared library. Its lyrics are kept for this service." (U4's gone note); "To delete this hymn, first choose Use my text on the newer version or Discard my changes." (the delete hint). The area grows downward; each line wraps to the editor's width, so nothing scrolls sideways. The row's "⚠" warning line stays under the heading, as in every editor (U4) (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4). |
| Lyrics box | A plain text area with a scroll bar (vertical only), word-wrapped, that can be typed in when the row has a hymn (W1). Enter is a new line; Tab and Shift+Tab move the focus (R18). It is off while a save or a delete runs (R11). |
| Mark | "● Not saved for everyone yet" (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 5: was "Only on this computer") in the messages under the buttons while the row has changes or a new hymn (R2); the dot is painted (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4: it was beside the Lyrics label). |
| Badge | "⚠ A newer shared version is available" in the messages under the buttons, after the mark, with the amber triangle, while R12 applies (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4: it was beside the mark). |
| Newer-version panel | Shown only with the badge: the label "Newer shared version (read only)", a read-only text area with the newer version's lyrics, and the button "Use my text on the newer version" (`hymn.useMyTextOnNewer`) under it; the hint "To delete this hymn, first choose Use my text on the newer version or Discard my changes." (`hymn.deleteHint`) shows with the panel, in the messages under the three buttons (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4) (W7) (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer). |
| Buttons | Discard my changes, Save for everyone and Delete for everyone, in that order, on and off as R3 says; Delete for everyone is off while the badge shows (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer). Each opens its HymnConfirmDialog. |
| Action line | Empty, "Saving for everyone…", "Deleting for everyone…", "Checking for updates…", "✔ Saved for everyone." or "✔ Deleted for everyone." (R11), with the green tick drawn by the app (U4 R33). A screen reader reads the line when it changes. |
| States | no hymn ("⚠ Choose a hymn"; the box is empty and cannot be typed in, all three buttons off); shared (no mark; Delete on); edited (mark; Save and Discard on); edited with a newer version (mark, badge, newer-version panel with its delete hint; Save and Discard on; Delete off) (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer); new hymn not yet saved (mark; Save and Discard on; Delete off); gone (U4's note; the box can be typed in; Save and Delete off); gone and edited (U4's note and the mark, no badge; Discard on; Save and Delete off; typing back or Discard shows the row's own copy) (Changed 2026-12-28, u5-hymns-and-sharing functional-design); lyrics that show nothing ("⚠ Type the lyrics." on the warning line; Save off, R5); an action running (the line, the box and the buttons off); no hymns in the library (the hint "No hymns yet. Open Settings and choose Check for updates, or choose ⊕ to add one.", FR3.8; the list is empty and "⊕" stays on) (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Steps 15-16 rulings; Changed 2026-12-30, Step 22 feedback 1) |

- Picking a hymn, or pressing "⊕", while the row has unsaved changes opens W6's question first (R13). Picking the row's own hymn does nothing (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1).
- The "⊕" button (`hymn.new`) sits right beside the drop-down, square and the same height, with U4's 8-pixel button gap. It shows no text: the app paints a filled disc in the theme's accent colour (FlatLaf `Component.accentColor`) with a white plus, read again when the theme changes, so it shows in both themes and on every system (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 2). The drop-down takes the rest of the row and narrows with the window, so nothing scrolls sideways. Its tooltip and accessible name are "New hymn…". It comes right after the drop-down in the Tab order, Space or Enter presses it, and it is never off. It opens the New hymn dialog, after W6's question when the row has unsaved changes, and the focus comes back to it (R18) (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1).
- In the open list, the arrow keys only move the highlight; a hymn is chosen with Enter or a click, so W6's question is asked once (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Steps 15-16 rulings; Changed 2026-12-30, Step 22 feedback 1).
- U4's behaviour stays: the search by title, other titles and first line; the list follows the library after Check for updates; the search field keeps its text and undo after a theme switch.
- Component names for tests: `hymn.choose`, `hymn.search`, `hymn.new` (Added 2026-12-30, Step 22 feedback 1), `hymn.lyrics`, `hymn.edited`, `hymn.newer`, `hymn.newerLyrics`, `hymn.useMyTextOnNewer`, `hymn.deleteHint`, `hymn.discard`, `hymn.save`, `hymn.delete`, `hymn.actionLine`.

### NewHymnDialog (M3e)

| Field | Value |
|---|---|
| Size | 520 by 420 |
| Fields | "Title": a one-line field that stops at the hymn slide type's `titleMaxLength`; "Lyrics": a text area with a scroll bar and the hint "Paste the lyrics here. Leave a blank line between parts." while empty |
| Buttons | Cancel, Add hymn |
| Rules | Add hymn is off until the title and the lyrics both have something that shows, then it is the default button; Escape and Cancel close it and change nothing; Enter in the lyrics is a new line, Tab moves the focus (R18). Add hymn closes it and puts the new hymn in the row (W4 step 3). The title is trimmed of spaces at both ends. |

### HymnConfirmDialog (M7)

A modal question with a title, the text, and Cancel (the default, with focus; Escape cancels) and the action's button. 440 by 200.

| Opened by | Title | Text | Action button |
|---|---|---|---|
| Save for everyone | "Save for everyone?" | "Save your changes to '<title>' for everyone? Everyone will see your version the next time they check for updates." | Save for everyone |
| Discard my changes (an edit) | "Discard my changes?" | "Discard your changes to '<title>'? Your unsaved edits on this computer will be lost, and the shared version will be used again. This can't be undone." | Discard my changes |
| Discard my changes (a new hymn not yet saved) | "Discard my changes?" | "Discard '<title>'? It was never saved for everyone, so it will be removed from this slide. This can't be undone." (Q1 A) | Discard my changes |
| Delete for everyone | "Delete for everyone?" | "Delete '<title>' for everyone? It will be removed from the shared library for all users. You can't undo this. A service already using the hymn keeps its lyrics." | Delete for everyone |
| Choosing another hymn over unsaved changes | "Choose another hymn?" | "Your changes to '<title>' are only on this computer and will be lost. Choose another hymn anyway?" (Q3 B) | Choose another hymn |
| Reload all hymns (Settings) | "Reset all local hymn edits?" | "Replace every hymn on this computer with the shared version? Changes you haven't saved for everyone will be lost." | Reset all local hymn edits (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3) |

`<title>` is the hymn's real title: the shared one, or a new hymn's typed one.

### HymnProblemDialog (M7, "Hymn not saved")

| Field | Value |
|---|---|
| Size | 440 by 200 |
| Title | "Hymn not saved" for a save or an add; "Hymn not deleted" for a delete |
| Text and buttons | As `functional-spec.md` R10: a refusal because someone else was first has Check for updates (the default) and Close; every other failure has OK (the default) |
| Rules | Escape closes it. Check for updates closes it and starts U4's check (W7 step 5). The focus goes back to the button that started the action, or to the lyrics box when that button is now off. |

### SettingsDialog (M6, U4's, with Reload all hymns)

U5 adds one group at the end of Settings' actions, after Replace setup file and Sign out of Google, and before the version line:

```
│ [ Reset all local hymn edits ]  ✔ Every hymn now matches    │
│                                   the shared library.       │
```

| Field | Value |
|---|---|
| Button | "Reset all local hymn edits" (`settings.reloadHymns`); opens the HymnConfirmDialog above. Its tooltip and accessible description: "Downloads every hymn again from the shared library. Unsaved hymn changes are lost." (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3) |
| Result line | Next to the button, like Check for updates' line: empty each time Settings opens, "✔ Every hymn now matches the shared library." after a reset that works while Settings is open (Q2 A) (`settings.reloadResult`) (Changed 2026-12-30, Step 22 feedback 3) |
| Hint | None: the text is the button's tooltip (Changed 2026-12-30, Step 22 feedback 3) |
| No shifting | Check for updates' result line under its button, and this result line beside its button, each keep a fixed space two text lines tall, empty or not, so nothing below moves when a line appears, changes or empties (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3) |
| Rules | The button is off while Check for updates runs, and Check for updates is off while a reload runs, because both refresh the same copy of the library. Settings stays open behind the reload's dialogs. |

### ReloadProgressDialog (M7)

"Resetting local hymn edits" (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3), 440 by 200: "Downloading every hymn from the shared library…" and a progress bar from the download's progress. Close is off and Escape does nothing until the download ends; the dialog closes by itself when it ends (W8).

### ReloadFailedDialog (M7)

"Reset all local hymn edits", 440 by 160: "⚠ Couldn't reset the hymns. Nothing was changed." (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3) with OK, the default; Escape closes it (W8 step 6).

## Interaction flows

| Flow | Steps | Story |
|---|---|---|
| Edit a hymn | Choose a hymn, type in the lyrics, see "● Not saved for everyone yet"; Make slides uses the edit | US7.1 |
| Save a hymn | Edit, choose Save for everyone, confirm, see "Saving for everyone…" then "✔ Saved for everyone." and no mark; or see "Hymn not saved" | US7.2 |
| Save after someone else | See "Hymn not saved", choose Check for updates, see the badge and the newer version, choose Use my text on the newer version, save again | US7.2, US7.6 |
| Discard | Choose Discard my changes, confirm, see the shared version (or, for a new hymn, "⚠ Choose a hymn") | US7.3 |
| Add a hymn | Choose "New hymn…", type a title and paste lyrics, choose Add hymn, see the mark, then Save for everyone | US7.4 |
| Delete a hymn | Choose Delete for everyone, confirm, see "✔ Deleted for everyone." and the gone note; or see "Hymn not deleted" | US7.5 |
| Delete after someone else changed it | See "Hymn not deleted", choose Check for updates; with an edit in the row, see the badge, Delete off and the delete hint, choose Use my text on the newer version or Discard my changes, then delete again (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer) | US7.5 |
| Pick another hymn over an edit | Choose another hymn, see "Choose another hymn?", Cancel or confirm; undo brings the edit back | US7.1 |
| Reload all hymns | Open Settings, choose Reload all hymns, confirm, see the progress, then "✔ Every hymn was reloaded."; or the failure message with nothing changed | US14.3 |

## Keyboard and focus

- Tab order in the HymnEditor: the drop-down, the lyrics box, the read-only newer version and Use my text on the newer version (when shown; a screen reader reads the delete hint with the button), Discard my changes, Save for everyone, Delete for everyone. A control that is off is skipped. The read-only newer version is reached by Tab so it can be read and copied.
- Tab order in the NewHymnDialog: Title, Lyrics, Cancel, Add hymn.
- In every dialog, Enter presses the default button (Cancel in each confirmation), and Escape does as the dialog's row says. When a dialog closes, the focus goes back to the control that opened it (R18).
- Undo and redo follow U4 R32 and `functional-spec.md` R14.

## Text and wording

Every line above is screen text in `messages.properties`, with the plain words of R17. No line names the shared library's service or its parts. The words "PPT" and "slides" are the only names for the output.

## Assumptions & Open Questions

- [assumption] The sizes are starting values, as in the Refined Mockups; the dialogs grow to fit their text.
- [assumption] The read-only newer version is a text area the operator can select and copy from, so parts of it can be pasted into the edit.
- None otherwise.
