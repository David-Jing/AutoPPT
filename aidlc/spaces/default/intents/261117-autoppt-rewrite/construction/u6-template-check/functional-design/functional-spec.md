# Functional Spec: u6-template-check

Unit U6 builds the developer-only Check template command (unit-of-work.md U6), story US13.3 in `inception/user-stories/stories.md` (acceptance criteria AC13.3.1 to AC13.3.3). Check template compares the slide template in Google Slides with the shared library's configuration and reports every mistake, so the developer finds it before an operator does (FR13.4, FR13.5). This file is the source of truth for the check's workflow and its states; `entities.md` holds the data and `rules.md` the rules. Every decision below comes from `functional-design-questions.md` (Q1 A to Q6 A, "Go with all six recommendations", with Q5 changed by Q7 B, and Q8 A; Changed 2026-12-26, u6-template-check functional-design).

## Scope of U6

In `core`, U6 builds `TemplateChecker`: one pure part that takes the configuration and what the template reader read, and returns the report (BR1.1 to BR4.2, BR5.4). In `google`, it adds three small reads to U2's `TemplateReader`. In `app`, it adds the Gradle task and the code that runs the check and prints the report (BR5.1 to BR5.6). It changes nothing operators see and nothing in a Make slides run.

## The changes to U2 code

- `TemplateReaderPort` gains `viewersMayCopy(templateId)`, one Drive `files.get` of `copyRequiresWriterPermission` (contract C1 and C11, Viewers may copy; Changed 2026-12-26).
- `Placeholder` gains `anchor`, the box's `shapeProperties.contentAlignment`, read up `Placeholder.parentObjectId` when unset or unspecified (BR3.2; Changed 2026-12-26, u6-template-check functional-design, review-01: it said "the way its font is", which goes through text runs instead).
- `viewersMayCopy` is not stored in `TemplateInfo`: the check program calls it and passes the answer to `TemplateChecker` beside `TemplateInfo` (Changed 2026-12-26, u6-template-check functional-design, review-01).
- `TemplateSlide` gains `cellPlaceholders`, the placeholder names written in the slide's table cells, so the schedule's `{Date}` is seen (BR2.1). Fonts in table cells are not added to `fontsInUse`: the schedule is never measured.
- The fakes in `testFixtures` gain the same three facts. The layouts and `MakeSlidesRun` read none of them, so no run changes.
- `TemplateSlide` and `Placeholder` keep their current constructors, which give `cellPlaceholders` an empty set and `anchor` empty, so every existing caller (the layouts, `MakeSlidesRun` and their tests in U2 to U4) compiles and behaves unchanged; only `PresentationReading` moves to the full constructors, and only the reader, the fakes and the check's tests set the new fields (Added 2026-12-26, u6-template-check functional-design, after the second review).
- `TemplateChecker` also takes the text measurer the layouts use, only to ask which measurement fonts the app bundles (BR3.3, `TextMeasurer.supports`; Added 2026-12-26, u6-template-check functional-design, Q8 A).

## Settled in the design (low-level)

Each was decided under David's delegation, with its reason:

- `TemplateChecker` is pure, in `core`, written test-first, and counts toward the `core` coverage floor: the rules are pure logic, and components.md puts them in `core`.
- The table of BR2.1 sits beside the layouts in `core`: the layouts already decide what they write into, so the check and the run cannot disagree.
- `TemplateChecker` calls the existing `SettingsCheck.missing` with every slide type (BR4.1): one rule for both, never two copies.
- The task is a `JavaExec` task `checkTemplate` in `app`, with its own main class, built with the same Guice modules as the app, and it passes `-PtemplateId` and `-PdevConfigDir` to the program as system properties set on that task alone, as `:app:run` does: nothing reaches the packaged app's launch options (BR5.6). It sets the same two JVM options as `:app:run`, no heap dump and no core dump on a crash, since the program holds the saved sign-in in memory (security-design S7, NFR9.7a; Changed 2026-12-26, u6-template-check functional-design, review-01).
- The report's lines are in `messages.properties`, like every other text of the app (FR13.6).
- Tests run against the existing fakes, with no real Google call (team.md); one manual run on the real template copy is the developer's check.

