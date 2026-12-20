# Code Summary: u3-layout

U3 builds the full layout of every slide type in `core`: the balanced `Paginator`, `PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout`, the title rules (`Titles`), the dates (`ServiceDates`) and the settings check (`SettingsCheck`). `MakeSlidesRun` runs a whole service through them; `SlideWriter` writes the new formatting into Google Slides; `EsvClient` gives each verse its chapter and each passage the ranges ESV parsed. Plan Steps 1 to 15, with Step 14a (the developer-only S2 rows, Q15) and the Q18 to Q20 corrections, are built and committed through 68106a0; the S2 record (Q21) and the stage review's fixes are built and not yet committed. Spike S2 passed on 2026-12-19 (see "Spike S2" below).

## Files created and modified

The 71 application-source paths are listed in `source-manifest.json`. By module:

| Module | Created | Modified |
|---|---|---|
| `core` main | `config/LayoutKind`, `config/SettingsCheck`, `dates/ServiceDate`, `dates/ServiceDates`, `dates/package-info`, `layout/HymnLayout`, `layout/SimpleSlideLayout`, `layout/SlideText`, `layout/TextBlockLayout`, `layout/Titles`, `model/VerseRange` | `config/Configuration`, `config/FontMap`, `config/FontMetrics`, `config/LayoutSettings`, `config/SlideType`, `layout/ChapterReferences`, `layout/LayoutException`, `layout/Paginator`, `layout/PassageLayout`, `model/Hymn`, `model/HymnBlock`, `model/Passage`, `model/PlannedSlide`, `model/Style`, `model/Verse`, `run/MakeSlidesRun`, `run/RunRequest`, `messages.properties`, `build.gradle.kts` (commonmark-java 0.33.0), `gradle.lockfile` |
| `core` tests | `LayoutKindTest`, `SettingsCheckTest`, `ServiceDatesTest`, `HymnLayoutTest`, `SimpleSlideLayoutTest`, `SlideTextTest`, `TextBlockLayoutTest`, `TitlesTest`, `ModelRecordsTest` | `CachesTest`, `AutoPptDataFilesTest`, `ConfigurationTest`, `DevConfigFolderTest`, `PaginatorTest`, `PassageLayoutTest`, `MakeSlidesRunTest`, `ConfigFiles` (test fixture), the test copies `layout.yaml`, `slide-types.yaml`, `fonts.yaml`, `presets/normal.yaml` |
| `google` | none | `PresentationReading`, `SlideWriter`, `SlideWriterTest` |
| `esv` | none | `EsvClient`, `EsvClientTest` |
| `library` | `HymnFileTest` | `HymnFile`, `LibrarySyncTest` |
| `app` | `slice/S2Rows` (developer only, Q15) | `AppModule`, `SliceViewModel`, `build.gradle.kts` (`-Ps2Rows` on the `run` task), `AppModuleTest`, `SliceViewModelTest`, `PortCallsOffUiThreadTest` |
| all five | none | `gradle.lockfile` of `app`, `esv`, `google`, `library` (Step 1 relocked every module after adding commonmark-java) |

## Key implementation decisions

David's decisions Q1 to Q21 are recorded word for word in `code-generation-plan.md`, "Decisions". In short:

