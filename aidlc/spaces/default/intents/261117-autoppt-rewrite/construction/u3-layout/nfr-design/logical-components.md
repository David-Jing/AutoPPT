# Logical Components: u3-layout

Unit U3 (kind `library`). This file lists where each U3 part lives, which failure stays inside which part, and what the parts share. The parts are designed in `security-design.md` (S1 to S6, D1 to D8). U3 is code inside the one desktop program, with no server and no cloud resource, so there is no infrastructure to place; the boundaries are packages in the `core` module and the U2-owned seams U3 changes.

## Parts by package

The module direction holds: `core` depends on no other module (ADR-001).

| Package or module | Parts | Uses |
|---|---|---|
| `autoppt.core.layout` | `Paginator` (fill and balance, D4, D5), `TextMeasurer` (existing), `PassageLayout` (full), `HymnLayout` (with its per-run `RandomGenerator`, D3), `TextBlockLayout` (commonmark-java, numbering), `SimpleSlideLayout`, `ChapterReferences` (BR2.7), the title rules (BR6.1, BR6.2) and the fixed slide strings (S6) | `core` model and config types, commonmark-java, the JDK |
| `autoppt.core.dates` | `ServiceDates` (BR7.3, BR7.4) | `java.time` |
| `autoppt.core.config` | `Configuration` (existing, no fallback values, S5), the settings check (S4) and the `LayoutKind` enum, the one list of known layout kinds (D2; Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 5) | the loaded files |
| `autoppt.core.run` | `MakeSlidesRun` (U2-owned): the settings check call and the `switch` over `LayoutKind`, with no `default` branch (D2) | every layout, U2's ports |
| `autoppt.core.model` | `Verse` (gains `chapter`), `Passage` (gains `parsedRanges`), `PlannedRow`, `PlannedSlide` (gains `titleSize`, `textBoxTopShift`), `Style` (contract C5 changes) (D6) | — |
| `google` (U2) | `SlideWriter` writes the added formatting, bullets last and from the last paragraph, the title size, the `{Text}` top shift and the speaker note after `clearNotes`; `PresentationReading`'s `Shape` gains `size` and `transform` (D6; Changed 2026-12-12, u3-layout nfr-design, review-01 Majors 1 and 2 and Minor 6) | Google Slides API |
| `esv` (U2) | `EsvClient` fills `Verse.chapter` and `Passage.parsedRanges` from the ESV reply (Q28) | ESV API |
| `app` (U2) | `AppModule`'s `RunFactory` builds the layouts and a fresh `RandomGenerator` for each run (D3) | every module |

## Failure domains

| Part | What can fail | What the rest sees | Blast radius |
|---|---|---|---|
| Settings check | A setting is missing, or a slide type has an unknown layout kind | The run stops before any ESV call: "A setting is missing from the shared library. Ask the developer."; one WARN line per item | The run; nothing is fetched or made |
| A layout | A box, size or font cannot be measured | `LayoutException`; the row is Problem "Couldn't measure the slide. Ask the developer."; all or nothing makes no PPT | The run (after every row is checked) |
| `PassageLayout` | The ESV returned no verse inside the parsed range | The row is Problem "The ESV leaves out '…'. Choose another verse." (BR2.8) | The run |
| `PassageLayout` | The parsed ranges run from one book into the next (checked before BR2.8) | The row is Problem "A passage can't run from one book into the next. Split it with ';' (for example 'Genesis 50; Exodus 1')." (BR2.9; Added 2026-12-19, u3-layout code-generation, review-01 Q22) | The run |
| The `switch` in `MakeSlidesRun` | A `LayoutKind` with no branch | Cannot happen at run time: the `switch` over the enum has no `default` branch, so the build fails (D2; Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 5) | None at run time |
| `SlideWriter` with new formatting | A Google call fails, including the speaker-note read and write | U2's existing rules: one retry, then the run stops and the copy goes to the Trash; a retried note is written only when the notes shape is still empty (D6) | The run |

(Changed 2026-12-12, u3-layout nfr-design: the row for a rotated hymn `{Text}` box is removed. The top-shift transform assumes an unrotated box, as the template's boxes are; a rotated box is an accepted, untested edge case with no check, D6.)

## Shared resources

| Resource | Shared by | Rule |
|---|---|---|
| `ConfigurationSnapshot` | every layout and the settings check | Read-only for the run |
| `TextMeasurer` and the bundled font | every layout | Stateless measuring; heights kept only inside one row's layout (D4) |
| `RandomGenerator` | `HymnLayout` only | One per run, made by `RunFactory` (D3) |
| The SLF4J log | every layout | Structure and keys only (S2) |

## Sources

- [Q1] to [Q11] The developer's answers in `nfr-design-questions.md` (Q8 to Q11 answer review-01).
- [scope] `security-design.md`, `components.md` (ADR-001), U2's `logical-components.md`, contracts C4 and C5.

## Assumptions & Open Questions

None.
