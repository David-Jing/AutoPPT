## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T05:21:19Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | core/src/main/java/autoppt/core/layout/ChapterReferences.java > of(), the `to` of a range that ends in the same chapter | BR2.7 says the reference uses the range "clipped to the chapter", but the code clips only a range that runs into a later chapter. When the range ends in the same chapter, `to` is the parsed last verse as ESV gave it. `EsvClientTest.aReplyThatCoversEveryParsedRangeIsAPassage` records that ESV parses "Psalm 23:1-10" as [19023001, 19023010] and returns Psalm 23, which has 6 verses. With that reply, a Bible Passage row ends with the reference line "—Psalm 23:1–10" under six verses, and a reference-passage row gets the title "PSALM 23:1-10". No PassageLayoutTest covers a parsed range past the chapter's last verse. | Clip `to` to the last verse ESV returned in that chapter in every case, as the cross-chapter branch already does. Then add a PassageLayoutTest for "Psalm 23:1-10" (parsed 19023001 to 19023010, verses 1 to 6) that expects "—Psalm 23:1–6". | New |
| R-02 | Minor | core/src/main/java/autoppt/core/layout/PassageLayout.java > layout(), the BR2.8 check, with esv/src/main/java/autoppt/esv/EsvClient.java > parsedRanges() | EsvClient accepts a reply with no `parsed` and returns a Passage with no ranges ("none when it has none"). `ChapterReferences.inside` then finds no verse inside any range, so PassageLayout stops the row with "The ESV leaves out '...'. Choose another verse." The operator gets a wrong reason for what is really a bad reply. | Choose one place to handle a reply with no `parsed`. Either EsvClient rejects it as `Malformed` (for example `ESV_PASSAGE_NO_PARSED`), or the BR2.8 check skips a piece that has no ranges. Add a test for the choice. | New |
| R-03 | Minor | core/src/main/java/autoppt/core/layout/ChapterReferences.java > inside() | `inside` compares ids modulo 1,000,000, so it ignores the book (its comment says so). For a piece that crosses a book boundary, such as "Genesis 50-Exodus 1", the range runs from 050001 to 001022, no verse falls inside it, and the row stops with the BR2.8 "leaves out" message. `of()` would also name every chapter with the first book. Nothing in the rules or tests says whether a cross-book piece is supported. | Compare full BBCCCVVV ids. That needs the book on `Verse`, or a book-aware check against the ranges. Otherwise state that a cross-book piece is out of scope and give it its own plain message, with a test. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u3-layout/code-generation/code-summary.md > Test coverage, Key implementation decisions | Several figures in code-summary.md do not match the plan or the build output. (1) The coverage figure "2236 of 2368" comes from the 602-test run. The latest report, `AutoPPT-u3-scratch/core/build/reports/jacoco/test/jacocoTestReport.xml`, gives 2244 of 2376 lines covered (still 94.4%). (2) The summary says Q1 to Q14 are recorded, but the plan's "Decisions" holds Q1 to Q21. (3) The summary says test-first ran for "Steps 3 to 11 and 14"; the plan says Steps 2 to 11. (4) The plan's Step 15 full-build bullet still reports 602 tests, while the summary reports 609 for the full build. | Update the coverage line to the latest report, the decision range to Q1 to Q21, and the test-first step range. Record the 609-test full build, with Spotless and the font check, in plan Step 15. | New |
| R-05 | Minor | core/src/test/resources/autopptdata/config/layout.yaml > verseNumberScale comment | The summary says U3 is "built and committed through 68106a0". `git status` shows this test copy modified but not committed: the `verseNumberScale` comment was changed to "0.65 was checked on real slides in spike S2". functional-spec.md, which gives the AutoPPTData lines, already uses the new comment. The scratch copy holds the same text, so the tests cover it. | Commit the layout.yaml comment change, or say in code-summary.md that it is still uncommitted. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine state lookup source-changes u3-layout` compared with source-manifest.json | 71 changed paths, the same set as the manifest's 71 writes | The manifest lists every path the Unit changed and nothing it did not. |
| `diff -rq` of core, google, esv, app and library `src` trees, workspace against AutoPPT-u3-scratch | No differences | The scratch build results apply to the reviewed source. |
| Scratch JUnit XML (`*/build/test-results/test`, run 2026-12-20 05:12 to 05:20 UTC) | 609 tests, 0 failures, 0 errors (core 403, esv 25, google 64, library 31, app 86) | Matches the test counts in code-summary.md. Gradle was not run in the project folder, as the project rule requires. |
| Scratch JaCoCo report, core | LINE missed 132, covered 2244 (94.4%) | Above the 80% core floor. The summary's line counts are slightly stale (Minor finding above). |
| Search of messages.properties, SlideText, SimpleSlideLayout and S2Rows for deck, GitHub, repo, commit, API and token | No match | NFR18.1 and the project's wording rule hold for U3's new text. |
| Existence check of traceability.json OK targets | All exist, including the root build.gradle.kts and TextMeasurer.java, which U3 did not change | The targets resolve. Spot-reads of Paginator, PassageLayout, ChapterReferences, Titles, HymnLayout, TextBlockLayout (lists and source line), SimpleSlideLayout, SettingsCheck, MakeSlidesRun and SlideWriter matched their IDs. |
| Read of PaginatorTest brute force | Independent enumeration of every valid split; it forbids a cut before a keep-with-previous unit and applies Q4's split | The BR3.2 test cannot pass regardless of the implementation. |
| Spotless and bundled-font check on the final source | Not confirmed | The JUnit results show the tests ran. The record for the final full `build` task (Spotless and font check) is the plan's 602-test entry. |

### Summary

The layout rules BR1.3 to BR8.4 are implemented as the current rules.md and Decisions Q1 to Q21 state them. The manifest matches the recorded changes exactly, 609 tests pass, and core line coverage is 94.4%. The one substantive defect is that a parsed range running past a chapter's last verse puts a verse that does not exist into the reference line or title. The other findings are edge-case error messages and stale figures in the summary.
