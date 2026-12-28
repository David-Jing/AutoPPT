# Code Generation Plan: u6-template-check

## Summary

- Builds: the developer-only Check template command: `TemplateChecker` and the table of what each layout kind needs in `core`, the reader's three small additions in `google`, the check's own log file name, and the `checkTemplate` Gradle task with its program and report in `app`; first, the four design corrections noted in U6's design stages
- Touches: U6 `functional-spec.md` and `rules.md`, `unit-of-work.md`, `components.md` (each archived first); `core/src/main/java/autoppt/core/` (`model/Placeholder`, `model/TemplateSlide`, `ports/TemplateReaderPort`, `cache/TemplateInfoCache`, new `layout/KindNeeds`, new `check/`), `core/src/testFixtures/.../fakes/FakeGoogleSlides`, `google/.../TemplateReader` and `PresentationReading`, `app/.../log/AutoPptLogConfigurator`, new `app/.../check/`, `app/build.gradle.kts`, `app/.../messages.properties`, and their tests
- Tests: about 45 new JUnit tests: test-first for `KindNeeds` and `TemplateChecker` in `core`; test-after for the reader additions (WireMock), the log file name, the report printer and the program (fakes, a temporary app-data folder, no real Google call)

Unit U6 `u6-template-check` (kind `library`), story US13.3 (AC13.3.1 to AC13.3.3). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS.md` and `README.md` are the developer's and are not changed. Nothing under `/Users/david/Documents/AutoPPTData` is edited. No secret file is read. Gradle runs only in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch` (`unit-test-instructions.md`).

