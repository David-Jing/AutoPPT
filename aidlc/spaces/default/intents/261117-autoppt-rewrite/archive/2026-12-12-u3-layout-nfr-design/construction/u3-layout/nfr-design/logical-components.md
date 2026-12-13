# Logical Components: u3-layout

Unit U3 (kind `library`). This file lists where each U3 part lives, which failure stays inside which part, and what the parts share. The parts are designed in `security-design.md` (S1 to S6, D1 to D8). U3 is code inside the one desktop program, with no server and no cloud resource, so there is no infrastructure to place; the boundaries are packages in the `core` module and the U2-owned seams U3 changes.

## Parts by package

The module direction holds: `core` depends on no other module (ADR-001).

| Package or module | Parts | Uses |
|---|---|---|
| `autoppt.core.layout` | `Paginator` (fill and balance, D4, D5), `TextMeasurer` (existing), `PassageLayout` (full), `HymnLayout` (with its per-run `RandomGenerator`, D3), `TextBlockLayout` (commonmark-java, numbering), `SimpleSlideLayout`, `ChapterReferences` (BR2.7), the title rules (BR6.1, BR6.2) and the fixed slide strings (S6) | `core` model and config types, commonmark-java, the JDK |
| `autoppt.core.dates` | `ServiceDates` (BR7.3, BR7.4) | `java.time` |
| `autoppt.core.config` | `Configuration` (existing, no fallback values, S5) and the settings check (S4) | the loaded files |
| `autoppt.core.run` | `MakeSlidesRun` (U2-owned): the settings check call and the `switch` on layout kind (D2) | every layout, U2's ports |
| `autoppt.core.model` | `Verse` (gains `chapter`), `Passage` (gains `parsedRanges`), `PlannedRow`, `PlannedSlide` (gains `titleSize`, `textBoxTopShift`), `Style` (contract C5 changes) (D6) | — |
| `google` (U2) | `SlideWriter` writes the added formatting (D6) | Google Slides API |
| `esv` (U2) | `EsvClient` fills `Verse.chapter` and `Passage.parsedRanges` from the ESV reply (Q28) | ESV API |
| `app` (U2) | `AppModule`'s `RunFactory` builds the layouts and a fresh `RandomGenerator` for each run (D3) | every module |

## Failure domains

| Part | What can fail | What the rest sees | Blast radius |
|---|---|---|---|
| Settings check | A setting is missing, or a slide type has an unknown layout kind | The run stops before any ESV call: "A setting is missing from the shared library. Ask the developer."; one WARN line per item | The run; nothing is fetched or made |
| A layout | A box, size or font cannot be measured | `LayoutException`; the row is Problem "Couldn't measure the slide. Ask the developer."; all or nothing makes no PPT | The run (after every row is checked) |
| `PassageLayout` | The ESV returned no verse inside the parsed range | The row is Problem "The ESV leaves out '…'. Choose another verse." (BR2.8) | The run |
| The `switch` in `MakeSlidesRun` | A layout kind with no branch (a programming error the settings check should have stopped) | `IllegalStateException`, handled by U2 as `Unexpected` | The run |
| `SlideWriter` with new formatting | A Google call fails | U2's existing rules: one retry, then the run stops and the copy goes to the Trash | The run |

## Shared resources

| Resource | Shared by | Rule |
|---|---|---|
| `ConfigurationSnapshot` | every layout and the settings check | Read-only for the run |
| `TextMeasurer` and the bundled font | every layout | Stateless measuring; heights kept only inside one row's layout (D4) |
| `RandomGenerator` | `HymnLayout` only | One per run, made by `RunFactory` (D3) |
| The SLF4J log | every layout | Structure and keys only (S2) |

## Sources

- [Q1] to [Q7] The developer's answers in `nfr-design-questions.md`.
- [scope] `security-design.md`, `components.md` (ADR-001), U2's `logical-components.md`, contracts C4 and C5.

## Assumptions & Open Questions

None.
