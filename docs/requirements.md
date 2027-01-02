# AutoPPT requirements

This is the current description of what AutoPPT does and must keep doing. It is written for the
developer and for AI agents changing the code. Where this file and the code disagree, the code is
right and this file should be fixed.

- How the app is built (modules, ports, threads, files on disk): `docs/architecture.md`.
- Why it is built that way: `docs/decisions.md`.
- The exact wording of every screen: `app/src/main/resources/autoppt/app/messages.properties`, and
  the run's and layout's messages in `core/src/main/resources/autoppt/core/messages.properties`.
  This file quotes a message only where the wording is itself a rule.

## What AutoPPT is for

AutoPPT builds the weekly Sunday worship PPT for FCNABC's English congregation. A non-technical
operator fills in the week's slides (passages, hymns, announcements and so on) and chooses Make
slides. The app copies the church's Google Slides template into the operator's Google Drive, fills
it in, removes the unused template slides and opens the result in the browser.

- Fewer than 10 operators, all trusted. Each signs in with their own Google account.
- Goal: the PPT is built in under 10 minutes and needs no touch-up, apart from the Chinese verse
  picture that the operator adds by hand.
- The app is a desktop app for Windows and macOS. It needs the internet for everything.
- Passage text comes from the ESV API. Hymns and all configuration live in the shared library, the
  private `AutoPPTData` repository, which the developer maintains.

## Rules that apply everywhere

### No hidden settings

- Every value a slide type needs (tags, title limits, layout values, fonts, the PPT name) is a
  setting in the shared library's configuration (`config/app.yaml`, `slide-types.yaml`,
  `presets/normal.yaml`, `layout.yaml`, `fonts.yaml`). The code has no fallback or default for any
  of them.
- A setting is required only for the slide types that use it. `core/.../config/SettingsCheck.java`
  is the list of which kind needs what.
- When Make slides is pressed and a setting the service's slide types need is missing, nothing is
  made in Drive, and the run says "A setting is missing from the shared library. Ask the
  developer." The log names the file, the slide type and the missing key.
- A setting that no slide type in the service uses may be missing; the PPT is still made.
- A setting an editor reads (a type's `name`, its `hasTitle`, the `titleMaxLength` of a titled
  type, the `numberedItems` of a `text-blocks` type) shows the same message as a row warning, so Make slides
  stays off until the developer fixes it.
- The app opens with an older configuration that lacks a newly added setting; only Make slides
  refuses. When a new app version needs a new setting, the developer adds it to `AutoPPTData` first.
- Slide types, presets and the template are read-only in the app. New slide types are added only
  by the developer, in `slide-types.yaml`.

### Plain words

- No screen says "GitHub", "repo", "commit", "API", "token" or "deck". The output is always a
  "PPT" or "slides".
- The app's words are: "shared library", "Check for updates", "Save for everyone", "Delete for
  everyone", "Discard my changes", "Setup file", "Sign in with Google", "Slide" and "Slide type".
  They replace the technical words: "Check for updates", not pull or sync; "Save for everyone",
  not commit or push; "Discard my changes", not revert; "Sign in with Google", not OAuth; "Setup
  file", not key file; "Copy details for support", not stack trace.
- Messages say what happened and what to do, in one or two short sentences. A failure the operator
  cannot fix says "Ask the developer…" or "contact the developer".
- The build's `WordingTest` searches the message files and the three `README.txt` guides for the
  forbidden words. It catches only GitHub, repo, commit, API, token and deck, so the other
  technical words above are checked by eye.
- Only the developer's Check template may name tags, placeholders and files.
- Every screen text is in a resource file, so another language can be added later. There is no
  language selector.

### Keyboard, contrast and states

- Every screen can be used by keyboard alone: Tab and Shift+Tab reach every control, Space toggles
  and presses, Enter presses a dialog's default button, and Escape follows one rule (below).
- Text contrast should be at least 4.5:1 in the light and the dark theme (not yet measured on every screen; see the known gaps in `docs/decisions.md`), including the muted grey
  setting text in the slide list and the white text on the accent-coloured Make slides button.
- The focused control always has a visible outline. Make slides shows a 2 px ring in the text
  colour around its fill.
- A state is never shown by colour alone. Warning, done and problem are painted icons of different
  shapes (an amber triangle, a green tick, a red cross), each with a word beside it or an
  accessible name ("Warning", "Done", "Problem").
