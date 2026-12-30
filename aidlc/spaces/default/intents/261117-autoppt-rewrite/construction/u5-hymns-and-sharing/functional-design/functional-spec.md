# Functional Spec: u5-hymns-and-sharing

Inputs: `unit-of-work.md` (U5), `unit-of-work-story-map.md`, `stories.md`, `requirements.md` (FR7, FR8, FR14.5, FR15.7, NFR8, NFR18), `components.md` (`ShareHymn`, `HymnStore`, `ReloadAllHymns`, `HymnMigrator`, `LibrarySync`, `ServiceBuilder`, `SlideEditors`), `contract-summary.md` (C2 failure table, C5, C6, C9), the Refined Mockups (`mockups.md` M3e, M6, M7; `interaction-spec.md`), U4's `functional-spec.md` (R9, R12, R14, R32, R33, W8) and `functional-design-questions.md` of this stage (Q1 to Q5, confirmed "Looks correct").

Stories this Unit implements (per `unit-of-work-story-map.md` and `stories.md`): US7.1 (the "Only on this computer" edit, AC7.1.2), US7.2, US7.3, US7.4, US7.5, US7.6 (the newer-version badge, AC7.6.2), US8.1, US14.3, and its share of US15.4, US18.4 and US18.10 for the screens and text it adds. The criteria are traced in `traceability.json`, with the rules that cover them in the table at the end.

## Scope of U5

U5 builds, in `core`: `ShareHymn` (the Save, Add, Delete and Discard rules for a hymn row, and Use my text on the newer version), `ReloadAllHymns` (the all-or-nothing rule of Reload all hymns), the local hymn edit kept in a hymn row with its clearing in `ServiceBuilder`, and the id rule for a new hymn. In `library` it builds `HymnStore` behind `HymnStorePort` (already in `core`), and adds to `LibrarySync` the steps Reload all hymns needs and the bookkeeping that lets this computer's copy of the library learn a hymn just saved or deleted. In `app` it turns U4's read-only hymn picker into the hymn editor (`SlideEditors`), adds the New hymn dialog, the hymn confirmations and the "Hymn not saved" message, and adds Reload all hymns to Settings with its confirmation, progress and failure dialogs. It also builds `HymnMigrator`, the one-time developer tool (W9).

It does not change reading the library (U2), Check for updates (U4, W8 there), the layouts (U3) or the update check (U7).

The approved documents are not changed by this stage: the answers to Q1 to Q5 add behaviour the Refined Mockups and FR7 leave open. The additions to M3e and M7 are written here and in `frontend-components.md`. One difference from M7 was kept by David: a refused or failed delete's dialog is titled "Hymn not deleted", where M7 shows one "Hymn not saved" dialog for every refusal; its texts are M7's (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer).

## Decisions from the questions

- **Q1 A.** Discard my changes is on for a new hymn not yet saved for everyone, and removes it from the row (W3, R9).
- **Q2 A.** A line under the hymn buttons shows the wait and the success of Save for everyone and Delete for everyone; Settings shows the success of Reload all hymns next to its button (R11, W8).
- **Q3 B.** Choosing another hymn in a row with unsaved lyrics changes asks first (W6, R13).
- **Q4 B.** The migration tool writes every title in title case, with small words in lower case unless first, and does not use the database's titles (W9, M5).
- **Q5 A.** Only hymn slides carry the "(n/N)" counter; FR8.3 is followed as written. A one-slide hymn whose bare title never appears with a counter in the archive is not found; operators add it later with New hymn… (W9, M2).
- **Delete with a newer shared version (David, 2026-12-28: "Delete: option 1").** Delete for everyone is off while a row shows "⚠ A newer shared version is available"; the operator first chooses Use my text on the newer version or Discard my changes, and the delete then sends the version the row now shows (R3, R8, R12, W5, W7). Without this, a delete from an edited row would send the old version every time and be refused every time (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer).
- **Kept by David (2026-12-28: "keep the rest").** Save, Delete, Discard and a successful Reload clear the service's undo history (R14); an emptied lyrics box warns "⚠ Type the lyrics." (R5); W6's question also shows before "New hymn…" (R13); the delete dialog's title "Hymn not deleted" (R10); Reload all hymns removes new hymns not yet saved (W8 step 5); the New hymn title stops at 50 characters (W4); the migration's small-word list (M5) and its stop on an output folder that is not empty (W9 step 2) (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer).

## Data the Unit keeps

Shapes only. The service file is U4's (contract C9): written by a temporary file and a rename, with no `schemaVersion`, keeping every key it does not know. U5 adds one key to a hymn row's settings.

```mermaid
erDiagram
  ROW ||--o| HYMN_COPY : "a hymn row keeps one"
  ROW ||--o| LOCAL_HYMN_EDIT : "a hymn row may keep one"
  HYMN_COPY }o--o| HYMN : "copy of (LibrarySync), by hymnId"
  LOCAL_HYMN_EDIT }o--o| HYMN : "based on the version basedOnSha"
```

<!-- Text fallback: a hymn row keeps one hymn copy (U4) and may keep one local hymn edit. The copy is a copy of one shared Hymn found by its id. The local edit is based on one version of that Hymn, named by basedOnSha; a new hymn's edit has no basedOnSha and no Hymn yet. -->

