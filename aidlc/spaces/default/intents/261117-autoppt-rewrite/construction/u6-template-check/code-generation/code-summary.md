# Code Summary: u6-template-check

Check template is the developer-only command that compares the slide template with the configuration and reports every mistake in one run (US13.3, FR13.4).

## What was built

| Step | Built | Files |
|---|---|---|
| 1 | Four design corrections (BR1.2 only for used tags, BR5.4 tie-break, U6's dependencies, sign-in before configuration). Documents only. | `functional-design/rules.md`, `functional-design/functional-spec.md`, `inception/units-generation/unit-of-work.md`, `inception/domain-design/components.md`; earlier copies in `archive/2026-12-28-u6-template-check-code-generation/` |
| 2 | `Placeholder.anchor` with the new `Anchor` enum, `TemplateSlide.cellPlaceholders`, `TemplateReaderPort.viewersMayCopy`, passed through by `TemplateInfoCache` uncached; the fake extended | `core/src/main/java/autoppt/core/model/{Anchor,Placeholder,TemplateSlide}.java`, `core/src/main/java/autoppt/core/ports/TemplateReaderPort.java`, `core/src/main/java/autoppt/core/cache/TemplateInfoCache.java`, `core/src/testFixtures/java/autoppt/core/fakes/FakeGoogleSlides.java`; tests `TemplateSlideTest`, `TemplateInfoCacheTest`, `CachesTest` |
| 3 | The table of placeholders each layout kind needs and measures | `core/src/main/java/autoppt/core/layout/KindNeeds.java`; test `KindNeedsTest` |
| 4 and 5 | The comparison: tags, placeholders, hymn title anchoring, fonts, settings, sharing and the report's order | `core/src/main/java/autoppt/core/check/{TemplateChecker,CheckReport,Problem,Notice}.java`; test `TemplateCheckerTest` |
| 6 | The reader reads the copy setting (one Drive `files.get`), each box's anchoring up its parents, and placeholders in table cells | `google/src/main/java/autoppt/google/{TemplateReader,PresentationReading}.java`; test `TemplateReaderTest` |
| 7 | The `autoppt.log.fileName` property, so the check has its own log | `app/src/main/java/autoppt/app/log/AutoPptLogConfigurator.java`; test `LoggingTest` |
| 8 | The program and the report printer | `app/src/main/java/autoppt/app/check/{CheckTemplateMain,CheckReportPrinter}.java`, `app/src/main/resources/autoppt/app/messages.properties` (`check.` keys); tests `CheckReportPrinterTest`, `CheckTemplateMainTest`, `CheckTemplateFilesTest` |
| 9 | The `checkTemplate` Gradle task | `app/build.gradle.kts` |
| 10 | This summary and `traceability.json` | this folder |

## How the developer runs it

```
./gradlew :app:checkTemplate -PtemplateId=<id> [-PdevConfigDir=<folder>]
```

- AutoPPT must be set up and signed in on the computer.
- Without `-PdevConfigDir`, the check reads this computer's copy of the shared library as last synced. With it, the folder is resolved against the project folder, as `:app:run` does.
- The task is not part of `build` or `check`, and the packaged app has no option for it.

## Exit codes

| Program | Meaning | Last line of the report |
|---|---|---|
| 0 | Passed | "Check template passed." |
| 1 | Problems found | "Check template found N problems." (or "1 problem") |
| 2 | Could not run | the line that says why |

The program's code shows in Gradle's failure line ("finished with non-zero exit value 2"). `./gradlew` itself ends with 1 on any failure, so the report's last line names the outcome (David at plan approval: keep the exit code as is).

## Log

`check-template.log` (rolled as `check-template.%i.log`) in the app's logs folder, never `autoppt.log`.

## Tests

| Class | Tests | Of which new for U6 |
|---|---|---|
| `autoppt.core.model.TemplateSlideTest` | 3 | 3 |
| `autoppt.core.cache.TemplateInfoCacheTest` | 2 | 2 |
| `autoppt.core.layout.KindNeedsTest` | 8 | 8 |
| `autoppt.core.check.TemplateCheckerTest` | 28 | 28 |
| `autoppt.google.TemplateReaderTest` | 25 | 7 |
| `autoppt.app.log.LoggingTest` | 12 | 3 |
| `autoppt.app.check.CheckReportPrinterTest` | 5 | 5 |
| `autoppt.app.check.CheckTemplateMainTest` | 8 | 8 |
| `autoppt.app.check.CheckTemplateFilesTest` | 1 | 1 |

Step 9 checks (scratch copy, 65 new tests included):

- `./gradlew build --no-daemon --rerun-tasks` with neither property: passed. core 738, google 82, esv 26, library 31, app 374 tests; none failed or skipped. core line coverage 96.33% (3489 of 3622).
- `./gradlew :app:checkTemplate --no-daemon` with no id: printed "Give the template's id: ./gradlew :app:checkTemplate -PtemplateId=<id>" and failed with the program's code 2. It wrote `check-template.log` in the real app-data logs folder.

## Interpretations

Taken from the code and the dated design changes. The stage diary (`memory.md`) is output-only and was not read.

- A `passageTag` counts as a named tag for the sermon kind only.
- A `{Title}` box on a slide of a title-writing kind that the table does not list (the Opening Passage) is checked for a box size and a font; a missing one is not reported.
- A tag several types share is checked once for everything they need. Only `{Date}` may be in a table cell.
- In a report group, problems with no slide number come first, then lowest slide number, then file, slide type, name and kind.
- Drive leaves `copyRequiresWriterPermission` out when it is false, so a missing field means viewers may copy.
- An unknown layout kind gets its own report line, separate from a missing setting.

## Not verified

- No real Google call was made. The run on a real template copy is the developer's manual check.
- Running beside a live AutoPPT was not tried in a second process (`CheckTemplateFilesTest` covers that the files are left unchanged). The lock fall-back (S7) was not built.
- The Slides documentation was not confirmed to say that an unset `contentAlignment` is drawn at the top.
