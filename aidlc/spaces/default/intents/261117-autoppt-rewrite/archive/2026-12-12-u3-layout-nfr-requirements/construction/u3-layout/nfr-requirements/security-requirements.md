# Security Requirements: u3-layout

Unit U3 (kind `library`) is pure layout logic in the `core` module: the paginator, the passage, hymn, text-block and simple-slide layouts, the dates, and the settings check that `MakeSlidesRun` calls before the template copy (`construction/u3-layout/functional-design/functional-spec.md`, `rules.md` BR1.1 to BR8.4). It has no screen and its own code makes no network call. Because U3's kind is `library`, this stage writes no performance, scalability, reliability or observability file; the requirements that would go there are in this file and in `tech-stack-decisions.md`.

Every row follows from the inception requirements (`inception/requirements-analysis/requirements.md`), the team and project rules, and the developer's answers in `nfr-requirements-questions.md` (Q1 to Q6, confirmed 2026-12-12). Contract C2 (failure kinds and messages) and C7 (the configuration files) in `inception/contract-design/contract-summary.md` bound what U3 reads and what it reports.

## Requirements

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR9.1 | U3 never reads, holds or passes on a key, token or other setup-file secret. Its inputs are the configuration snapshot, the template info and one row's content. | NFR9; project rule on secrets; Q1 | Code review: no U3 class takes a `Secrets` value or a port that holds one |
| NFR9.2 | U3's log lines hold no service text. At INFO it logs one line per laid-out row: the slide type key, the number of slides, and the rule events (a title cut with "…", a verse split across slides, a 2-line title). At WARN it logs the settings check (the file, the slide type key and the missing key, one line each) and an unmeasurable slide (the slide tag and what is missing). It never logs verse, lyric, title, announcement, catechism or quote text; the typed reference may be logged, as FR15.4 allows. | NFR9; FR15.4; BR8.2, BR8.4; Q4 A | A test lays out a passage, a hymn and an announcement with known text and checks that no log line holds any of that text |
| NFR10.1 | U3's own code makes no network call. The ESV passages, the shared library (from GitHub) and the template info are fetched by U2's ESV, library and Google adapters and handed to U3, and the slides are written to Google by U2's adapter. NFR10's allowed services (Google, the shared library, the ESV API and the update check) are unchanged. | NFR10; BR8.3; Q1 B | U3's classes depend on no network port, and U3's tests run with no network |
| NFR12.1 | A U3 build loads an older configuration file. A setting that a slide type in the service needs but the file lacks does not fail the load; Make slides makes no slides and shows "A setting is missing from the shared library. Ask the developer." (BR8.4). The new keys are additive, so older builds ignore them and `schemaVersion` does not change. The developer adds every new setting to AutoPPTData before the first U3 build is used (functional-spec.md, The AutoPPTData changes). | NFR12 (Changed 2026-12-12, u3-layout nfr-requirements); FR13.3a; Q2 A | A test loads today's `layout.yaml` with a U3 build (it loads) and makes slides for a passage row (no slides, the message, one log line per missing key) |
| NFR13.1 | Every U3 rule is pure logic in `core`, written test-first (team.md), and counts toward `core`'s 80% line-coverage floor enforced in the build. The U2 model change U3 needs (each `Verse` carries its chapter, `Passage` carries ESV's parsed ranges) is in `core` under the same floor; reading the ESV verse ids and parsed ranges is in the ESV adapter, which has no floor and is tested against a fake. | NFR13; team.md Testing Posture; Q1 | The build fails when `core` line coverage is below 80% |
| NFR13.2 | Thorough tests cover the four parts NFR13 names: passage layout, pagination, text measurement and chapter references. Every other U3 part (hymn layout, text-block layout and numbering, titles, dates, the settings check) has one test for the main case and one for each corner case `functional-spec.md` lists. | NFR13; Q3 B | The test list holds these tests |
| NFR13.3 | The hymn layout takes its random source from outside: a `java.util.random.RandomGenerator` given through Guice. The app gives it a fresh, unseeded generator for each run; tests give it a fixed seed, so the no-repeat rule of BR4.6 is checked exactly. | NFR13; BR4.6; Q5 A | A test with a fixed seed checks the picks and the no-repeat rule over more hymns than backgrounds |
| NFR13.4 | U3 has no time target (NFR1 and NFR3 record time but do not fail on it). A test checks that BR3.2's balancing always ends, because each move narrows a difference and the moves are limited by the number of units, and that laying out a 100-slide service finishes in a test run without a timeout. | NFR1, NFR3, NFR13; Q6 A | Those two tests |
| NFR14.1 | Java 21, Spotless with google-java-format enforced in the build, Guice 7 constructor injection only, `core` uses only `jakarta.inject` annotations, and no Checkstyle. | NFR14; Q1 | The build fails on a Spotless violation |
| NFR15.1 | U3 measures text only with the bundled TeX Gyre Adventor through `TextMeasurer`, with the font chosen from `fonts.yaml`, and bundles no new font. | NFR15; Q1 | The existing `checkBundledFonts` build check passes with no new file |
| NFR16.1 | U3 adds no service and only free libraries: commonmark-java (already pinned, 0.33.0) and the JDK (`java.text.BreakIterator`, `Locale.ROOT` upper case). | NFR16; Q1 | The dependency list in the build report adds nothing for U3 |
| NFR18.1 | Nothing U3 writes into a slide or a message says "deck". Its new messages are "A setting is missing from the shared library. Ask the developer." and "The ESV leaves out '…'. Choose another verse." | NFR18; project rule; Q1 | A text search of U3's message keys and test fixtures for "deck" finds none |

## Threat considerations

U3 has no endpoint, no stored data and no secret, so it has no attack surface of its own. Its inputs come from the developer-controlled shared library and from ESV through U2's adapters, which already check what they receive (U2's NFR9 rows). The risks that remain are:

- **Service text in the log.** NFR9.2 limits the log to structure and keys.
- **A malformed configuration value** (a negative number, a split range out of order). BR8.1 treats it as a malformed file, as contract C7 says.
- **Very large input** (a 176-verse chapter, a hymn of many blocks). NFR13.4 checks that layout always ends and finishes within a test run.

## Requirements that do not apply to U3

| Inception NFR | Why not |
|---|---|
| NFR2 | Start-up: U3 does no start-up work. |
| NFR4 | Operating systems: U3 is plain Java with no platform code; U7 builds and checks each platform. |
| NFR5 | Ease of use is checked on the finished app (U4). |
| NFR6 | Slide quality is measured over 4 Sundays after launch; U3's part is its layout rules, checked by NFR13.2 and the manual check before each release. |
| NFR7 | Legacy retirement is checked after launch. |
| NFR8 | Keyboard and contrast: U3 has no screen. |
| NFR11 | Reliability of typed work: U3 writes no file. |
| NFR17 | Release safety belongs to U7. |

NFR1 and NFR3 are recorded under NFR13.4 (no time target, only a check that layout ends).
