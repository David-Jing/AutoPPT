# Build and Test Questions

Every automated check passed in the scratch copy on 2027-01-02: the full build (`./gradlew build --no-daemon --rerun-tasks`) and each of the 23 distinct test commands in the seven Units' test instructions. Build and Test also lists every measurable target in the Units' designs and gives each one a verdict. Most are shown by the build. The five questions below cover the checks that can only be done by hand, where no run is recorded.

A target left unchecked is reported as "Unverified" at the end of this stage. You can still accept the stage with those targets open; they are listed at the approval question so you can judge them.

Fill in each `[Answer]:` with a letter, or write your own answer after `X`.

## Q1. [Developer] The Intel Mac zip

The release holds a zip for Intel Macs (`AutoPPT-1.0.0-macos-x64.zip`). Its file layout was checked, but no one has opened it on an Intel Mac. So it is not shown that it opens, shows "Version 1.0.0", and keeps settings when it replaces an installed copy (NFR4.1, NFR4.2, release check list section 4).

A. An operator or I will open it on an Intel Mac before the next Sunday, following its README.txt, and I'll tell you the result (Recommended: it is the only zip no one has opened)
B. No operator uses an Intel Mac: record it as not checked and keep building the Intel zip
C. No operator uses an Intel Mac: stop building the Intel zip from the next release
X. Other (please specify)

[Answer]: B

## Q2. [Developer] Keyboard and contrast by hand

Several designs ask for a hand check that every screen works by keyboard alone and that text has a contrast of at least 4.5:1 in the light and the dark theme (NFR8.1, NFR8.2). The U2 keyboard and light-theme pass is recorded in `docs/manual-test-checklist.md` section 10. The U4 and U5 screens, the dark theme, and the new-version screen were looked at in their walk-throughs, but no keyboard-only pass or contrast measurement is recorded for them.

A. I'll do one keyboard-only and contrast pass now on the main window, Settings, the hymn dialogs and the new-version screen (with `./gradlew :app:run -Pversion=0.9.0`), in both themes, and tell you the result (Recommended)
B. The walk-throughs count as the keyboard check; record contrast as not measured
C. The walk-throughs count as both checks
X. Other (please specify)

[Answer]: B (the new-version screen was also checked by keyboard alone and in both themes in the U7 walk-through on 2027-01-01)

## Q3. [Developer] "Tests pass with the network blocked"

Several Units ask that the test suite passes with the network blocked, to show that no test calls a real service (NFR13.2). No such run is recorded. The tests talk only to local fakes on 127.0.0.1.

A. I search the test code for any real service address and record that search as the check; you do nothing (Recommended)
B. You turn Wi-Fi off and run `./gradlew build --offline --no-daemon` once in the scratch copy, and tell me the result
X. Other (please specify)

[Answer]: A

## Q4. [Developer] Checks that can only happen after launch

Three targets can only be checked once operators use the app, and no later step in this plan checks them: timing one operator's first full set of slides after launch (NFR5.1), the 4 Sundays of use before the old app is retired (NFR6, NFR7), and the new-version prompt appearing only once a second release is published (NFR17.1, release check list section 5).

A. Record them as "after launch", not checked in this stage; you check them as the release check list and the Sundays go (Recommended)
B. Add a short "after launch" section to `docs/release-checklist.md` listing the three, so they are not forgotten
X. Other (please specify)

[Answer]: X. No need to do post-launch checks here

## Q5. [Developer] One-off developer checks with no recorded run

These hand checks are in the designs, but no run is recorded:
- the template check (`./gradlew :app:checkTemplate`) on the real template, and while AutoPPT is open (U6: NFR13.1, NFR11.1);
- a network capture of one start-up and one run, showing only the expected services are called (U2: NFR10.1);
- the shared library's real answer when two people save the same hymn (U5: the "first save wins" message).

A. Record them as not checked: they are developer-only or rare, and the automated tests cover the same code (Recommended, under the happy-path rule)
B. I'll run the template check once on the real template, with AutoPPT open, and tell you the result; record the other two as not checked
X. Other (please specify)

[Answer]: A
