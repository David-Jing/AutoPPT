# Code Generation Plan: u3-layout

## Summary

- Builds: the full layout logic in `core` (balancing paginator, passage, hymn, text-block and simple-slide layouts, service dates, the settings check and one `LayoutKind` list), the run choosing a layout per row, and the U2-owned changes it needs (the plan and style shapes, the ESV verse chapters and parsed ranges, and `SlideWriter` writing the new formatting and the speaker note)
- Touches: `core/src/main/java/autoppt/core/` (`layout/`, `dates/`, `config/`, `model/`, `run/`), `core/src/main/resources/autoppt/core/messages.properties`, `core/build.gradle.kts` and `core/gradle.lockfile` (commonmark-java), `core/src/test/resources/autopptdata/config/` (the test copies), `esv/src/main/java/autoppt/esv/EsvClient.java`, `google/src/main/java/autoppt/google/SlideWriter.java` and `PresentationReading.java`, `app/src/main/java/autoppt/app/` (`AppModule`, `slice/`), and their tests
- Tests: about 150 new or changed JUnit tests (5 to 12 per component), test-first for `core`'s pure logic, test-after for the `esv`, `google` and `app` changes, against the existing fakes
- Adds: 1 data-model element no requirement names directly, `RunRequest.rows`; see Assumptions