- **Settings (Q1 C, Q13):** each setting is required only where it is used. `safetyMargin` and `lineHeight` for the five paged kinds; `sideInset` and `widthScale` for those and every type whose title is measured. The small title size is per slide type: `titleSmallScale` in `slide-types.yaml` (above 0, at most 1), times the `{Title}` box's own size, rounded down. `layout.yaml` has no `titleSmallSize`.
- **Balancing (Q3, Q4, Q5):** fill gives the fewest slides; one dynamic-programming pass then picks the split with the smallest sum of squared line counts, earlier slides fuller on a tie. A reference or source line is never cut from the unit before it: that unit is split at a line first. When not one line fits beside the reference, it goes alone on the next slide.
- **Hymns (Q6, Q10):** a hymn file is the lyrics as pasted, blocks split at blank lines, no headers, no `arrangement`. A hymn row carries the `Hymn` itself; the run has no library port.
- **Text blocks (Q7 B, Q8 B, Q9):** whole paragraphs move; only a paragraph taller than a slide is split at sentences into even parts, a sentence at a word. Unsupported Markdown is written as plain text with no warning. Every single Enter is a new line.
- **The run (Q11, Q12, Q14):** one settings check before any ESV call; a `switch` over `LayoutKind` with no default. When a row is a Problem, the rows that checked out fine are Skipped and no PPT is made. The Chinese Monthly Scripture row of a finished run is To do with "add the Chinese verse picture to slide N". `rowStarted` is sent when work on each row begins.
- **S2 and its corrections (Q15 to Q21):** S2 runs with the developer-only `-Ps2Rows`; several rows In progress at once, and a scale that rounds a title to 0, are accepted; announcements, supplications and Spiritual Wisdom on `autoppt:title-text 2` and a new `prayer-of-confession` type on `autoppt:title-text 5`; Spiritual Wisdom's 2-line title is not shrunk; the verse start uses `verseNumberScale`; S2 passed.
- **Writing (Step 12):** title size and the hymn `{Text}` shift in the row's batch; every other style first, then the bullets from the last paragraph to the first, each with its level's indents; the speaker note after `clearNotes`, read and written only when the notes are empty.

Readings made during the build, confirmed by David or the orchestrator, or left for David (see "Open"):

