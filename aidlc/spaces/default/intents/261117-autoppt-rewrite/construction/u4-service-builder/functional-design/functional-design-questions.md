# Functional Design Questions: u4-service-builder

Unit U4 (kind `ui`) builds the service and its rows (`ServiceBuilder`, `ServiceStore`), the main window, the progress dialog, the error dialog and Settings, the editors for each slide type with a read-only hymn picker (`SlideEditors`), the full Make slides run with its clean-up (`MakeSlidesRun`, `SlidesCleaner`), and `ErrorModel` (unit-of-work.md U4). The questions below ask only what the documents leave open. Q1 to Q5 are about what the operator sees; Q6 to Q8 are about the saved service.

## Carried forward (not asked)

These are settled in requirements.md, the Refined Mockups, the U3 plan's Decisions (Q1 to Q22), team.md and project.md, and the design follows them:

- Every setting is required only where it is used, with no hidden or code fallbacks (FR13.3a); Make slides checks them first (U3's settings check).
- Hymns are plain blocks separated by blank lines, with no labels and no arrangement (U3 Q6). U4's picker is read-only; editing and saving are U5's.
- A hymn row hands the run the `Hymn` itself, with any local edit applied, resolved by `ServiceBuilder` (U3 Q10).
- Text blocks split at paragraphs first (U3 Q7); every Enter is a new line and a blank line starts a paragraph (U3 Q9); the text block and quote editors warn about formatting the slides can't show while the user types, and Make slides shows no warning (U3 Q8 B).
- Make slides is all or nothing: every row is checked first, a row that can't be made is Problem, the rows that checked out fine are Skipped, and no PPT is made (FR12.3, U3 Q11). A row is In progress from when work on it begins (U3 Q14). The Chinese Monthly Scripture row of a finished run is To do in Google Slides with its slide number, which U4 only shows (U3 Q12).
- Slide types and tags are as U3 Q18 and Q19 set them, with Prayer of Confession on `autoppt:title-text 5`; values that may differ per slide type live on the slide type.
- The reference is checked when the passage field loses focus and again at Make slides (interaction-spec.md, Passage field).
- Plain words only on screen (no "GitHub", "repo", "commit", "API" or "token"), and the output is called "PPT" or "slides", never "deck".
- Happy path first, simple code, and user input as simple as plain pasting.

Where the Refined Mockups still show the rule from before "all or nothing" (M2a "A row that cannot be made is left out of the run", M4b's finished PPT with a Problem row) or the order choice (M2b "Choose an order above"), or a stack trace in the support details (M5), the requirements win (FR12.3, FR3.3, FR15.3). Q5 asks only the wording that this leaves open.

## Q1. [Designer] How does the text editor show formatting?

Announcements, Supplications, Catechism and Spiritual Wisdom share one editor with Bold, Italic, Bullet list, Numbered list and Link buttons, and the text is saved as Markdown (CommonMark) (FR9.1, FR9.2). The mockups (M3f to M3h) show the buttons but not what the text looks like while the user types, and design-system-mapping.md says only "a toolbar of toggle buttons and a text area". Which kind of box should it be?

A. A plain text box that shows the markers. Bold puts `**` around the selected words, Italic puts `*`, Bullet list starts each selected line with `- `, Numbered list starts them with `1. `, `2. `, `3. `, and Link asks for the web address and writes `[words](address)`. Pasted text goes in exactly as it is. The warning about things the slides can't show sits under the box. (Recommended: pasting stays plain pasting, the box holds exactly what is saved, and it is the least code.)
B. A styled box: bold looks bold and lists look like lists, with the markers hidden, and the app turns it into Markdown when it saves. Pasting from an email or Word keeps only bold, italic, lists and links. Nicer to read, but much more code and more ways for pasted text to come out wrong.
C. As A, plus a small read-only preview under the box that shows the styled result.
X. Other (please specify)

[Answer]: A

## Q2. [Designer] Does the passage field show the passage text?

The design document (F1, the settings table) says a Bible Passage row "shows the passage text from the ESV API, or a plain error". The approved mockups (M3a to M3c) show only the field, the `?` button and an error line under it. The reference is already fetched when the field loses focus, and passage text may be kept in memory only, never on disk (FR5.11). Should the editor show the text it fetched?

A. Yes: after each check, the passage text shows read-only under the field, one line per verse with its number, so the operator can see it is the right passage; an error shows in its place. (Recommended: the check already fetches the text, so it costs one read-only box, and a wrong reference is caught before Make slides.)
B. No: only the error line, as the mockups show.
X. Other (please specify)

[Answer]: B (no need, it only blots the UI, we sometimes pull very long passages)

## Q3. [Designer] Which actions ask before they clear typed work?

"New service" clears every row's settings and starts again from the default slide list (FR3.3), and Remove takes a row out of the service (FR3.5). The documents give neither one a confirmation, and there is no undo. The hymn actions already ask first, with Cancel as the default button (FR7.2).

A. New service asks "Start a new service? Everything typed in this service will be cleared." with Cancel as the default button and Escape cancelling. Remove acts at once, with no question. (Recommended: New service is the one click that can wipe a whole service; asking on every Remove would slow normal editing.)
B. Both ask: New service as in A, and Remove when the row has something typed in it.
C. Neither asks.
X. Other (please specify)

[Answer]: A

## Q4. [Designer] What happens when the saved service's date has passed?

The app reopens the service as it was left (AC3.4.1), and only New service starts a fresh one (FR3.3). So an operator who opens the app the next week finds last week's date, which goes into the header slides and next week's schedule (FR4.3, FR10.2).

A. Keep the saved date, and show a line under it: "This date has passed. Choose New service to start this week's service, or change the date." (Recommended: nothing changes behind the operator's back, and an old date is hard to miss.)
B. Keep the saved date and say nothing.
C. Move the date to the coming Sunday by itself, keeping the rows as they are.
X. Other (please specify)

[Answer]: A

## Q5. [Designer] What does the progress dialog say when a row has a problem and no PPT is made?

With all or nothing, a row that can't be made (for example "We couldn't find 'Jhon 3:16'") shows Problem, the other rows show Skipped, and no PPT is made (FR12.3, U3 Q11). The mockup M4b was drawn for the older rule and says "Last week's slides were kept, because a row had a problem", which no longer fits: nothing was made, so last week's PPT is not touched.

A. A first line "⚠ No slides were made. Fix the rows marked Problem, then choose Make slides again.", in the same layout as a stopped run (M4c): Open in browser and Copy link off, Close on and the default button, and nothing said about last week's slides. (Recommended: it says what happened and what to do next, in the layout the operator already knows.)
B. As A, with a second line "Last week's slides were kept."
X. Other (please specify)

[Answer]: A

## Q6. [Developer] What does a hymn row keep in the service file?

A hymn row hands the run the hymn itself (U3 Q10), and when a hymn is deleted "a service row already using the hymn keeps its lyrics" (FR7.7). U4's picker is read-only, but a hymn can still disappear from this computer when someone else deletes it and the library refreshes at start-up or on Check for updates. A row nobody edited should follow the shared version (only a local edit keeps its own text, FR7.8, and local edits come with U5).

A. The row keeps the hymn's id and a copy of its title and lyrics as last seen. While the shared hymn is there, the row uses the shared version and refreshes its copy; when the hymn is gone, the row uses its copy, and the right panel says "This hymn is no longer in the shared library. Its lyrics are kept for this service." (Recommended: it meets FR7.7 now, and U5's local edit fits beside it.)
B. The row keeps only the hymn's id; a hymn that is gone makes the row warn "Choose a hymn". Less to save, but the row loses its lyrics, which FR7.7 rules out.
X. Other (please specify)

[Answer]: A

## Q7. [Developer] What happens when the saved service can't be read as it was saved?

The service file is written safely, a temporary file then a rename (NFR11), but it can still be unreadable (damaged, or edited by hand), and a row can name a slide type that the developer later took out of `slide-types.yaml`. For the default slide list, contract C7 already says an unknown type is skipped and reported.

A. An unreadable file is kept as `service.json.bad` (replacing an older one), a new service starts from the default slide list, and the app says once "Your saved service couldn't be opened, so a new one was started." A row with a slide type that is gone stays in the list with "⚠ This slide type is no longer available. Remove this row.", and is a Problem at Make slides; nothing typed in it is lost. (Recommended: the operator's text is never thrown away silently, and the app always opens.)
B. As A, but rows whose slide type is gone are dropped when the service opens, with one message that names them.
C. An unreadable file stops start-up with the error dialog until the file is removed.
X. Other (please specify)

[Answer]: A

## Q8. [Developer] What happens when the service can't be saved?

The service saves itself on every change (FR3.7). When the disk is full or the folder can't be written, the previous good file survives and "a clear message" is shown (NFR11), but the documents don't say how often, and a save happens on every change.

A. The first failed save opens the error dialog once: "Your changes couldn't be saved on this computer. Check that the disk has free space. What you typed stays in the window." After that, a line in the bottom bar says "⚠ Changes not saved", each change tries again, and the line goes away at the next save that works. (Recommended: one clear message, no dialog on every key press, and the operator can see the state until it is fixed.)
B. The error dialog on every failed save.
C. Only the line in the bottom bar, with no dialog.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 A: the text editor is a plain text box that shows the Markdown markers; the buttons insert them, pasted text goes in as it is, and the warning about formatting the slides can't show sits under the box.
- Q2 B: the passage field shows no passage text, only the error line under the field; the reference is still checked when the field loses focus and again at Make slides (David: "no need, it only blots the UI, we sometimes pull very long passages").
- Q3 A: New service asks "Start a new service? Everything typed in this service will be cleared." with Cancel as the default button and Escape cancelling; Remove acts at once.
- Q4 A: a saved date that has passed is kept, with the line "This date has passed. Choose New service to start this week's service, or change the date."
- Q5 A: when a row is a Problem and no PPT is made, the progress dialog's first line is "⚠ No slides were made. Fix the rows marked Problem, then choose Make slides again.", in the stopped-run layout (Open in browser and Copy link off, Close on and default), with nothing said about last week's slides.
- Q6 A: a hymn row keeps the hymn's id and a copy of its title and lyrics as last seen; it uses the shared version while it exists and refreshes the copy, and uses the copy when the hymn is gone, with "This hymn is no longer in the shared library. Its lyrics are kept for this service."
- Q7 A: an unreadable service file is kept as `service.json.bad`, a new service starts from the default slide list, and the app says once "Your saved service couldn't be opened, so a new one was started."; a row whose slide type is gone stays with "⚠ This slide type is no longer available. Remove this row." and is a Problem at Make slides.
- Q8 A: the first failed save opens the error dialog once ("Your changes couldn't be saved on this computer. Check that the disk has free space. What you typed stays in the window."), then a bottom-bar line "⚠ Changes not saved" stays, each change tries again, and the line goes at the next save that works.
- Q9 A: a new required setting `numberedItems` on every text-blocks slide type in `slide-types.yaml` (true for Supplications, false for Announcements and Catechism); when true, the app numbers the items 1, 2, 3 in item order, an item's later paragraphs and lines stay under its number, and those boxes have no Numbered list button. David adds the setting to AutoPPTData.
- Q10 A: a required `name` on every slide type in `slide-types.yaml`, shown in the slide list and "+ Add slide"; a type without one is left out of "+ Add slide", and its rows are a Problem at Make slides with "A setting is missing from the shared library. Ask the developer.", the log naming the file, the type and the key. David adds the names to AutoPPTData.
- Q11 A: Call to Worship and Sermon Passage become two slide types, `call-to-worship` and `sermon-passage` (layout kind and editor `reference-passage`), each its own entry in "+ Add slide"; the `reference-titled-passage` type and the "Name in the slide list" field go away, and a saved row of the old type stays as a row whose type is gone until it is removed. David changes `slide-types.yaml` and `presets/normal.yaml` in AutoPPTData.
- Q12 A: a new editor value `sermon-header` for the Sermon Header (title and speaker, no date); the editor shows the Speaker field for it, and U4's Code Generation changes U3's layout to write the speaker for that editor instead of by the tag. David changes the Sermon Header's `editor` in AutoPPTData.
- Q12 follow-up (accepted at the summary, "Accept it"): U4's Code Generation also moves U3's `Titles` and `SettingsCheck` from the `autoppt:title-text 13` tag to the `sermon-header` editor, so all three find the Sermon Header the same way; that tag is used only by the Sermon Header.
- Q13 X: a Catechism row holds exactly one catechism, so the Catechism slide type gets its own editor, `editor: catechism`: a title and one Body box with the usual formatting buttons, no "+ Add item"; its layout is unchanged (`layoutKind: text-blocks`), it needs no `numberedItems` (that setting is required only on types whose editor is `text-blocks`), and the default slide list keeps its two Catechism rows, this week and next week, each with its own title and body (David: "There's only 1 catechism per Catechism slide instance, never more than 1. However do note that we have current week Catechism and next week Catechism, each showing an unique Catechism"). David changes the Catechism's `editor` in AutoPPTData.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct

## Q9. [Developer] How are Supplications numbered? (follow-up from the first review, R-03)

FR9.3 says supplications are numbered items whose numbers carry on across slides, and the editor keeps one box per item. The draft numbered them in the app by spotting the slide-type key `supplications`. The review found that this puts behaviour that differs per slide type in code, against the rule that per-slide-type values live on the slide type. It also left open how an item with a second paragraph is written.

A. A new setting on each text-block slide type in `slide-types.yaml`, `numberedItems`, required on every `text-blocks` type and nowhere else: `true` for Supplications, `false` for Announcements and Catechism. When it is `true`, the app numbers the items 1, 2, 3 in item order, an item's later paragraphs and lines stay under its number, and the Numbered list button is not shown in those boxes. You add the setting to AutoPPTData. (Recommended: it lives on the slide type like the other per-type values, and operators type no numbers.)
B. As A, but the app spots the key `supplications` in code, with no new setting.
C. The app does not number them: the operator presses Numbered list in each item, and because every item then starts with "1.", U3's rule counts them up 1, 2, 3 across slides.
X. Other (please specify)

[Answer]: A

## Q10. [Developer] Where does each slide type's name come from? (follow-up from the first review, R-04)

The slide list and "+ Add slide" show each slide type by name ("Opening Passage", "Next Week's Schedule"). `slide-types.yaml` has no name field. The draft kept the names in the app's text file and showed the bare key (`next-week-schedule`) for a type with no name, which the review found is a hidden fallback and puts an internal word on screen.

A. A required `name` on every slide type in `slide-types.yaml` (for example `name: "Opening Passage"`), next to its `defaultTitle`. A type without one is a missing setting: it is left out of "+ Add slide", its rows are a Problem at Make slides with "A setting is missing from the shared library. Ask the developer.", and the log names the file, the type and the key. You add the names to AutoPPTData. (Recommended: a new slide type needs no new app version, and `defaultTitle`, also shown on screen, already lives there.)
B. A required entry for each key in the app's text file. A type without one is treated the same way as in A. A new slide type then also needs a new app version.
X. Other (please specify)

[Answer]: A

## Q11. [Designer] How do Call to Worship and Sermon Passage appear in "+ Add slide"? (follow-up from the first review, R-08)

AC4.1.1 lists "the reference-titled passage rows Call to Worship and Sermon Passage" among what "+ Add slide" offers. Today both are one slide type, `reference-titled-passage`, and the default slide list gives each its name in the list. The draft offered one menu entry, "Call to Worship or Sermon Passage", with a "Name in the slide list" field.

A. Two slide types in `slide-types.yaml`, `call-to-worship` and `sermon-passage`, each with layout kind and editor `reference-passage` and its own name; the default slide list names them, and the `reference-titled-passage` type and the "Name in the slide list" field go away. A saved service row of the old type stays as a row whose type is gone (Q7 A) until it is removed. You change `slide-types.yaml` and `presets/normal.yaml` in AutoPPTData. (Recommended: the menu matches AC4.1.1, and the operator has no extra field.)
B. One entry and the "Name in the slide list" field, as drafted.
X. Other (please specify)

[Answer]: A

## Q12. [Developer] How does the app know the Sermon Header has a Speaker field? (follow-up from the first review, R-09)

The Sunday Service, Worship and Sermon headers all use the `header` editor in `slide-types.yaml`, but only the Sermon Header has a speaker. The draft showed the Speaker field for the type whose template tag is `autoppt:title-text 13`, the same rule U3's layout uses to write the speaker. The review found that a field chosen by template tag is a hidden convention that breaks if the tag moves.

A. A new editor value, `sermon-header`, for the Sermon Header in `slide-types.yaml` (title and speaker, no date). The editor shows the Speaker field for it, and U4's Code Generation changes U3's layout to write the speaker for that editor instead of by the tag. You change the Sermon Header's `editor` in AutoPPTData. (Recommended: the slide type says what it has, and the tag can move without breaking it.)
B. Keep the tag rule, the same as U3's layout today.
C. Use the key `sermon-header` in code.
X. Other (please specify)

[Answer]: A

## Q13. [Designer] How does the editor know Catechism has one body box? (follow-up from the second review, R-13)

Announcements and Supplications have several item boxes with "+ Add item"; Catechism has one box labelled Body (mockup M3g, FR9.4). All three use `editor: text-blocks` in `slide-types.yaml`, and nothing there tells them apart, so the app could only check the key `catechism` in code, against the rule that per-slide-type values live on the slide type.

A. Catechism uses the same several-item editor as Announcements, starting with one item; the operator can add more, and each item is a paragraph on the slides. Nothing is added to `slide-types.yaml`, and mockup M3g changes from one Body box to items. (Recommended: no new setting, the slides come out the same for one item, and the editor stays one simple rule.)
B. A new required setting on every `text-blocks` type, `singleItem` (true for Catechism, false for Announcements and Supplications); when true, the editor shows one Body box with no "+ Add item". You add it to AutoPPTData.
X. Other (please specify)

[Answer]: X. David: "There's only 1 catechism per Catechism slide instance, never more than 1. However do note that we have current week Catechism and next week Catechism, each showing an unique Catechism". So Catechism gets its own editor value in `slide-types.yaml`, `editor: catechism` (one Body box, no "+ Add item"), the same way Q12 A gave the Sermon Header its own editor; no new setting on the other text-block types, the layout is unchanged, and the preset keeps its two Catechism rows (this week and next week), each with its own title and body.
