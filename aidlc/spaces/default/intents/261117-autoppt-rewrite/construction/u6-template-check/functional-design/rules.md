# Rules: u6-template-check

The rules of Check template (unit-of-work.md U6; story US13.3; requirements FR13.1, FR13.2, FR13.4, FR13.5). Each rule names its source in `inception/requirements-analysis/requirements.md` and, where one settled it, the answer in `functional-design-questions.md`. Group 1 is tags, 2 placeholders, 3 fonts and the hymn title's anchoring, 4 settings and sharing, 5 running the check and its report. The rules key on a slide type's `layoutKind`, never on its key, so a type added to `slide-types.yaml` is checked by the rules of its kind.

```yaml
rules:
  - id: BR1.1
    statement: Every tag a slide type names is on a template slide.
    category: validation
    applies_to: TemplateView, Configuration
    trigger: The check runs.
    logic: The tags a slide type names are its tag or tags, in order for a static type, and the sermon's passageTag. IF such a tag is in the speaker notes of no template slide THEN it is a tag-missing problem naming the tag and the slide types that use it. The hymn-background tag follows BR1.4 instead. On the untagged template v3 every tag is reported (FR13.1).
    violation: An operator's Make slides stops when it reaches a row of that type.
    source: FR13.1, FR13.4, AC13.3.1

  - id: BR1.2
    statement: A tag a slide type names is on one template slide only, except the hymn-background tag.
    category: validation
    applies_to: TemplateView
    trigger: The check runs.
    logic: This rule applies only to the tags a slide type names (BR1.1's list); an autoppt tag no slide type names is only BR1.3's heads-up, however often it is written. (Changed 2026-12-28, u6-template-check code-generation, design corrections.) IF a tag other than autoppt:hymn-background is written on more than one slide THEN it is a tag-not-unique problem naming the tag and every slide it is on. IF it is written more than once in one slide's speaker notes THEN it is a tag-repeated problem naming that slide and the tag; a tag both repeated on one slide and on other slides gives both problems. (Changed 2026-12-26, u6-template-check functional-design, the second review, a tag written twice on one slide had only the more-than-one-slide line.)
    violation: The run uses the first slide with the tag, which may not be the one the developer edited.
    source: FR13.1, FR13.4

  - id: BR1.3
    statement: An autoppt tag that no slide type names is a heads-up, never a problem.
    category: policy
    applies_to: TemplateView, Configuration, Notice
    trigger: The check runs.
    logic: IF a template slide's speaker notes hold an autoppt tag that no slide type names (BR1.1's list, the hymn-background tag included) THEN it is a tag-unused heads-up naming the slide and the tag, for example a typo such as autoppt:titel-text 2, or the unused layout 3 slide's autoppt:title-text 3 (contract C10). A heads-up is listed under its own heading after the problems (BR5.4) and never makes the check fail. Each tag is listed once for each slide it is on, however often it is written there, and never as a BR1.2 problem (Changed 2026-12-28, u6-template-check code-generation, design corrections). (Changed 2026-12-26, u6-template-check functional-design, David's later answer to Q5, Q7 B, it was a problem that failed the check.)
    violation: A typo goes unseen where it is, and only the tag it should have been is reported missing.
    source: FR13.4 (Q5, Q7 B)

  - id: BR1.4
    statement: The template has at least one hymn background.
    category: validation
    applies_to: TemplateView
    trigger: The check runs.
    logic: IF no slide carries autoppt:hymn-background THEN it is one no-hymn-background problem, in place of BR1.1's tag-missing for that tag.
    violation: No hymn can be made.
    source: FR13.4, contract C10

  - id: BR2.1
    statement: Each layout kind needs fixed placeholders on its slides, and the layout measures some of them.
    category: constraint
    applies_to: KindNeeds
    trigger: The check runs; the table is fixed in the code beside the layouts.
    logic: "For each tag of a slide type, by the type's layoutKind: passage needs {Title} measured and {Text} measured, except on the slide tagged autoppt:opening-passage, which needs {Text} measured only (the Offering's slide, autoppt:offering, needs both); reference-passage, text-blocks and quote need {Title} measured and {Text} measured; header and title-only need {Title} measured and {Text} not measured; sermon needs, on its tag's slide (the Sermon Header), {Title} and {Text} not measured, and on its passageTag's slide {Title} measured and {Text} measured; hymn needs {Title} measured and {Text} measured on every hymn background; schedule needs {Date}, in a text box or a table cell, and at least one schedule role read from its table; static needs nothing. No kind needs {Reference}. When a slide of a kind that writes a title (every kind but static and schedule) has a {Title} box that the table does not list as needed, such as the Opening Passage's slide, that box is checked for a box size and a font (BR2.3), as other title boxes are; a missing one is never reported. Today the run writes an empty title there and measures nothing (MakeSlidesRun.titleOf, ServiceBuilder), so this keeps the box ready for a title rather than stopping a run; BR3.1's " Bold" key is not added for it. (Changed 2026-12-28, u6-template-check code-generation, the Opening Passage title box.) A tag several types share is checked once, for everything they need. A layoutKind not in this list is reported by BR4.1."
    violation: The check and the run would disagree on what a slide needs.
    source: FR13.2, FR13.4, contract C10 (Changed 2026-12-26, u6-template-check functional-design, the Offering's slide needs {Title} and {Text})

  - id: BR2.2
    statement: Each tagged slide has the placeholders its kind needs.
    category: validation
    applies_to: TemplateSlideView, KindNeeds
    trigger: A tag from BR1.1 is found.
    logic: IF the slide with the tag (the first, when BR1.2 also reports it; every one for the hymn backgrounds) lacks a placeholder BR2.1 lists for it THEN it is a placeholder-missing problem naming the slide, the tag and the placeholder. A schedule slide with no role in its table is a placeholder-missing problem naming "a schedule role".
    violation: The run stops on that row, or writes the text nowhere.
    source: FR13.2, FR13.4, AC13.3.1

  - id: BR2.3
    statement: A placeholder the layout measures has a box size and a font.
    category: validation
    applies_to: PlaceholderView, KindNeeds
    trigger: A placeholder BR2.1 marks as measured is found.
    logic: IF its box size or its font is not given by the template, through the box's parents THEN it is a placeholder-unmeasurable problem naming the slide, the placeholder and which of the two is missing. There is no fallback size or font (FR13.3a).
    violation: The layout cannot measure the text, and the run stops on that row.
    source: FR13.3a, FR13.4

  - id: BR3.1
    statement: Every font in a placeholder box has a measurement font.
    category: validation
    applies_to: TemplateSlideView, Configuration
    trigger: The check runs.
    logic: "The font keys the layouts look up in fonts.yaml are checked, on every slide whose tag a slide type names: each family in the slide's fontsInUse; for each placeholder BR2.1 marks as measured whose text is bold, its family plus \" Bold\"; and for the {Text} of a text-blocks or quote slide, its family plus \" Bold\" too, since bold Markdown there is measured in the bold face. IF such a key has no entry in fonts.yaml's font map THEN it is a font-unmapped problem naming the key and every slide it is on. Fonts in fixed static text are never read, so they are never reported. That fonts.yaml has the values each mapped font needs is BR4.1's. (Changed 2026-12-26, u6-template-check functional-design, review-01: only plain family names were checked.)"
    violation: The layout cannot measure text in that font, and the run stops.
    source: FR13.4, NFR15, AC13.3.1, AC13.3.3

  - id: BR3.3
    statement: Every measurement font fonts.yaml names for a checked font key is one the app bundles.
    category: validation
    applies_to: Configuration
    trigger: The check runs, for each font key BR3.1 checks that fonts.yaml maps.
    logic: IF the measurement font fonts.yaml gives for the key is one the app's text measurer does not support (the same test the layouts make, TextMeasurer.supports) THEN it is a measurement-font-not-bundled problem naming the font key, the measurement font as written and the file fonts.yaml; each measurement font is reported once, with every font key that names it. (Added 2026-12-26, u6-template-check functional-design, Q8 A.)
    violation: The run stops on that row with the measurement font missing, for example after a typo in a fonts.yaml value.
    source: FR13.4, NFR15 (Q8 A)

  - id: BR3.2
    statement: The hymn slide's {Title} box is anchored at the top.
    category: validation
    applies_to: PlaceholderView
    trigger: The check runs, for every hymn background.
    logic: The anchoring is the box's shapeProperties.contentAlignment, and, when that is unset or CONTENT_ALIGNMENT_UNSPECIFIED, the same field of its parent placeholder, up Placeholder.parentObjectId (layout, then master). IF the {Title} box on a hymn background is anchored in the middle or at the bottom, or its value is CONTENT_ALIGNMENT_UNSUPPORTED, THEN it is a hymn-title-not-top problem naming the slide. A box whose anchoring neither it nor its parents give is drawn at the top by Slides, so it counts as top. (Changed 2026-12-26, u6-template-check functional-design, review-01, the chain and the two other values are stated.)
    violation: A 2-line hymn title grows upward over the slide's edge instead of down over the room the layout keeps for it.
    source: FR13.4, FR6.4 (U3 Functional Design Q46)

  - id: BR4.1
    statement: Every setting any slide type needs, and app.yaml's pptName, is present.
    category: validation
    applies_to: Configuration
    trigger: The check runs.
    logic: The check runs Make slides' own settings check over every slide type in slide-types.yaml, not only those of a service. Each setting it finds missing, and each unknown layoutKind, is a setting-missing problem naming the file, the slide type (none for pptName) and the setting, as the run's log names them.
    violation: An operator meets "A setting is missing from the shared library. Ask the developer." on a Sunday, when the type is first used.
    source: FR13.3, FR13.3a, FR12.9 (Q4 A)

  - id: BR4.2
    statement: People the template is shared with as Viewer may copy it.
    category: validation
    applies_to: TemplateView
    trigger: The check runs.
    logic: IF viewers may not copy the template (Drive's copyRequiresWriterPermission is true) THEN it is one viewers-cannot-copy problem. Whether the template sits in the shared template folder stays on the release checklist; the check does not read the folder.
    violation: Every operator's run stops at the copy with the share-the-template message.
    source: FR13.5, FR12.6, AC13.3.2 (Q6 A)

  - id: BR5.1
    statement: The check runs only on the template whose id the developer gives.
    category: policy
    applies_to: CheckRequest
    trigger: The developer runs the Gradle task.
    logic: "IF no -PtemplateId is given, or it is blank, THEN the check does not run and says \"Give the template's id: ./gradlew :app:checkTemplate -PtemplateId=<id>\"; the outcome is could-not-run. There is no fallback to the template in app.yaml."
    violation: The developer checks a template other than the one meant.
    source: FR13.5 (Q2 A)

  - id: BR5.2
    statement: The configuration comes from the developer's folder when one is named, else from the shared library as last synced.
    category: policy
    applies_to: CheckRequest, Configuration
    trigger: The check starts.
    logic: IF -PdevConfigDir is given THEN the configuration is read from that folder, as ./gradlew :app:run reads it; ELSE from this computer's copy of the shared library as last synced. Nothing is downloaded. IF the configuration cannot be read THEN the check says so in one line, with the file it could not read, and the outcome is could-not-run.
    violation: A change to slide-types.yaml could only be checked after operators already have it.
    source: FR13.3, FR13.5 (Q3 A)

  - id: BR5.3
    statement: A template that cannot be read ends the check with one plain line.
    category: policy
    applies_to: CheckRequest, TemplateView
    trigger: Reading the template or its copy setting fails, or there is no sign-in.
    logic: The check uses the setup file and Google sign-in AutoPPT saved on this computer. IF there is none THEN it says "Open AutoPPT and sign in first." IF the read fails THEN it says, by the failure's kind, "This template can't be opened with your Google account. Check the id, and that it's shared with you." (AccessDenied, NotFound), "Sign in again in AutoPPT, then run the check again." (SignInExpired), "No internet connection." (ConnectionLost), or "Couldn't read the template. Try again." (any other kind). The outcome is could-not-run, and nothing is compared.
    violation: The developer sees an error trace in place of the reason.
    source: FR13.4 (Q1 A), contract C2, C11

  - id: BR5.4
    statement: One run reports every problem, then its heads-ups, then the outcome.
    category: policy
    applies_to: CheckReport, Problem, Notice
    trigger: The comparison ends.
    logic: The report prints one line for each problem, grouped in this order - tags (BR1.1, BR1.2, BR1.4), placeholders and the hymn title (BR2.2, BR2.3, BR3.2), fonts (BR3.1, BR3.3), settings (BR4.1), sharing (BR4.2). Then, when there is any, the heading "Heads-up (these do not fail the check):" and one line for each heads-up (BR1.3), by slide number, then by tag. (Changed 2026-12-26, u6-template-check functional-design, Q7 B, the heads-ups and their heading; BR3.3 added.) Within a group, problems with no slide number come first, in the order of what they name (a tag, a file then a slide type then a setting); then the others by their lowest slide number, then by what they name. (Changed 2026-12-26, u6-template-check functional-design, review-01, problems with no or several slide numbers are placed.) Two problems still tied (the same lowest slide number, or none, and the same subject) are ordered by their kind, in the order the kinds' rules appear in this file. (Changed 2026-12-28, u6-template-check code-generation, design corrections.) The last line is "Check template passed." when there is no problem, whatever the heads-ups, else "Check template found N problems." (or "1 problem"). The task succeeds only when the check passed; it fails when the check found a problem or could not run. A heads-up never changes the outcome.
    violation: The developer fixes one mistake per run.
    source: FR13.4, AC13.3.1 (Q1 A)

  - id: BR5.5
    statement: The report and the log hold no secret and no slide text.
    category: policy
    applies_to: CheckReport
    trigger: Always.
    logic: The report names only slide numbers, tags, placeholder names, font names, file names, slide type keys and setting keys. The log follows the app's rules and holds only counts and problem kinds; never a setup-file key, the sign-in, or text from a slide.
    violation: A secret or a slide's text leaves the computer in a support message.
    source: NFR9 (project.md, Forbidden)

  - id: BR5.6
    statement: Check template is for the developer only.
    category: policy
    applies_to: CheckRequest
    trigger: Always.
    logic: The command is a Gradle task in the project, ./gradlew :app:checkTemplate. The app operators get has no button, menu or option for it, and its launch options never hold the template id or the config folder.
    violation: An operator could start a developer tool.
    source: FR13.4 (Q1 A)
```