## State machine

### SM1. One run of Check template

```mermaid
stateDiagram-v2
  [*] --> Starting
  Starting --> CouldNotRun: no template id (BR5.1)
  Starting --> CouldNotRun: no saved sign-in (BR5.3)
  Starting --> ReadingConfiguration: id given and signed in
  ReadingConfiguration --> CouldNotRun: configuration cannot be read (BR5.2)
  ReadingConfiguration --> ReadingTemplate: configuration read
  ReadingTemplate --> CouldNotRun: the template or its copy setting cannot be read (BR5.3)
  ReadingTemplate --> Comparing: template read
  Comparing --> Passed: no problem, with or without heads-ups
  Comparing --> Failed: one or more problems
  Passed --> [*]
  Failed --> [*]
  CouldNotRun --> [*]
```

Text fallback: a run starts; without a template id, or without a saved sign-in, it could not run. Otherwise it reads the configuration, then the template; if either cannot be read, it could not run. (Changed 2026-12-28, u6-template-check code-generation, design corrections: the sign-in is checked at the start, before the configuration.) Otherwise it compares them and ends passed when nothing is wrong, failed when something is; a heads-up never makes it fail. Only passed lets the Gradle task succeed.

## Workflows

### W1. Running Check template

1. The developer edits a copy of the template (FR13.5) and, from the project folder, runs `./gradlew :app:checkTemplate -PtemplateId=<the copy's id>`, adding `-PdevConfigDir=<folder>` to compare with an unpushed configuration (Q1 A, Q3 A).
2. With no id, the check prints "Give the template's id: ./gradlew :app:checkTemplate -PtemplateId=<id>" and the task fails (BR5.1).
3. The check uses the setup file and the Google sign-in AutoPPT saved on this computer. With none, it prints "Open AutoPPT and sign in first." and the task fails (BR5.3), before the configuration is read, so a computer where AutoPPT was never set up gets this line (NFR Design security-design S1a). (Changed 2026-12-28, u6-template-check code-generation, design corrections: this step was step 4, after the configuration.)
4. The configuration is read from the folder, else from this computer's copy of the shared library as last synced; nothing is downloaded (BR5.2). If it cannot be read, the check prints one line naming the file, and the task fails. (Changed 2026-12-28, u6-template-check code-generation, design corrections: this step was step 3.)
5. The template is read once (`TemplateReaderPort.read`), and its copy setting once (`viewersMayCopy`). A failure prints the plain line BR5.3 gives for its kind, and the task fails.
6. `TemplateChecker` compares them (W2) and returns the report.
7. The report prints one line per problem, in BR5.4's order; then, when there is any, the heading "Heads-up (these do not fail the check):" and one line per heads-up; then "Check template passed." or "Check template found N problems." The task succeeds only when the check passed; heads-ups never change that (Changed 2026-12-26, u6-template-check functional-design, Q7 B).
8. Once it passes, the developer puts the copy's id in `app.yaml` and follows the release checklist, which confirms the copy sits in the shared template folder (FR13.5, AC13.3.2).

### W2. Comparing the template with the configuration (TemplateChecker)

1. Tags: every tag each slide type names is on a slide (BR1.1); each of those tags but the hymn backgrounds' is on one slide only, and written there once (BR1.2; only tags a slide type names, Changed 2026-12-28, u6-template-check code-generation, design corrections); an autoppt tag on a slide that no type names is a heads-up, not a problem (BR1.3; Changed 2026-12-26, u6-template-check functional-design, Q7 B); there is a hymn background (BR1.4).
2. Placeholders: for each tag found, the slide has what its kind needs (BR2.1, BR2.2), and each measured placeholder has its box size and font (BR2.3); each hymn background's `{Title}` is anchored at the top (BR3.2).
3. Fonts: every font key the layouts look up has a measurement font in `fonts.yaml`, on a slide a type uses: each font in a placeholder box, and the family plus " Bold" for a bold measured placeholder and for a text-blocks or quote `{Text}` (BR3.1; Changed 2026-12-26, u6-template-check functional-design, review-01); and each measurement font it maps them to is one the app bundles (BR3.3; Added 2026-12-26, u6-template-check functional-design, Q8 A).
4. Settings: Make slides' settings check over every slide type, and `pptName` (BR4.1).
5. Sharing: viewers may copy the template (BR4.2).
6. Every problem and every heads-up is kept; nothing stops the comparison early (BR5.4).

