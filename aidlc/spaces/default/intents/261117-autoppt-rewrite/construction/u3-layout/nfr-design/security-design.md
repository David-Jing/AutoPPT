# Security Design: u3-layout

Unit U3 (kind `library`) is pure layout logic in `core`. This file designs how U3 meets its NFR requirements (`construction/u3-layout/nfr-requirements/security-requirements.md`, NFR9.1 to NFR18.1). Because U3's kind is `library`, there is no separate performance, scalability, reliability or observability design; the parts that would go there are here (D1 to D5) and in `logical-components.md`. Decisions come from `nfr-design-questions.md` (Q1 to Q7, confirmed 2026-12-12).

## Security parts

| ID | Design | Meets |
|---|---|---|
| S1 | **No secret reaches U3.** The layouts take only `ConfigurationSnapshot`, `TemplateInfo`, the row content and, for hymns, a `RandomGenerator`. No U3 class takes `Secrets`, `SecretStore` or any port (Q1). | NFR9.1 |
| S2 | **Structure-only logging.** Each layout logs through SLF4J into U2's existing Logback pipeline, with its known-secret converter (U2 S3). At INFO, one line per row: the slide type key, the slide count and the rule events (title cut, verse split, 2-line title). At WARN, the settings check (one line per missing key: file, slide type key, key) and an unmeasurable slide (tag and what is missing). The typed reference is written only through the existing `LogRef`, which quotes it, joins it onto one line and cuts it to 100 characters (FR15.4). No other row text is passed to a logger call (Q1). | NFR9.2 |
| S3 | **No network.** `core` holds no network client; U3's classes call no port. ESV text, the library and `TemplateInfo` arrive from U2's adapters through `MakeSlidesRun`, and slides leave through `SlideWriterPort` (Q1). | NFR10.1 |
| S4 | **The settings check.** One class in `autoppt.core.config`, beside `Configuration`, takes the snapshot and the slide types of the service's rows and returns the missing settings (file, slide type key, key). It also returns any slide type whose layout kind this app does not know (Q7 A). `MakeSlidesRun` calls it once, right after `TemplateReaderPort.read` and before any `BibleSource` call (Q4 A). Anything returned makes no slides and shows "A setting is missing from the shared library. Ask the developer."; no ESV request is made and no row is laid out. No new failure kind is added to contract C2 (Q1). | NFR12.1; FR13.3a; BR8.4 |
| S5 | **Malformed values.** `Configuration` keeps U2's rule: a value that is present but not a number, or below its minimum (for example `hymnSplitFrom` above `hymnSplitTo`), makes the file malformed as contract C7 says. Only a missing value goes to S4 (BR8.1). | NFR12.1 |
| S6 | **Wording.** U3's two new messages go in `core/src/main/resources/autoppt/core/messages.properties`; its fixed slide strings ("— ", "…", the date endings, the hymn counter) are constants in `autoppt.core.layout`. A test searches both for "deck" and for GitHub, repo, commit, API and token. | NFR18.1 |

## Design parts (performance, reliability, testing)

| ID | Design | Meets |
|---|---|---|
| D1 | **Packages.** All layouts and their helpers (paginator, measurer, title rules, numbering, references) are in `autoppt.core.layout`, sharing package-private helpers; `ServiceDates` is in `autoppt.core.dates`; the settings check is in `autoppt.core.config`. Each layout is one class with one public method that takes a row and returns its `PlannedRow` (Q2 A). | NFR14.1 |
| D2 | **Choosing the layout.** `MakeSlidesRun` holds each layout as a field (`passageLayout`, `hymnLayout`, `textBlockLayout`, `simpleSlideLayout`) and picks one with a `switch` on the row's layout kind, so the run reads top to bottom (Q3 B). The `default` branch throws an `IllegalStateException` as a programming error only, because S4 has already refused an unknown kind (Q7 A). | NFR13.2; NFR14.1 |
| D3 | **A fresh random generator per run.** The `RunFactory` provider in `AppModule` builds the layouts with `new` for each run and passes `HymnLayout` a new unseeded `RandomGenerator`; tests pass a seeded one (Q1). | NFR13.3 |
| D4 | **Measure each unit once per row.** A layout measures every verse, block or sentence once, keeps the heights in a list while the row is laid out, and drops the list when the row is done; balancing then adds and subtracts kept heights. No cache across rows or runs (Q6 A). | NFR1, NFR3 (via NFR13.4) |
| D5 | **Balancing ends.** Each accepted move lowers the sum of squared line counts. A test asserts the sum falls on every move; a second test lays out a 100-slide service under an explicit JUnit timeout (60 seconds), as a guard against a loop, not a speed target. | NFR13.4 |
| D6 | **Writing the new formatting.** The `PlannedSlide` shape of contract C4 gains `titleSize` and `textBoxTopShift`, and C5's `Style` gains a tab-based `HangingIndent`, `AlignEnd` with `indentEnd`, `BulletList` with its level and indent, and `SpaceAbove`. U2's `SlideWriter` adapter in `google` writes them. This is a change to U2-owned contracts and the adapter, archived and marked "(Changed 2026-12-12, u3-layout nfr-design)" in `contract-summary.md` and `components.md`, and built in U3's Code Generation (Q5 A). | NFR13.1 (the plan stays in `core`); FR5.8, FR9.6 |
| D7 | **Tests and coverage.** U3's code is in `core`, written test-first and under the 80% line floor. Thorough tests for passage layout, pagination, measurement and references; main case plus each corner case of `functional-spec.md` for the rest. The `Verse` chapter and `Passage` parsed ranges are `core` types under the floor; the ESV adapter that fills them is tested against a fake. | NFR13.1, NFR13.2 |
| D8 | **One new library.** `core/build.gradle.kts` adds commonmark-java 0.33.0 as `implementation`, and `core/gradle.lockfile` is updated; measurement keeps the bundled TeX Gyre Adventor through `TextMeasurer`. | NFR15.1, NFR16.1 |

## The run order with U3

```text
MakeSlidesRun.run
  checkAccess, read template            (U2)
  settings check                         (S4: missing settings or unknown kinds -> stop)
  for each row: fetch passage if any     (U2 BibleSource)
                switch on layout kind -> layout.plan(row)   (D2)
  any row Problem -> stop, no PPT        (all or nothing)
  copy template, clear notes, write rows (U2 SlideWriter, with D6 formatting)
```

## Sources

- [Q1] to [Q7] The developer's answers in `nfr-design-questions.md`.
- [scope] `security-requirements.md` and `tech-stack-decisions.md` (U3 NFR Requirements), `functional-spec.md` and `rules.md` (U3 Functional Design), contracts C2, C4, C5 and C7, U2's `security-design.md` and `logical-components.md`.

## Assumptions & Open Questions

None.