Unit U3 `u3-layout` (kind `library`). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS.md` and `README.md` are the developer's and are not changed. Nothing under `/Users/david/Documents/AutoPPTData` is edited: the AutoPPTData changes listed in `functional-spec.md` ("The AutoPPTData changes") are the developer's to apply, and this build changes only the test copies in `core/src/test/resources/autopptdata/config/`. No secret file is read. Gradle runs only in a scratch copy outside the project folder (`unit-test-instructions.md`).

Inputs: `unit-of-work.md` (U3), `functional-spec.md`, `rules.md` (BR1.1 to BR8.4) and `entities.md` (Functional Design), `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `security-design.md` (S1 to S6, D1 to D8, "How `SlideWriter` writes D6") and `logical-components.md` (NFR Design), `cicd-pipeline.md` (Infrastructure Design), `contract-summary.md` (C2, C3, C4, C5, C7), `components.md`, `requirements.md`, `stories.md`, and the Testing Contract below.

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: custom\n- **Methodology evidence**: the interview (Q3) chose test-first (TDD) for the paginator and other pure logic, and test-after for the rest, so no single methodology fits.\n- These test and style practices apply to the AutoPPT repository only. The AutoPPTData repository holds only hymn Markdown and YAML config, with no code.\n- \"core\" is the Gradle module named in the design document, section 9 (the modules are core, google, esv, library and app). It holds the pure layout and pagination logic.\n- **Ordering**: Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.\n- We enforce an 80% line-coverage floor on the `core` module only (layout, pagination and other pure logic), checked in the automated build before merge. There is no coverage floor on the Swing UI or on the Google, ESV and shared-library adapters.\n- Network clients (Google, GitHub, ESV) are tested against fakes. The real services are used only in the spikes and the manual check.\n- Before each release we manually check one real PPT built in Google Drive."
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:ecc79e9afa1d2c0e831efbc8c0355a85c55b36410d589d97d21b7a327b167aee",
  "contract_sha256": "sha256:743ada8f045164912af94d18137bf9edf047d04eb96b9f980cbbe33694817c73"
}
```

Applied here: test-first (failing test, then code, then tidy while green) for every `core` step (Steps 2 to 11); implement then test for the `google`, `esv` and `app` steps (Steps 12 and 13). U3's tests are run by their test classes (`unit-test-instructions.md`); there is no U3 test tag (Changed 2026-12-16, plan approval: the tag step was removed at the developer's request and the later steps renumbered). Standard strategy: 5 to 8 tests per component (more where a step lists the corner sweep), unit tests plus integration tests at the run boundary (`MakeSlidesRunTest` against the port fakes) and the writer boundary (`SlideWriter` against recorded requests). The 80% line floor on `core` stays as it is.

## Steps

### Step 1: Build skeleton for U3 (D8; NFR15.1, NFR16.1)

- [x] `core/build.gradle.kts`: add `implementation(libs.commonmark)` (commonmark-java 0.33.0, already pinned in `gradle/libs.versions.toml`); regenerate `core/gradle.lockfile` with `--write-locks` in the scratch copy and copy it back. No other dependency, no new font file. (Changed 2026-12-16, u3-layout code-generation: the lock files of `app`, `esv`, `google` and `library` change too, each by one commonmark line, because those modules depend on `core` and commonmark is on their runtime classpaths; all five were regenerated and copied back, commit 02e8b21.)
- [x] Packages: `autoppt.core.layout` (existing), new `autoppt.core.dates`; the settings check and `LayoutKind` in `autoppt.core.config` (D1, D2).

### Step 2: `ServiceDates`, test-first (BR7.3, BR7.4; US3.1, US4.2, US10.2; AC3.1.x, AC4.2.x, AC10.2.x)

- [x] `autoppt.core.dates.ServiceDates` with an injected `java.time.Clock` (the computer's time zone): service date = today if Sunday, otherwise the next Sunday; next week's date = the Sunday after; the text "September 27th, 2026" with the ordinal ending as a `Superscript` range (1st, 2nd, 3rd, 4th, 11th to 13th, 21st, 22nd, 23rd, 31st). `ServiceDate` record (`serviceDate`, `nextWeekDate`, `headerText`) as in entities.md. 8 tests.

### Step 3: Configuration values and `LayoutKind`, test-first (BR8.1, BR8.4, S4, S5, D2; US13.2; AC13.2.3; NFR12.1)

- [x] `LayoutSettings` (C7, entities.md `LayoutSettings`): every value optional when read, with no fallback (`DEFAULT_SIDE_INSET` and `DEFAULT_REFERENCE_RIGHT_INDENT` removed): `verseGap`, `blockGap`, `paragraphGap`, `safetyMargin`, `sideInset`, `referenceRightIndent`, `verseTextStart`, `titleSmallSize`, `hymnSplitFrom`, `hymnSplitTo`, `emptyRoleText`. `sourceIndent` is no longer read (an unknown key is ignored, so AutoPPTData keeps it). A present value that is not a number or below its minimum (negative; `hymnSplitFrom` above `hymnSplitTo`) still makes `layout.yaml` malformed (S5).
- [x] `FontMetrics`: `lineHeight` and `widthScale` optional when read, with no fallback.
- [x] `SlideType` gains `titleMaxLength` (optional when read, 1 or more).
- [x] `autoppt.core.config.LayoutKind` enum: `PASSAGE`, `REFERENCE_PASSAGE`, `HYMN`, `TEXT_BLOCKS`, `QUOTE`, `HEADER`, `STATIC`, `SCHEDULE`, `TITLE_ONLY`, with `Optional<LayoutKind> of(String)` from the `slide-types.yaml` string (`passage`, `reference-passage`, `hymn`, `text-blocks`, `quote`, `header`, `static`, `schedule`, `title-only`). `SlideType.layoutKind` stays a string (C7).
- [x] `autoppt.core.config.SettingsCheck`: takes the `ConfigurationSnapshot` and the slide types of the service's rows; returns each missing setting (file, slide type key, key) by the table in rules.md BR8.4 and `functional-spec.md` ("The AutoPPTData changes"), and each unknown layout kind (`slide-types.yaml`, key, kind as written; Q7 A, Q10 A). Tests: every required key per kind missing in turn (a parameterized test), an unknown kind, a type not in the service not checked, all present gives nothing. 10 tests.
- [x] Update `ConfigurationTest` and `AutoPptDataFilesTest` for the optional values and the new keys.
- [x] (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C: David's answer under "Decisions" below.) `SettingsCheck` splits the per-font check: `safetyMargin` and every mapped font's `lineHeight` only for the five paged kinds (passage, reference-passage, hymn, text-blocks, quote); `sideInset` and every mapped font's `widthScale` for those five and for every type whose title is measured (the `titleSmallSize` condition: a `{Title}`, not sermon-header), so header and title-only need them too. `SettingsCheckTest` changed first (6 new parameterized rows, 2 new tests, the font test widened; 7 failed before the code change). Design documents archived in `archive/2026-12-19-u3-layout-code-generation/` and changed: `rules.md` BR8.4, `entities.md` (`safetyMargin`, `sideInset`, `FontMetrics`, `lineHeight`, `widthScale`), `functional-spec.md` (the settings table), `contract-summary.md` (C7 `safetyMargin`, `sideInset`, `metrics`).

### Step 4: Shared model changes in `core` (D6; C4, C5; Q28, Q5 A, Q8 A, Q9 A)

- [x] `Verse` gains `chapter` (from the ESV verse id; `startsChapter` is replaced by comparing chapters). `Passage` gains `parsedRanges` (a list of `VerseRange(first, last)` verse ids BBCCCVVV).
- [x] `PlannedSlide` gains `OptionalDouble titleSize` and `double textBoxTopShift` (0 elsewhere), with the existing `notes`.
- [x] `Style`: `BulletList(int level, double indentStart, double indentFirstLine)`; `NumberedList` removed; `HangingIndent`, `AlignEnd(indentEnd)` and `SpaceAbove` unchanged in shape.
- [x] Update the existing U2 code and tests that build these records (`PassageLayout`, `FakeBibleSource`, `FakeGoogleSlides`, `MakeSlidesRunTest`). Tests after: the record checks (negative shift, level below 0). 5 tests. (Done 2026-12-19: `FakeBibleSource` and `FakeGoogleSlides` build none of these records, so they are unchanged. The build also needed `EsvClient`, `SlideWriter` (the `NumberedList` case removed; bullets otherwise as before until Step 12), `CachesTest`, `EsvClientTest`, `SlideWriterTest`, `SliceViewModelTest` and `PortCallsOffUiThreadTest` changed. Until Step 13, `EsvClient` counts chapters from 1 within a passage and passes no parsed ranges, each marked TODO for Step 13. `ModelRecordsTest` has 6 tests.)

### Step 5: `Paginator` with balancing, test-first (BR3.1, BR3.2, D4, D5; US5.3, US12.6; AC5.3.x, AC12.6.1; NFR13.2, NFR13.4)

- [x] Fill in order (fewest slides; BR3.1), which fixes the slide count. Then balance by Q3 (see Decisions): one dynamic-programming pass over the filled units chooses, among every way to cut them in order into that many slides where every slide fits (heights with gaps), the split with the smallest sum of squared line counts, the earlier slides fuller on a tie; no move loop (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3). By Q4, there is never a cut between a keep-with-previous unit and the unit before it: before the fill, a unit that does not fit on an empty slide with the following keep-with-previous unit is split at a line, its last part (a continuation, no verse number) taking as many of its last lines as fit with it, gap included (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4). Heights measured once per row and kept in a list for that row only (D4). Splitting a unit taller than an empty slide is the caller's rule (a verse at a line, a block evenly, a sentence at a word); the paginator keeps U2's split at a line, and a hymn or text caller splits its units before they reach it.
- [ ] Tests: fewest slides; no overflow; 21 one-line units with room for 8 give 7, 7, 7; 14 lines with room for 10 give 7, 7; the 22-line tie gives 8, 7, 7; the chosen split's sum of squares is the smallest of every valid split with the same slide count, by brute force on several small rows with uneven units and a reference line (D5); the reference line stays with the last unit; a one-unit row; a split too-tall unit; the 100-slide service under `@Timeout(60)` (a guard, not a speed target) (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3). (Done 2026-12-19, redone for Q3: `PaginatorTest` has 18 tests, 10 for balancing; the brute-force test checks 40 seeded rows of 4 to 13 uneven units with gaps and, in about half, a reference line. The move-loop tests and the `eachStep` hook are gone. The pass keeps the best cost of the units from j on, on k slides, and reads the cuts from the front taking the longest first slide that keeps that cost, which is how the tie gives the fuller earlier slides. `PassageLayoutTest` needed no change.) (Done 2026-12-19 for Q4: `splitBeforeKept` runs before the fill; `PaginatorTest` has 20 tests, the 2 new ones checking the exact parts and the continuation mark with and without a gap, and the brute-force rows now include a unit near slide height before the reference and check that no slide starts with it; the brute force applies the same split and forbids every cut before the reference. `PassageLayoutTest` needed no change. The cut stays allowed only on a slide too small for one line beside the reference line, where nothing can be split off (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).)
- [x] Tests written first: the 21-unit and the brute-force tests failed under the move loop, then passed with the pass. For Q4 the two split tests and the brute-force test failed before `splitBeforeKept`, then passed (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).

### Step 6: `PassageLayout`, full, test-first (BR1.3, BR1.4, BR2.1 to BR2.8, BR6.1, BR6.2; US5.1, US5.2, US5.3, US5.4, US5.7; AC5.1.x, AC5.2.x, AC5.3.x, AC5.4.x, AC5.7.x)

- [x] W1: pieces at semicolons; `ChapterRun`s at each change of `Verse.chapter`; one `VerseStart` per row (the larger of `verseTextStart` and the widest raised number plus one normal space); each verse paragraph "number, tab, text" with the number `Superscript`, `HangingIndent(start, 0)` and `SpaceAbove(verseGap)` after the first on a slide; `referenceText` per chapter from `parsedRanges` (full chapter and verses, en dash in reference lines, hyphen in titles, ESV's own reference for a piece that is not continuous); the reference paragraph for `PASSAGE` rows with `AlignEnd(referenceRightIndent)`; titles by kind (row title on every slide, the chapter reference for `REFERENCE_PASSAGE`, none for Opening Passage), in capitals.
- [x] BR2.8: a piece whose returned verses all fall outside its parsed ranges stops the row with "The ESV leaves out '<reference>'. Choose another verse." (new `layout.esvOmits` message).
- [x] Tests: the worked examples and the corner sweep of `functional-spec.md` that concern passages (Genesis 1-2 both kinds, John 3:16, 18, Psalm 1, Genesis 1:30-2:3, 5, Matthew 18, Matthew 18:11, John 3:16-18, Psalm 119 verse start, a cleared title, a verse taller than a slide split at a line, a missing box size). The existing 26 `PassageLayoutTest` cases are kept where they still hold and changed where the rules changed. About 30 tests. (Done 2026-12-19: `PassageLayout.layout(row, kind, tag, title, pieces, template)` takes the layout kind and the row's title (empty for the Opening Passage; not used for `reference-passage`); titles are only put in capitals (`Locale.ROOT`), fitting is Step 7's. `ChapterReferences` is rewritten for BR2.7 from the parsed ranges, with "Psalms" written "Psalm" for one chapter (entities.md ChapterRun.book). A later part of a split verse hangs with `HangingIndent(start, start)`, so its first line starts at the verse start too (Q7 A). `LayoutException` gains `ESV_OMITS` and `esvOmits(reference)`, and `messages.properties` gains `layout.esvOmits` now (listed again in Step 14). `MakeSlidesRun` calls the new signature with `PASSAGE` and no title, as the U2 slice did (Step 11 replaces it); `MakeSlidesRunTest` and the `ConfigFiles` fixture gained `verseTextStart: 0`. `PassageLayoutTest` has 40 tests, 13 of them new; the 27 earlier ones are kept, with their expected texts changed to the tab after the number, the en dash in a reference line and the new reference forms.)

### Step 7: Title rules, test-first (BR6.1, BR6.2; US12.6; AC12.6.1)

- [x] Package-private `Titles` in `autoppt.core.layout`: upper case with `Locale.ROOT`; fit on one line at the template size, else 2 lines at `titleSmallSize` (sets `PlannedSlide.titleSize`); a title that does not fit on 2 lines is cut at the last whole word with "…"; the sermon-header title is the exception (template size, as many lines as it needs). Tests: Latin, CJK (unchanged), digits only, a Turkish default locale, the cut, 1-line never small. 8 tests. (Done 2026-12-19: `Titles.fit(title, templateSlide)` returns the text and an `OptionalDouble` size. It measures by width only against the slide's `{Title}` box (Q1 C): the box width less `sideInset` on each side, over the title font's `widthScale`; no box height, `safetyMargin` or `lineHeight`. `titleSmallSize` is read only when a title needs 2 lines. A single word too wide for 2 lines is cut inside the word. An empty title is not measured, and a slide tagged `autoppt:title-text 13` is never measured. `LayoutException` gains `TITLE_PLACEHOLDER_MISSING`. `PassageLayout` fits each chapter's title once, for both passage kinds, and sets `PlannedSlide.titleSize` on a 2-line title; `textBoxTopShift` stays 0. `TitlesTest` has 9 tests; `PassageLayoutTest` has 3 new ones (43), and its test template now has a `{Title}` box and `titleSmallSize`.)
- [x] Tests written first: `TitlesTest` failed to compile before `Titles` existed; 3 tests then failed on test fixtures whose boxes were too narrow, which were corrected before the green run.

### Step 8: `HymnLayout`, test-first (BR4.1 to BR4.7, D3; US6.1, US6.2, US6.3; AC6.1.x, AC6.2.x, AC6.3.x; NFR13.3)

- [x] W2: blocks in file order as written (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6: there is no arrangement); a lyric line too wide split at punctuation between `hymnSplitFrom` and `hymnSplitTo` of its length, else at the space nearest the middle; the title measured once with " (9/9)"; on 2 lines `titleSize` and `textBoxTopShift` (one title line at the size written) on every slide; paginated once with `blockGap`, a block taller than a slide split evenly; "TITLE (n/N)" or the bare title, the counter after a "…"; one background per hymn from a run-scoped pool with no repeat until used up, from an injected `RandomGenerator`. No credits slide.
- [x] Tests: the worked case "O LOVE THAT WILL NOT LET ME GO"; one-slide hymn; a block over two slides split in three; split at punctuation and at the middle; a seeded generator over more hymns than backgrounds (no repeat, then a fresh pool); no hymn background in the template gives the layout Problem. 10 tests. (Done 2026-12-19: `HymnLayout(measurer, settings, fonts, random).layout(row, tag, hymn, template)`; one layout per run holds the used backgrounds. The blocks are taken in file order; a block with no lines is left out (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6). `Titles.fit(title, counter, slide)` measures with " (9/9)" and leaves the counter out of the returned text, so the cut comes before it. The shift is one title line: the title font's `lineHeight` times `titleSmallSize` times the title box's line spacing, taken off the top of the capacity. `LayoutException` gains `HYMN_BACKGROUND_MISSING`. `HymnLayoutTest` has 11 tests and `TitlesTest` 1 more (10).)
- [x] Q6 (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6): the U2-owned `Hymn` drops `arrangement` and `HymnBlock` drops `header`; `library`'s `HymnFile` reads the lyrics as blocks split at one or more blank lines (empty or only white space), with no header pattern, and no longer knows `arrangement`, so a file that still has it keeps it in `extraFrontMatter`, unused. `HymnLayout` takes the blocks in file order (the TODO and its `IllegalArgumentException` are gone). Tests changed first: new `HymnFileTest` (6 tests), `HymnLayoutTest`'s arrangement test replaced by a chorus written twice, `LibrarySyncTest`'s test hymn written without headers. The open question on an unmatched arrangement name no longer applies.
- [x] Tests written first: `HymnLayoutTest` and the new `TitlesTest` case failed to compile before the code; one fixture (a text box too low once the title line was taken off) was corrected before the green run.

### Step 9: `TextBlockLayout`, test-first (BR5.1 to BR5.6, S6; US9.2, US9.3, US9.4, US9.5; AC9.2.x to AC9.5.x)

- [x] W4 with commonmark-java: bold, italic, links, line breaks, bullet and numbered lists; anything else as plain text, with no warning (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8: the editor warns); units are whole paragraphs, a list item counting as one, and only a paragraph taller than a slide is split at sentences into the fewest even parts, a sentence taller than a slide at a word (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7); plain-text numbers by BR5.2 (as written, all-equal counts up), numbered before pagination so numbers carry on, a split item shows no number on the next slide; `HangingIndent` at the widest number plus one normal space with a tab after the number; bullets as the leading tabs for their level and `BulletList(level, indent)` (Q9 A); sentences from `java.text.BreakIterator` (English); `paragraphGap`; the title repeated on every slide; for `QUOTE` (Spiritual Wisdom) the source line "— " last, `AlignEnd(referenceRightIndent)`; long words broken at a character boundary (BR5.6).
- [x] Tests: lists 1, 1, 1 across two slides; 3, 5, 7; nested lists; a wrapped bullet's indent; unsupported Markdown written as plain text (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8); two paragraphs that each fit move whole; a paragraph taller than a slide split at sentences into even parts; a sentence taller than a slide split at a word; a numbered item split across slides shows no number on the next slide (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7); a long word; emoji and right-to-left text; the source line kept last. 12 tests. (Done 2026-12-19: `TextBlockLayout(measurer, settings, fonts).layout(row, kind, tag, title, markdown, source, template)`, `kind` TEXT_BLOCKS or QUOTE. Each item's written number is read from the Markdown at the item's source position. A heading, code block, block quote or HTML block becomes one plain paragraph (a code block's lines as line breaks); a thematic break is left out. Every single Enter, a soft or hard line break, is the in-paragraph line break U+000B, and each line is measured on its own (Changed 2026-12-19, u3-layout code-generation, Step 9 Q9; was: a soft line break is a space). A paragraph with bold text is measured with the bold measurement font. An empty text gives one slide with the title and an empty `{Text}`. The source line is a keep-with-previous unit, so Q4 and Q5 apply through the `Paginator`. `TextBlockLayoutTest` has 17 tests.)
- [x] Tests written first: `TextBlockLayoutTest` failed to compile before the code; then 2 failed (a test range off by one, and a code block at the top level written as nothing), fixed in the test and in the code before the green run.

### Step 10: `SimpleSlideLayout`, test-first (BR7.1, BR7.2, BR7.5 to BR7.7; US4.2, US10.1, US11.1; AC4.2.x, AC10.1.x, AC11.1.x)

- [x] Header (title and `ServiceDate.headerText`), Sermon Header (sermon title and speaker, no date, on `autoppt:title-text 13`), Next Week's Schedule (each role, `emptyRoleText`, next week's date), Chinese Monthly Scripture (title only on `autoppt:title-text 2`, empty `{Text}`, the reminder in `notes`), static (copied as they are). Tests: each kind, an empty role, the reminder only on that slide, titles in capitals. 8 tests. (Done 2026-12-19: `SimpleSlideLayout(measurer, settings, fonts).layout(row, kind, tags, title, speaker, roles, date, template)` for `HEADER`, `SCHEDULE`, `TITLE_ONLY` and `STATIC`. The Sermon Header is the `HEADER` type whose tag is `autoppt:title-text 13`. Schedule roles are keyed by the template's `ScheduleRole.placeholderKey`; a role that is missing or only spaces gets `emptyRoleText`; `{Date}` is next week's date with its ending raised. The reminder text `CHINESE_REMINDER` is the F12 panel note's wording from high-level-design.md. Titles go through `Titles`. `SimpleSlideLayoutTest` has 8 tests; it failed to compile before the code.)
- [x] Q9 (Changed 2026-12-19, u3-layout code-generation, Step 9 Q9): in `TextBlockLayout` a soft line break is written as a hard one (U+000B) and each line is measured on its own. `TextBlockLayoutTest`'s soft-break test was replaced by one where every single Enter is a new line and a blank line a new paragraph, plus a numbered and bullet item with an Enter and a measuring test (19 tests); the three failed before the code changed.

### Step 11: `MakeSlidesRun` with the settings check and the `switch`, test-first (S2, S4, D2, D3; C3; US18.3; AC18.3.x; NFR13.2)

- [ ] `RunRequest` carries `rows` (see Assumptions); the slice window's one passage row becomes a one-element list. `MakeSlidesRun` holds `passageLayout`, `hymnLayout`, `textBlockLayout` and `simpleSlideLayout` as fields; after `TemplateReaderPort.read` and before any `BibleSource` call it runs `SettingsCheck` once: anything returned ends the run with no ESV request, no slides and "A setting is missing from the shared library. Ask the developer." (new `run.settingMissing` message), one WARN line per item (S2). Then per row: fetch the passage if any, map the type's string with `LayoutKind.of`, and `switch` over `LayoutKind` with no `default` branch. All or nothing and one event per row (C3) are unchanged. After a row's batch, a planned slide with a note gets it written (Step 12).
- [ ] Logging: INFO one line per row (slide type key, slide count, rule events); WARN for each missing setting and unknown kind and for an unmeasurable slide; no row text but the typed reference through `LogRef` (S2, NFR9.2).
- [ ] Tests against the port fakes: a missing setting stops before any ESV call; an unknown kind stops the same way; a service of one row per kind; a row Problem makes no PPT; the note slide; the log lines hold no passage text. About 12 new tests beside the existing 30.

### Step 12: `SlideWriter` and `PresentationReading` in `google`, implement then test (D6 items 1 to 4; Q8 A, Q9 A; FR5.8, FR9.6, FR11.2)

- [ ] Style requests in this order: every other style first at the planned offsets, then the `createParagraphBullets` requests last, from the last bullet paragraph to the first (preset `BULLET_DISC_CIRCLE_SQUARE`), each followed by `updateParagraphStyle` (`indentStart`, `indentFirstLine`) on that paragraph with its end moved back by the removed tabs. The `NumberedList` request is removed.
- [ ] `titleSize`: `updateTextStyle` `fontSize` on the new `{Title}` shape, `ALL`. `textBoxTopShift`: `updatePageElementTransform` `ABSOLUTE` on the new `{Text}` shape, `translateY` plus the shift and `scaleY` times (h minus shift) over h, in EMU (12,700 per point); the transform assumes an unrotated box (no rotation check). `PresentationReading.Shape` gains `size` and `transform`.
- [ ] Speaker note: remove the `SLIDES_WRITE_NOTES_NOT_IN_U2` refusal; after the row's batch, for a slide with a note, read the new slide's notes page (`speakerNotesObjectId`) and `insertText` the note at index 0, only when the shape is empty (a retry writes it once). `clearNotes` still runs first.
- [ ] Tests: a nested bullet (level 1) followed by a bold and a link range, the bullet request after both and both on the planned characters; two bullet paragraphs last to first with each indent's range; the `fontSize` request; the top-shift transform for a known unrotated box; the note written after `clearNotes`, only on its slide, once on a retry. 8 tests.

### Step 13: `EsvClient` and `AppModule`, implement then test (Q28, D3)

- [ ] `EsvClient` fills `Verse.chapter` from the verse id and `Passage.parsedRanges` from the reply's `parsed`. Tests against WireMock: one chapter, across chapters, a passage that is not continuous, an omitted verse (Matthew 18:11 returns 18:10 and 18:12). 5 tests.
- [ ] `AppModule`'s `RunFactory` builds the four layouts with `new` for each run and gives `HymnLayout` a new unseeded `RandomGenerator`; the wiring test checks two runs get different generators. 2 tests.

### Step 14: Wording, messages and test copies (S6, BR8.4; NFR18.1; US13.2)

- [ ] `messages.properties`: `run.settingMissing` "A setting is missing from the shared library. Ask the developer." and `layout.esvOmits` "The ESV leaves out ''{0}''. Choose another verse."; fixed slide strings ("— ", "…", the date endings, the hymn counter) as constants in `autoppt.core.layout`. A test searches the constants for "deck", GitHub, repo, commit, API and token; the existing `WordingTest` already covers `messages.properties`. 2 tests.
- [ ] Test copies in `core/src/test/resources/autopptdata/config/`: `layout.yaml` gets the lines of `functional-spec.md` ("Lines to add") with `sourceIndent` kept, and `titleSmallSize` as 80% of the template's `{Title}` font size rounded down (Q43 C; the developer gives the template's size at this step, see Assumptions); `slide-types.yaml` gets `titleMaxLength` on every type with a `{Title}` (sermon-header 120; working values for the rest, noted in `code-summary.md` for the developer to set); `fonts.yaml` comment change. `AutoPptDataFilesTest`'s byte-identical statement is noted as untrue until the developer applies the same changes to AutoPPTData.

### Step 15: Full build, spike S2 and documentation (BR1.1, BR1.2, SM1, W6; NFR13.1, NFR14.1)

- [ ] `./gradlew build --no-daemon` in the scratch copy: Spotless, compile, every module's tests, the `core` 80% floor, the font check. `spotlessApply` there if needed and copy the changed files back.
- [ ] Spike S2 (W6): the developer makes one real PPT from his own terminal with a Bible Passage row "Psalm 119:9-10; Psalm 119:97-104", an Announcements row with a numbered list holding items 9 and 10 and a wrapping item, and a Spiritual Wisdom row with a source, and judges it in Google Slides. The result (pass or fail and the PPT used) is recorded in `code-summary.md`; on a fail, Code Generation waits for his decision (no spacing fallback).
- [ ] `code-summary.md`, `source-manifest.json` and `traceability.json` (Step 5 of the stage), with the AutoPPTData changes the developer still has to apply.

## Story traceability

| Story | Steps |
|---|---|
| US3.1, US4.2, US10.2 | 2, 10 |
| US5.1, US5.2, US5.3, US5.4, US5.7 | 5, 6, 7, 13 |
| US6.1, US6.2, US6.3 | 5, 7, 8 |
| US9.2, US9.3, US9.4, US9.5 | 5, 7, 9 |
| US10.1, US11.1 | 10, 12 |
| US12.6 | 5, 6, 7 |
| US13.2 (AC13.2.3) | 3, 11, 14 |
| US18.3 | 11, 15 |

## Assumptions

- `RunRequest.rows` (Step 11): the run needs every row of the service to run the settings check once and to `switch` per row (D2, S4, contract C3's one event per row), but no document names the field. Each row carries its `RowId`, its `SlideType` key, its title and its content (a passage field, a hymn id, Markdown text, roles, a speaker). The U2 slice window sends one passage row; U4's service builder fills the full list.
- `titleSmallSize` (Step 14): Q43 C says Code Generation reads the template's `{Title}` font size. The build calls no Google service, so the developer gives that size when Step 14 starts; the number goes in the test copy and in `code-summary.md` for AutoPPTData.
- The `titleMaxLength` values in the test copy, except sermon-header's 120, are working values; the developer sets the real ones after S2 and the first real hymns (functional-spec "Open").

## Decisions

David's answers to the two questions left open after Step 3 (2026-12-19), as he gave them:

- [decided] Q1 (which slide kinds need the measuring settings): Option C, each setting is required by its use and only there.
  - `safetyMargin` and `lineHeight` (every font fonts.yaml maps): the five body kinds whose text is paged: passage, reference-passage, hymn, text-blocks, quote.
  - `sideInset` and `widthScale` (every font fonts.yaml maps): those five kinds, plus every type whose title is measured, which is the same condition that requires `titleSmallSize` (a type with a {Title}, but not sermon-header). So header (not sermon-header) and title-only need them too. Reason: Step 7's `Titles` measures title width only (one line at the template size, else 2 lines at titleSmallSize, else cut with "…"); it uses no box height. Sermon-header's title is never measured.
- [decided] Q2 (`referenceRightIndent` only for passage and quote): keep it as it is. No change.
- [decided] Q3 (balancing, after Step 5; supersedes the local move rule of Functional Design FQ3 B): Fill as before (BR3.1), which fixes the slide count, the fewest. Then, among all ways to cut the units, in order, into that many slides where every slide fits (heights with gaps, as the fill checks), choose the one with the smallest sum of squared line counts. On a tie, the earlier slides are the fuller ones (22 lines on 3 slides give 8, 7, 7, not 7, 7, 8). Whole units only; a unit taller than an empty slide is still split at a line first; there is never a cut between a keep-with-previous unit (the reference or source line) and the unit before it. 21 one-line units with room for 8 give 7, 7, 7; 14 lines with room for 10 give 7, 7. Built as a plain dynamic-programming pass over the units (best cost for the first j units on k slides), no move loop.
- [decided] Q4 (reference and source line, after Step 5 Q3): A keep-with-previous unit (the passage reference line, the Spiritual Wisdom source line) is never cut from the unit before it, so it never starts a slide on its own. When that unit and the one before it do not fit together on an empty slide, the unit before it is split at a line first: its last part takes as many of its last lines as fit on one slide with the reference line (gap included), and the rest stays before it as its own unit (split further at a line if it is still taller than a slide, as now). This is the one case where a verse that fits on a slide by itself is split (an exception to V2 and BR2.2), and it happens only for the last verse of a chapter that nearly fills a slide by itself. The split parts are units for the fill and for the Q3 pass, and the continuation part carries no verse number, as for any split verse.
- [decided] Q5 (after Step 5 Q4): In the edge case where not one line fits beside the reference line on a slide, the reference line goes alone on the next slide, as the code does now; no new error (an accepted, untested edge case). In every typical case the reference line is never alone on a slide (Q4).
- [decided] Q6 (hymn format, after Step 8; changes contract C6): A hymn file is its front matter, then the lyrics as the user pastes them, in the sung order. Blocks are separated by one or more blank lines (a line that is empty or only spaces); there are no block header lines such as "[v1]" or "[c]" and no `arrangement` key. A repeated chorus is pasted again where it is sung. Each hymn has one set of lyrics (no variants). Lines are kept as written, including repeat marks such as "(x2)". Make slides shows the blocks in file order. Reason: users simply paste hymns; labels and an arrangement make adding a hymn harder and nothing uses the block type.
- [decided] Q7 (text blocks: what the paginator cuts between): B. Paragraphs are the units: a paragraph (a list item counts as a paragraph) that fits on an empty slide moves whole, with `paragraphGap` between paragraphs, the Paginator's one gap, so the Paginator does not change. Only a paragraph taller than an empty slide is split, at sentence boundaries, into the fewest parts that each fit, as even as possible (like a hymn block split evenly); each part is measured and written as one paragraph (its sentences joined as written); a single sentence taller than a slide is split at a word (BR5.6). Reason: each paragraph stays whole where it can; the Q3 balancing then works on whole paragraphs, as it does on whole verses.
- [decided] Q8 (unsupported Markdown): B. The layout writes Markdown it cannot render as plain text and nothing else; Make slides shows no warning and logs none. Warning the user is the editor's job (U4), shown while the user types. Contract C4's `PlannedRow` does not change.
- [decided] Q9 (line breaks in text blocks, after Step 9): Every single Enter the user types is a new line within the paragraph on the slide (a CommonMark soft line break is written like a hard one). A blank line still starts a new paragraph, with `paragraphGap`. Reason: users type and paste plain text and expect a new line where they pressed Enter.
