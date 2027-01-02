# Integration Test Instructions

Standard test strategy: the integration tests sit at the key boundaries between the Units, and all of them run inside `./gradlew build`. They were written in Code Generation; each Unit's `code-generation/unit-test-instructions.md` names them and `code-summary.md` records their counts. This file lists them by boundary and says how to run one boundary alone. Checks against the real services are done by hand with `docs/manual-test-checklist.md` and `docs/release-checklist.md`; this file does not repeat those steps.

## Framework and setup

| Part | Setup |
|---|---|
| Runner | JUnit Jupiter through Gradle's `test` task in each module, and `:app:migrationTest` |
| HTTP fakes | WireMock in-process, bound to `127.0.0.1` on a random port (`google`, `esv`, `library`) |
| Port fakes | Hand-written fakes in `core`'s `testFixtures` (`FakeGoogleSlides`, `FakeLibrarySync`, `ScriptedReleaseChecker`, `FakeConnectivityProbe`, `FakeHymnStore` and others); no mocking library |
| Files | JUnit `@TempDir` for app-data folders; real file stores where the boundary is the file system |
| Windows | None open: `java.awt.headless=true` |

## Boundaries and their tests

| Boundary | Units | Tests | Run alone |
|---|---|---|---|
| Google adapters to the Slides and Drive services | U2, U3, U4, U6 | `GoogleAuthTest`, `LoopbackReceiverTest`, `TemplateReaderTest`, `SlideWriterTest`, `SlidesCleanerTest`, `HttpsConnectivityProbeTest` | `./gradlew :google:test --no-daemon` |
| ESV adapter to the passage service | U2, U3 | `EsvClientTest` | `./gradlew :esv:test --no-daemon` |
| Shared library adapters to the file service | U2, U5, U7 | `LibrarySyncTest`, `ArchiveExtractorTest`, `HymnStoreTest`, `ReleaseCheckerTest` | `./gradlew :library:test --no-daemon` |
| Make slides run over the ports | U2, U3, U4 | `MakeSlidesRunTest` with the `core` fakes | `./gradlew :core:test --no-daemon --tests 'autoppt.core.run.MakeSlidesRunTest'` |
| Start-up over the ports | U2, U7 | `StartupTest`, `StartupViewModelTest` | `./gradlew :core:test :app:test --no-daemon --tests 'autoppt.core.startup.StartupTest' --tests 'autoppt.app.startup.StartupViewModelTest'` |
| Hymn sharing over the store and the library | U5 | `ShareHymnTest`, `ReloadAllHymnsTest`, `MainWindowViewModelTest` | `./gradlew :core:test :app:test --no-daemon --tests 'autoppt.core.hymns.*' --tests 'autoppt.app.main.MainWindowViewModelTest'` |
| Main window, settings and close order | U4, U5 | `MainWindowViewModelTest`, `SettingsViewModelTest`, `CloseOrderTest`, `PortCallsOffUiThreadTest` | `./gradlew :app:test --no-daemon --tests 'autoppt.app.main.*' --tests 'autoppt.app.settings.*'` |
| Template check with real file stores | U6 | `CheckTemplateFilesTest`, `CheckTemplateMainTest` | `./gradlew :app:test --no-daemon --tests 'autoppt.app.check.*'` |
| Guice wiring of the whole app | U2 to U7 | `AppModuleTest` | `./gradlew :app:test --no-daemon --tests 'autoppt.app.AppModuleTest'` |
| Logging and secret removal end to end | U2, U4, U5, U6 | `LoggingTest` | `./gradlew :app:test --no-daemon --tests 'autoppt.app.log.LoggingTest'` |
| Hymn migration, archive and database readers | U5 | the `migrationTest` source set | `./gradlew :app:migrationTest --no-daemon` |

## Expected coverage

- `core`: at least 80% line coverage on the full suite (the Testing Contracts, team.md). No floor on `google`, `esv`, `library` or `app`.
- Each adapter: one success, its main credentials failure and one service failure, as the Unit designs ask.

## Test data

- Replies are written in each test (JSON and YAML literals, recorded archives built by `TestArchive`).
- Configuration fixtures: `core/src/test/resources/autopptdata/`.
- No test uses real data, real keys or the network: every HTTP test talks to WireMock on `127.0.0.1`.
