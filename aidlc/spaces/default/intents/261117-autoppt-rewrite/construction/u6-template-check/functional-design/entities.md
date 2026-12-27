# Entities: u6-template-check

The data Check template works with (unit-of-work.md U6). It reads two things that already exist, the configuration (U2 `Configuration`, contract C7) and what the template reader reads (U2 `TemplateReader`, contracts C5 and C10), and makes one new thing, the report. Nothing here is saved: a report lives only for one run of the check. Rule ids are in `rules.md`; the workflow is in `functional-spec.md`.

```yaml
entities:
  - name: CheckRequest
    description: One run of Check template, as the developer starts it (Q1 A, Q2 A, Q3 A).
    attributes:
      - name: templateId
        type: text
        required: true
        constraints: The id the developer gives with -PtemplateId; never taken from app.yaml (BR5.1).
      - name: configFolder
        type: text
        required: false
        constraints: The folder given with -PdevConfigDir; when absent, the shared library as this computer last synced it is used (BR5.2).
    relationships:
      - to: CheckReport
        cardinality: one-to-one
        direction: a request makes one report

  - name: TemplateView
    description: What the check knows about the template - U2's TemplateInfo, with two facts added to it for this Unit (a placeholder's anchor and a slide's cellPlaceholders; contract C5, Changed 2026-12-26, u6-template-check functional-design), and whether viewers may copy it, read apart.
    attributes:
      - name: slides
        type: list of TemplateSlideView
        required: true
        constraints: In template order; a slide's number in the report is its place in this list, from 1.
      - name: scheduleRoles
        type: list of role (label, placeholder key)
        required: true
        constraints: Read from the schedule slide's table; may be empty.
      - name: hymnBackgrounds
        type: list of slide
        required: true
        constraints: Every slide tagged autoppt:hymn-background, in template order.
      - name: viewersMayCopy
        type: yes or no
        required: true
        constraints: Drive's copyRequiresWriterPermission is false (contract C11, Viewers may copy). Not part of TemplateInfo - the check program reads it with its own port call, viewersMayCopy, and passes it to TemplateChecker beside TemplateInfo (Changed 2026-12-26, u6-template-check functional-design, review-01).
    relationships:
      - to: TemplateSlideView
        cardinality: one-to-many
        direction: a template holds its slides

  - name: TemplateSlideView
    description: One template slide as the reader reads it (U2's TemplateSlide).
    attributes:
      - name: number
        type: whole number
        required: true
        min: 1
      - name: tags
        type: list of text
        required: true
        constraints: The autoppt tags in its speaker notes, as written, duplicates kept.
      - name: placeholders
        type: list of PlaceholderView
        required: true
        constraints: The placeholders written in its text boxes.
      - name: cellPlaceholders
        type: set of text
        required: true
        constraints: The placeholder names written in its table cells, such as {Date} (added for this Unit).
      - name: fontsInUse
        type: set of text
        required: true
        constraints: The fonts used in the text boxes that hold a placeholder; fixed static text is not in it.
    relationships:
      - to: PlaceholderView
        cardinality: one-to-many
        direction: a slide holds its placeholders

  - name: PlaceholderView
    description: One placeholder in a text box, such as {Title} (U2's Placeholder).
    attributes:
      - name: name
        type: text
        required: true
      - name: boxSize
        type: width, height and font size
        required: false
        constraints: Empty when the template does not give it.
      - name: fontFamily
        type: text
        required: false
        constraints: Empty when the template does not give it.
      - name: anchor
        type: text
        required: false
        constraints: The box's vertical anchoring, its shapeProperties.contentAlignment, read up Placeholder.parentObjectId when unset or unspecified (added for this Unit); unsupported when Slides gives CONTENT_ALIGNMENT_UNSUPPORTED; empty when neither the box nor its parents say, which Slides draws at the top (BR3.2). (Changed 2026-12-26, u6-template-check functional-design, review-01.)
        allowed: [top, middle, bottom, unsupported]

  - name: KindNeeds
    description: What each layout kind needs on its template slides, one fixed table beside the layouts (BR2.1). It is derived from what each layout writes into and measures, never configured.
    attributes:
      - name: layoutKind
        type: text
        required: true
        unique: true
        allowed: [passage, reference-passage, header, sermon, text-blocks, quote, title-only, hymn, schedule, static]
      - name: placeholders
        type: list of (placeholder, measured)
        required: true
        constraints: For each tag the kind's slide type names; see BR2.1 for the table.

  - name: CheckReport
    description: The result of one run, printed in the terminal (BR5.4).
    attributes:
      - name: problems
        type: list of Problem
        required: true
        constraints: Every problem found, in the order of BR5.4; empty when the check passes.
      - name: outcome
        type: text
        required: true
        allowed: [passed, failed, could-not-run]
        constraints: passed when there are no problems, whatever the notices; failed when there is at least one problem; could-not-run when the request, the configuration or the template could not be read (BR5.3).
      - name: notices
        type: list of Notice
        required: true
        constraints: The heads-ups, listed after the problems under their own heading (BR5.4); they never change the outcome (Added 2026-12-26, u6-template-check functional-design, Q7 B).
    relationships:
      - to: Problem
        cardinality: one-to-many
        direction: a report lists its problems
      - to: Notice
        cardinality: one-to-many
        direction: a report lists its heads-ups

  - name: Problem
    description: One thing the template or the configuration gets wrong; any one makes the check fail.
    attributes:
      - name: kind
        type: text
        required: true
        allowed: [tag-missing, tag-not-unique, tag-repeated, no-hymn-background, placeholder-missing, placeholder-unmeasurable, hymn-title-not-top, font-unmapped, measurement-font-not-bundled, setting-missing, viewers-cannot-copy]
        constraints: (Changed 2026-12-26, u6-template-check functional-design - tag-unknown is now a Notice, Q7 B; tag-repeated added after the second review; measurement-font-not-bundled added, Q8 A.)
      - name: slideNumbers
        type: list of whole number
        required: false
        constraints: The template slides it is about, from 1; empty for a problem about the configuration or the whole template.
      - name: subject
        type: text
        required: true
        constraints: The tag, placeholder, font or setting it names, as written; with the slide type key and file for setting-missing, and the font key, the measurement font and fonts.yaml for measurement-font-not-bundled. Never a secret, a sign-in or slide text.

  - name: Notice
    description: A heads-up about the template that never makes the check fail (Added 2026-12-26, u6-template-check functional-design, Q7 B).
    attributes:
      - name: kind
        type: text
        required: true
        allowed: [tag-unused]
        constraints: An autoppt tag no slide type names (BR1.3).
      - name: slideNumber
        type: whole number
        required: true
        min: 1
      - name: tag
        type: text
        required: true
        constraints: As written in the slide's speaker notes.
```

