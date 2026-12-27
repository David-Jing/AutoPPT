# Design System Mapping: AutoPPT Rewrite

Inputs: `wireframes.md` and `user-flow.md` (rough mockups), `mockups.md`, `interaction-spec.md`, `stories.md`, `requirements.md`, `team-practices.md`, and `refined-mockups-questions.md` (Q1 to Q7). The design system is Java Swing with FlatLaf (design document D1; team-practices.md). There is no web component library. Class names below are the standard Swing classes. Where a choice is not yet decided it is marked "proposed" and is settled when the code is written.

## Themes and Colour (Q5)

| Item | Mapping | Status |
|---|---|---|
| Light theme | FlatLaf's light theme | decided (FR14.1) |
| Dark theme | FlatLaf's dark theme | decided (FR14.1) |
| Accent colour | The theme's default accent colour; no custom colour. Make slides is filled with it, with white text, and its hover and pressed shades are worked out from it (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9) | decided (Q5) |
| Choice of theme | A radio button group in Settings (FR14.1), applied at once. The parts kept between showings, the connection cover, the kept editors and the library download dialog, take the new theme before they next show (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) | decided (Q6) |
| Theme at start | The saved theme is read from `settings.json` and set as the FlatLaf look and feel before the first window, so the start-up screen and the wizard use it; FlatLaf's light theme when none is saved | decided (FR14.1; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| State marks | A symbol and a word for every state, as well as any colour: Done with a green tick icon, Problem with a red cross icon, a warning with an amber triangle icon (each a Java2D-painted `Icon` with fixed colours, `StatusIcon`), `– Skipped`, `⟳ In progress`, `● Only on this computer` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2). The Chinese Monthly Scripture row of a finished run ends Done, and its reminder is in that slide's speaker notes (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27 follow-up: there was a `✎ To do in Google Slides` state) | decided (Q5; NFR8) |
| Text contrast | At least 4.5:1 in both themes, checked with a contrast measure | decided (NFR8) |
| Contrast of controls and borders | At least 3:1, following the framework's component template | proposed |

## Component Mapping