## The report's lines

Each line is one problem or heads-up. Slide numbers count from 1 in template order. `<...>` is filled from the problem.

| Problem | Line |
|---|---|
| tag-missing (BR1.1) | `No slide has the tag "<tag>" (used by <slide type keys>).` |
| tag-not-unique (BR1.2) | `The tag "<tag>" is on more than one slide: <slide numbers>.` |
| tag-repeated (BR1.2) | `Slide <n> has the tag "<tag>" more than once in its speaker notes.` (Added 2026-12-26, u6-template-check functional-design, after the second review) |
| no-hymn-background (BR1.4) | `No slide is a hymn background (tag "autoppt:hymn-background").` |
| placeholder-missing (BR2.2) | `Slide <n> ("<tag>") has no <placeholder>.` |
| placeholder-unmeasurable (BR2.3) | `Slide <n> ("<tag>"): the template does not give the <font or box size> of <placeholder>.` |
| hymn-title-not-top (BR3.2) | `Slide <n> (hymn background): the {Title} box is anchored in the middle, not at the top.`, or `at the bottom, not at the top.`, or `Slide <n> (hymn background): the {Title} box has an alignment Slides calls unsupported.` (Changed 2026-12-28, u6-template-check code-generation, check run fixes: it named no anchoring) |
| font-unmapped (BR3.1) | `The font "<font key, for example Century Gothic Bold>" on slide <n> has no measurement font in fonts.yaml.`, or `on slides <n> and <m>`, or `on slides <n>, <m> and <k>` (Changed 2026-12-28, u6-template-check code-generation, check run fixes: it said "slides" for one slide) |
| configuration unreadable (BR5.2) | `Check template can't read <file>.`, the file without its `config/` folder, with no internal code (Added 2026-12-28, u6-template-check code-generation, check run fixes: David, "Go with both recommendations") |
| measurement-font-not-bundled (BR3.3) | `fonts.yaml: the measurement font "<measurement font>" (for <font keys>) is not one the app has.` (Added 2026-12-26, u6-template-check functional-design, Q8 A) |
| setting-missing (BR4.1), a slide type's setting | `<file>: <slide type key> is missing "<setting>".` |
| setting-missing (BR4.1), app.yaml's pptName | `app.yaml is missing "pptName".` (Changed 2026-12-26, u6-template-check functional-design, review-01) |
| setting-missing (BR4.1), a layout kind the app does not know | `slide-types.yaml: <slide type key> has the layout kind "<kind>", which the app does not know.` (Changed 2026-12-26, u6-template-check functional-design, review-01) |
| viewers-cannot-copy (BR4.2) | `People the template is shared with can't copy it. In Drive's Share settings, let viewers download, print and copy.` |

After the problems, when there is any heads-up (Added 2026-12-26, u6-template-check functional-design, Q7 B):

