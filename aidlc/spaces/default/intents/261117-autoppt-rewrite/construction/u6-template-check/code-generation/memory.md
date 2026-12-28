<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-28T02:41:00Z Step 8: the design gives no wording for a configuration that cannot be read from the library cache, so the check prints "Check template can't read <file> (<code>)." with config/ dropped, the file being the last one read. A developer folder problem prints the DevConfigProblem message as is.
- 2026-12-28T02:41:00Z Step 8: when the owner-only folders cannot be made, the check prints the unexpected-problem line and exits 2 without logging, since a logger would create the logs folder with ordinary access. Main exits silently there.
- 2026-12-28T02:31:25Z Opening Passage {Title}: built as decided (checked for box size and font, BR2.3 only, not added to the BR3.1 bold key). The run writes an empty title there and never measures it (ServiceBuilder.runRow sends an empty title; Titles.fit returns before measuring), so the reason given in rules.md BR2.1 is not accurate.
- 2026-12-28T02:22:17Z Step 5, BR3.3: the font keys named on a measurement-font-not-bundled line are the checked keys (the rule's trigger) that map to that font, in alphabetical order, not every fonts.yaml key that maps to it.
- 2026-12-28T02:22:17Z Step 5, BR3.1: every slide with a tag a type names is checked, static ones included; a static slide adds nothing because the reader lists fonts only for boxes that hold a placeholder, so no static skip is coded (AC13.3.3).
- 2026-12-28T02:22:17Z Step 5, BR4.1: Problem.file holds the name Configuration and the run's log use (config/fonts.yaml and so on), while the report lines in functional-spec show the bare file name, so Step 8's printer must drop the folder. An unknown layout kind is marked by Problem.unknownLayoutKind, since SettingsCheck gives it in the same shape as a missing setting and the report prints it as its own line.
- 2026-12-28T02:22:17Z Step 5, BR5.4: what a problem names is compared as plain strings: a setting by file, slide type key (none first) and setting; any other problem by its subject, so two placeholder problems on one slide are ordered by placeholder name.
- 2026-12-28T02:14:58Z u6 Step 4: a passageTag counts as a tag a slide type names (BR1.1) only for the sermon layout kind, the one kind that writes on it.
- 2026-12-28T02:14:58Z u6 Step 4: a measured placeholder with neither box size nor font gives two placeholder-unmeasurable problems, one for each, so each report line names one (BR2.3).
- 2026-12-28T02:14:58Z u6 Step 4: no-hymn-background and the hymn title's anchoring are checked whatever the slide types say, and the hymn-background tag is never a heads-up (BR1.3, BR1.4, BR3.2).
- 2026-12-28T02:14:58Z u6 Step 4: problem subjects are the tag or placeholder as written, "a schedule role" for a schedule without one, and "{Title}" for hymn-title-not-top; tag-missing lists slide type keys in configuration order.
- 2026-12-28T02:10:00Z Step 3: KindNeeds is a record with a static of(type, tag) and an and(other) merge; each need carries tableCellAllowed so the schedule Date may sit in a table cell, and a merge allows a cell only when both types do.

- 2026-12-28 (developer, Step 2): until Step 6, the google TemplateReader.viewersMayCopy throws UnsupportedOperationException naming that step; no main code calls the method yet apart from the TemplateInfoCache pass-through.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-28T02:22:17Z Step 5 test-first: before the red run, Problem got its two new components (file, unknownLayoutKind) as data only, so the new tests compiled and failed on assertions rather than on compile errors. No checking code was written before that run.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
- 2026-12-28: For David (decision recorded): code review-01 Minor, the configuration-unreadable line shows an internal code such as (CONFIG_MISSING); recommended: drop it. Not fixed after the READY verdict, so the verdict stands until he answers.
- 2026-12-28: For David (decision recorded): the Slides documentation for contentAlignment could not be opened here. From memory it says an unset value is inherited from a parent placeholder, and without one follows the editor's default for new shapes (top for a text box, middle for most other shapes). BR3.2 counts unset as top. Recommended: keep it, and check the real hymn background's title box in the walk-through.
- 2026-12-28: For the orchestrator: the Opening Passage {Title} box decision rested on the run measuring that title; it does not (ServiceBuilder sends an empty title, Titles.fit measures nothing). The check can now fail a template whose run works. rules.md BR2.1 wording corrected to say so.
- 2026-12-28T02:31:25Z Plan Step 6 asks to confirm in the Slides documentation that an unset contentAlignment is drawn at the top. It could not be opened from the build session, so the assumption behind BR3.2 is still unconfirmed.
- 2026-12-28: After U6: inception/units-generation/unit-of-work-dependency.md still lists U6 as depending on u2-first-slice only, while unit-of-work.md now says u2, u3 and u4 (Step 1). Left as it is on the orchestrator's word, since it can change the build order; update it (archive first, mark Changed) once U6 is done.
- 2026-12-28: David kept the current plan after the Decisions section was added ("Keep the current plan"); recorded as decision 7b902718.
- 2026-12-28: Infrastructure Design review-01 Minor 1 (developer-visible): ./gradlew ends with 1 on any failure, so its exit code cannot tell found problems from could not run. Plan Step 9 keeps the design (the program's 0, 1 or 2 shows in Gradle's failure line; the report's last line names the outcome) and the question goes to David with that recommendation.
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