| Data | Where | Owner | Fields |
|---|---|---|---|
| Hymn row settings | inside the row | `ServiceBuilder` | U4's `hymnId` and `hymnCopy`, plus `hymnEdit` (below) when the row has a local edit or a new hymn |
| Local hymn edit (`hymnEdit`) | inside a hymn row | `ServiceBuilder` | `lyrics`: the lyrics box text as typed; `basedOnSha`: the version of the shared hymn the edit was made from (absent for a new hymn); `title`: only for a new hymn, the title typed in the New hymn dialog |
| Hymn file written by a save | the shared library, `hymns/<id>.md` | `HymnStore` | contract C6: `schemaVersion: 1`, `id`, `title`, `language`, `aliases`, `updated` (today's local date), `updatedBy` (the typed user name), every front-matter key this app does not know, then the lyrics |
| Proposed hymn files and report | a local folder the developer names | `HymnMigrator` | the same hymn file shape (no `updated`, no `updatedBy`), and `report.md` (W9) |

A new hymn row has no `hymnId` and no `hymnCopy` until its first successful save. A U4 build that opens a service saved by U5 ignores `hymnEdit` and keeps it (C9): its edited rows show the shared version, and a new-hymn row shows "Choose a hymn".

## Workflows

### W1. Editing the lyrics

1. In a hymn row with a shared hymn chosen, the lyrics box can be typed in (M3e). The text is the row's lyrics: the shared version, or the row's edit when it has one.
2. The first change makes a local edit: the typed text, based on the version shown (`basedOnSha`). From then on the row's copy (U4 R12) stays that version and is no longer refreshed from the library (R1).
3. While the typed text's blocks differ from the copy's blocks, the row has changes: "● Not saved for everyone yet" shows in the messages under the hymn buttons (AC7.1.2; Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4), and Save for everyone and Discard my changes are on (R3). When the operator types it back to the same blocks, the edit is dropped and the row follows the shared version again, or, when its hymn is gone from the library, shows its own copy (Changed 2026-12-28, u5-hymns-and-sharing functional-design).
4. Every change saves the service (U4 W5) and is an undo step (U4 R32; R14). The edit survives closing the app; New service clears it (FR7.8).
5. Make slides uses the edited lyrics for this row at once, whether or not they are saved for everyone (FR7.1; R4).

### W2. Save for everyone

1. The operator chooses Save for everyone. The app asks "Save your changes to '<title>' for everyone? Everyone will see your version the next time they check for updates." with Cancel as the default button and Escape cancelling (M7, AC7.2.1). Cancel changes nothing.
2. On confirm, the line under the buttons says "Saving for everyone…", and the three buttons and the lyrics box are off (R11). `ShareHymn` asks `HymnStorePort.save` to write the hymn with the row's `basedOnSha`, never the SHA in this computer's copy now (AC7.2.4), and the message "Update hymn: <title> (by <name>)" (AC7.2.2; R6).
3. **Saved.** This computer's copy of the library learns the new version at once. The row's edit is dropped, its copy becomes the saved version, and it shows that version with no mark. The line says "✔ Saved for everyone." (R11). A later save from the same row builds on the new version (AC7.2.5). Other rows using the same hymn with no edit follow the new version; rows with their own edit of it now have a newer shared version (W7).
4. **Someone else saved first** (`Conflict`). The edit stays in the row as typed (AC7.2.3). The "Hymn not saved" dialog says "⚠ Someone else saved this hymn first. Choose Check for updates to see their version, then choose Use my text on the newer version, or Discard my changes." with Check for updates (the default) and Close (Escape closes) (M7). Check for updates runs W7.
5. **Any other failure** shows the same dialog with the reason of R10 and an OK button; the edit stays.

### W3. Discard my changes

1. The operator chooses Discard my changes. For an edit of a shared hymn the app asks "Discard your changes to '<title>'? Your unsaved edits on this computer will be lost, and the shared version will be used again. This can't be undone." (M7, AC7.3.1). For a new hymn not yet saved for everyone it asks "Discard '<title>'? It was never saved for everyone, so it will be removed from this slide. This can't be undone." (Q1 A). Cancel is the default button, Escape cancels, and Cancel changes nothing.
2. On confirm, the edit is dropped (AC7.3.2). A shared hymn's row shows the shared version in this computer's copy now; a row whose hymn is gone from the library shows its copy; a new hymn's row has no hymn and warns "⚠ Choose a hymn" (Q1 A). Nothing is sent to the shared library.

### W4. New hymn

1. The "⊕" button right beside the drop-down, named "New hymn…" in its tooltip and for a screen reader, starts a new hymn (M3e, FR7.6); the drop-down lists only hymns (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1). Pressing it, after W6's question when the row has unsaved changes, opens the New hymn dialog: Title, Lyrics ("Paste the lyrics here. Leave a blank line between parts." as the empty box's hint), Cancel and Add hymn.
2. Add hymn is off until the title and the lyrics both have something that shows; then it is the default button. Escape cancels, and Cancel leaves the row as it was. The title stops at the hymn slide type's `titleMaxLength` (50 today), as every title field does (A2).
3. Add hymn puts the new hymn in this row only: its title and lyrics are the row's `hymnEdit`, with no `basedOnSha`. The row shows the title in the slide list and in the drop-down's field, the lyrics in the box, and "● Not saved for everyone yet" (R2). It makes slides at once (R4). Add hymn is an undo step (R14).
4. The new hymn joins the shared library only through Save for everyone (W2 step 1's confirmation, naming the title). Its id is made at that save from this computer's copy of the library (R7): `love-incarnate`, or `love-incarnate-2` when the id is taken there (AC7.4.2, AC7.4.3). `ShareHymn` asks `HymnStorePort.create` to add it, with the message "Add hymn: <title> (by <name>)".
5. **Added.** The row now holds the shared hymn: its `hymnId`, its copy, no edit and no mark; the hymn is listed in the drop-down, and the line says "✔ Saved for everyone.".
6. **Someone else added a hymn with this id first** (`Conflict`). The text stays in the row. The "Hymn not saved" dialog says "⚠ Someone else added a hymn with this title first. Choose Check for updates, then Save for everyone again to add yours as a separate hymn." with Check for updates (the default) and Close (AC7.4.4). After Check for updates, the next save makes the id again from the refreshed copy, so it gets a free id such as `love-incarnate-2`.

### W5. Delete for everyone

1. Delete for everyone is on when the row's hymn is in the shared library and the row does not show the newer-version badge (R3; Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer). The app asks "Delete '<title>' for everyone? It will be removed from the shared library for all users. You can't undo this. A service already using the hymn keeps its lyrics." with Cancel as the default button and Escape cancelling (M7, AC7.5.1).
2. On confirm, the line says "Deleting for everyone…" and the buttons and the lyrics box are off. `ShareHymn` asks `HymnStorePort.delete` with the version the row showed when the operator confirmed: the edit's `basedOnSha` when the row has an edit, otherwise the SHA of the shared version on screen (FR7.7), and the message "Delete hymn: <title> (by <name>)".
3. **Deleted.** This computer's copy of the library drops the hymn at once, so it leaves the drop-down. Every row using it, this one included, keeps its lyrics (its copy, or its edit) with U4's note "This hymn is no longer in the shared library. Its lyrics are kept for this service." (AC7.5.2, AC7.5.3). The line says "✔ Deleted for everyone.".
4. **Someone else changed it first** (`Conflict`). Nothing changes. The "Hymn not deleted" dialog says "⚠ Someone else changed this hymn first. Choose Check for updates to see their version, then delete it again if you still want to." with Check for updates (the default) and Close (AC7.5.3). After Check for updates, a row with no edit follows the newer version, so the next delete sends it and works. A row with its own edit shows the newer-version badge (W7), Delete for everyone is off, and the hint "To delete this hymn, first choose Use my text on the newer version or Discard my changes." shows in the messages under the buttons (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4); after either, the next delete sends the version the row then shows and works, unless someone changed the hymn again in between (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer).

### W6. Choosing another hymn over unsaved changes

1. When the row has unsaved lyrics changes (R2: an edit with changes, or a new hymn not yet saved for everyone) and the operator chooses another hymn in the drop-down, or presses "⊕" (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 1), the app first asks "Your changes to '<title>' are only on this computer and will be lost. Choose another hymn anyway?" with Cancel as the default button and Escape cancelling (Q3 B). The second button reads "Choose another hymn".
2. Cancel leaves the row as it was and puts the row's title back in the drop-down's field.
3. On confirm, the other hymn replaces the row's hymn and its edit, as U4's choosing does (or the New hymn dialog opens). The pick is an undo step, so undo brings back the old hymn with its edit (R14).
4. Choosing the hymn the row already has asks nothing and changes nothing.

### W7. A newer shared version

1. When this computer's copy of the library comes to hold a version of a hymn other than a row's `basedOnSha`, and that row has changes, the edit is kept (AC7.6.2). That happens after Check for updates (U4 W8, from Settings or from the "Hymn not saved" or "Hymn not deleted" dialog), and after a save of the same hymn from another row (W2 step 3) (Changed 2026-12-28, u5-hymns-and-sharing functional-design). Beside the Lyrics label the badge "⚠ A newer shared version is available" shows, the newer version shows read-only under the lyrics box under the label "Newer shared version (read only)", the button "Use my text on the newer version" shows under it, and under the button the hint "To delete this hymn, first choose Use my text on the newer version or Discard my changes." (M3e). Delete for everyone is off while the badge shows (R3; Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer).
2. Save for everyone stays on and is refused as in W2 step 4, because the edit is based on the older version (AC7.2.4).
3. **Use my text on the newer version** keeps the typed text and bases the edit on the newer version shown: `basedOnSha` and the row's copy become that version. The badge, the read-only copy, the button and the hint go away, and Delete for everyone is on again. Nothing is sent to the shared library. The next Save for everyone, with its usual confirmation, replaces that version; a save by someone else in between is refused again the same way (AC7.2.3). When the typed text's blocks equal the newer version's, the edit is dropped.
4. Discard my changes with the badge showing returns the row to the newer shared version (W3), and Delete for everyone is on again.
5. When the hymn leaves the library while the badge shows, the row keeps its edit with U4's gone note, and the badge goes, because there is no shared version to compare with (SM1) (Changed 2026-12-28, u5-hymns-and-sharing functional-design).
6. When the check runs from the "Hymn not saved" or "Hymn not deleted" dialog, the dialog closes and the line under the hymn buttons says "Checking for updates…" while it runs. It then goes, or, when the check fails, shows that check's failure line from U4 W8 step 3 (for example "Couldn't check for hymn updates"). Its other results are as U4 W8 describes.

### W8. Reload all hymns

1. Settings has the button "Reset all local hymn edits" (the action this document calls Reload all hymns) under Replace setup file and Sign out of Google, with the tooltip "Downloads every hymn again from the shared library. Unsaved hymn changes are lost." and no hint line under it, and a result line next to it that starts empty each time Settings opens (M6; Q2 A). Check for updates' result line under its button and this result line each keep a fixed two-line space, so nothing below moves when a line appears, changes or empties (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3).
2. The app asks "Reset all local hymn edits?": "Replace every hymn on this computer with the shared version? Changes you haven't saved for everyone will be lost." (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3: the title) with Cancel as the default button and Escape cancelling (AC14.3.1, AC14.3.2). Cancel changes nothing.
3. On confirm, the blocking dialog "Resetting local hymn edits" (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3) shows "Downloading every hymn from the shared library…" and a progress bar, over Settings (AC14.3.5; M7). Escape does nothing and Close is off.
4. `ReloadAllHymns` asks `LibrarySync` to download the whole shared library again (hymns and configuration) into a temporary copy, in the same way as the full download at start-up. Every hymn and every unsaved edit stay as they were while it runs (AC14.3.5).
5. **Every file has arrived.** The temporary copy replaces this computer's copy. Then every local hymn edit in the service's rows is cleared: an edited row shows the shared version, and a row holding a new hymn not yet saved for everyone has no hymn and warns "⚠ Choose a hymn" (AC14.3.3). As after a Check for updates that works (U4 W8 steps 4 and 6), the configuration is read again, every hymn row is matched again, every row's warning is worked out again, the drop-down's list is filled again, and the start-up note "Couldn't check for hymn updates" leaves the bottom bar. The dialog closes and the line next to the button says "✔ Every hymn now matches the shared library." (Q2 A; Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3).
6. **The download fails** (any failure, a lost connection included). Nothing changes: the copy and every edit are as they were. The dialog closes and the message "⚠ Couldn't reset the hymns. Nothing was changed." (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3) shows with OK as the default (Escape closes) (AC14.3.6; M7). A lost connection also shows U2's connection cover.
7. The shared library is never written (AC14.3.4).

### W9. The hymn migration (developer tool)

1. The developer runs it on the Mac, as a Gradle task like Check template: `./gradlew :app:migrateHymns -Parchive=<archive folder> -Pdatabase=<path to HymnDatabase.db> -Pout=<output folder>`. The archive is `/Users/david/Library/CloudStorage/OneDrive-Personal/FCNABC/Sunday Service`, downloaded to the Mac first (FR8.1). It needs no setup file, no sign-in and no connection, and never writes to the shared library (FR8.6).
2. It stops before reading anything, with a plain line, when the archive or the database is missing or the output folder is not empty, so one run never mixes with the files of an earlier one. Hidden entries, whose names start with ".", such as the `.DS_Store` that Finder leaves, do not count (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Steps 20-21 rulings).
3. A Sunday folder is a folder of the archive named `year.month.day` (for example `2024.7.7`), which gives its PPTs' date; every other entry of the archive (the `OBS` folder, images, videos, the template, the notes) is skipped and not listed. In every Sunday folder it reads every `.pptx` file except those whose name, in any case and with any extra words, holds "Stream", "Streaming", "Projected", "Projection", "projector" or "Announcements", and the Office lock files whose names start with `~$` (AC8.1.1). A PPT with no hymn slides, such as a sermon-only PPT, gives no hymns. A Sunday folder left with no PPT to read is listed in the report (M8) (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A: it read only the files whose names end in `-Regular.pptx`).
4. It finds the hymns in each PPT by the rules M1 to M4, takes each hymn from the newest PPT that holds it (AC8.1.1), and takes from the database only the hymns that are in no PPT it read (M6; AC8.1.5).
5. It writes one proposed `hymns/<id>.md` for each hymn (M7) and `report.md` (M8) into the output folder. A PPT or slide it cannot read is listed in the report and does not stop the others (AC8.1.2).
6. The developer reviews and edits the files, then commits them to the shared library by hand; the app then loads them as the shared hymns, because they are written in the hymn file shape U2's reader takes (AC8.1.6, AC8.1.7).

## State machines

### SM1. A hymn row (U4's SM3 with edits)

```mermaid
stateDiagram-v2
  [*] --> NoHymn
  NoHymn --> Shared: a hymn is chosen
  NoHymn --> NewUnsaved: Add hymn
  Shared --> Shared: a newer version arrives; the copy follows it
  Shared --> Edited: the lyrics are changed
  Edited --> Shared: typed back, Discard, saved, or Reload all hymns
  Edited --> EditedNewer: a newer version arrives
  EditedNewer --> Edited: Use my text on the newer version
  EditedNewer --> Shared: typed back, Discard, or Reload all hymns
  NewUnsaved --> Shared: saved for everyone
  NewUnsaved --> NoHymn: Discard, or Reload all hymns
  Shared --> CopyOnly: the hymn leaves the library
  Edited --> CopyOnlyEdited: the hymn leaves the library
  EditedNewer --> CopyOnlyEdited: the hymn leaves the library
  CopyOnly --> CopyOnlyEdited: the lyrics are changed
  CopyOnlyEdited --> CopyOnly: typed back, Discard, or Reload all hymns
  CopyOnly --> Shared: the hymn is back
  CopyOnlyEdited --> Edited: the hymn is back at the edit's version
  CopyOnlyEdited --> EditedNewer: the hymn is back at another version
```

<!-- Text fallback: a new hymn row has no hymn (NoHymn). Choosing a hymn makes it Shared; Add hymn makes it NewUnsaved. A Shared row follows each newer shared version. Changing the lyrics of a Shared row makes it Edited; typing them back, Discard, a successful save or Reload all hymns makes it Shared again. When a newer version of an Edited row's hymn arrives (Check for updates, or a save of the same hymn from another row) it is EditedNewer, with the badge and Delete for everyone off; Use my text on the newer version makes it Edited on the newer version, and typing back, Discard or Reload makes it Shared on the newer version. A NewUnsaved row becomes Shared when it is saved for everyone, and NoHymn after Discard or Reload. When the hymn leaves the library, a Shared row becomes CopyOnly, and an Edited or EditedNewer row CopyOnlyEdited. Changing the lyrics of a CopyOnly row makes it CopyOnlyEdited; typing back, Discard or Reload makes it CopyOnly again, showing its own copy. When the hymn comes back, CopyOnly becomes Shared, and CopyOnlyEdited becomes Edited if it is back at the version the edit was based on, otherwise EditedNewer. Choosing another hymn from any state goes to Shared, after W6's question when the row has unsaved changes. -->

Choosing another hymn leads to Shared from every state, after W6's question in Edited, EditedNewer, NewUnsaved and CopyOnlyEdited. Delete for everyone is on only in Shared and Edited (R3). (Changed 2026-12-28, u5-hymns-and-sharing functional-design: the paths a typed-in gone hymn, a hymn coming back and a save from another row take; David's delete answer.)

