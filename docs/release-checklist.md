# Release check list

Work through this for every release, before you publish it. The release workflow
(`.github/workflows/release.yml`) only makes a **draft**; no operator's app sees a release until
you publish it by hand.

## 1. Set the version

1. In `gradle.properties`, set `version=` to the new version: raise the last number for fixes and
   the middle one for new features. The first number must be 1 or more: jpackage won't make a Mac
   app whose version starts with 0. `-Pversion=0.9.0` is for `:app:run` only.
2. Commit it to `main` and wait for the Build workflow to pass on all three computers.

## 2. Only when the packaging or the release workflow changed

1. Run `./gradlew :app:packageRelease` on the Mac, unzip
   `app/build/release/AutoPPT-<version>-macos-arm64.zip` into a new folder, follow its
   "README.txt", open the app and check that the start-up screen shows the version.
2. Read the `check-tag` job of `release.yml`: the tag must be `v` followed by the `version=` line
   of `gradle.properties`, or the workflow stops before any zip is made.
3. Read the permissions of `release.yml`: `contents: read` at the top, and `contents: write` on the
   `draft-release` job only, so only that job can write.

## 3. Make the draft

1. Push the tag: `git tag v<version>` then `git push origin v<version>`.
2. Wait for the Release workflow to finish. The draft release must hold exactly three zips:
   `AutoPPT-<version>-windows-x64.zip`, `AutoPPT-<version>-macos-arm64.zip` and
   `AutoPPT-<version>-macos-x64.zip`.

If a job fails, no draft is made. Fix the cause, delete the tag (`git push origin :v<version>`
and `git tag -d v<version>`), and start again from step 1 or 3.

## 4. Check each zip on its kind of computer

For each of the three zips:

- [ ] It unzips to one `AutoPPT` folder holding only the app and `README.txt`.
- [ ] The app opens after the first-open steps of its `README.txt`.
- [ ] The start-up screen shows the new version.
- [ ] The app holds `licences.txt`: on a Mac in `AutoPPT.app/Contents/app/`, on Windows in
      `app\`.
- [ ] Replace one installed copy with it, as `README.txt` says, and find the service and
      the settings kept.

## 5. Check the app

- [ ] Make one real PPT in Google Drive with a zip about to be published. If the layout or the
      layout settings changed, use the sample in
      [Check on real slides](layout-calibration.md#check-on-real-slides-after-a-layout-change).
- [ ] The Build workflow's `WordingTest` passed: it searches the message files and the three
      `README.txt` guides for words operators must not see.
- [ ] Start the previous version. While the release is a draft, it shows
      no new-version screen. Check this now, before publishing.

## 6. Publish

1. Publish the draft by hand on the release page. Leave "Set as the latest release" ticked and "Set as a pre-release" unticked: the app's update check sees only the latest release, and pre-releases never count.
2. See the new-version screen: start the previous version again, or run
   `./gradlew :app:run -Pversion=0.9.0` in the project. Press Download and see
   the browser download this computer's zip, then Continue. Check the screen by keyboard alone
   (Tab, Space, Enter, Escape) and its contrast in the light and the dark theme.

## Release description

Every release's description is a short list of what changed for operators, in plain words (no technical terms), followed by this block unchanged except for the version in the three file names:

```markdown
## Which file to download

| Your computer | File |
|---|---|
| Windows | `AutoPPT-<version>-windows-x64.zip` |
| Mac with an Apple chip (M1, M2, M3 or later) | `AutoPPT-<version>-macos-arm64.zip` |
| Mac with an Intel chip | `AutoPPT-<version>-macos-x64.zip` |

Not sure which Mac you have? Open the Apple menu and choose "About This Mac". "Chip: Apple M…" means an Apple chip; "Processor: Intel…" means Intel.

## Getting started

1. Unzip the download. You get an `AutoPPT` folder with the app and `README.txt`.
2. Follow `README.txt`. It explains where to keep the app and what to do the first time you open it:
   - **Windows:** click "More info", then "Run anyway".
   - **Mac:** open the app once, then go to System Settings › Privacy & Security and click "Open Anyway".
3. On first start, AutoPPT asks for the setup file. Ask the developer for it.

## Updating later

When a newer version is out, AutoPPT tells you at start-up and offers a Download button. Quit AutoPPT, put the new version in place of the old one as `README.txt` describes, and open it. Your settings and the service you are working on are kept.
```

## Rollback

Mark an earlier release as the latest on the release page, or delete the bad release. The app reads
only the latest published release. An operator who already updated puts the earlier zip in place
of the app by hand; the settings and the service are kept.
