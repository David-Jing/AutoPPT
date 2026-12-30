# NFR Design Questions: u5-hymns-and-sharing

Unit U5 (kind `ui`). For a `ui` Unit this stage writes the performance design, the security design, the logical components and the traceability; scalability, reliability and observability designs are for service Units only. Most of U5's design follows what U2 and U4 already built, so Q1 lists it for you to confirm. Q2 is about the migration tool: the real archive of past services does not match what the requirements assume about its file names.

## Decided without asking (say if any should change)

- **One hymn action at a time.** Save, Add and Delete for everyone share one background task kind, so only one runs at a time in the whole service. While one runs, Save for everyone and Delete for everyone are off in every hymn row; typing and Discard my changes stay on in the other rows. Reload all hymns has its own task kind, and its blocking dialog keeps every hymn action from starting while it runs.
- **A result that comes back late.** A save's or delete's result is applied to the row it started from, found by its row id. If that row was removed, or its hymn changed, while the call ran, this computer's copy of the library still learns the change, and no row's edit is touched.
- **This computer's copy of the library after a save or delete** is updated the way a refresh updates it: the new file and the new cache marker are written by a temporary file and a rename, so an interrupted update leaves the copy as it was or as it should be, never half-done.
- **Reload all hymns** downloads into U2's staging folder and swaps it in as U2's full download does; the edits are cleared on the Swing thread only after the swap has succeeded.
- **The id check** (lower-case letters, digits and hyphens only) runs in `HymnStore` before any request is sent (security NFR11.1).
- **The migration's dates** come from the Sunday folder's name, which is `year.month.day` (for example `2024.7.7`). Entries in the archive that are not such folders (the `OBS` folder, `Start.png`, the countdown videos, the template and the instructions) are skipped and not listed.

## Q1. What your documents already answer

1. **Background work.** Every slow task runs through U2's `BackgroundWork` on its own virtual thread, and its result reaches the view model on the Swing thread; at most one task of each kind runs at once. U5 adds two task kinds: one for Save, Add and Delete for everyone, and one for Reload all hymns. The Check for updates started from the "Hymn not saved" dialog uses U4's Check for updates kind. Source: U2 performance-design D1; U4 NFR Design Q1 A; U5 performance NFR2.1.
2. **The service on the Swing thread.** `ServiceBuilder` is used only on the Swing thread, and a save or a run works on an unchangeable copy of the service made there; the local hymn edit is part of each row's copy. Source: U4 NFR Design Q2 A.
3. **One path for every change.** Only the main window's view model calls `ServiceBuilder` and refreshes the list, the warnings and the editor after each call; the hymn editor calls that view model. Source: U4 NFR Design Q5 A.
4. **Readable code.** No interface-plus-registry designs: the editors stay chosen by a `switch` on the slide type's `editor` value. Source: U3 NFR Design Q3 B, Q10 A.
5. **View models without Swing.** The hymn editor, the New hymn dialog and the Reload all hymns row each have a view model with no Swing type, built by Guice constructor injection and tested against fakes. Source: U4 NFR13.2; U5 security NFR13.2.
6. **Security pieces stay where U2 put them.** `Redactor` for every log line, `PrivateFiles` for every local write, U2's secret store for the shared-library key and U2's HTTP set-up; U5 adds no new security component. Source: U2 NFR Design Q5 A; U5 security NFR9.1, NFR11.3.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Product owner] Which PPTs in each Sunday folder should the migration read?

The requirements say the tool reads only the `*-Regular.pptx` file in each Sunday folder and ignores the Stream and Projected files (FR8.1, AC8.1.1). I listed the file names in the archive (names only, nothing opened), and many folders have no file of that name:

- **2020, 2021 up to early June, and a few later weeks** (for example 2021.10.31 and 2022.10.23) hold only Stream and Projected files (for example `Sunday-Worship-Slides-Feb-7th-2021-Stream.pptx` and `...-Projected.pptx`), or a `Worship.pptx` with an `Announcements.pptx`, or a single `Sunday Worship June 7th, 2020.pptx`.
- **Many weeks from 2023 to 2026** hold one file named like `Worship-2025-11-09.pptx` or `Sunday-Worship-Slides-November-15th-2026.pptx`, with no "Regular" in the name.
- **Some "Regular" files** have extra words: `- Regular (1)`, `-Regular-1`, `-Regular 2`, `- Regular (UPDATED)`, `-Regular-Updated`, `Copy-of-...-Regular`, `2022-07-03Regular`, `August 8th. regular`.
- **Some folders** also hold sermon-only PPTs (for example `Psalm 8.pptx`, `Why Bible.pptx`) and Office lock files starting with `~$`.

Hymns found only in the folders the tool skips would come only from the legacy database, and only if the database has them. Whatever you choose, the folder name gives each PPT's date, a hymn slide is still one whose title ends in "(n/N)", and the change is written into FR8.1, AC8.1.1 and U5's functional spec (each archived first).

A. Read every PPT in each Sunday folder except the Stream, Streaming, Projected, Projection, projector and Announcements files and the `~$` lock files, in any case and with any extra words. Hymns are found by their "(n/N)" titles, so a sermon-only PPT simply gives none. When the same hymn is in two PPTs of one folder (for example `Regular` and `Regular 2`), the one changed last wins. Folders left with no PPT to read (mostly 2020 and early 2021) are listed in the report. (Recommended: it reads every week's main PPT whatever it was called, and keeps the rule "not Stream, not Projected" that FR8.1 means.)
B. Read only files whose name says "Regular", in any case and with any extra words, as FR8.1 says now; every other folder is listed in the report as having no Regular PPT.
C. As A, and for a folder left with nothing to read, also read its Stream PPT, in case its hymn slides carry the same "(n/N)" titles.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 (A): all six settled points stand: slow work runs through U2's `BackgroundWork`, one task of each kind at a time, with U5 adding one kind for Save, Add and Delete for everyone and one for Reload all hymns, and the dialogs' Check for updates using U4's kind; `ServiceBuilder` only on the Swing thread, with saves and runs working on an unchangeable copy that includes each row's local hymn edit; only the main window's view model calls `ServiceBuilder`, and the hymn editor calls that view model; editors chosen by a `switch`, no registries; view models with no Swing types, built by Guice and tested against fakes; `Redactor`, `PrivateFiles`, U2's secret store and HTTP set-up, with no new security component.
- Q2 (A): in each Sunday folder the migration reads every PPT except the Stream, Streaming, Projected, Projection, projector and Announcements files and the `~$` lock files, in any case and with any extra words; a sermon-only PPT gives no hymns; when the same hymn is in two PPTs of one folder, the one changed last wins; folders left with no PPT to read are listed in the report. FR8.1, FR8.5, AC8.1.1, AC8.1.5 and U5's functional spec (W9 steps 3 and 4, M4, M6, M8 and the corner sweep) were archived and changed to say so.
- The "Decided without asking" list at the top of this file stands as written: one hymn action at a time across the service, with Save and Delete for everyone off in every row while one runs; a late result applied only to the row it started from, while this computer's copy of the library still learns the change; that copy updated by a temporary file and a rename; Reload all hymns swapping in as U2's full download does, with edits cleared only after the swap; the id check in `HymnStore` before any request; the migration's dates from the `year.month.day` folder names, with other archive entries skipped.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