### SM2. A hymn action in one row

```mermaid
stateDiagram-v2
  [*] --> Idle
  Idle --> Asking: Save, Discard or Delete is chosen
  Asking --> Idle: Cancel or Escape
  Asking --> Running: confirmed (Save or Delete)
  Asking --> Idle: confirmed (Discard, done at once)
  Running --> Done: it worked
  Running --> Refused: someone else was first
  Running --> Failed: any other failure
  Done --> Idle: the operator types, chooses another hymn or selects another row
  Refused --> Idle: the dialog closes
  Failed --> Idle: the dialog closes
```

<!-- Text fallback: a row's hymn action starts Idle. Choosing Save, Discard or Delete asks first; Cancel or Escape returns to Idle. Discard is done at once on confirm. A confirmed Save or Delete runs, with the line saying it is saving or deleting and the buttons off. It ends Done (the success line, until the operator types, chooses another hymn or selects another row), Refused (the someone-else-first dialog) or Failed (the dialog with the plain reason); both dialogs return the row to Idle when they close. -->

## Rules

### The local edit

- **R1. The local edit.** A hymn row keeps at most one local edit: the lyrics as typed and the version they are based on (`basedOnSha`), or for a new hymn its title and lyrics. The same hymn in two rows has two separate edits. While a row has an edit of a shared hymn, its copy (U4 R12) is the version the edit is based on and is not refreshed by Check for updates. The typed text's blocks are found as a hymn file's are: one or more blank lines (empty or only white space) end a block, and every other line is kept as written (FR7.6). The row has changes while those blocks differ from its copy's blocks; when they are the same, the edit is dropped and the row follows the shared version again, or shows its own copy when its hymn is gone from the library (W1) (Changed 2026-12-28, u5-hymns-and-sharing functional-design).
- **R2. "● Not saved for everyone yet".** (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 5: was "Only on this computer") Shows in the messages under the three hymn buttons, after the action line (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4: it was beside the Lyrics label), while the row has changes, or holds a new hymn not yet saved for everyone (AC7.1.2). The dot is painted by the app, like the sign-in dot (U4 R35), and a screen reader reads the mark as "Not saved for everyone yet".
- **R3. The buttons.** Save for everyone is on while the row has changes or a new hymn, its hymn is in the library or is new, its lyrics show something (R5), and no action runs in the row. Discard my changes is on while the row has changes or a new hymn, and no action runs. Delete for everyone is on while the row's hymn is in the shared library, the row does not show the newer-version badge (R12), and no action runs; it is off for a new hymn, for a hymn gone from the library, and while the badge shows (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer). A row whose hymn is gone keeps its lyrics editable for this service, with Save for everyone off.
- **R4. What the row hands the run.** U4 R14's hymn, with the local edit applied: the title (the shared title, the copy's, or a new hymn's typed title) and the blocks of the typed text (U3 Q10). Make slides needs no save for everyone first.
- **R5. Lyrics that show nothing.** A hymn row whose lyrics are empty or only white space warns "⚠ Type the lyrics." on its warning line and in the slide list, and keeps Make slides off, as U4 R9's other warnings do. Save for everyone is off while it warns. In U4 R9's order, where the first warning that applies is the one shown, it comes straight after "Choose a hymn": a hymn row warns that its type is gone, then that its type lacks a setting, then "Choose a hymn", then "Type the lyrics." (Changed 2026-12-28, u5-hymns-and-sharing functional-design).

