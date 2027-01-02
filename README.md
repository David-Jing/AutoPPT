# AutoPPT

Automated worship slide creator for FCNABC.

AutoPPT builds the Sunday service PPT in Google Slides. The operator fills in the slide list (passages, hymns, announcements, schedule and so on), clicks **Make slides**, and the app copies the church template into their Google Drive, fills each slide from the template's `autoppt:` tags, and opens the result in the browser. Bible text comes from the ESV API. Hymns and the shared settings come from the [AutoPPTData](https://github.com/David-Jing/AutoPPTData) repository.

## Project layout

- `core`: the pure logic (configuration, layout and pagination, the service, the run, the template check).
- `google`: Google sign-in, Slides and Drive.
- `esv`: the ESV API client.
- `library`: downloads and caches AutoPPTData.
- `app`: the Swing desktop app (Java 21, FlatLaf, Guice).
- `docs/`: [requirements](docs/requirements.md), [architecture](docs/architecture.md), [decisions](docs/decisions.md), [Google setup](docs/google-setup.md), [layout calibration](docs/layout-calibration.md) and the [release checklist](docs/release-checklist.md).
- `AGENTS.md`: the rules for AI agents working on the code.

## Commands

Run each from the project folder.

| What | Command |
|---|---|
| Run the app | `./gradlew :app:run` |
| Run the app with local configuration files instead of AutoPPTData (for trying `layout.yaml` and similar before pushing) | `./gradlew :app:run -PdevConfigDir=../AutoPPTData/config` |
| Build and run all tests, formatting and coverage checks | `./gradlew build` |
| Fix formatting | `./gradlew spotlessApply` |
| Check a Slides template against the configuration (developer only, needs AutoPPT set up and signed in on this computer) | `./gradlew :app:checkTemplate -PtemplateId=<template id>` |
| The same check against local configuration files | `./gradlew :app:checkTemplate -PtemplateId=<template id> -PdevConfigDir=../AutoPPTData/config` |

The template check prints each problem, then heads-ups that don't fail the check, and ends with "Check template passed.", "Check template found N problems." or the reason it couldn't run. It writes `check-template.log` beside the app's own log. Run it before switching to a new template.

The app's own files (setup, sign-in, saved service, logs) live in the user's app-data folder, for example `~/Library/Application Support/AutoPPT` on macOS. No secret belongs in this repository.