## Rules summary

| Id | Rule | Source |
|---|---|---|
| BR1.1 | Every tag a slide type names is on a slide | FR13.1, FR13.4 |
| BR1.2 | A tag a type names is on one slide only and written there once, except the hymn backgrounds (Changed 2026-12-28, u6-template-check code-generation, design corrections) | FR13.1, FR13.4 |
| BR1.3 | An autoppt tag no type names is a heads-up and never fails the check | Q5, Q7 B |
| BR1.4 | At least one hymn background | FR13.4 |
| BR2.1 | The fixed table of placeholders each layout kind needs and measures | FR13.2, contract C10 |
| BR2.2 | Each tagged slide has its placeholders | FR13.2, FR13.4 |
| BR2.3 | A measured placeholder has a box size and a font | FR13.3a |
| BR3.1 | Every font in a placeholder box has a measurement font | FR13.4, NFR15 |
| BR3.2 | The hymn {Title} box is anchored at the top | FR13.4, U3 Q46 |
| BR3.3 | Every measurement font fonts.yaml names is bundled | Q8 A |
| BR4.1 | Every type's settings and pptName are present | Q4 A |
| BR4.2 | Viewers may copy the template | Q6 A |
| BR5.1 | Only the template whose id is given | Q2 A |
| BR5.2 | The developer's folder or the synced library | Q3 A |
| BR5.3 | An unreadable template gives one plain line | Q1 A |
| BR5.4 | Every problem in one run, then the heads-ups, then passed or failed | AC13.3.1, Q7 B |
| BR5.5 | No secret and no slide text | NFR9 |
| BR5.6 | Developer only | Q1 A |