### Sharing

- **R6. Save for everyone.** `ShareHymn` sends the hymn with the row's lyrics, its `basedOnSha` (never the SHA in this computer's copy now) and the message "Update hymn: <title> (by <name>)", where the name is the one saved in Settings (FR14.3). The file keeps the front matter of the shared version in this computer's copy, every key this app does not know written back unchanged (AC7.2.6), with `updated` set to today's local date, `updatedBy` to the name, and `schemaVersion: 1`, the lowest version that holds its content (FR7.9). After a success this computer's copy learns the new version at once, and the row's edit is dropped (AC7.2.5). The first save wins: a stale `basedOnSha` is refused (AC7.2.3, AC7.2.4).
- **R7. A new hymn's id.** Made at each save attempt from this computer's copy of the library (FR7.6): the title with accents removed, lower case, every run of characters other than ASCII letters and digits turned into one hyphen, and hyphens trimmed from both ends (`love-incarnate`). When an id in the copy matches it ignoring case, `-2`, `-3` and so on is added until it does not (AC7.4.2). When nothing is left, the id is `hymn-` and six random lower-case letters and digits (AC7.4.3). The hymn is written with `language: en` and no other titles, with the message "Add hymn: <title> (by <name>)", and sent with no SHA, so a hymn file already there with that id is refused (AC7.4.4).
- **R8. Delete for everyone.** `ShareHymn` sends the edit's `basedOnSha` when the row has an edit, otherwise the SHA of the shared version on screen when the operator confirmed (FR7.7), with the message "Delete hymn: <title> (by <name>)". After a success this computer's copy drops the hymn at once, and every row using it keeps its lyrics (U4 R12) (AC7.5.2, AC7.5.3). Users cannot undo a delete; the developer can restore it from the shared library's history. While the row shows the newer-version badge, Delete for everyone is off (R3), so a delete never sends an edit's older version once the newer one is on screen; after Use my text on the newer version or Discard my changes, the version sent is the one the row then shows (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer).
- **R9. Discard my changes.** Drops the row's edit with no call to the shared library (AC7.3.2): a shared hymn's row shows the version in this computer's copy now; a row whose hymn is gone shows its copy; a new hymn not yet saved is removed from the row, which warns "⚠ Choose a hymn" (Q1 A).
- **R10. Refusals and failures** (contract C2). On every one, the typed text stays in the row as it was and nothing is retried. The dialog is "Hymn not saved" for a save or an add and "Hymn not deleted" for a delete:

