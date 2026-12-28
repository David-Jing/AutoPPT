# Functional Design Questions: u5-hymns-and-sharing

Unit U5 (kind `ui`) adds hymn editing to U4's read-only hymn picker: the "Only on this computer" edit, Save for everyone, Discard my changes, Delete for everyone, New hymn…, the newer-version badge and Use my text on the newer version (`ShareHymn`, `HymnStore`). It also adds Reload all hymns to Settings (`ReloadAllHymns`, with its download and swap steps added to `LibrarySync`), the clearing of local hymn edits in `ServiceBuilder`, and the one-time hymn migration tool (`HymnMigrator`) (unit-of-work.md U5). The questions below ask only what the documents leave open. Q1 to Q3 are about what the operator sees in the hymn editor; Q4 and Q5 are about the migration tool.

## Carried forward (not asked)

These are settled in requirements.md (FR7, FR8, FR14.5), the Refined Mockups (M3e, M6, M7 and interaction-spec.md), contract-summary.md and U4's design, and the design follows them:

- The editor has the drop-down with "New hymn…" as its last entry, one lyrics box with the hint "Leave a blank line between parts.", and the buttons Discard my changes, Save for everyone and Delete for everyone. Save for everyone and Discard my changes are on only when the lyrics differ from the shared version; Delete for everyone is on when a shared hymn is chosen (M3e). Typing the lyrics back to the shared text removes "● Only on this computer" (interaction-spec.md, the edited state).
- The confirmation texts, the "Hymn not saved" conflict dialog (Check for updates as its default button) and the Reload all hymns confirmation, progress and failure dialogs are as M7 draws them.
- New hymn… opens the New hymn dialog (a title and the lyrics, Cancel and Add hymn, Add hymn off until both are typed; M3e). Add hymn puts the new hymn in this row only, marked "● Only on this computer". It makes slides at once and joins the shared library only after Save for everyone (FR7.1, AC7.4.4). Only a new hymn takes a title: the editor has no title field for a shared hymn.
- A local edit belongs to its row and is saved with the service (FR7.8), so the same hymn in two rows has two separate edits. New service and Reload all hymns clear them.
- The first save wins, using the row's `basedOnSha` (the version the edit was made from). After a successful save the row's edit is dropped and this computer's copy of the library learns the new version at once, so the next save from the row builds on it (FR7.4, contract C6).
- After Delete for everyone, every row using the hymn, including the row it was deleted from, keeps its lyrics with U4's note "This hymn is no longer in the shared library. Its lyrics are kept for this service." (FR7.7; M7: "A service already using the hymn keeps its lyrics").
- Reload all hymns downloads the whole shared library (hymns and configuration) into a temporary copy, puts it in place only when all of it has arrived, then clears every local hymn edit; a failure changes nothing (FR14.5, M7).
- Save, add and delete need a connection. A lost connection shows the connection cover and "The internet connection was lost"; a refused key says "Ask the developer for a new setup file."; the typed text stays on every failure (contract C2 table).
- Plain words only on screen (no "GitHub", "repo", "commit", "API" or "token"), and the output is called "PPT" or "slides", never "deck".

## Decided without asking (say if any should change)

