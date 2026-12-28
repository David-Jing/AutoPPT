## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Iteration:** 2
**Verdict Dictated:** no
**Date:** 2026-12-28

All four check-run fixes are in the code, the messages, the tests and the design, and they agree with each other. (1) check.configUnreadable reads "Check template can't read {0}." and CheckTemplateMain sends the failure code to the log only; CheckTemplateMainTest expects "Check template can't read app.yaml." and "Check template can't read fonts.yaml.". (2) TemplateChecker no longer checks the Opening Passage {Title} box. KindNeeds still gives that slide a measured {Text} only, and BR2.1 in rules.md says why the title box is not checked. (3) Problem has Optional anchor, which is set only by notAtTop for HYMN_TITLE_NOT_TOP. CheckReportPrinter maps MIDDLE, BOTTOM and UNSUPPORTED to the three new messages, which match the functional-spec table word for word. TOP cannot reach the printer, because checkHymnTitles filters it out. (4) The font line uses check.oneSlide and check.manySlides, and CheckReportPrinterTest covers one, two and three slides. FONT_UNMAPPED always carries at least one slide, because fontKeys adds a key only with a slide number, so the subList call in namedSlides cannot get an empty list. I did not run the build or the tests, as the brief asked; the 1251-test green build is the developer's report.

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | app/src/main/resources/autoppt/app/messages.properties > check.configUnreadable; app/src/main/java/autoppt/app/check/CheckTemplateMain.java > compare | This changes what the developer sees. When the configuration cannot be read, the line also shows the failure's internal code, for example "Check template can't read fonts.yaml (CONFIG_MISSING).". BR5.2 and W1 step 4 ask for one line naming the file, and BR5.5 lists what the report may name: slide numbers, tags, placeholder names, font names, file names, slide type keys and setting keys. An error code is not on that list. The code holds no secret, so this is wording only. | Drop the code from the line, leaving "Check template can't read fonts.yaml." (the log already records it). Otherwise, add a dated note to rules.md BR5.2 that the code is shown. Update the expected lines in CheckTemplateMainTest to match. | Resolved (reviewer) |

> R-01 Reviewer note: messages.properties check.configUnreadable is "Check template can't read {0}."; CheckTemplateMain.compare puts the code only in the log detail; CheckTemplateMainTest expects the lines with no code.
