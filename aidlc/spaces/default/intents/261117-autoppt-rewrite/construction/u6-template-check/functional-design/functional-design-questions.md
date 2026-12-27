# Functional Design Questions: u6-template-check

Unit U6 (kind `library`) builds the developer-only Check template command (`TemplateChecker`; unit-of-work.md U6; story US13.3, requirements FR13.4 and FR13.5). It compares the slide template in Google Slides with the shared library's configuration and reports every mistake before an operator meets it on a Sunday. It needs only U2's template reader and configuration. The questions below ask only what the documents leave open, and each one changes what you, as the developer, do or see. Q1 to Q3 are about how you run it; Q4 to Q6 are about what it checks.

## Carried forward (not asked)

These are settled in requirements.md, stories.md, contract-summary.md (C10), components.md, the U3 Functional Design questions (Q46) and team.md and project.md, and the design follows them:

- What the check confirms (FR13.4, AC13.3.1, AC13.3.3): every tag the slide types name is in the template's speaker notes (a static type's `tags` in order, and the Sermon's `passageTag` too); every tag is on one slide only, except the hymn-background pool tag; each tagged slide has the placeholders its layout kind needs (contract C10: no `{Reference}` anywhere); there is at least one hymn background; every font in a placeholder box has a measurement font in `fonts.yaml`. Fonts in fixed static text are never checked.
- The hymn slide's `{Title}` box must be anchored at the top, so a second title line grows downward, and Check template confirms it on every hymn background (U3 Functional Design Q46; the developer found template v3 anchored top left).
- On the untagged template v3 the check reports every tag as missing (FR13.1).
- Every setting is required where it is used, with no hidden or code fallback (FR13.3a). So a placeholder box whose font or size the template does not give is a problem too, since the layout cannot measure it.
- Template edits are made on a copy, and the copy's id goes into `app.yaml` only after the check passes (FR13.5). Keeping every template version in the one shared Drive folder stays on the developer's release checklist.
- Happy path first, small and simple code.

## Settled in the design (low-level, not asked)

Decided under David's delegation; each has a one-line reason:

- The checking rules are one pure part in `core` (`TemplateChecker`) that takes the configuration and what the template reader read, and returns the list of problems; it is written test-first and counts toward the `core` coverage floor. Reason: the rules are pure logic, and components.md puts them in `core` (Domain Design Q4 A).
- The placeholders each layout kind needs are one table beside the layouts, taken from what each layout writes into (contract C10). Reason: the layouts already decide it, so the check and the run cannot disagree.
- The template reader also reads the `{Title}` box's top or bottom anchoring (and, if Q6 A, whether viewers may copy the file). Reason: the anchoring is the one fact the checker needs that the reader does not read yet.
- Every problem is reported in one run, not only the first (AC13.3.1), one line each, naming the template slide by its number in the template (from 1) and the tag, placeholder or font; a last line says the check passed or how many problems it found. Reason: one run shows the developer everything to fix.
- A template that cannot be read (not shared with you, not found, no internet, sign-in expired) gives one plain line saying why, and the check fails. Reason: there is nothing to compare.
- The report and the log never hold the setup file's keys or the sign-in, and the log follows the app's usual rules. Reason: project rule on secrets.
- Wiring through Guice constructor injection like the rest of the app; tests against the existing fakes, with no real Google call (team.md). Reason: team practice.

## Q1. [Developer] How do you run Check template?

Requirements say only "a developer-only Check template command" (FR13.4). Operators must never see it, and the app already has a developer-only Gradle option, `-PdevConfigDir` on `./gradlew :app:run` (docs/layout-calibration.md).

A. A Gradle task in the project: `./gradlew :app:checkTemplate -PtemplateId=<id>`. It prints the report in the terminal and the task fails when the check finds a problem. It uses the setup file and Google sign-in AutoPPT already saved on this computer, so it needs no sign-in of its own; when there is none, it says to open AutoPPT and sign in first. Nothing is added to the app operators get. (Recommended: you already work in the project and the terminal, operators can never reach it, and it adds no button or hidden option to the app.)
B. A "Check template" button in Settings, shown only when the app starts with a developer option, with the report in a dialog.
C. A command-line option of the packaged app, `AutoPPT --check-template <id>`, printing the report.
X. Other (please specify)

[Answer]: A

## Q2. [Developer] Which template does it check?

You edit a copy of the template and swap its id into `app.yaml` only after the check passes (FR13.5), so the template to check is usually not the one in use.

A. Only the one whose id you give each time: with no id, it does not run and says the id is needed. To check the template in use, you pass the id from `app.yaml`. (Recommended: you always check exactly what you name, and there is no hidden fallback to the template in use.)
B. The id you give, or the template in `app.yaml` when you give none.
C. Always the template in `app.yaml`; to check a copy you first put its id there.
X. Other (please specify)

[Answer]: A

## Q3. [Developer] Which configuration does it compare the template with?

The slide types, tags and fonts it checks come from the shared library. When you change `slide-types.yaml` together with the template, you may want to check before you push the change for operators.

