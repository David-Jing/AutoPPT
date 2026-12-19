# Unit Test Instructions: u3-layout

Unit U3 `u3-layout` (kind `library`). These instructions cover U3's tests only. They follow the Testing Contract in `code-generation-plan.md`: test-first for the paginator and other pure logic in `core`, test-after for the `esv`, `google` and `app` changes; Standard strategy (5 to 8 tests per component, more where the corner sweep asks for it).

## Test framework setup

| Part | Setup |
|---|---|
| Runner | JUnit Jupiter 6.x (as pinned in `gradle/libs.versions.toml`) on the JUnit Platform, through Gradle's `test` task in each module |
| Assertions | AssertJ |
| HTTP | WireMock in-process, for the `EsvClient` tests (Step 13) |
| Fakes | The existing hand-written port fakes in `core`'s `testFixtures` (`FakeBibleSource`, `FakeGoogleSlides`, `RecordingRunListener`, `ConfigFiles` and the rest); no mocking library |
| Random | A seeded `java.util.random.RandomGenerator` passed to `HymnLayout` (NFR13.3) |
| Time | A fixed `java.time.Clock` passed to `ServiceDates` |
| Measuring | The bundled TeX Gyre Adventor through `TextMeasurer`, as the U2 layout tests do |
| Unit filter | U3's tests are selected by their exact test classes with Gradle's `--tests` option (the list under "How to run THIS UNIT's tests"). There is no U3 test tag (Changed 2026-12-16, plan approval: the tag was removed at the developer's request). An existing U2 test class that U3 changes keeps its `@U2` tag |
| Java | A Java 21 toolchain, provisioned by Gradle on the first run |

## How to run THIS UNIT's tests

Build in a scratch copy of the project, never in the project folder, so Gradle writes its build output outside it (`SCRATCH` is any folder outside the project). Repeat the copy before each run so it matches the project:

```
rsync -ac --delete --exclude .git --exclude aidlc --exclude .kiro --exclude .vscode --exclude build --exclude .gradle --exclude '*/build' /Users/david/Documents/AutoPPT/ "$SCRATCH/"
```

Then run from `$SCRATCH`, always with `--no-daemon`:

U3's test classes, by module (each exists from the step that writes it; a `--tests` filter that matches no class fails the run, so name only classes that exist at that point):

| Module | Test classes |
|---|---|
| `core` | `autoppt.core.dates.ServiceDatesTest` (Step 2); `autoppt.core.config.SettingsCheckTest`, `autoppt.core.config.LayoutKindTest`, `autoppt.core.config.ConfigurationTest`, `autoppt.core.config.AutoPptDataFilesTest` (Step 3); `autoppt.core.model.PlanModelTest` (Step 4); `autoppt.core.layout.PaginatorTest` (Step 5); `autoppt.core.layout.PassageLayoutTest` (Step 6); `autoppt.core.layout.TitlesTest` (Step 7); `autoppt.core.layout.HymnLayoutTest` (Step 8); `autoppt.core.layout.TextBlockLayoutTest` (Step 9); `autoppt.core.layout.SimpleSlideLayoutTest` (Step 10); `autoppt.core.run.MakeSlidesRunTest` (Step 11); `autoppt.core.layout.SlideStringsTest` (Step 14) |
| `google` | `autoppt.google.SlideWriterTest` (Step 12) |
| `esv` | `autoppt.esv.EsvClientTest` (Step 13) |
| `app` | `autoppt.app.AppModuleTest` (Step 13) |

1. The first test-first cycle, from Step 2 on (its first run is the expected failing run):

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.dates.ServiceDatesTest'
   ```

2. U3's `core` tests, with one `--tests` per `core` class in the table that exists at that point, for example after Step 5:

   ```
   ./gradlew :core:test --no-daemon --tests 'autoppt.core.dates.ServiceDatesTest' --tests 'autoppt.core.config.SettingsCheckTest' --tests 'autoppt.core.config.LayoutKindTest' --tests 'autoppt.core.config.ConfigurationTest' --tests 'autoppt.core.config.AutoPptDataFilesTest' --tests 'autoppt.core.model.PlanModelTest' --tests 'autoppt.core.layout.PaginatorTest'
   ```

3. U3's tests in every module, once all of them exist (from Step 14 on):

   ```
   ./gradlew :core:test --tests 'autoppt.core.dates.ServiceDatesTest' --tests 'autoppt.core.config.SettingsCheckTest' --tests 'autoppt.core.config.LayoutKindTest' --tests 'autoppt.core.config.ConfigurationTest' --tests 'autoppt.core.config.AutoPptDataFilesTest' --tests 'autoppt.core.model.PlanModelTest' --tests 'autoppt.core.layout.*' --tests 'autoppt.core.run.MakeSlidesRunTest' :google:test --tests 'autoppt.google.SlideWriterTest' :esv:test --tests 'autoppt.esv.EsvClientTest' :app:test --tests 'autoppt.app.AppModuleTest' --no-daemon
   ```

4. The coverage floor, as its own command with nothing after it (see Expected coverage targets):

   ```
   ./gradlew :core:test :core:jacocoTestCoverageVerification --no-daemon
   ```

After a formatting failure, `./gradlew spotlessApply --no-daemon` in the scratch copy rewrites the files; copy the changed files back to the project.

## Expected coverage targets

- `core`: at least 80% line coverage (team.md, NFR13.1, the `mvp` floor). The floor covers all of `core`, so **Build and Test checks it on the full suite** with command 4. A U3 run that fails only on this threshold, with every selected test passing, is recorded with U3's test results and is not a failed test. The threshold is never lowered to make a run pass.
- `google`, `esv`, `app`: no floor (team.md).

## Tests by component

| Module | Component | Tests | Order |
|---|---|---|---|
| `core` | `ServiceDates` | 8 | Test-first |
| `core` | `LayoutSettings`, `FontMetrics`, `SlideType`, `LayoutKind`, `SettingsCheck` | 10 new, plus changes to `ConfigurationTest` and `AutoPptDataFilesTest` | Test-first |
| `core` | Model records (`Verse`, `Passage`, `PlannedSlide`, `Style`) | 5 | Test-first |
| `core` | `Paginator` with balancing | 10 | Test-first |
| `core` | `PassageLayout` | about 30 (the kept and changed U2 cases and the passage corner sweep) | Test-first |
| `core` | Title rules | 8 | Test-first |
| `core` | `HymnLayout` | 10 | Test-first |
| `core` | `TextBlockLayout` | 12 | Test-first |
| `core` | `SimpleSlideLayout` | 8 | Test-first |
| `core` | `MakeSlidesRun` | about 12 new beside the existing 30 | Test-first |
| `core` | Wording of the fixed slide strings | 2 | Test-first |
| `google` | `SlideWriter` (bullets last, title size, top shift, speaker note) | 8 | Test-after, recorded requests |
| `esv` | `EsvClient` (chapters, parsed ranges, omitted verse) | 5 | Test-after, WireMock |
| `app` | `RunFactory` wiring (a fresh generator per run) | 2 | Test-after |

Integration tests at the key boundaries: the run against the port fakes (`MakeSlidesRunTest`: the settings check before any ESV call, one row per layout kind, all or nothing, the speaker note), and the writer against recorded Google requests (`SlideWriterTest`). The balancing guard is a 100-slide service under `@Timeout(60)`; it is not a speed target. Balancing is checked against every valid split of small rows by brute force (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3).

## Mocking and stubbing guidance

- Use the port fakes and WireMock; never call a real Google or ESV service (NFR10.1, NFR13.2). A test run with the network blocked must pass.
- Layout tests build `ConfigurationSnapshot`, `TemplateInfo` and row content directly in the test, with box sizes and font sizes that make the expected line counts easy to check.
- The `SlideWriter` tests check the recorded `batchUpdate` requests: their order and their ranges.
- Never write a test that passes whatever the code does.

## Test data management

| Data | Where |
|---|---|
| Copies of the AutoPPTData configuration files | `core/src/test/resources/autopptdata/config/`, changed in Step 14; AutoPPTData itself is not edited |
| Passage samples | Short public-domain-length samples written in each test; no recorded real ESV replies beyond a short sample |
| Hymn and text samples | Written in each test |
| The bundled font | `core/src/main/resources/fonts/` |
