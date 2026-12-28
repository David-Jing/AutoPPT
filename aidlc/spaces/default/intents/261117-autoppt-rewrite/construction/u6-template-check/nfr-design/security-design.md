# Security Design: u6-template-check

Unit U6 (kind `library`) is the developer-only Check template command, the Gradle task `./gradlew :app:checkTemplate -PtemplateId=<id>` (U6 `functional-spec.md` W1). This file designs how U6 meets its NFR requirements (`construction/u6-template-check/nfr-requirements/security-requirements.md`, NFR9.1 to NFR18.1). Because U6's kind is `library`, there is no separate performance, scalability, reliability or observability design; the parts that would go there are here (D1 to D4) and in `logical-components.md`.

No design questions were asked: David's NFR answers (Q1 A as a preference, Q2 A) and the Functional Design settle every choice that changes what the developer sees, and the rest is low-level wiring settled below with its reason.

## Security parts

| ID | Design | Meets |
|---|---|---|
| S1 | **The check's start-up.** The program's main class, `CheckTemplateMain` in `autoppt.app.check`, runs these steps of `Main`'s start-up order, in the same order and through the same calls: (1) the silent default uncaught-exception handler; (2) one `Redactor` put in `RedactorHolder` before anything logs; (3) the owner-only app-data, library and logs folders made when missing, before the first logger, so Logback never makes the logs folder itself (Main step 3, review R8-01); (4) the first logger, with the logging uncaught-exception handler; (5) `secrets.json` loaded through `FileSecretStore`, which registers every value with the `Redactor` before any Google call; (6) the one injector, built with the app's own Guice modules. It skips every other step: it never takes the single-copy lock, never creates `autoppt.lock`, never runs `PrivateFiles.cleanStaleTemporaryFiles`, and starts no screen. `Main` is not changed. (Step 3 added after review-02 of NFR Requirements, Minor.) | NFR9.1; NFR9.4 |
| S2 | **Structure-only report and log.** A `CheckReportPrinter` in `autoppt.app.check` builds each line from a `Problem` or `Notice` and its fields only: slide numbers, tags, placeholder names, font names, file names, slide type keys and setting keys. It never prints slide text, an exception message or a stack trace. Each port failure prints the BR5.3 line for its kind; an unexpected error prints "Check template stopped on an unexpected problem. See the log." and logs only the exception's class name. Every log line goes through U2's Logback pipeline with its known-secret converter. | NFR9.1; NFR9.2 |
| S3 | **No crash dumps.** The `checkTemplate` `JavaExec` task sets `-XX:-HeapDumpOnOutOfMemoryError` and `-XX:-CreateCoredumpOnCrash`, the same two options as `:app:run`. | NFR9.3 |
| S4 | **Read-only on the app's files.** The program reads `secrets.json` (S1 step 5), the setup file and the configuration (from `-PdevConfigDir`, else the library cache through `LibrarySync.cachedFile`, BR5.2). It never calls a `save`, `sync`, move or delete on any of them, never writes `settings.json` or `service.json`, and keeps a refreshed access token in memory only (U2's `GoogleAuth` saves the refresh token only at sign-in). The only things it may create are the folders of S1 step 3, when they are missing, and its own log files (S5). | NFR9.4; NFR11.1 |
| S5 | **The check's own log file.** `AutoPptLogConfigurator` gains the system property `autoppt.log.fileName` (a base name, default `autoppt`). The active file is `<base>.log` and the rolled files `<base>.%i.log`, in the same logs folder. A value that is not only letters, digits and hyphens is ignored and the default is used, so the property can never name a path. The `checkTemplate` task alone sets `-Dautoppt.log.fileName=check-template`; the app and `:app:run` never set it. | NFR9.5 |
| S6 | **Network.** The program calls only `TemplateReaderPort.read(templateId)` and `TemplateReaderPort.viewersMayCopy(templateId)`, plus the token refresh `GoogleAuth` makes when it needs one. It never calls `checkAccess`, `LibrarySync.sync`, the ESV client or the update check. The template id is passed as given; Google refuses an id that is not shared with the developer (BR5.3). Code Generation confirms that `TemplateReader` encodes the id as a URL path segment, as it does for the app's own template id. | NFR10.1 |
| S7 | **Running while AutoPPT is open (Q1, a preference).** Because of S1 and S4 the program takes no lock and runs beside the app. If Code Generation finds a technical problem with that, the fall-back is: the program tries the single-copy lock through `SingleInstanceGuard` before step 5. When another process holds it, the program prints "Close AutoPPT first, then run the check again." and ends with exit code 2. When it gets the lock, it holds it until it ends and still skips `cleanStaleTemporaryFiles`. The Code Generation plan records why, if the fall-back is taken. | NFR11.1 |