| Screen element | Swing class | Notes |
|---|---|---|
| Main window | `JFrame` | Opens at 1100 by 700, minimum 900 by 600, saves its size and position (Q2) |
| List and settings split | `BorderLayout`: the list on the west, as wide as its widest row (320 to 450), the editor panel taking the rest | No horizontal scroll bar on the list (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) |
| Slide list | `JList` in a `JScrollPane`, with drag and drop through a `TransferHandler`, and visible Add, Remove, Move up and Move down `JButton`s under it (Q6) | A custom row renderer draws the status icon, the type's name, always in full, and the main setting at the right, at most 20 characters, then "…", and cut shorter with "…" when the row is too narrow; the row's accessible name keeps the whole setting (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). The setting is a muted grey taken from the FlatLaf theme, at least 4.5:1 on the list's background in both themes; on a selected row the name and the setting both use the selection's text colour (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8; the row has no handle since Step 20 feedback 3) |
| Row warning mark | The amber warning icon and a word in the row renderer (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2) | Q5 |
| Top bar | `JPanel` with a date picker (left aligned) and `JButton`s, and no greeting (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) (no order `JComboBox`: removed 2026-12-04 with the Holy Communion preset) | The frame has no default button: Make slides starts only with a click or Space (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback). Make slides is a `JButton` filled with FlatLaf's `Component.accentColor`, with white text, set through its FlatLaf style (background, focused, hover and pressed backgrounds, and text colour): #2675bf at 4.80:1 in the light theme and #4b6eaf at 5.06:1 in the dark theme. The hover and pressed shades are a little darker, so the text stays readable. While off it keeps FlatLaf's usual disabled look. The colours are set again after a theme change, and the button is still not a default button (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). While it has the focus, a 2 px ring in the theme's text colour (FlatLaf's `Label.foreground`) surrounds the fill, in the light and the dark theme (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). While any row shows a warning the button is off, and its `JToolTip` says "Fix the rows marked ⚠ first."; the rows' own `⚠` marks are the visible reason (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) |
| Date picker | A `JSpinner` with a date model, or a small date field with a drop-down calendar | proposed; decided when coding |
| Bottom bar | `JPanel` with a `JButton` link and `JLabel`s | Settings and the note `JLabel` at the left; the note stays on one line and takes the room between Settings and the sign-in status, and when it does not fit it is cut with "…" and its `JToolTip` holds its full text (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes); at the right end, right aligned, the sign-in status: a `JLabel` with a Java2D-painted dot `Icon` (green, amber or red, fixed colours, with an accessible description "Signed in", "Offline" or "Sign in needed") and its line. Check for updates is in the Settings dialog (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4) |
| Settings panel | `JPanel` in a `JScrollPane` | Swapped by the row's slide type |
| Passage field | `JTextField` with a `JButton` labelled `?` | The `?` opens a `JPopupMenu` or `JDialog` with the help text, and replaces a hover tooltip, which a keyboard cannot reach (Q6) |
| Hymn picker | An editable, filtering `JComboBox` | Filters by title, other titles and first line. It keeps its search text and its undo after a theme switch, and its list fills again after Check for updates, so "No hymns yet…" goes once hymns have arrived (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| Lyrics area | `JTextArea` in a `JScrollPane` (Q4) | One text area, parts separated by blank lines, no headers (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6) |
| Text block editor | `JPanel` of blocks, each with a toolbar of `JToggleButton`s and a text area | Underline is not offered. For Announcements and Supplications, an "Edit all…" `JButton` sits beside "+ Add item" (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up) |
| Edit all items dialog | A modal `JDialog` titled "Edit all items", with a `JLabel` note above a multi-line `JTextArea` in a `JScrollPane` that opens holding the row's current items, and Done and Cancel `JButton`s (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up) | Done is the default button and replaces the row's whole item list; Enter in the text area is a new line; Escape cancels (mockups M3f; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11). The dialog is 480 by 360. Tab and Shift+Tab are the text area's focus keys, so Tab moves to the buttons, Done first, then Cancel (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes), and a tab is never typed; when the dialog closes, the focus goes back to the "Edit all…" button (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12) |
| Schedule name field | A `JTextField`, with no drop-down (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8) | One for each role in the template |
| Check box and radio group | `JCheckBox`, `JRadioButton` with a `ButtonGroup` | Space toggles |
| Wizard | A full window (`JFrame`) with a `CardLayout`, not a `JDialog` | One card for each step, with Back and Next; Escape is not bound (Q7); closing the window quits the app |
| Start-up screen | A small undecorated-title `JFrame` or `JDialog` | One `JLabel` for the status line |
| Progress dialog | A modal `JDialog` with a list of rows and a `JProgressBar` | Blocks the main window (Q3). Each row's state column has one fixed width, the icon or text symbol in a cell as large as an icon (empty for Waiting), so every row's word starts at the same place (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| Confirmation and conflict dialogs | Modal `JDialog` with a message and buttons | Cancel is the default button |
| Error dialog | Modal `JDialog` | OK is the default button |
| Connection cover | An application-modal `JDialog` owned by the topmost open dialog (for example Settings during Check for updates, or the progress dialog), else by the main window; not the frame's glass pane, which another open dialog would leave out (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) | Blocks all input behind it, and its Try again and Quit can be used while the dialog it belongs to stays open; after a run stops for a lost connection it shows over the progress dialog. It takes the new theme after a theme switch (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |
| Settings dialog | Modal `JDialog` | Includes the Check for updates `JButton` with a result `JLabel` next to it, whose full download opens a blocking progress `JDialog` over Settings (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4), the version label and the Reload all hymns `JButton`, which opens a confirmation `JDialog` with Cancel as the default (Q7), then a blocking progress `JDialog` and, on failure, an OK message `JDialog` (R-11 fix) |
| Tooltips and hints | `JToolTip` only for extra hints that nothing depends on, and visible labels or the `?` help button for anything needed | Important text is never tooltip-only, with one exception: when Make slides is off because no row has anything to make, its reason is the tooltip "Add something to make first." only (accessibility-checklist G9; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). The bottom-bar note is not tooltip-only: its start stays on screen, only the part that does not fit is in its tooltip, and its screen-reader name is always the full note (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes) |

## Layout Tokens (proposed)

| Token | Value | Use |
|---|---|---|
| Spacing unit | 8 pixels | Gaps between controls, padding in dialogs |
| Editor spacing | 12 and 4 pixels | In every editor of the right panel: 12 px from the heading to the first label or line, and from one field group (label, field, notes) or line of text to the next; 4 px from a label to its field and from a field to its grey note or ⚠ warning line. A hidden part (an empty warning line, a hidden note) takes no space. No editor adds space of its own (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 29: David's "The gap between the slide name and the input is inconsistent between the slide types, can we fix that? As well, any other gaps between slide configs should be consistent.") |
| Main window | 1100 by 700, minimum 900 by 600 | Q2 |
| Left list width | Its widest row, 320 to 450 pixels (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback) | Slide list |
| Dialog widths | 420 to 560 pixels, starting values finalised in code (Q6) | Start-up 420, confirmations 440, Settings 480, progress 520, wizard 560 |
| Type | The look-and-feel's default font and size | No custom font; the PPT's own fonts are in the template, not the app |
| Corner and border style | The theme's default | No custom styling |

## Wording Tokens

| Say | Never say |
|---|---|
| shared library | GitHub, repo |
| Check for updates | pull, sync |
| Save for everyone | commit, push |
| Delete for everyone | delete a file |
| Discard my changes | revert |
| Setup file | key file |
| Sign in with Google | OAuth |
| PPT, slides | deck |
| Copy details for support | stack trace dump |

Source: the plain-language vocabulary in the design document and the project rules (FR15.7; NFR18).

## Compliance With the Design System

- Every control is a standard Swing component styled by FlatLaf, so no custom painting is needed except the list row renderer, the progress row marks and the sign-in dot (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4).
- Keyboard access, focus rings and default buttons come from the standard components, except Make slides' focus ring, which the app sets (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes). The accessibility checklist lists what must be checked on top of that (`accessibility-checklist.md`).
- The only decisions that are not yet fixed are the date picker's exact form, whether the divider can be dragged, and the contrast of controls. They are marked proposed above.

## Assumptions & Open Questions

None.
