# Functional Design Questions: u1-spikes

Unit U1 records the result of the three spikes (S1 text measurement, S2 the hanging indent with a superscript verse number, S3 Google sign-in as an unverified app) and the values they set, so that U2 and U3 can read them (unit-of-work.md, FR17.1, US17.1). U1 has no app code. Most of the results already came out of the U2 manual test and the layout calibration; the questions below confirm those and ask only what no document records.

## Q1. What your documents already answer

These answers come from the records of the U2 manual test and calibration. Confirm them, or say which need changing.

1. **S1, text measurement (passage slides): pass, with tuned values.** After calibration, passage text stays inside its box and the split between slides looks right. Source: `docs/manual-test-checklist.md` §7, "Text fits (spike S1)", ticked.
2. **S1 values set.** `layout.yaml`: verse gap 12 pt, safety margin 0 pt, reference indent from the right 36 pt, side inset not set (7.2 pt each side), source-line indent 6 pt. `fonts.yaml`: Century Gothic and Century Gothic Bold measured with TeX Gyre Adventor, line height 1.23 times the font size, width scale 1.0. Source: AutoPPTData commit `26a0e19`, "Set the tuned passage layout (12 pt verse gap, 36 pt reference indent) and Century Gothic line height".
3. **S1 fallback not used.** The template keeps Century Gothic; there is no switch to a Google Fonts family (Questrial or Didact Gothic). Source: the same `fonts.yaml`, and feasibility-assessment.md, "Spikes to Run First".
4. **S3, publishing without branding links: pass.** The consent screen was set to In production with no homepage or privacy-policy links. Source: `docs/manual-test-checklist.md` §0, "(Answer: Google allowed once you pass the Google hasn't verified this app page)".
5. **S3, the unverified-app warning: a warning, not a block.** Sign-in works after Advanced and continue, and Google shows the app as "AutoPPT". Source: `docs/manual-test-checklist.md` §4, "[x, the label is AutoPPT]".
6. **S3 fallback not used.** The app keeps the full `drive` scope; the `drive.file` scope with the Google Picker is not used. Source: `docs/google-setup.md` and high-level-design.md §10.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Q2. [Developer] Spike S2, the hanging indent with a superscript verse number

Your documents do not record an S2 result. The design (high-level-design.md §12) defines S2 as one slide built through the API that tests the hanging indent (`indentStart` and `indentFirstLine`) with a tab or with spaces after the superscript number, plus the source line set to the right. U2's passage slides write the superscript number and a space but no hanging indent, so continuation lines start at the left edge (rule V5 asks them to line up with the text after the number). The manual checklist's "Fonts (spike S2)" line checked the inherited font size, which is a different question. U3 builds the full layout and needs the indent method. What should U1 record for S2?

A. Not run yet: run it now, before U3, as the design describes, and record the method that renders evenly
B. It was run: record the result I give (say which method passed: tab or spaces)
C. Not run yet: move it into U3's design, because only U3 uses the hanging indent, and record S2 as deferred to U3
X. Other (please specify)

[Answer]: C

## Q3. [Developer] Spike S3, sign-in still working after a week

The design's pass condition for S3 (high-level-design.md §12) has two parts: the unverified-app warning can be clicked through, which passed, and "the app still works on day 8", which checks that Google does not expire the sign-in after 7 days, as it does for an app left in Testing. Your documents do not record the day-8 check. What should U1 record?

A. Checked: the app still worked without signing in again 8 or more days after the first sign-in, so S3 passes
B. Not checked yet: record S3 as passed on the warning, with the day-8 check still to do (the app was published In production, so a 7-day expiry is not expected)
C. Checked, and it failed: I had to sign in again (the documented fallback is the `drive.file` scope with the Google Picker)
X. Other (please specify)

[Answer]: A. The previous Python app never had its Google sign-in expire, so none is expected. The handling for an expired sign-in stays as built: invalid_grant at a refresh is SignInExpired and shows "Please sign in with Google again." with the Sign in again button (FR15.5, M8b). A user who needs to refresh their credentials uses Sign out of Google or Replace setup file in Settings (FR14.1, FR14.2, U4).

## Q4. [Developer] What S1 covered

The design (high-level-design.md §12) asks S1 to compare sample verses, hymns, titles and announcements with what Slides renders. The calibration checked Bible passage slides only, because U2 builds no other slide type. How should U1 record S1?

A. Pass for passage slides; each later Unit that builds another slide type (hymns and titles in U3, announcements in U4) checks its own slides against the same values and adjusts them if needed
B. Pass for passage slides only; run the hymn, title and announcement samples now, before U3, through a test copy of the template
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- S1 (text measurement) passes for Bible passage slides, with the values in AutoPPTData commit `26a0e19`: verse gap 12 pt, safety margin 0 pt, reference indent 36 pt, side inset left out (7.2 pt), source indent 6 pt, Century Gothic measured with TeX Gyre Adventor at line height 1.23 and width scale 1.0. The Google Fonts fallback is not used.
- Each later Unit that builds another slide type (hymns and titles in U3, announcements in U4) checks its own slides against these values and adjusts them if needed.
- S2 (the hanging indent with a superscript verse number) has not been run. It moves into U3's design, because only U3 uses the hanging indent, and U1 records it as deferred to U3.
- S3 (sign-in as an unverified app) passes: the consent screen is In production with no branding links, the warning can be clicked through, Google names the app "AutoPPT", and sign-in still worked 8 or more days after the first sign-in. The `drive.file` fallback is not used.
- An expired sign-in keeps the handling already built: `invalid_grant` at a refresh is `SignInExpired` and shows "Please sign in with Google again." with the Sign in again button (FR15.5, M8b). Sign out of Google and Replace setup file in Settings (FR14.1, FR14.2) come with U4.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