A. The shared library as this computer last synced it, or the folder you name with `-PdevConfigDir=<folder>`, the same option `./gradlew :app:run` already takes. (Recommended: you can check an unpushed `slide-types.yaml` with the copy, and it adds no new option.)
B. Only the shared library as last synced; to check a change, you push it first.
X. Other (please specify)

[Answer]: A

## Q4. [Developer] Should it also check every slide type's settings?

Make slides already checks the settings, but only for the slide types the service uses (FR13.3a). A missing setting for another type (for example `titleSmallScale` on a type added to `slide-types.yaml`) shows only when an operator first adds that row and presses Make slides, as "A setting is missing from the shared library. Ask the developer."

A. Yes: Check template also reports every setting any slide type needs that is missing, and `app.yaml`'s `pptName`, by the same rule Make slides uses, naming the file, the slide type and the setting. (Recommended: one run finds what an operator would otherwise find on a Sunday, and the rule already exists.)
B. No: Check template checks the template only, as FR13.4 lists.
X. Other (please specify)

[Answer]: A

## Q5. [Developer] What about an `autoppt:` tag that no slide type uses?

A slide's speaker notes may hold an `autoppt:` tag that is not in `slide-types.yaml`, for example a typo such as `autoppt:titel-text 2` or a tag left over from a removed type. The tag it should have been is reported missing anyway, but without saying which slide holds the typo.

A. A problem: the check fails and names the slide and the unknown tag. (Recommended: the typo is found where it is, and the result is simply passed or failed.)
B. A note under the report that does not make the check fail.
C. Not reported.
X. Other (please specify)

[Answer]: A

Note (added 2026-12-27, after the first design review): David's later answer replaces A. His words: "For unused/unknown tags in template, let's not fail on it but simply give a headsup is sufficient". An `autoppt:` tag that no slide type uses is a heads-up line in the report and never fails the check (Q7).

## Q6. [Developer] Should it check that operators can copy the template?

Every run makes a copy of the template, so a template that operators may view but not copy stops every run with the share-the-template message (FR12.6, FR13.5). Drive keeps this as the file's "Viewers and commenters can see the option to download, print, and copy" setting, which the check can read. Whether the copy sits in the shared template folder is on the release checklist, and the app does not know that folder.

A. Yes: the check fails when viewers may not copy the template; the shared folder stays on the release checklist. (Recommended: one more read finds a mistake that would stop every operator's run, and no new setting is needed.)
B. No: both stay on the release checklist.
C. Yes, and the folder too: the shared template folder's id becomes a new required setting in `app.yaml`, and the check fails when the template is not in it.
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

David's answer, word for word: "Go with all six recommendations for the questions."

- Q1: Check template is a Gradle task in the project, `./gradlew :app:checkTemplate -PtemplateId=<id>`. It prints the report in the terminal, and the task fails when the check finds a problem. It uses the setup file and Google sign-in AutoPPT already saved on this computer; with none, it says to open AutoPPT and sign in first. Nothing is added to the app operators get.
- Q2: It checks only the template whose id you give each time. With no id it does not run and says the id is needed. There is no fallback to the template in `app.yaml`.
- Q3: It compares the template with the shared library as this computer last synced it, or with the folder named by `-PdevConfigDir=<folder>`, the option `./gradlew :app:run` already takes.
- Q4: It also reports every setting any slide type needs that is missing, and `app.yaml`'s `pptName`, by the same rule Make slides uses, naming the file, the slide type and the setting.
- Q5 (changed by Q7): An `autoppt:` tag in the template that no slide type uses is a heads-up, listed under its own heading after the problems, naming the slide and the tag. It never fails the check.
- Q6: The check fails when viewers may not copy the template. Whether the copy sits in the shared template folder stays on the release checklist.
- Q7: The unused layout 3 slide keeps its `autoppt:title-text 3` tag, as contract C10 describes; the check lists it as a heads-up and still passes.
- Q8: A measurement font in `fonts.yaml` that the app does not bundle is a problem: the check fails and names the font and the file.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct

## Q7. [Developer] What happens to the unused layout 3 slide's tag?

Asked after the first design review. Contract C10 tags the template's unused Apostles' Creed layout slide `autoppt:title-text 3`, and no slide type uses that tag. Under Q5 A the check would report it as a problem on every run, so a template built as C10 describes could never pass.

A. That slide carries no tag, and C10's row says so. (Recommended at the time: the smallest change, with Q5 A kept.)
B. The slide keeps its tag, and every `autoppt:` tag no slide type uses becomes a heads-up that does not fail the check (this changes Q5).
X. Other (please specify)

[Answer]: B. David's words: "For unused/unknown tags in template, let's not fail on it but simply give a headsup is sufficient"

## Q8. [Developer] What about a measurement font the app does not bundle?

Asked after the first design review. If `fonts.yaml` maps a template font to a measurement font the app does not ship (a typo in a value), the check passes, but an operator's run stops on that row.

A. A problem: the check fails and names the font and the file. (Recommended: one more line finds a typo that would stop a run.)
B. Not checked: the run's own failure covers it.
X. Other (please specify)

[Answer]: A. David's words: "Font typo fails"