**Each step stands on its own.** Every step leaves the project compiling, formatted and green under the full `./gradlew build` (compile, Spotless, every module's tests, the 80% line floor on `core`, the lock and font checks), so the orchestrator can check, build and commit it before the next step starts. A step's tests are written in the same step as its code: before it for Steps 3 to 5 (`core` pure logic), after it for the rest. The happy path comes first in each step: a template that matches the configuration passes before any problem is reported.

Inputs: `unit-of-work.md` (U6), `functional-spec.md` (W1, W2, SM1, the report's lines), `rules.md` (BR1.1 to BR5.6) and `entities.md` (Functional Design), `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), `security-design.md` (S1 to S7, D1 to D4) and `logical-components.md` (NFR Design), `cicd-pipeline.md` (Infrastructure Design), `contract-summary.md` (C1, C2, C5, C7, C10, C11), `components.md`, `requirements.md` (FR13.1 to FR13.6), and the Testing Contract below.

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: custom\n- **Methodology evidence**: the interview (Q3) chose test-first (TDD) for the paginator and other pure logic, and test-after for the rest, so no single methodology fits.\n- These test and style practices apply to the AutoPPT repository only. The AutoPPTData repository holds only hymn Markdown and YAML config, with no code.\n- \"core\" is the Gradle module named in the design document, section 9 (the modules are core, google, esv, library and app). It holds the pure layout and pagination logic.\n- **Ordering**: Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.\n- We enforce an 80% line-coverage floor on the `core` module only (layout, pagination and other pure logic), checked in the automated build before merge. There is no coverage floor on the Swing UI or on the Google, ESV and shared-library adapters.\n- Network clients (Google, GitHub, ESV) are tested against fakes. The real services are used only in the spikes and the manual check.\n- Before each release we manually check one real PPT built in Google Drive."
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:ecc79e9afa1d2c0e831efbc8c0355a85c55b36410d589d97d21b7a327b167aee",
  "contract_sha256": "sha256:743ada8f045164912af94d18137bf9edf047d04eb96b9f980cbbe33694817c73"
}
```

How this plan follows it: the project structure, the test runner (JUnit Jupiter, AssertJ, WireMock, JaCoCo) and the Gradle scratch copy are already in place from U2 to U4, so there is no bootstrap step; Step 2 runs the existing `core` tests once to confirm the unit-scoped command before the first test-first step (Step 3). The `core` pure logic (Steps 3 to 5) is written test-first; every other layer (Steps 2 and 6 to 9) is implemented first and then tested.

## Decisions

- **Exit code of the Gradle task (Infrastructure Design review-01, Minor 1).** David, at plan approval: "Approve the plan, keep exit code as is". `./gradlew :app:checkTemplate` keeps ending with code 1 on any failure; the program's own 0, 1 or 2 shows in Gradle's failure line, and the report's last line says which outcome it was ("Check template passed.", "Check template found N problems." or the could-not-run line). No extra task settings are added for it (Step 9).

## Steps

### Step 1: Design corrections (documents only, no code)

Each document is copied into `aidlc/spaces/default/intents/261117-autoppt-rewrite/archive/2026-12-28-u6-template-check-code-generation/` (same relative path) before it is changed, and each change is marked "(Changed 2026-12-28, u6-template-check code-generation, design corrections)".

- [x] **BR1.2 only for used tags** (`functional-design/rules.md` BR1.2; `functional-spec.md` W2 step 1): tag-not-unique and tag-repeated apply only to tags a slide type names (BR1.1's list). An `autoppt:` tag no slide type names is only BR1.3's heads-up, listed once for each slide it is on, however often it is written there.
- [x] **BR5.4 tie-break** (`rules.md` BR5.4): within a group, two problems at the same place (same lowest slide number, or none, and the same subject) are ordered by their kind, in the order the kinds' rules appear in `rules.md`.
- [x] **U6's dependencies** (`inception/units-generation/unit-of-work.md` U6; `inception/domain-design/components.md` TemplateChecker): U6 depends on u2-first-slice, u3-layout and u4-service-builder; its implementation note names what it uses from each (U2: the template reader, `Configuration`, `GoogleAuth`, `FileSecretStore`, the logging set-up; U3: the layouts and `TextMeasurer`, beside which the kind table sits; U4: Make slides' settings check as U4 changed it). `components.md` adds `depends_on` rows for `Paginator` (`TextMeasurer.supports`, BR3.3) and the four layouts (`PassageLayout`, `HymnLayout`, `TextBlockLayout`, `SimpleSlideLayout`: the kind table, BR2.1).
- [x] **Sign-in before configuration** (`functional-spec.md` W1 steps 3 and 4, SM1; from NFR Design security-design S1a): W1 checks the saved sign-in (old step 4) before reading the configuration (old step 3); SM1 gains `Starting --> CouldNotRun: no saved sign-in (BR5.3)` and drops "no sign-in" from the `ReadingTemplate` transition, with its text fallback updated.

Story: US13.3 (keeps the design true to what is built).

### Step 2: The reader's model and port additions (`core`, test-after)

- [x] `Placeholder` gains `anchor`, an `Optional<Anchor>` with the new enum `Anchor` (`TOP`, `MIDDLE`, `BOTTOM`, `UNSUPPORTED`) in `autoppt.core.model` (entities.md PlaceholderView; BR3.2). `TemplateSlide` gains `cellPlaceholders`, a `Set<String>` (entities.md TemplateSlideView; BR2.1). Both keep their current constructors, which set the new fields empty, so every existing caller compiles and behaves unchanged (entities.md Summary).
- [x] `TemplateReaderPort` gains `boolean viewersMayCopy(String templateId) throws PortFailure` (contract C11, Viewers may copy; BR4.2). `TemplateInfoCache` passes it straight through, never cached, as it does `checkAccess`.
- [x] `FakeGoogleSlides` (`core/src/testFixtures`) gains the three facts: a settable `viewersMayCopy` answer and failure, and slides and placeholders built with `cellPlaceholders` and `anchor`.
- [x] Tests, after the code: the old constructors give empty new fields (2 tests in the existing model tests or a new `autoppt.core.model.TemplateSlideTest`); `TemplateInfoCache` calls the reader's `viewersMayCopy` on every call (1 test, new `autoppt.core.cache.TemplateInfoCacheTest`). Run the existing `core` tests once with the unit-scoped command, so it is confirmed before Step 3.

Story: US13.3 (AC13.3.1, AC13.3.2).

### Step 3: What each layout kind needs (`core`, test-first)

- [ ] Write `autoppt.core.layout.KindNeedsTest` first (about 6 tests): each `LayoutKind` gives the placeholders and the measured flags of BR2.1, including the Opening Passage's `{Text}` only, the Offering's `{Title}` and `{Text}`, the sermon's two slides, the schedule's `{Date}` and role, and nothing for static; no kind needs `{Reference}`.
- [ ] Then `autoppt.core.layout.KindNeeds` (BR2.1, security-design D3): one fixed table keyed by `LayoutKind`, beside the layouts, returning for a slide type and each of its tags the needed placeholders and whether each is measured.

Story: US13.3 (AC13.3.1). Rules: BR2.1.

### Step 4: TemplateChecker, tags and placeholders (`core`, test-first)

- [ ] Write `autoppt.core.check.TemplateCheckerTest` first, happy path first: a fake template that matches the test configuration copy (`core/src/test/resources/autopptdata/config/`) passes with no problem and no heads-up. Then tags: BR1.1 (missing, naming the slide types; the untagged template reports every tag, FR13.1), BR1.2 (a used tag on two slides; written twice on one slide; both; an unused tag repeated gives only heads-ups, Step 1), BR1.3 (a typo tag and the layout 3 slide's `autoppt:title-text 3` are heads-ups and the check still passes), BR1.4. Then placeholders: BR2.2 (missing `{Text}`; `{Date}` found only in a table cell; a schedule with no role; the first of two slides with one tag is checked), BR2.3 (no box size; no font), BR3.2 (middle, bottom and unsupported fail; top and empty pass).
- [ ] Then `autoppt.core.check.TemplateChecker` with `CheckReport`, `Problem` (with `Problem.Kind`, the eleven kinds of entities.md) and `Notice`: `check(ConfigurationSnapshot, TemplateInfo, boolean viewersMayCopy)` returns the report; nothing stops the comparison early (BR5.4). It is constructed with the `TextMeasurer` the layouts use (Step 5's BR3.3).

Story: US13.3 (AC13.3.1). Rules: BR1.1 to BR1.4, BR2.2, BR2.3, BR3.2.

### Step 5: TemplateChecker, fonts, settings, sharing and the report's order (`core`, test-first)

- [ ] Add to `TemplateCheckerTest` first: BR3.1 (a family with no measurement font; the " Bold" key for a bold measured placeholder and for a text-blocks or quote `{Text}`; a font only in static text is never reported, AC13.3.3), BR3.3 (a fonts.yaml measurement font `TextMeasurer.supports` rejects, reported once with every key that names it), BR4.1 (a missing setting, a missing `pptName` and an unknown layout kind, through `SettingsCheck.missing` over every slide type), BR4.2 (viewers cannot copy), and BR5.4 (groups in order; no-slide problems first; then by lowest slide number; the Step 1 tie-break by kind; heads-ups by slide then tag; the outcome passed, failed or could-not-run).
- [ ] Then the code in `TemplateChecker`. `core` stays at or above its 80% line floor.

Story: US13.3 (AC13.3.1, AC13.3.2, AC13.3.3). Rules: BR3.1, BR3.3, BR4.1, BR4.2, BR5.4.

### Step 6: The reader reads the three facts (`google`, test-after)

- [ ] `TemplateReader.viewersMayCopy`: one Drive `files.get` of the template with `fields=copyRequiresWriterPermission`, answering true when it is false; errors map to C2 kinds as the reader's other calls do, with C1's timeouts and no retry (security-design S6, D2).
- [ ] `PresentationReading`: each `Placeholder`'s `anchor` from the box's `shapeProperties.contentAlignment`, read up `Placeholder.parentObjectId` (layout, then master) when unset or `CONTENT_ALIGNMENT_UNSPECIFIED`; `UNSUPPORTED` for `CONTENT_ALIGNMENT_UNSUPPORTED`; empty when none says (BR3.2). Each `TemplateSlide`'s `cellPlaceholders` from the text in its table cells. Fonts in table cells are not added to `fontsInUse`. `PresentationReading` moves to the full constructors. The Slides documentation for `contentAlignment` is checked to confirm that an unset anchoring is drawn at the top (functional-spec Assumptions); if it is not, the plan stops and the developer is asked.
- [ ] Tests in `autoppt.google.TemplateReaderTest`, after the code, with WireMock (about 6): `viewersMayCopy` true and false, sending only the Drive request; a 404 is `NotFound`; anchor from the box, from its layout parent, and empty; `{Date}` in a table cell. The existing reader tests stay green.

Story: US13.3 (AC13.3.1, AC13.3.2). Requirements: NFR10.1.

### Step 7: The check's own log file name (`app`, test-after)

- [ ] `AutoPptLogConfigurator` gains `LOG_FILE_NAME_PROPERTY = "autoppt.log.fileName"`, a base name defaulting to `autoppt`; the active file is `<base>.log` and the rolled files `<base>.%i.log`, in the same logs folder. A value that is not only letters, digits and hyphens is ignored (security-design S5).
- [ ] Tests, after the code, in `autoppt.app.log.LoggingTest` (3 tests): with `check-template` the active and rolled names are `check-template.log` and `check-template.%i.log`; without it they stay `autoppt.log` and `autoppt.%i.log`; `../x` falls back to the default.

Requirements: NFR9.5.

### Step 8: The check program and its report (`app`, test-after)

- [ ] `autoppt.app.check.CheckTemplateMain`: the start-up of security-design S1 (silent handler, `Redactor`, owner-only folders, first logger, `secrets.json` through `FileSecretStore`, the `java.util.logging` bridge, `DevConfigFolder.open`, the injector with the app's modules) and S1a (no saved sign-in: "Open AutoPPT and sign in first." before the configuration is read); no lock, no `cleanStaleTemporaryFiles`, no screen. Then the run order of security-design: BR5.1, the configuration (BR5.2), `read` and `viewersMayCopy` (BR5.3; never `checkAccess`), `TemplateChecker`, the report. A `run(...)` method returns the exit code (0 passed, 1 problems, 2 could not run, D1); `main` only calls it and `System.exit`. The S7 fall-back (refuse while AutoPPT is open) is built only if running beside the app hits a technical problem, and the reason is then written in this plan.
- [ ] `autoppt.app.check.CheckReportPrinter`: one line per problem and heads-up from the report's fields only, the heads-up heading, and the last line (functional-spec, The report's lines; BR5.4, BR5.5). The lines go in `app/src/main/resources/autoppt/app/messages.properties` under `check.` keys, saying "PPT" or "slides", never "deck" (D4).
- [ ] Tests, after the code (about 12): `autoppt.app.check.CheckReportPrinterTest` (each line's text; the order; the passed line with heads-ups; "1 problem" and "N problems"; no key of the check's says "deck"); `autoppt.app.check.CheckTemplateMainTest` with the fakes (no id; no sign-in before any configuration read; a configuration that cannot be read; each BR5.3 failure line; a passing and a failing template with their exit codes; known secret values and slide text absent from the report, the log and standard error, with one line logged through `java.util.logging` reaching the log redacted, NFR9.1, NFR9.2); `autoppt.app.check.CheckTemplateFilesTest` (a temporary app-data folder holding real `secrets.json`, `settings.json`, `service.json`, a library cache, one `.autoppt-tmp-` file and an `autoppt.lock`, the real file stores, Google fake: every file unchanged byte for byte afterwards, NFR9.4).

Story: US13.3 (AC13.3.1 to AC13.3.3). Rules: BR5.1 to BR5.5. Requirements: NFR9.1, NFR9.2, NFR9.4, NFR11.1, NFR18.1.

### Step 9: The `checkTemplate` Gradle task (`app`, build configuration)

- [ ] In `app/build.gradle.kts`, a `JavaExec` task `checkTemplate` (group `verification`, description for the developer) running `autoppt.app.check.CheckTemplateMain` on the app's runtime classpath, with `-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash` (NFR9.3) and `autoppt.log.fileName=check-template` (NFR9.5). `-PtemplateId` becomes `autoppt.check.templateId` and `-PdevConfigDir` becomes `autoppt.dev.configDir` (resolved against the project folder, as `:app:run` does), each set only when given, so `./gradlew build` configures with neither (Infrastructure Design review-01, Minor). The task is not a dependency of `build` or `check`, and nothing is added to the release's launch options (BR5.6).
- [ ] Exit codes: the program's 0, 1 or 2 shows in Gradle's failure line, and `./gradlew` itself ends with 1 on any failure; the report's last line ("Check template passed.", "Check template found N problems.", or the could-not-run line) tells the outcomes apart (Infrastructure Design review-01, Minor; no change to David's choices).
- [ ] Check, after the change: `./gradlew build` passes in the scratch copy with neither property given, and `./gradlew :app:checkTemplate` with no id prints the BR5.1 line and fails. The real-template run is the developer's manual check, not part of this step.

Story: US13.3 (AC13.3.2). Rules: BR5.1, BR5.6. Requirements: NFR9.3, NFR9.5.

### Step 10: Code summary and traceability

- [ ] `code-summary.md` (what was built, how to run the check, the exit codes, the files changed), `traceability.json` (every FR13 requirement, BR rule and NFR id of U6 to its step and test), and `source-manifest.json` (every source path created or changed).

Story: US13.3.

## Story and rule traceability

| Story or rule | Steps |
|---|---|
| US13.3 AC13.3.1 (every mistake reported in one run) | 2, 3, 4, 5, 6, 8 |
| US13.3 AC13.3.2 (the copy setting; the release checklist) | 2, 5, 6, 9 |
| US13.3 AC13.3.3 (static-text fonts never reported) | 5 |
| BR1.1 to BR1.4 | 1, 4 |
| BR2.1 to BR2.3, BR3.2 | 3, 4, 6 |
| BR3.1, BR3.3, BR4.1, BR4.2 | 5, 6 |
| BR5.1 to BR5.6 | 1, 5, 8, 9 |
| NFR9.1 to NFR9.5, NFR10.1, NFR11.1, NFR1.1, NFR13.1, NFR18.1 | 6, 7, 8, 9 |