- `RunRequest` carries the service date; `MakeSlidesRun` gets the configuration snapshot; the slice window sends the coming Sunday's date (accepted).
- A row whose slide type is not in the shared library stops the run like a missing setting (`key="type"` in its WARN line).
- `SlideWriter` remembers, per copy and row, the slides of each row whose batch went through, so a retry after a failed note goes straight to the note and the batch is never sent twice.
- `EsvClient` takes each passage's first chapter from `passage_meta[i].chapter_start[0]` (the text reply has no id per verse) and later chapters from the `[c:n]` numbers. A passage with no verse id is `Malformed`, and so is a reply with no `parsed` ranges (`ESV_PASSAGE_NO_PARSED`, from the stage review), which the layout would otherwise report as verses the ESV leaves out.
- A passage whose parsed ranges run from one book into the next ("Genesis 50-Exodus 1") stops its row with "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." (BR2.9, Q22, from the stage review's cross-book finding, R-03). The check reads the book part of the verse ids ESV already returns, and runs before the BR2.8 "leaves out" check.
- A chapter's reference never runs past the last verse ESV returned in it, also when ESV parsed the range past the chapter's end ("Psalm 23:1-10" gives "—Psalm 23:1–6"; from the stage review, BR2.7 "clipped to the chapter").
- The fixed slide strings are in `SlideText` (dashes, "…", the hymn counter, the date endings).

## Test coverage

- Full `./gradlew build --no-daemon --rerun-tasks` in the scratch copy, 2026-12-20, after S2 and the stage review's fixes: passed. Spotless, compile, every module's tests, the `core` 80% line floor and the bundled-font check.
- Tests: 614, no failures: `core` 407, `esv` 26, `google` 64, `library` 31, `app` 86 (after Q22).
- `core` line coverage: 2260 of 2393 lines, 94.4% (floor 80%).
- Test-first for every `core` rule (plan Steps 2 to 11, as the plan orders, and also the Step 14 test copies and the Q13, Q14, Q18 to Q20 changes); implement-then-test for the adapters and the developer-only S2 rows (Steps 12, 13 and 14a), as the plan orders. The fixes from the stage review (the reference range clipped to the chapter's last returned verse, a reply with no `parsed` refused as malformed, and a passage across two books stopped with its own message, Q22) were also test-first.

## Tests written but not executed in this stage

- **Spike S2** (BR1.1, FR17.1): a manual check of one real PPT in Google Slides, run by the developer, not by this stage's build; it passed on 2026-12-19 (see below).
- **The other two CI platforms:** `.github/workflows/build.yml` runs the build on `windows-2025`, `macos-15` and `macos-15-intel`. This stage ran it on this Mac only; the Windows and Intel runs happen on the next push to `main`.
- **Real services:** the Google, ESV and library clients are tested against fakes (team.md). Only S2 and the manual check before each release use the real services.

## Deviations from the plan

- Step 4 also changed `EsvClient` so the build compiled (chapters counted from 1 and no parsed ranges until Step 13, both marked TODO); Step 13 removed both TODOs.
- Step 11: `MakeSlidesRun` also stops on a row whose slide type is not in the library (not named by the plan).
- Step 12: the "once on a retry" note needed `SlideWriter` to remember which rows' batches went through, because the run retries `writeRow` as a whole. The plan's "paced with the other writes (A-08)" has no pacer in the code, so nothing was added for it.
- Step 13: `AppModule` already matched the plan from Step 11; only the generator was moved behind `AppModule.hymnGenerator()` for the test. The wiring test cannot see which generator a run holds.
- Step 14: Q13 replaced the planned `titleSmallSize` line; the two planned messages already existed from Steps 6 and 11.

## AutoPPTData changes the developer still has to apply

Nothing under `/Users/david/Documents/AutoPPTData` was edited. The exact lines are in `functional-design/functional-spec.md`, "The AutoPPTData changes". After them, each file is byte-identical to this project's copy in `core/src/test/resources/autopptdata/config/`:

1. `config/slide-types.yaml` (the whole file is given in the spec): add `reference-titled-passage` and `prayer-of-confession` (on `autoppt:title-text 5`, Q19); move `announcements`, `supplications` and `spiritual-wisdom` to `autoppt:title-text 2` (Q18); give `offering` the default title "Offering"; change the `sermon-header` tag to `autoppt:title-text 13` and the `chinese-monthly-scripture` tag to `autoppt:title-text 2`; delete the `title-only` type; add `titleMaxLength` to every type with a `{Title}` (sermon-header 120, 40 for the rest as working values) and `titleSmallScale: 0.8` to every one of them but sermon-header (`spiritual-wisdom` gets `1.0`, Q20); add the header comment.
2. `config/presets/normal.yaml` (the whole file is given in the spec): the comment, and five rows (rows 6 and 8 retitled, rows 12 and 19 to `reference-titled-passage`, row 16 Prayer of Confession to `prayer-of-confession`, Q19).
3. `config/layout.yaml`: the comment changes, and add `sideInset`, `verseTextStart`, `verseNumberScale` (0.65, Q20), `blockGap`, `paragraphGap`, `hymnSplitFrom` and `hymnSplitTo`. Keep `sourceIndent`.
4. `config/fonts.yaml`: the `widthScale` comment.

Until they are applied, a U3 build makes no slides ("A setting is missing from the shared library. Ask the developer."), and `AutoPptDataFilesTest`'s statement that the test copies match AutoPPTData is untrue. The U2 build ignores the new keys, so they can be applied at any time. The `titleMaxLength` 40s and every `titleSmallScale` 0.8 are starting values for the developer to set.

## Spike S2

S2 is the first real Make slides run after the hanging indent with a tab is built; the developer judges it (BR1.1). A fail is recorded and Code Generation waits for his decision, with no spacing fallback (BR1.2).

**How it runs (Q15, plan Step 14a):** the window built in U2 has one passage field. Started with the developer-only Gradle property `-Ps2Rows`, it adds the Announcements and Spiritual Wisdom rows below after the typed passage row, their text fixed in `app/src/main/java/autoppt/app/slice/S2Rows.java`, so one Make slides makes all three in one PPT. The packaged app never sets the property; without it the window is as before.

**Before you start:** apply the AutoPPTData changes (see "AutoPPTData changes the developer still has to apply" above), or run with this project's test copies, which already hold every change. The three S2 rows all use the template slide tagged `autoppt:title-text 2` (Q18; before Q18 the Announcements and Spiritual Wisdom rows used `autoppt:title-text 3` and `autoppt:title-text 5`).

**The command**, from the AutoPPT folder in your own terminal:

```sh
cd /Users/david/Documents/AutoPPT
./gradlew --no-daemon :app:run -PdevConfigDir=core/src/test/resources/autopptdata/config -Ps2Rows
```

After you have committed the AutoPPTData changes, `./gradlew --no-daemon :app:run -Ps2Rows` uses the downloaded library instead. The log's start-up WARN line names the configuration folder when `-PdevConfigDir` is used.

**How to enter it:** type `Psalm 119:9-10; Psalm 119:97-104` in the passage field and press Make slides. You type nothing else: rows 2 and 3 come from `S2Rows`. The window's one row line shows the latest row event of the three rows, so it ends on the last row's state; a Problem on any row shows there with its reason. When the run finishes, the PPT opens from its link.

**The rows:**

1. Bible Passage, passage `Psalm 119:9-10; Psalm 119:97-104`.
2. Announcements, title `Announcements`, text (Markdown):

   ```markdown
   Welcome to everyone joining us this morning.

   9. Bible study meets on Wednesday at 7:30 pm in the fellowship hall.
   10. The church picnic is on Saturday, October 3rd, at Riverside Park. Bring a dish to share and a folding chair, and sign up at the welcome table so we know how many people are coming.
   ```

3. Spiritual Wisdom, title `Spiritual Wisdom and Profound Sayings`, text `We must accept finite disappointment, but never lose infinite hope.`, source `Martin Luther King Jr.`

**What to check in Google Slides:**

- Verses: each verse number is raised; the verse text starts after the number and every wrapped line of a verse lines up under its first word (the hanging indent), with no extra spaces.
- References: Psalm 119:9-10 and Psalm 119:97-104 each start a new slide; each ends with its reference line "—Psalm 119:9–10" and "—Psalm 119:97–104", with an en dash between the verse numbers, right-aligned and kept in from the right edge; no stanza heading (Beth, Mem) appears in the text.
- Balance: the slides of Psalm 119:97-104 hold about the same number of lines, the earlier ones a little fuller if not even, and no slide starts with the reference line on its own.
- Numbered items: "9." and "10." line up, and both items' text starts at the same point; item 10's second line lines up under its first word, not under the number.
- Source line: "— Martin Luther King Jr." is the last paragraph of the last Spiritual Wisdom slide, right-aligned and kept in from the right edge, and not alone on a slide.
- Titles: every slide title is in capitals ("ANNOUNCEMENTS", "SPIRITUAL WISDOM AND PROFOUND SAYINGS"); a title too long for one line is on 2 lines at the smaller size.

**Result:**

- First run (old tags): the formatting passed, but the slide types pointed at the wrong template layouts; fixed by Q18 and Q19.
- Second run (2026-12-19, the new tags): **passed for formatting** on the new tags, except two points, both fixed (Q20, plan "Decisions"): line distribution good, hanging indent on the new line even, everything else good. The two points:
  1. The `SPIRITUAL WISDOM AND PROFOUND SAYINGS` title should not shrink on 2 lines: `spiritual-wisdom` now has `titleSmallScale: 1.0`.
  2. The gap between the verse number and its first word was a bit too far, even with a 3-digit number. The layout measured the number at the full body size, but it is written raised, which Slides draws smaller. The new `layout.yaml` setting `verseNumberScale` scales it.
- Third run (2026-12-19, with Q20's fixes): **PASSED**. David: "The gap looks good now. Everything is now good" (Q21). `verseNumberScale: 0.65` is the value S2 checked.

**S2: PASSED (2026-12-19).**

## Open

- Settled by David (plan "Decisions"): Q15, S2 runs with `-Ps2Rows`; Q16, several rows "In progress" at once under Q14 is accepted; Q17, a `titleSmallScale` that rounds a title size down to 0 is an accepted, untested edge case (the row fails to measure); Q18 and Q19, after S2's first run, the layout tags: announcements, supplications and Spiritual Wisdom on `autoppt:title-text 2`, a new `prayer-of-confession` type on `autoppt:title-text 5`, no type on `autoppt:title-text 3`, the Offering on `autoppt:offering` only.
- Q20 and Q21: S2 passed on its third run; `spiritual-wisdom`'s `titleSmallScale` is 1.0 and `verseNumberScale` is 0.65.
- Still working values: the `titleMaxLength` 40s, which the developer sets after the first real hymns (functional-spec "Open"). `BR1.1` is OK in `traceability.json`.
