<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
- 2026-12-31: Steps 10 to 12 done (Step 12 resumed after a stopped run). The traceability file traces U7's 22 acceptance criteria and 19 NFR ids, one existing file per OK target as the sensor requires, AC15.4.2 N/A (U5's hymn action names); the sensor passed. The source manifest lists the 35 paths the source-changes lookup shows. No line is only a backslash and 1. Green build: core 885, app 443, migrationTest 44, google 82, library 53, esv 26; core line coverage 96.8%.
- 2026-12-31: Steps 4 to 6 built. A tag that is not a version is thrown as `Malformed` with code `RELEASE_TAG_INVALID`, so the port's rule (empty only for not newer or no zip) holds. `ReleaseChecker` takes a log sink in its test constructor, as `HymnStore` does. The scripted checker's link is always the Apple Silicon one. Continue shows "Checking for updates…" while the library refresh runs. The new-version screen's Download opens the link through a new `openLink` on the start-up listener, which `ScreenFlow` sends to `Desktops.browse`. Green build: core 885, app 439, migrationTest 44, google 82, library 53, esv 26.
- 2026-12-31: Steps 1 to 3 built. `ReleaseChoice` is itself the sealed interface, with `choose` as its static method. A newer release's one link is keyed by `Platform.id()` (for example `macos-arm64`). `ConnectivityProbe`'s comment also named 5 s, so it now names the shared limit too. The red run for Steps 2 and 3 was the compile failure of the new tests. The green build had core 881, app 435, migrationTest 44, google 82, library 52 and esv 26 tests.
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
- 2026-12-31: Steps 7 to 9 built. Step 7: the version file is written by a `WriteProperties` task (`versionFile`) into a generated resources folder, not by filtering in `processResources`: both filtering forms failed the configuration cache. Step 8: licence plugin 3.1.6 keeps the Gradle project in its tasks, so its three tasks are marked not compatible with the configuration cache; every `build` now runs without that cache and prints 3 problems as a warning. The allowed list uses the plugin's normalized names (Apache 2.0, MIT, BSD 2 and 3 clause, EPL 1.0 and 2.0, PUBLIC DOMAIN); GUST is left out because the font is not a library dependency. The lock files did not change. Step 9: the files beside the app are copied to `release/extra` and merged with `ditto` (a Copy into the jpackage folder would clear it), and the zip leaves out Mac extended attributes. Mac zip: 66 MB, 757 entries, signature verifies after unzip. Green build: core 885, app 443, migrationTest 44, google 82, library 53, esv 26.
- 2026-12-31: The plan folds in the five Minor findings carried from the Infrastructure Design review (R-01 to R-05), moves the 5 s start-up time limit to one shared constant in core (`StartupTimeLimit.SHORT_CALL`), and updates the `ReleaseCheckerPort` comments that still said 5 s. The version moves to `gradle.properties` so the tag check needs only a checkout.
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