## Summary

- **CheckRequest** is what the developer types: the template id, which is always given (Q2 A), and an optional config folder (Q3 A).
- **TemplateView**, **TemplateSlideView** and **PlaceholderView** are U2's `TemplateInfo`, `TemplateSlide` and `Placeholder` with two small additions the check needs, a placeholder box's vertical anchor and the placeholders written in table cells, plus whether viewers may copy the file, which the check program reads with its own port call and passes to `TemplateChecker` beside `TemplateInfo`. The layouts ignore all of them. (Changed 2026-12-26, u6-template-check functional-design, review-01.)
- **KindNeeds** is one fixed table of which placeholders each layout kind needs and which of them the layout measures (BR2.1).
- **CheckReport**, **Problem** and **Notice** are the result: every problem found in one run, the heads-ups that never fail it, and passed, failed or could not run (Changed 2026-12-26, u6-template-check functional-design, Q7 B: Notice added).
- `TemplateSlide` and `Placeholder` keep their current constructors, which give the new fields empty (`cellPlaceholders` an empty set, `anchor` empty), so every existing caller in U2 to U4, the layouts, `MakeSlidesRun` and their tests, compiles and behaves unchanged; only the reader (`PresentationReading`, which moves to the full constructors) and the check's fakes and tests set them (Added 2026-12-26, u6-template-check functional-design, after the second review).