- Save for everyone, Delete for everyone, Discard my changes and Reload all hymns are not undo steps (Discard's confirmation already says "This can't be undone."). Typing in the lyrics box, choosing a hymn and Add hymn are undo steps, as R32 says for the other editors.
- A hymn that is gone from the shared library (deleted elsewhere) keeps its lyrics editable for this service. Save for everyone and Delete for everyone are off for it, because there is no shared version to change.
- A save, add or delete that fails for any other reason shows in the same "Hymn not saved" dialog, with "Couldn't save the hymn for everyone. Your text is kept." (or, for a delete, "Couldn't delete the hymn. Nothing was changed.") and an OK button.
- The messages the shared library records are "Update hymn: <title> (by <name>)", "Add hymn: <title> (by <name>)" and "Delete hymn: <title> (by <name>)". Only the developer sees them.
- A new hymn gets the language `en` and no other titles.
- The migration tool is a developer-only Gradle task, like the template check: `./gradlew :app:migrateHymns -Parchive=<folder> -Pdatabase=<path to HymnDatabase.db> -Pout=<folder>`. Title variants it merges into one hymn become that hymn's other titles (`aliases`), so a search finds them. A hymn whose lyrics hold Chinese characters gets `language: zh-Hant`, every other hymn `en`. The report's possible duplicates are hymns whose first lines match after ignoring case, spaces and punctuation.

## Q1. [Designer] What does Discard my changes do on a new hymn that was never saved?

For a shared hymn, Discard my changes goes back to the shared version (FR7.5). A hymn made with New hymn… and not yet saved for everyone has no shared version to go back to. The same is true after its save was refused because someone else took the title first (AC7.4.4).

A. Discard my changes is on for it and removes the new hymn from the row. The confirmation reads "Discard 'Love Incarnate'? It was never saved for everyone, so it will be removed from this slide. This can't be undone.", and the row then shows "⚠ Choose a hymn". (Recommended: one clear way to drop a new hymn, with the usual confirmation.)
B. Discard my changes is off for a new hymn. To drop it, the operator chooses another hymn from the drop-down.
X. Other (please specify)

[Answer]: A

## Q2. [Designer] What does the editor show while a hymn action runs, and after it works?

Save for everyone and Delete for everyone go to the shared library and can take up to 30 seconds. The mockups draw the confirmations and the conflict dialog, but nothing for the wait or for a success. Reload all hymns has its progress dialog, but no success message either.

A. A line under the three buttons, like the line next to Check for updates in Settings. While the action runs it says "Saving for everyone…" or "Deleting for everyone…", and the three buttons and the lyrics box are off. Then it says "✔ Saved for everyone." or "✔ Deleted for everyone.", and the line goes when the operator types, chooses another hymn or selects another row. After Reload all hymns works, the line next to its button in Settings says "✔ Every hymn was reloaded." (Recommended: the operator sees that something is happening and that it worked, where they are looking, with no extra dialog.)
B. The same wait line with the buttons off, but no success line. The "● Only on this computer" mark going away (after a save) or the "no longer in the shared library" note (after a delete) shows that it worked, and Reload's progress dialog just closes.
C. A small blocking progress dialog for save and delete, like Reload's, and no success line.
X. Other (please specify)

[Answer]: A

## Q3. [Designer] What happens when the operator chooses another hymn in a row that has unsaved lyrics changes?

A row's local edit belongs to the hymn it was made on. Choosing another hymn from the drop-down replaces the row's hymn, so the typed lyrics would no longer be in this service. Undo (Cmd+Z or Ctrl+Z) already takes back a hymn pick, for up to 50 steps until the app closes (R32).

A. The other hymn replaces it without asking, and undo brings back the old hymn with its edit. (Recommended: no extra dialog, and undo restores the typed lyrics.)
B. The app first asks "Your changes to 'Love Incarnate' are only on this computer and will be lost. Choose another hymn anyway?", with Cancel as the default button and Escape cancelling.
X. Other (please specify)

[Answer]: B

## Q4. [Developer] How does the migration tool write each hymn's title?

In the past PPTs the hymn titles are in capitals, for example "HE WILL HOLD ME FAST (1/5)". The slides write every title in capitals anyway (U3), so the title in the hymn file shows only in the drop-down, the slide list and the save messages. The 5 test hymns in AutoPPTData use ordinary capitals ("What a Friend We Have in Jesus"). The legacy `HymnDatabase.db` has its own titles for the hymns it holds.

A. The database's title when the database has the same hymn (titles compared ignoring case and punctuation), otherwise title case: each word starts with a capital, and small words such as "a", "an", "and", "in", "of", "on", "the" and "to" stay lower case unless they come first. The report lists every title made by title case, so you can fix any in review. (Recommended: the drop-down reads like the test hymns, and the database's spelling wins where it has one.)
B. Title case for every hymn, without using the database's titles.
C. Keep the capitals as they are on the slides.
X. Other (please specify)

[Answer]: B (but small words such as "a", "an", etc. should stay as lower case)

## Q5. [Developer] Do other slides in the past PPTs have titles ending in "(n/N)"?

The tool treats every slide whose title ends in a counter such as "(2/5)" as a hymn slide (FR8.3). If other slides in the old PPTs also carry a counter, for example a Bible passage or announcements that run over two slides, they would come out as proposed hymns.

A. No, only hymn slides have the counter. The tool follows FR8.3 as written, and any stray one shows in the report for you to delete in review. (Recommended, if it matches the PPTs: the simplest rule.)
B. Yes. The tool also skips slides whose title, without the counter, reads as a Bible reference (such as "JOHN 8:12-20") or is one of the other slide titles (Announcements, Supplications, Catechism, Spiritual Wisdom and Profound Sayings), and the report lists the titles it skipped.
X. Other (please specify)

[Answer]: A; however, a rare few hymns do exists where they exists as 1 slide only (no "n/N" marker, just the title in full caps), if they are hard to detect, we can ignore them in the migration given how little they are

## Consolidated Summary Confirmation

- Q1 (A): Discard my changes is on for a new hymn that was never saved for everyone. Its confirmation reads "Discard 'Love Incarnate'? It was never saved for everyone, so it will be removed from this slide. This can't be undone.", and confirming removes the hymn from the row, which then shows "⚠ Choose a hymn".
- Q2 (A): a line under the three hymn buttons says "Saving for everyone…" or "Deleting for everyone…" while the action runs, with the buttons and the lyrics box off, then "✔ Saved for everyone." or "✔ Deleted for everyone."; the line goes when the operator types, chooses another hymn or selects another row. After Reload all hymns works, the line next to its button in Settings says "✔ Every hymn was reloaded."
- Q3 (B): choosing another hymn in a row with unsaved lyrics changes (a local edit, or a new hymn not yet saved for everyone) first asks "Your changes to 'Love Incarnate' are only on this computer and will be lost. Choose another hymn anyway?", with Cancel as the default button and Escape cancelling. Cancel keeps the row as it was. A confirmed pick is still an undo step, as R32 says.
- Q4 (B, with David's note): the migration tool writes every hymn title in title case and does not use the database's titles. Each word starts with a capital; small words (a, an, and, in, of, on, the, to and similar) stay lower case unless they come first.
- Q5 (A, with David's note): only hymn slides carry the "(n/N)" counter, so the tool follows FR8.3 as written, and any stray result shows in the report for the developer to delete. A one-slide hymn whose bare title is never seen with a counter anywhere in the archive is not detected; operators add any such hymn later with New hymn…. FR8.3's existing rule stays: a bare title is still recognised when the same title appears with a counter elsewhere.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