| Failure | Message | Buttons |
|---|---|---|
| `Conflict` on a save | "⚠ Someone else saved this hymn first. Choose Check for updates to see their version, then choose Use my text on the newer version, or Discard my changes." | Check for updates (default), Close |
| `Conflict` on an add | "⚠ Someone else added a hymn with this title first. Choose Check for updates, then Save for everyone again to add yours as a separate hymn." | Check for updates (default), Close |
| `Conflict` on a delete | "⚠ Someone else changed this hymn first. Choose Check for updates to see their version, then delete it again if you still want to." | Check for updates (default), Close |
| `KeyRejected` | "⚠ Ask the developer for a new setup file." | OK |
| `ConnectionLost` | "⚠ The internet connection was lost", with U2's connection cover | OK |
| any other kind on a save or an add | "⚠ Couldn't save the hymn for everyone. Your text is kept." | OK |
| any other kind on a delete | "⚠ Couldn't delete the hymn. Nothing was changed." | OK |

  Escape closes each of these dialogs. Every failure is logged with its error code and never with the token or the lyrics (project.md Forbidden).
- **R11. The action line** (Q2 A). A line under the three buttons, the first of the messages there (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4). While a save or a delete runs it says "Saving for everyone…" or "Deleting for everyone…", and the three buttons and the lyrics box are off. After a success it says "✔ Saved for everyone." or "✔ Deleted for everyone." with U4's green tick (R33), until the operator types in the lyrics, chooses another hymn or selects another row. A refusal or a failure leaves it empty, and its dialog says what happened. While a check started from the "Hymn not saved" dialog runs, it says "Checking for updates…" (W7 step 5).
- **R12. A newer shared version** (AC7.6.2). While a row has changes and this computer's copy holds its hymn at a version other than the edit's `basedOnSha`, the row shows the badge "⚠ A newer shared version is available" (U4 R33's amber triangle), the newer version read only under the lyrics box, Use my text on the newer version, and the hint "To delete this hymn, first choose Use my text on the newer version or Discard my changes."; the badge and the hint are in the messages under the three buttons, with the action line, the mark and the gone note, in that order (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 4: the badge was beside the Lyrics label), and Delete for everyone is off (W7; Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer). A row with no changes has no badge; it follows the shared version (U4 R12). A row whose hymn is gone has no badge.
- **R13. Choosing another hymn over unsaved changes** (Q3 B; W6). The question shows before the pick, or before the New hymn dialog, only while the row has changes or a new hymn. Cancel keeps the row as it was.
- **R14. Undo.** Typing in the lyrics box, choosing a hymn (also after W6's question), Use my text on the newer version and Add hymn are undo steps, as U4 R32 says; a run of typing in the lyrics box of one row is one step. A successful Save for everyone, a successful Delete for everyone, Discard my changes and a successful Reload all hymns are not steps, and each clears the service's undo history, so undo never brings back an edit that was saved, discarded or reloaded, or a version that was deleted. The New hymn dialog's two boxes have their own field undo (U4 R32).

### Reload all hymns

- **R15. All or nothing** (FR14.5). `ReloadAllHymns` asks `LibrarySync` for a full download of the shared library into a temporary copy. Only when every file has arrived does the copy replace this computer's copy, and only then does `ServiceBuilder` clear every local hymn edit in the service's rows (AC14.3.3). Any failure leaves the copy and every edit as they were and returns one failure for W8 step 6 (AC14.3.6). It never writes to the shared library (AC14.3.4). It does not clear the undo history when it fails.
- **R16. One action at a time where they meet.** Reload all hymns is in Settings, which is modal, so no hymn action can start while it runs. Its progress dialog blocks Settings until it ends. A save or a delete still running in a row when Settings opens finishes as usual.

### Wording and keyboard

- **R17. Plain words** (AC15.4.1, AC15.4.2, AC18.10.1). Every new line is screen text in `messages.properties`. None says "GitHub", "repo", "commit", "API", "token" or "deck"; the actions are called "Save for everyone", "Delete for everyone", "Discard my changes", "Check for updates" and "Reload all hymns", and the output "PPT" or "slides". The messages the shared library records ("Update hymn: …", "Add hymn: …", "Delete hymn: …") are seen only by the developer.
- **R18. Keyboard and contrast** (AC18.4.1, AC18.4.2). Every control is reached by Tab and Shift+Tab. Tab in the lyrics box and in the New hymn dialog's lyrics box moves the focus on and never types a tab; Enter there is a new line. In each dialog Enter presses its default button and Escape does as R10, W2 to W6 and W8 say. When a dialog closes, the focus goes back to the button that opened it, or to the drop-down after W6's question. The new lines use the theme's text colours (at least 4.5:1 in both themes); the badge and the success line carry words beside their icons, so no state is shown by colour alone.

### The migration tool (W9)

- **M1. A hymn slide** (FR8.3). A slide whose title ends in a counter "(n/N)" (digits, a slash and digits in brackets, spaces allowed) is a hymn slide. The full-width counter "（n/N）" of the Chinese PPTs, with full-width or plain digits and slash, counts the same (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Steps 20-21 rulings). Consecutive hymn slides whose titles are the same after removing the counter and ignoring case, spaces and punctuation are one hymn, whatever their counters say, so "(1/1)" on five slides gives one five-slide hymn (AC8.1.3). Two hymns on adjacent slides with different titles stay two hymns.
- **M2. A one-slide hymn with a bare title** (FR8.3, Q5 A). A slide with no counter is a hymn slide only when its title, compared the same way, appears with a counter on another slide anywhere in the archive. Any other one-slide hymn is not found; operators add it later with New hymn….
- **M3. Blocks** (FR8.4). A hymn slide's text is its body placeholders' text, or, when none holds text, the text of its other text box with the most text (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22: lyrics in text boxes). In each hymn slide's text, an empty paragraph ends a block, and a slide can hold more than one block. The blocks are written in the order of the slides and of the paragraphs, separated by one blank line, and a block sung again is written out again (AC8.1.4). Each line is kept as written, "(x2)" included; only white space at the ends of a line is removed.
- **M4. Newest wins** (FR8.1). Hymns in different PPTs are the same hymn when their titles are the same as compared in M1. A hymn's lyrics are taken from the newest PPT that holds it, by the Sunday folder's date; when two PPTs of the same folder hold it (for example `Regular` and `Regular 2`), the one changed last, by the file's last-modified time, wins (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A). When its blocks differ in an older PPT, the report lists that hymn with the dates whose blocks differ (FR8.6).
- **M5. Titles** (Q4 B). Every title is written in title case: the counter is removed, each word starts with a capital and the rest of the word is lower case, and the small words a, an, and, as, at, but, by, for, from, in, into, nor, of, on, or, the, to and with stay lower case unless they come first ("He Will Hold Me Fast", "What a Friend We Have in Jesus"). A word holding no Latin letters is kept as written. The database's titles are not used for a hymn found in a PPT; a hymn taken from the database (M6) has its database title written the same way. The title variants seen for a hymn (their spellings before title case) are listed in the report, and the variants that still differ after title case become its other titles (`aliases`), so a search finds them.
- **M6. The database as a fallback** (FR8.5). A hymn from the legacy `HymnDatabase.db` is taken only when no hymn found in a PPT the tool read (W9 step 3) has the same title as compared in M1; a hymn in both is taken from the PPT (AC8.1.5). The database has one table, `Hymn`, with one row per slide of a hymn: `HymnName` (the title, in capitals), `Version`, `Number` (the slide, 1 to `End`), `End` (the slide count), `Lyrics` (that slide's text) and `Comments` (unused). One hymn is made per `HymnName`, from its highest `Version`, with one block per row in `Number` order; a row whose text shows nothing adds no block, and a name with no lyrics is listed in the report. When the file has no `Hymn` table with the columns `HymnName`, `Version`, `Number` and `Lyrics`, the report and the console say so with the tables and columns the file holds, and the PPT hymns are still written (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22: the database's real layout).
- **M7. The proposed files.** One `hymns/<id>.md` per hymn, with `schemaVersion: 1`, the id made by R7's rule from the title, with a clash among the proposed hymns given `-2`, `-3` and so on, the title, `language: zh-Hant` when the lyrics hold Chinese characters and `en` otherwise, `aliases` only when it has any, and the lyrics as M3 writes them. No `updated` or `updatedBy`: the developer's commit is the first save.
- **M8. The report** (`report.md`; FR8.6, AC8.1.6). Its sections: every hymn with its id, title and source (the PPT's Sunday date, or "database"); the title variants merged into each hymn; possible duplicates (hymns with different titles whose first lines are the same after ignoring case, spaces and punctuation); hymns whose blocks differ between PPTs (M4); the PPTs and slides it could not read, each with the file and the slide number; and the Sunday folders with no PPT to read (W9 step 3) (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A); and "Hymns split or repeated in one PPT": each PPT and hymn title (compared as in M1) found in two runs of slides that are not next to each other, so the developer can check the lyrics kept, which are unchanged by this section (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Steps 20-21 rulings). Each section says "None." when it is empty.

## Error handling and corner sweep

| Corner | Behaviour |
|---|---|
| Two operators save the same hymn | The first save wins; the second is refused (W2 step 4, R6) |
| An operator saves twice in a row from one row | Both succeed, because the row builds on the version it saved (AC7.2.5, R6) |
| A refresh brings a newer version after the edit | The save is still refused; the badge and Use my text on the newer version follow (AC7.2.4, W7) |
| Save chosen twice quickly | The buttons are off while a save runs, so only one is sent (R11) |
| The same hymn in two rows | Two separate edits; a save from one makes the other's edit older, so it shows the badge (R1, W2 step 3) |
| A hymn deleted elsewhere while edited | The row keeps its edit, with U4's gone note; Save for everyone and Delete for everyone are off; Discard returns to its copy (R3, R9) |
| Delete refused on an edited row | After Check for updates the badge shows and Delete is off; Use my text on the newer version or Discard turns it on, and the next delete sends the version shown (R3, R8, W5 step 4) (Changed 2026-12-28, u5-hymns-and-sharing functional-design, David's delete answer) |
| A new hymn whose title gives a taken id | `-2` and up, from this computer's copy; refused only when someone else took it since (R7, W4 step 6) |
| A Chinese title | `hymn-` and six random characters (R7, AC7.4.3) |
| A title that differs only by case | The same id, so `-2` (R7) |
| Lyrics emptied in the box | "⚠ Type the lyrics." keeps Make slides off; Save for everyone is off (R5) |
| A hymn file with a key this app does not know | Written back unchanged by a save (R6, AC7.2.6) |
| The connection lost during a save, a delete or a reload | The cover shows; the action reports it; nothing typed is lost (R10, W8 step 6) |
| A failed reload | Nothing changes (R15) |
| Reload all hymns with new hymns not yet saved | They are discarded with the other edits, as the confirmation says (W8 step 5) |
| Closing the app with unsaved edits | They are kept in the service and come back (FR7.8) |
| A U4 build opens a service with edits | It ignores and keeps `hymnEdit` (C9; Data the Unit keeps) |
| Migration: a broken PPT or slide | Listed in the report; the rest goes on (AC8.1.2, M8) |
| Migration: Stream, Projected, Announcements, lock and other files | Not read (W9 step 3) |
| Migration: a week's main PPT not named "Regular", or two of them in one folder | Read; within a folder the PPT changed last wins (W9 step 3, M4) |
| Migration: a Sunday folder with only Stream and Projected files | Listed in the report; its hymns come only from the database, when it has them (M6, M8) (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A) |
| Migration: the output folder already holds files | The tool stops before reading anything (W9 step 2) |
| Migration: a hymn in the database and a PPT | Taken from the PPT (M6) |

## Traceability

| Criteria | Rule or workflow |
|---|---|
| AC7.1.2 | W1, R1, R2 |
| AC7.2.1, AC7.2.2 | W2, R6 |
| AC7.2.3, AC7.2.4 | W2 step 4, W7, R6, R10, R12 |
| AC7.2.5, AC7.2.6 | R6 |
| AC7.3.1, AC7.3.2 | W3, R9 |
| AC7.4.1 | W4, R1 |
| AC7.4.2, AC7.4.3, AC7.4.4 | W4, R7, R10 |
| AC7.5.1, AC7.5.2, AC7.5.3 | W5, R8, R10 |
| AC7.6.2 | W7, R12 |
| AC8.1.1 to AC8.1.7 | W9, M1 to M8 |
| AC14.3.1 to AC14.3.6 | W8, R15 |
| AC15.4.1, AC15.4.2, AC18.10.1 | R17 |
| AC18.4.1, AC18.4.2 | R18, `frontend-components.md` Keyboard and focus |

AC7.1.1 (search) and AC7.6.1 (Check for updates) are U4's; AC7.1.3 (a malformed file) and AC7.6.3 (a too-new file) are U2's reader (`traceability.json`).

## Sources

- [Q1] to [Q5] `functional-design-questions.md` of this stage, confirmed "Looks correct".
- [scope] U5 in `unit-of-work.md`; the stories in `unit-of-work-story-map.md` and `stories.md`.
- FR7, FR8, FR14.5, FR15.7, NFR8 and NFR18 in `requirements.md`; contracts C2, C6 and C9 in `contract-summary.md`; `ShareHymn`, `HymnStore`, `ReloadAllHymns`, `HymnMigrator` and `LibrarySync` in `components.md`.
- M3e, M6 and M7 in `mockups.md`, and `interaction-spec.md`.

## Assumptions & Open Questions

- **The legacy database's layout** is now known and is part of M6 (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22: the database's real layout).
- **Hymn slides' text.** A hymn slide's title is in its title placeholder. Its lyrics are in its body (or content) placeholders when one of them holds text; otherwise, as in the PPTs exported from Google Slides, they are taken from the slide's other text box with the most text, and split into blocks as M3 says. A hymn slide with no such text is listed in the report as one it could not read (Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 22: lyrics in text boxes, found in the real migration run, where Google Slides exports keep the lyrics in a plain text box).
- [assumption] **Reload all hymns also reloads the configuration,** because it is the same full download as at start-up (high-level-design.md §8.3), so the configuration is read again after it (W8 step 5).
- None otherwise.