- Every field has a visible label. A disabled control's reason is visible text where it matters
  (the row's ⚠ line explains why Make slides is off; its tooltip says "Fix the rows marked ⚠ first.").
- A tooltip only adds to what the screen shows, because the keyboard cannot reach it. Text the
  operator needs is a visible label or line, or sits behind a button such as the passage `?`. The
  one exception is Make slides' "Add something to make first.". Text cut with "…" keeps its start
  on screen and is whole in its tooltip and accessible name.
- When a dialog closes, the focus goes back to the control that opened it.
- Tab in a multi-line text box moves the focus on and never types a tab. Enter in such a box is a
  new line.
- Full screen-reader support is not a requirement. The app still gives accessible names to icons,
  the sign-in dot and cut-off text, so a screen reader hears the full value.
- Escape closes or cancels any dialog, with these exceptions: it does nothing on the no-connection
  screen, the connection cover, the wizard steps, the library download dialog, the hymn-reset
  progress dialog and the progress dialog while a run goes; it quits on the library-not-available
  and update-required screens; and it means Continue on the new-version screen.
- Undo is Cmd+Z on macOS and Ctrl+Z on Windows. Redo is Cmd+Shift+Z, or Ctrl+Y or Ctrl+Shift+Z on
  Windows. In a focused text field they undo that field's typing. Elsewhere in the main window they
  undo changes to the service as a whole (below).

### Secrets and privacy

- The ESV key, the shared-library token, the Google client ID and secret, and the Google refresh
  token are stored only in `secrets.json` in the app-data folder. There is no OS keychain.
- On macOS the app-data folders are owner-only (0700) and the files 0600. On Windows they keep the
  permissions they inherit from the user's profile.
- A secret is never logged and never appears in the support details. Before a line reaches the
  log, every known secret value (from the setup file, `secrets.json` and tokens as they are
  obtained) is replaced with `[removed]`. There is no pattern-based redaction.
- Passage text, hymn lyrics and reply bodies are never logged. An exception is logged by its
  failure code, kind and class names with its stack frames, never its message.
- The passage reference as typed and the reference ESV returned may be logged, each quoted, on one
  line and cut to 100 characters.
- Nothing is sent anywhere except Google (sign-in, Slides, Drive), the shared library's file
  service and its archive download host, the ESV API and the public latest-release address of the
  update check. There is no remote logging and no cloud hosting.
- Passage text is fetched for each run and never written to disk.

### Platforms and local data

- Windows 10 and 11 (x64), and macOS 12 or later on Apple Silicon and Intel.
- Local data lives in the app-data folder: `%APPDATA%\AutoPPT` on Windows and
  `~/Library/Application Support/AutoPPT` on macOS. It holds `secrets.json`, `settings.json`,
  `service.json`, the single-copy lock file, the `library/` cache and `logs/`. Replacing the app
  folder with a new version keeps all of it.
- Every local file is written to a temporary file and then renamed, so an interrupted write or a
  full disk never replaces the last good copy.
- Local files carry no `schemaVersion`; unknown keys are kept and written back unchanged.
- Shared files (hymns, configuration) and the setup file carry a `schemaVersion`. An app refuses a
  file whose version is newer than it understands and asks for a new app version. The app writes
  version 1, the only version there is today.
- All dates use the computer's local time zone.
- Only one copy of the app runs at a time. A second launch says "AutoPPT is already open." and
  exits. The check is an operating-system file lock, so a crash never blocks the next launch.
- The app uses only free services and free fonts.

## First-run setup wizard and the setup file

The wizard appears when the app lacks its setup: the saved keys, the operator's name or a Google
sign-in. It opens at the first missing step, with what is already saved filled in. Every other
start goes straight to the main window.

It has four steps, one screen each, with "Step n of 4", Back and Next (Finish on the last step).
Next stays off until the step is done. Back keeps what was typed. Escape does nothing, and closing
the window quits the app.

| Step | What the operator does | Rules |
|---|---|---|
| 1. Setup file | Drops the setup file on the window or picks it with Browse | The file holds the Google client ID and secret, the ESV key, the shared-library token and its repository name, with a `schemaVersion`. The app checks the ESV key and the shared-library token with one cheap request each and names the part that failed in plain words ("The scripture key doesn't work…", "Shared library access doesn't work…"). It also says when the file is not a setup file or needs a newer app. The keys are saved only when both checks pass. Then it offers "Delete the setup file now", a permanent delete. |
| 2. Your name | Types a name | Required. It is used only in the messages the shared library records for hymn saves; the app shows no greeting. |
| 3. Sign in with Google | Chooses Sign in with Google | The system browser opens for Google sign-in with a loopback redirect. While the app waits, Cancel ends the wait at once. See [Sign-in](#sign-in). |
| 4. Shared library | Waits | The app downloads the whole shared library with a progress bar. Finish stays off until it is done, then the main window opens. A failed download offers Try again. |

A lost connection during the wizard shows the connection cover; the wizard stays on its step and
keeps what was typed.

The setup file can be replaced later from Settings; it goes through the step 1 checks, and the old
keys stay in use unless both checks pass.

## Start-up

Every launch shows a small start-up screen with the app name, the version and one status line.
It uses the saved theme, or light when none is saved. Closing it quits the app. Nothing blocking
runs on the Swing thread, and there is no time target for start-up.

The steps, in order:

1. **"Checking your internet connection…"**: one HTTPS request to a Google address with a 5-second
   limit. A captive portal or a blocked network counts as not connected. With no connection, the
   screen says "You're not connected to the internet. Connect, then choose Try again." with Try
   again (the default) and Quit. It checks again by itself every 5 seconds and carries on when the
   connection returns.
2. **"Checking for updates…"**: the app-version check (see [New-version screen](#new-version-screen)),
   one unauthenticated request with the same 5-second limit. A failure is silent.
3. If setup is missing, the wizard opens at its first missing step; the wizard loads the library
   itself, and the rest of start-up is skipped.
4. Still under "Checking for updates…", the **shared-library refresh**:
   - With a complete cached copy, the app compares the library's list of files with the cache and
     downloads only the changed files, at most 20. It replaces cached files only when every changed
     file has arrived, so an interrupted refresh catches up next time.
   - When more than 20 files changed, or there is no complete cached copy, it runs the full
     download instead: the whole library as one archive, with a progress bar, replacing the cache
     only when every file has arrived.
   - A hymn file that cannot be read is skipped and reported; every other hymn still loads. A file
     that is too new never replaces a readable cached copy, and the app notes "A newer version of
     AutoPPT is needed for some of the shared library…".
   - If the refresh fails, the app keeps the cache and opens with the note "Couldn't check for hymn
     updates" in the main window's bottom bar, or "Ask the developer for a new setup file." when
     the shared-library token is refused. The first note stays until a Check for updates works.
   - If a full download over a complete cache fails, the app also keeps the cache with "Couldn't
     check for hymn updates".
   - If the full download fails with no complete cache, the main window does not open. The screen
     says "Couldn't get the shared hymn library. Check your connection and choose Try again." (or
     a reason for a lost connection, a download that took too long or refused access) with Try
     again and Quit. Escape quits.
5. **"Getting ready…"**: the app reads the configuration from the cache and opens the main window.
   A configuration the app cannot read, or one that is too new, shows "This version of AutoPPT
   can't read the shared library. Ask the developer for the new version." instead.

Each library request has an ordinary timeout. There is no time target for the refresh or the
full download.

## Connection lost

- There is no offline mode. Once start-up has opened a window, the app checks the connection every
  5 seconds, and a call that fails for a lost connection reports it at once.
- When the connection is lost, a cover blocks the open window and any open dialog, with the same
  message as start-up, Try again (the default) and Quit. Escape does nothing. Nothing behind it
  takes focus or input.
- Typed work stays. When the connection returns, the cover closes by itself and everything is as
  it was.
- A lost connection during Make slides stops the run ("The internet connection was lost"); see
  [Make slides](#make-slides). Any other action that was running, such as a hymn save, ends with
  "The internet connection was lost".
- The bottom bar's sign-in status shows the amber dot and "No internet connection" meanwhile.

## Main window and the slide list

The main window opens at 1100 by 700, centred, the first time, and at its saved size and position
after that. It cannot be made smaller than 900 by 600; a saved position off every screen is moved
onto the main screen. No editor or dialog scrolls sideways.

- **Top bar:** the service date picker (shown as "Sunday 22 Nov 2026"), New service, and Make
  slides at the right.
- **Left:** the slide list, as wide as its widest row (about 320 to 450 px), with + Add slide,
  Remove, Move up and Move down.
- **Right:** the editor of the selected row, which narrows with the window and scrolls up and down.
- **Bottom bar:** Settings and one note at the left; the sign-in status at the right.

### The service

- The app keeps one service, the one being built. It opens as it was left. There is no list of
  services and nothing is copied from earlier services or PPTs.
- The service date defaults to the coming Sunday: today if today is Sunday, otherwise the next
  Sunday. A saved date that has passed is kept, with the line "This date has passed. Choose New
  service to start this week's service, or change the date." until the date is today or later.
- A new service starts from the one default slide list, `presets/normal.yaml`. There is no order or
  preset choice. Holy Communion is not in the default list; the operator adds it with + Add slide.
- New service asks "Start a new service? Everything typed in this service will be cleared." with
  Cancel as the default. It starts again from the default list with empty settings and drops every
  local hymn edit.
- The service autosaves to `service.json` after every change. Closing the app while a save runs
  waits for it, saves once more, and quits only after the last save has written.
- A failed save shows the error dialog once, and "⚠ Changes not saved" stays in the bottom bar.
  What was typed stays in the window. If the hymns or settings could not be read when the window
  opened, the app never writes `service.json` in that session, so a good saved service is never
  replaced.
- A saved service that cannot be read is deleted and a new one is started, and the app says once "Your
  saved service couldn't be opened, so a new one was started." A row with no id or type is dropped
  and logged; the rest loads.
- An empty service shows "This service has no slides yet." with a hint to use New service or
  + Add slide.

### Rows

- + Add slide lists every slide type in `slide-types.yaml` that has a `name`, with the static types in
  a "Static slide" submenu. Any type can be added
  more than once. Remove, or the Delete key, removes a row from this service only, at once and
  with no question; undo brings it back.
- Rows are reordered by drag and drop, with Move up and Move down, or with Alt+Up and Alt+Down.
  Arrow keys move the selection, and Enter moves the focus into the editor.
- The selected row shows `▶` at its left as well as the list's selection colours, so the
  selection is never shown by colour alone.
- A row shows its slide type's `name`, never the typed title. At the right, right aligned and in a
  muted grey, it shows its main setting: the passage as typed, the hymn's title, the number of
  items that have text ("(5)"), the first line of a catechism, the header or sermon title, and so
  on. The setting is cut at 20 characters with "…", and shorter when the row is narrow; the progress
  dialog cuts it the same way; a screen reader and the support details get it whole. The Chinese
  Monthly Scripture row shows ✎ as a reminder.
- A row shows the green tick when it has no warning, and the amber triangle when it does. The
  warning's reason shows under the editor's heading. The first reason that applies is shown:
  1. the slide type is gone from the configuration ("This slide type is no longer available.
     Remove this row."; the row is named "Slide no longer available", keeps its settings and has no
     editor), or the type lacks a setting the editor reads;
  2. a hymn row with no hymn ("Choose a hymn"), or with lyrics that show nothing ("Type the
     lyrics.");
  3. a passage row with an empty passage ("Choose a passage"), except the Sermon;
  4. the last passage check could not find a piece ("We couldn't find 'Jhon 3:16'") or found it
     too long;
  5. a row that still needs something typed: "Type the catechism.", "Type the quote.", "Type the
     sermon title and speaker.", or, for Next Week's Schedule, "Type at least one name." (only
     names under the template's current roles count).
- An Announcements or Supplications row with no item that has text has no warning. It makes no
  slides.
- A passage field is checked against ESV when it loses the focus. The result belongs to the row
  and the text it was made for: it disappears when the text changes and comes back if the text
  does.

### Make slides button

- Make slides is on only when the service has rows, no run is going, no row shows a warning, and at
  least one row has something to make.
- While a row warns, its tooltip says "Fix the rows marked ⚠ first." When no row warns but nothing
  would be made (only empty Announcements or Supplications rows), it says "Add something to make
  first." The first wins when both apply.
- It is never the default button and no key starts it; only a click, or Space while it has the
  focus.

### Undo in the main window

Outside a text field, undo and redo cover the whole service: add, remove, move, drag and drop, New
service, choosing a hymn, the date, and typing. One run of typing in one field of one row is one
step; it ends when the selected row changes or another field gets the focus. A schedule name typed
and then deleted leaves no step. Undoing New service brings back the rows and their passage
warnings. Hymn saves, deletes, discards and a successful reset clear the undo history.

### Sign-in status and notes

- The bottom bar's sign-in status is a painted dot and a line: green "Signed in with Google", amber
  "No internet connection" while the connection is lost, red "Sign in again needed" after a run
  stopped because sign-in expired, until signing in works again. Amber wins while offline. The dot
  is read as "Signed in", "Offline" or "Sign in needed". It is not a Tab stop. It never shows the
  account's address: the app asks Google only for Slides and Drive access, so it does not know
  the address, and showing it would need another scope and a new consent screen.
- The one note at the left stays on one line, cut with "…" and shown whole in its tooltip.

## Slide types and their editors

The app knows a slide type by its `layoutKind` and `editor` in `slide-types.yaml`, and finds its
template slide by its `tag`. Every type whose layout kind is not `static` or `schedule` has
`hasTitle`: `true` when its slide has a `{Title}` and its row a Title field, `false` when not (the
Opening Passage). Only a `passage` type may be `false`; every other kind always writes a title, so
`false` there stops Make slides like a missing setting. These are the types the shared library defines today:

| Slide type | Layout kind / editor | What the operator types | What the slides show |
|---|---|---|---|
| Opening Passage | `passage` | A passage | No title. The passage, then "—John 8:12" as the last paragraph of the same box, on the last slide. |
| Bible Passage, Monthly Scripture, Bible Verse Memorization, Prayer of Confession | `passage` | A title and a passage | The title on every slide; each chapter ends with its reference line. Prayer of Confession has its own template slide. Bible Verse Memorization (Next Week) is a second Bible Verse Memorization row with its own title. |
| Offering | `passage` | A title (default "Offering") and a passage | As a Bible Passage, on the Offering slide. |
| Call to Worship | `reference-passage` | A passage only | Each chapter's slides are titled with that chapter's reference ("GENESIS 1:1-31"); no reference line. |
| Sunday Service Header, Worship Header | `header` | A title (defaults "Sunday Service", "Worship") | The title, and the service date in `{Text}` ("September 27th, 2026", ordinal raised). |
| Sermon | `sermon` | A sermon title, a speaker and a passage | A Sermon Header slide (title at the template size on as many lines as needed, up to 120 characters, and the speaker; no date), then passage slides titled by reference, as Call to Worship. An empty passage makes no passage slides and is not a warning. |
| Hymn | `hymn` | A hymn from the shared library, lyrics editable | See [Hymn slides](#hymn-slides). |
| Announcements, Supplications | `text-blocks` | A title and a list of items | One item per slide or more. Supplications are numbered by the app (`numberedItems: true`). |
| Catechism | `text-blocks` / `catechism` | A title and one body | The body, continued on more slides when long. The default list has this week's and next week's rows. |
| Spiritual Wisdom | `quote` | A title (default "Spiritual Wisdom and Profound Sayings"), a quote and a source | The quote's paragraphs, then "— source" right aligned on the last slide. An empty source is fine. |
| Chinese Monthly Scripture | `title-only` | A title (default 本月金句) | The title and an empty body; a reminder in the speaker notes to add the Chinese verse picture. The editor says so. |
| Next Week's Schedule | `schedule` | One name per role | The date of the Sunday after the service date, and each name; an empty role shows `layout.yaml`'s `emptyRoleText` ("N/A"). |
| Lord's Prayer, Apostles' Creed, Holy Communion, Doxology, Benediction | `static` | Nothing | The template slides copied as they are. |

### Titles

- A row's title starts as the preset row's title, else the type's `defaultTitle`, else empty. An
  empty title makes no title on the slides. The configuration writes titles in title case.
- Every title is written in capitals on the slides: typed, default, reference, hymn and header
  titles. The app converts the text, because Slides has no all-caps style. Text with no upper case
  (本月金句) is unchanged. The editor shows the title as typed. Body text, dates and speakers keep
  their case.
- Each titled type has a `titleMaxLength` (50 today; 120 for the sermon title), which the editor
  enforces. The hymn counter does not count.
- A title that fits on one line at the `{Title}` box's size is written so. Otherwise it is written
  on 2 lines at the small size: the box's size times the type's `titleSmallScale`, rounded down to a
  whole point.
- A title that would fit on one line at the small size is split into 2 lines by the app: at the first
  space where the top line is at least `titleSplit` (0.7) of the title's width, or at the last space
  when none reaches it. The two lines are one paragraph, so no space is added between them. A
  one-word title stays on one line at the small size.
- A title still too long for 2 lines is cut at the last whole word with "…"; the row is still made.
- The Sermon Header's title is never measured or made smaller.
- Only hymn slides move their text box down for a 2-line title.

### Passages

- The editor shows no fetched passage text, only its warning line: a long passage would fill the
  panel, and the PPT is checked in Google Slides.
- The passage field takes ESV references. Pieces are separated by a semicolon only, and each piece
  is sent to ESV as one query; the app does not parse references itself.
- A `?` button beside the field (a button, so the keyboard reaches it) opens a pop-up of what works
  ("Genesis 1:1-10", "John 3:16, 18", "Psalm 23; Romans 8:28") and what does not (Chinese book
  names, other translations).
- ESV options: verse numbers on; headings, footnotes, passage references, short copyright and
  Selahs off; poetry not indented. Psalm 119's stanza headings are removed.
- Each verse is one paragraph with its line breaks removed, with a gap between verses. Verse numbers
  are superscript. The first word of every verse and every wrapped line start at the same place:
  the larger of `verseTextStart` and the row's widest verse number plus `verseNumberGap` spaces
  (`wideVerseNumberGap` when the row has a 3-digit verse), using Slides' own hanging indent.
- Each piece starts a new slide, and so does each new chapter within a piece.
- The reference line ("—Romans 8:13–14", en dash) follows a chapter's last verse in the same box,
  right aligned and `referenceRightIndent` from the right edge, on that chapter's last slide only.
  It always gives chapter and verses: "—Psalm 1:1–6" for a whole chapter, chapter:verse for one
  verse, and ESV's own list form for a piece that is not continuous ("—John 3:16, 18"). A blank line
  takes the place of the verse gap above it when the slide has room; this never changes the slide
  count.
- Reference titles use a hyphen ("GENESIS 1:30-31"); reference lines use an en dash.
- A verse that does not fit starts the next slide. A verse is split only when it alone is taller
  than a slide, at a line. A chapter's last verse is split at a line when needed so that the
  reference line never stands alone on a slide.
- Row problems, each keeping the run from making a PPT. A reference ESV can't find and a passage
  that is too long also show on the row as soon as the field loses the focus; the others show in
  the progress dialog when Make slides runs:
  - a reference ESV cannot find: "We couldn't find '…'";
  - a passage over ESV's limit (500 verses or half a book, or a whole book asked for by name):
    "This passage is too long for one request. Choose a shorter passage.";
  - verses the ESV leaves out entirely ("Matthew 18:11"): "The ESV leaves out '…'. Choose another
    verse.";
  - a piece that runs from one book into the next: "A passage can't run from one book into the
    next. Split it with ';' …";
  - ESV's rate limit: "Too many passages were asked for just now. Wait a minute and try again."
- The app does not count ESV's limits (5,000 queries a day, 1,000 an hour, 60 a minute) itself; it
  reports ESV's answer.

### Hymn slides

- A hymn shows its blocks in file order, which is the sung order. A repeated chorus is written out
  again in the file. Repeats are never collapsed and blocks are never merged.
- Blocks sharing a slide are separated by a gap. A block that does not fit moves to the next slide;
  a block taller than a slide is split evenly.
- A line too wide for the box is split at a comma, semicolon, exclamation mark or full stop between
  `hymnSplitFrom` and `hymnSplitTo` of its length (0.4 and 0.8), otherwise at the space nearest the
  middle. A line that fits stays whole, and nothing is left to soft-wrap.
- A hymn on several slides shows "TITLE (n/N)" on each; a one-slide hymn shows the bare title.
  The title is measured with the hymn's own widest counter ("(5/5)" for five slides, none for
  one), so every slide of a hymn has the same title layout, and the counter ends the second line. A
  2-line title moves the top of `{Text}` down by one title line.
- Each hymn gets one random background from the `autoppt:hymn-background` pool, used on all its
  slides. No background repeats in a service until the pool is used up.
- No CCLI numbers, copyright lines or credits appear on hymn slides.

### Text items: Announcements, Supplications, Catechism, Spiritual Wisdom

- Text is stored as CommonMark. Each item is a plain text box that shows the marks. The buttons
  write them: Bold (`**`), Italic (`*`), Bullet list (`- `), Numbered list (`1. `, renumbered as
  items change) and Link (`[words](address)`, with a "Web address" dialog). Underline is not
  offered. Pasted text goes in as it is.
- A single Enter is a new line within the paragraph; a blank line starts a new paragraph.
- Text the slides cannot show (a table, unpaired `**`) goes on the slide as plain text, and the
  editor warns "Some of this can't be shown on the slides and will appear as plain text." Parts
  with no words or horizontal lines give "Some of this won't show on the slides." Make slides shows
  no such warning.
- Announcements and Supplications have + Add item, and Up, Down and Remove on each item. "Edit
  all…" opens "Edit all items" (480 by 360): the row's items with a blank line between them. Done
  splits the box at blank lines (lines that are empty or hold only any kind of space), trims each
  part, drops empty parts and replaces the whole list as one undo step. Done with the box as it
  opened changes nothing; an empty box removes every item.
- An item has text only when it shows something on a slide. Spaces of any kind, invisible
  characters, emphasis marks with no words, `---`, a lone `>` or `#`, or a link with no words have
  no text. Such an item makes no slide, takes no number and is not counted in the row's "(n)". The
  editor keeps it as typed.
- Each item starts its own slide and never shares one. A long item continues on more slides with
  the row's title, split between whole paragraphs (a list item counts as a paragraph). Only a
  paragraph taller than a slide is split, at sentence boundaries (Java's English sentence breaker)
  into the fewest even parts, and a sentence taller than a slide at a word.
- The app numbers Supplications 1, 2, 3 across the row. A number the operator typed at the start of
  an item ("1." or "1)") is replaced. Before a list, the number is on its own line on the same
  slide as the list; before a quote, heading or code it shares the first line.
- Bullets use Slides' own bullets, with an indent of the bullet's width plus one space per level.
  Numbered lists are written as plain-text numbers with a hanging indent, because Slides restarts
  numbering in each box. Each item keeps the number written before it (3, 5, 7 stays so), except
  that a list whose numbers are all the same counts up from it (1, 1, 1 gives 1, 2, 3). Numbering
  carries on across slides.
- A Catechism body or a quote that shows nothing (only `****` or `---`) counts as empty.
- Very long words, emoji, combining marks and right-to-left text do not break the layout. A word
  too wide for a line is broken inside the word, but never inside one visible letter (an accented
  letter or a joined emoji stays whole).
- Nothing typed here is stored centrally, and Google Sheets is not used.

### Next Week's Schedule

- The editor has one plain text field per role placeholder in the template, labelled with the
  template's left-column text. A new role in the template becomes a new field with no code change.
- The roles load when the main window opens. A failed load is silent and retried when the row
  opens; a failure there shows "Couldn't get the roles from the slide template." with Try again.
- The date is the service date plus 7 days, in the header date form.
- Values replace the placeholder text and keep the cell's formatting.

### Balancing slides

For one passage chapter, one hymn or one text item, the app uses the fewest slides that fit. Among
the ways to cut the whole verses, blocks or paragraphs into that many slides, it picks the one with
the smallest sum of squared line counts, and on a tie the one with fuller earlier slides (22 lines
on 3 slides give 8, 7, 7). The aim is slides within 2 lines of each other; this is a soft rule. A
reference or source line never starts a slide on its own. Text is measured with TeX Gyre Adventor
standing in for Century Gothic; `docs/layout-calibration.md` covers the values.

## Hymns: search, add, edit and share

### Choosing and editing

- "Choose a hymn" is an editable drop-down that filters by title, other titles and first line,
  ignoring case. Opening it without typing shows every hymn.
- Choosing a hymn fills the lyrics box with the shared version. The lyrics box holds the blocks in
  sung order, a blank line between them ("Leave a blank line between parts.").
- Editing the lyrics applies to this service at once, shared or not. The row then shows "● Unsaved
  changes". A row keeps at most one local edit and the version it was based on. The edit is saved
  with the service and survives closing the app. New service drops it.
- Choosing another hymn, or New hymn, over unsaved changes asks first ("Choose another hymn?").
- A row whose hymn was deleted from the shared library keeps its lyrics for this service and says
  "This hymn is no longer in the shared library. Its lyrics are kept for this service."
- Make slides does not need a hymn to be saved for everyone first.
- With no hymns at all, the editor says "No hymns yet. Open Settings and choose Check for updates,
  or choose ⊕ to add one."

### New hymn

- The ⊕ button beside the drop-down opens "New hymn": a title (at most the hymn type's
  `titleMaxLength`) and one box for the pasted lyrics, split into blocks at blank lines, each line
  kept as written. Add hymn stays off until both are typed.
- The new hymn lives in the row until it is saved for everyone. Its id is made at each save: the
  title with accents removed, lower case, runs of other characters turned into one hyphen
  (`love-incarnate`). When that id exists, ignoring case, `-2`, `-3` and so on is added. A title
  with no usable letters (a Chinese title) gets `hymn-` and six random letters and digits.

### Sharing through the shared library

- **Save for everyone**, **Discard my changes** and **Delete for everyone** each ask first, naming
  the hymn and the effect. Cancel is the default and Escape cancels.
- While a save or delete runs, the line under the buttons says "Saving for everyone…" or
  "Deleting for everyone…", and the buttons and lyrics box are off. Success shows "✔ Saved for
  everyone." or "✔ Deleted for everyone.".
- Save writes the hymn with `updated` (today) and `updatedBy` (the name from Settings), keeping the
  file's other fields. The shared library records "Update hymn: <title> (by <name>)", "Add hymn:
  …" or "Delete hymn: …"; only the developer sees these.
- The first save wins. A save or delete is sent against the version the edit was based on (or the
  version on screen), never the one in the cache now. If someone else changed the hymn first, it is
  refused with a "Hymn not saved" or "Hymn not deleted" dialog whose default is Check for updates.
  The typed text always stays in the row. Nothing is retried.
- A save that timed out (30 seconds) may still have reached the shared library. The next save is
  then refused; after Check for updates the newer version is the operator's own text, and Use my
  text on the newer version clears the edit, because equal lyrics leave nothing to save.
- After Check for updates brings a newer version of a hymn the row has edited, the row shows "⚠ A
  newer shared version is available", the newer lyrics read only, and **Use my text on the newer
  version**, which keeps the typed text and bases it on the newer version so the next save replaces
  it on purpose.
- Delete for everyone is off for a new hymn, a hymn gone from the library, and while the newer-
  version badge shows. Deleting cannot be undone in the app; the developer can restore a hymn from
  the shared library's history. A service already using a deleted hymn keeps its lyrics.
- Discard my changes drops the local edit with no call to the shared library. For a new hymn it
  removes the hymn from the row.
- Users cannot restore older versions, and concurrent edits are never merged.

### Check for updates

- The shared library refreshes at each start (not during the wizard) and with Check for updates in
  Settings. The button is off while a check runs, and the result shows next to it: "✔ Hymns are up
  to date.", the newer-version note, the new-setup-file message, "The internet connection was
  lost" or "Couldn't check for hymn updates".
- The check runs for the main window, so closing Settings does not stop it. Each time Settings
  opens, the result line is empty, or says "Checking for updates…" while a check still runs; a
  result shows only if the check ends while that Settings window is open. When the full download
  is needed, its progress shows over Settings while Settings is open, otherwise over the main
  window.
- A check that works clears the bottom bar's "Couldn't check for hymn updates" note.
- Hymn rows with no local edit follow the new shared versions. A local edit is kept.

### Hymn files

- One Markdown file per hymn under `hymns/`, with front matter (`schemaVersion`, `id`, `title`,
  `language`, and optional `aliases`, `updated` and `updatedBy`) and the lyrics as blocks separated by
  blank lines, with no block headers. Files are read as UTF-8 with a byte-order mark and CRLF
  allowed.
- The library is sized for up to 500 hymns.

## Make slides

### The run

A run either makes the whole PPT or makes none. The steps:

1. Check that the operator can read the template, and read it. A template that is not shared shows
   "Ask the developer to share the slide template with your Google account and allow copying."
2. Make a Problem of every row that cannot be made: a slide type gone or without a `name`, no hymn,
   an empty passage (not the Sermon), or anything the row warnings ask for, with the same words.
3. Check every setting the service's slide types need, and `pptName`, once.
4. Check every row in list order: fetch its passage and lay it out. Every row is checked, so all
   problems show at once. If any row is a Problem, the others show Skipped and no PPT is made:
   "No slides were made. Fix the rows marked Problem, then choose Make slides again."
5. Copy the template into the operator's Drive, named from `pptName` (today
   "Sunday Worship {date}", the service date as yyyy-MM-dd), and mark the copy as in progress.
6. Clear the speaker notes of every slide once, so no made slide carries a tag.
7. Duplicate each row's template slide for each slide it needs, in list order, fill placeholders
   and styles in batches, and write the Chinese reminder into its notes.
8. Delete every original template slide, put the slides in order, and mark the copy as finished.
9. Clean up (below), then open the PPT in the default browser.

Nothing is written in Drive before every row has a plan. A run that finds nothing to make (only
empty Announcements or Supplications rows) makes no PPT, touches nothing in Drive, shows every row
Done and says "Nothing to make: every row is empty." with no link.

### The progress dialog

- Opens over the main window when the run starts, titled "Making your slides...". Each row shows a
  state, the slide type's name and its main setting, laid out as in the slide list. States: Waiting
  (no symbol), ⟳ In progress (from when work on the row begins), Done, Problem (with its reason on
  its own line) and – Skipped.
- The count is "n of N rows finished".
- Messages sit under the progress bar with their icons and a hanging indent.
- After a finished run: Open in browser and Copy link ("Link copied"), plus the clean-up lines.
  Close is the default; Escape closes only after the run.
- Only a finished run gives a link. There is never a link to an incomplete PPT.

### Stops and errors

- Any failure after the copy stops the run at once. The rows not done show Skipped, and the first
  line is "The run stopped: …". The message is "Couldn't make the slides. Try again. If it keeps
  happening, contact the developer." with Try again, except:
  - a lost connection: "The internet connection was lost" with the connection cover;
  - an expired sign-in: "Please sign in with Google again." with Sign in again;
  - a full Drive: "Your Google Drive is full";
- Failures before the copy (connection, sign-in, a refused key or Google client, an unreadable
  template, a failed copy) stop the run with their own message and no PPT; a refused key or client
  says "Ask the developer for a new setup file." with Try again.
- After a stop after the copy, the copy is moved to the Drive Trash ("The unfinished PPT was moved
  to the Trash."), never deleted for good. After a lost connection, or when the Trash fails, it is
  left in Drive marked in progress and nothing extra is said.
- On a rate limit (429) or server error (5xx) while clearing notes or writing a row, the app retries
  once after the server's wait hint (at most 5 seconds) or 2 seconds. The template copy is never
  retried. A retried row write that finds its slide ids already there stops the run.
- Try again closes the dialog and runs Make slides again with the service as it is now. If a row
  now warns, no run starts.

### Clean-up after a finished run

- Every file of the operator's still marked in progress is moved to the Trash. No file id is kept
  on the computer, so this works after local files are lost.
- With "Delete last week's slides when I make new ones" on (the default), the most recent earlier
  PPT made by the app and owned by the operator, other than the one just made, is moved to the
  Trash: "Last week's slides ('…') were moved to the Trash. You can restore them from there for 30
  days."
- Old PPTs are found by the app's file property, not by name. Files shared by others are never
  touched. A stopped run moves nothing, and a half-built PPT is never taken for last week's.
- Clean-up failures are lines in the summary and never change the run's outcome. Nothing in
  clean-up is retried.

### Size and speed

The app handles a PPT of up to 100 slides. About 2 minutes for 60 slides and 3.5 minutes for 100
on a home connection are reference values, not targets. Progress is always visible.

## Settings

Settings is a modal dialog from the bottom bar. Close is the default; Escape and the close button
close it.

| Control | Behaviour |
|---|---|
| Delete last week's slides when I make new ones | On by default. |
| Your name | Saved when Settings closes; later hymn saves use it. Has its own undo. |
| Theme: Light or Dark | Applies to every window at once and is saved. The start-up screen and the wizard use it from the next launch. |
| Check for updates | See [Check for updates](#check-for-updates). |
| Reset all local hymn edits | Asks "Replace every hymn on this computer with the shared version? Changes you haven't saved for everyone will be lost." (Cancel is the default). Then downloads the whole library into a temporary copy under a blocking progress dialog. Only when every hymn has arrived does it replace the local copy and drop every local edit and unsaved new hymn in the service. On failure the service and its edits are kept: "Couldn't reset the hymns. Nothing was changed." A disk failure part way through replacing the local copy leaves it counted as not complete, so the next start runs the full download. It never changes the shared library. |
| Replace setup file | A file chooser, then the step 1 checks; the result shows in its own dialog. |
| Sign out of Google | Removes the refresh token, then opens the sign-in step at once. |
| "AutoPPT x.y.z" | The app version, also on the start-up screen and in the support details. |

## Sign-in

- Google sign-in uses the system browser and a loopback redirect. The refresh token is stored in
  `secrets.json`.
- The operator must grant both Slides and Drive access. If one was unticked, nothing is saved and
  the step says "Please allow all the requested access and sign in again."
- A Google client that the token endpoint refuses (any 401, or `invalid_client`, `unauthorized_client` or `deleted_client`, at sign-in or later) shows "This setup
  file doesn't work with Google sign-in. Ask the developer for a new setup file." Because Google
  shows a bad client only as a page in the browser, a cancelled wait says "If Google showed an
  error, ask the developer for a new setup file."
- When a run stops because sign-in expired, the progress dialog offers Sign in again. It opens the
  sign-in-again step: wizard step 3 alone, with the keys and name kept. Next returns to the main
  window. Closing it quits the app.
- The app is an unverified Google app, which allows up to 100 users.

## New-version screen

- During "Checking for updates…" the app asks the public latest-release address of AutoPPT's own
  releases, with no key. Only the latest published release counts; drafts and pre-releases do not.
  "Newer" means a higher major.minor.patch.
- When a newer release has a zip for this computer, the start-up screen shows "A new version of
  AutoPPT is available (x.y.z)" with Download and Continue. Continue is the default, and Escape
  means Continue.
- Download opens this computer's zip in the browser and keeps the screen open with "The new version
  is downloading in your web browser. To update, quit AutoPPT and follow README.txt in the new
  download." Continue carries on with start-up.
- A failed or slow check, a version that is not newer, or a release with no zip for this computer
  shows nothing. The app never downloads or replaces itself.

## Closing and quitting

- Closing the main window, Cmd+Q, Quit on the connection cover and closing the sign-in-again step
  all go through the same closing steps: the final service save, then the settings with the
  window's size and position, then quit.
- During a run, quitting first asks "Slides are being made. Quit anyway?" with Keep making slides
  (the default; Escape keeps going) and Quit anyway. Quit anyway saves as usual and stops the run;
  a copy already made stays in Drive marked in progress for the next finished run to move to the
  Trash. Last week's PPT is not touched.
- Closing the start-up screen or a wizard step quits the app.

## Errors, logs and support details

- Problems with what the operator typed show on the row before Make slides. Problems found by a run
  show in the progress dialog.
- Other runtime problems (the first failed save, an unexpected failure of background work) open the
  error dialog "Something went wrong" with a plain summary, what to try, Copy details for support,
  Open log folder and OK.
- Each key failure has one message: an ESV key or shared-library token refused (401 or 403, or a 404 from the shared library's listing, archive or token check) gives
  "Ask the developer for a new setup file."; an expired Google sign-in asks to sign in again; a
  refused Google client gives "Ask the developer for a new setup file.".
- A local rolling log in `logs/`: `autoppt.log` and up to 4 older files of at most 1 MB each. The
  app logs at INFO, or DEBUG when the `autoppt.log.level` property or `AUTOPPT_LOG_LEVEL` says so.
  Nothing is printed to a console and nothing is sent anywhere. No heap or core dumps are written on
  a crash.
- "Copy details for support" copies: "AutoPPT x.y.z", the operating system and version, the Java
  version, the error code, the exception class name, and the affected row by its name and main
  setting ("Hymn (Love Incarnate)"), with the passage as typed and the reference ESV returned. It
  never holds an exception message, a stack trace, passage text or a secret.

## Developer tools

These run from Gradle on the developer's computer and are never in the operators' app.

### Check template

`./gradlew :app:checkTemplate -PtemplateId=<id>` compares a template with the configuration and
reports every problem in one run. It uses the app's saved sign-in ("Open AutoPPT and sign in
first.") and changes nothing. Without `-PdevConfigDir` it compares with this computer's copy of
the shared library as last synced and downloads nothing, so after pushing a configuration change,
open AutoPPT or choose Check for updates first. It fails when:

- a tag a slide type uses is on no slide, or is on more than one slide (except the hymn-background
  pool), or is repeated in one slide's notes;
- there is no hymn background;
- a tagged slide lacks a placeholder its layout kind needs, or the template does not give a
  placeholder's box size or font;
- a hymn background's `{Title}` box is not anchored at the top (an unset alignment counts as top),
  because a 2-line title must grow down into the room the layout keeps for it;
- a font used in a placeholder box has no measurement font in `fonts.yaml`, or the measurement font
  is not one the app bundles (fonts in fixed static text are not checked);
- a setting is missing or a layout kind is unknown;
- viewers of the template cannot copy it.

An `autoppt:` tag that no slide type uses is a heads-up only and never fails the check.

Template changes are made on a copy. Once the check passes, the copy's id replaces the old one in
`app.yaml`. Every template version is kept in one Drive folder shared as Viewer with every
operator, with copying allowed, because a Drive copy does not carry its original's sharing.

Template slides are found by the tag in their speaker notes, so slides can be moved with no code
change. The template carries `{Title}`, `{Text}`, `{Date}` on the schedule slide and the schedule role placeholders; there is no
`{Reference}` placeholder. Placeholder boxes use Century Gothic only, measured with TeX Gyre
Adventor, the only bundled font, whose licence ships beside it.

### Local configuration folder

The system property `autoppt.dev.configDir` (or `-PdevConfigDir=` for Check template) points the
app at a local `AutoPPTData` configuration folder instead of the cached shared library, for
calibration. See `docs/layout-calibration.md`.

## Packaging and updating

- Each release is three zips, one per computer: `AutoPPT-<version>-windows-x64.zip`,
  `-macos-arm64.zip` and `-macos-x64.zip`. Each holds one `AutoPPT` folder with a self-contained app
  image (a bundled Java runtime) and a `README.txt` for that computer. There is no installer, no
  `.msi` and no `.dmg`.
- The Mac app carries only the free ad-hoc signature, which Apple Silicon needs to open an app.
  There is no paid code signing, so operators see a first-open warning.
- Each `README.txt` tells the operator how to put the app in place, how to pass the first-open
  warning (Windows: "More info", then "Run anyway"; macOS: "Done", then Privacy & Security, then
  "Open Anyway"), and how to update by replacing the folder or app. Settings and the service are
  kept.
- Releases are tagged `vMAJOR.MINOR.PATCH`, matching `version=` in `gradle.properties`. The release
  workflow makes a draft only. The developer checks each zip and publishes by hand, so operators see
  the new-version screen only after the check. `docs/release-checklist.md` has the steps.
- The app updates only when the operator downloads and replaces it.

## Out of scope

- Presenting, previewing or editing slides in the app.
- Generating the Chinese verse or pinyin picture.
- Creating or editing slide types, presets or the template in the app.
- Built-out Chinese support and a language selector.
- More than one saved service, or copying from earlier services or PPTs.
- An order or preset choice in the main window.
- Restoring older hymn versions, merging concurrent hymn edits, and undoing a delete in the app.
- Schedule name suggestions.
- An offline mode.
- Remote logging, telemetry and cloud hosting.
- Google Sheets input.
- An installer, paid code signing, and any automatic download or replacement of the app.
- Full screen-reader support.
- Linux.