| Heads-up | Line |
|---|---|
| heading | `Heads-up (these do not fail the check):` |
| tag-unused (BR1.3) | `Slide <n> has the tag "<tag>", which no slide type uses.` (for example the unused layout 3 slide's `autoppt:title-text 3`) |

## Error handling at the Unit's boundaries

- **Google (reading the template and its copy setting):** each failure kind of contract C2 maps to one line in BR5.3; nothing is retried, and nothing is compared.
- **The configuration:** a file that cannot be read gives the configuration's own load error, the file named, and the check could not run.
- **No setup file or sign-in:** "Open AutoPPT and sign in first."
- **An unexpected error inside the check:** one line, "Check template stopped on an unexpected problem. See the log.", the log holding only the exception class, and the task fails.

## Corner sweep

- **An empty template** (no slides): every tag is missing and there is no hymn background; the check fails.
- **The untagged template v3:** every tag is reported missing (FR13.1).
- **A tag several types share** (`autoppt:title-text 2`): checked once, for everything those types need (BR2.1).
- **Two slides with the same tag:** reported, and the first one's placeholders are checked, as the run uses the first (BR1.2, BR2.2).
- **A font in fixed static text:** never read, never reported (AC13.3.3).
- **The template as contract C10 describes it:** the unused layout 3 slide's `autoppt:title-text 3` is listed as a heads-up, and the check still passes (BR1.3, Q7 B).
- **A tag written twice in one slide's notes:** its own line naming the slide (BR1.2).
- **A typo in a fonts.yaml measurement font:** a problem naming the font and fonts.yaml (BR3.3, Q8 A).
- **A type with a layoutKind the check does not know:** reported as a setting, by Make slides' own check (BR4.1).
- **Running it twice:** each run reads afresh; nothing is cached or saved.

## Entity relationships (derived from entities.md)

```mermaid
erDiagram
  CheckRequest ||--|| CheckReport : makes
  CheckReport ||--o{ Problem : lists
  CheckReport ||--o{ Notice : "lists as heads-ups"
  TemplateView ||--o{ TemplateSlideView : holds
  TemplateSlideView ||--o{ PlaceholderView : holds
  KindNeeds }o--o{ TemplateSlideView : "is checked against"
```

Text fallback: a request makes one report, which lists any number of problems and of heads-ups; the template holds its slides and each slide its placeholders; the table of what each layout kind needs is checked against the tagged slides.

## Rules summary (derived from rules.md)

- **Tags (BR1.1 to BR1.4):** every tag a type names is on a slide, on one slide only and once there, except the hymn backgrounds; an autoppt tag no type names is a heads-up that never fails the check; there is a hymn background.
- **Placeholders (BR2.1 to BR2.3):** one fixed table of what each layout kind needs and measures (the Offering needs `{Title}` and `{Text}`); each tagged slide has its placeholders; each measured one has a box size and a font.
- **Fonts and the hymn title (BR3.1 to BR3.3):** every font key the layouts look up has a measurement font, and each is one the app bundles; the hymn `{Title}` box is anchored at the top.
- **Settings and sharing (BR4.1, BR4.2):** every type's settings and `pptName` are present; viewers may copy the template.
- **Running and the report (BR5.1 to BR5.6):** only the id given; the developer's folder or the synced library; one plain line when the template cannot be read; every problem in one run, then the heads-ups, then passed or failed; no secret or slide text; developer only.

## Sources

- [Q1] to [Q6] The developer's answers in `functional-design-questions.md`: all six recommended options, with Q5 changed by his later answer to [Q7] (B); [Q8] A.
- [scope] Requirement, story and contract ids come from `requirements.md`, `stories.md`, `unit-of-work.md`, `components.md` and `contract-summary.md`. What each layout kind writes into and measures was read from U3's and U4's layouts (`PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout`, `Titles`) and `SettingsCheck`, and what the reader reads from U2's `TemplateReader` and `PresentationReading`. The hymn title's anchoring is U3 Functional Design Q46.

## Assumptions & Open Questions

- [assumption] A text box whose vertical anchoring neither it nor its layout or master placeholder gives is drawn at the top by Google Slides, so BR3.2 counts it as top. Code Generation confirms this against the Slides documentation for `contentAlignment` before relying on it.
- [decided] The Offering slide has `{Title}` and `{Text}`: FR13.2 and contract C10's Offering row now say so (Changed 2026-12-26, u6-template-check functional-design).
- [assumption] A schedule slide needs at least one role in its table (BR2.1), since FR13.2 says the template carries the schedule roles.
- [decided] An `autoppt:` tag no slide type uses, the unused layout 3 slide's `autoppt:title-text 3` among them, is a heads-up that never fails the check; the slide keeps its tag and C10 is unchanged (BR1.3; Q5 changed by Q7 B, David's "For unused/unknown tags in template, let's not fail on it but simply give a headsup is sufficient").
- [decided] A measurement font in `fonts.yaml` that the app does not bundle is a problem naming the font and the file (BR3.3; Q8 A, David's "Font typo fails").
- None of the design's decisions are open.