## Design parts (performance, reliability, testing, wording)

| ID | Design | Meets |
|---|---|---|
| D1 | **Exit codes.** Passed ends with 0; found problems ends with 1; could not run (no id, configuration, sign-in, a Google read, an unexpected error, or the S7 fall-back) ends with 2. Any non-zero code fails the Gradle task. Heads-ups never change the code. | FR13.4; BR5.4 |
| D2 | **Timeouts, no retry.** Each Google read keeps contract C1's timeouts (connect 10 s, read 30 s) and is not retried; a timeout is `TimedOut` (C2) and prints "Couldn't read the template. Try again." There is no time target for a whole check (Q2 A). | NFR1.1 |
| D3 | **Tests.** `TemplateChecker` is pure, in `autoppt.core.check`, written test-first and under `core`'s 80% line floor; the table of what each layout kind needs sits beside the layouts in `autoppt.core.layout`. The reader's `viewersMayCopy`, `anchor` and `cellPlaceholders` additions are tested after the code with WireMock, `viewersMayCopy` sending only the Drive request. The program has three tests, run against the existing fakes with no real Google call: NFR9.1 and NFR9.2 (known secret values and slide text absent from the report and the log, for a check that cannot read the template and one that finds problems); NFR9.4 (a temporary app-data folder with real `secrets.json`, `settings.json`, `service.json`, a library cache, one `.autoppt-tmp-` file and an `autoppt.lock`, real file stores, Google fake, every file unchanged byte for byte afterwards); NFR9.5 (a logging context with and without the property, checking the active and rolled names). The S7 fall-back, if taken, adds a test that the check refuses while the lock is held. One manual run on a real template copy before each template swap. | NFR13.1; NFR9.1 to NFR9.5 |
| D4 | **Wording.** The report's lines are in the app's `messages.properties`, like every other text of the app. A test searches the check's message keys for "deck". "Tag" and "placeholder" may appear, since only the developer reads the report. | NFR18.1 |

## The check's run order

```text
CheckTemplateMain
  silent handler, Redactor, owner-only folders, first logger     (S1 steps 1 to 4)
  no template id -> print BR5.1 line, exit 2
  [fall-back only] try the lock; held -> print the close line, exit 2   (S7)
  load secrets.json through FileSecretStore                        (S1 step 5)
  build the injector                                               (S1 step 6)
  read the configuration (devConfigDir or the cache) -> fails: exit 2   (BR5.2)
  no sign-in -> "Open AutoPPT and sign in first.", exit 2          (BR5.3)
  TemplateReaderPort.read, viewersMayCopy -> fails: BR5.3 line, exit 2  (S6)
  TemplateChecker.check -> report printed                          (S2)
  passed -> exit 0; problems -> exit 1                             (D1)
```

Text fallback: the check sets up redaction, its folders and logging, stops when no id is given, loads the saved sign-in, builds the injector, reads the configuration and then the template and its copy setting, compares them and prints the report; any step that cannot be done ends with one plain line and a failed task.

## Sources

- [scope] `security-requirements.md` and `tech-stack-decisions.md` (U6 NFR Requirements, with David's Q1 A as a preference with a fall-back and Q2 A); U6 `functional-spec.md` and `rules.md`; contracts C1, C2 and C11; today's `Main.java` start-up order, `AutoPptLogConfigurator.java` (`FILE_NAME`, `autoppt.log.dir`), `SingleInstanceGuard`, `FileSecretStore`, `PrivateFiles` and `GoogleAuth`; review-02 of U6 NFR Requirements (the folder step).

## Assumptions & Open Questions

- [assumption] No Guice module of the app binds an eager singleton that writes a file when the injector is built. The NFR9.4 test fails if one does, and Code Generation then builds the check's injector without that binding.
- [assumption] A library sync AutoPPT runs during a check can replace cache files between two of the check's reads, so one run may compare a mix of old and new files. This is accepted: the developer runs the check again after the sync.
