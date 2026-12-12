# Functional Spec: u1-spikes

Unit U1 (kind `spec`) records whether the three spikes passed and the values they set (unit-of-work.md U1). It implements story US17.1 in `inception/user-stories/stories.md` (FR17.1). It has no app code; the recorded results are the product. The answers behind this record are in `functional-design-questions.md` (2026-12-08).

## Spike results

| Spike | Question | Result | Covers | Fallback used | Recorded on | Evidence |
|---|---|---|---|---|---|---|
| S1 | Does the paginator's measured text match what Slides renders? | Pass | Bible passage slides only (BR1.5) | No: the template keeps Century Gothic | 2026-12-06 (the checklist and the AutoPPTData commit); the padding measured 2026-12-07 | `docs/manual-test-checklist.md` §7, "Text fits (spike S1)"; AutoPPTData commit `26a0e19`; the developer's padding measurement |
| S2 | Does the hanging indent with a superscript verse number render evenly? | Deferred to U3 (u3-layout) | Not run | No | 2026-12-08 | Q2: only U3 uses the hanging indent |
| S3 | Does Google show a warning, not a block, for the unverified app, and does the sign-in last? | Pass | Publishing, the warning and the sign-in after 8 days | No: the app keeps the full `drive` scope | 2026-12-06 (publishing and the warning); 2026-12-08 (the day-8 check) | `docs/manual-test-checklist.md` §0 and §4; Q3 |

(The "Recorded on" column was added 2026-12-07, u1-spikes functional-design.)

**These results are final as of 2026-12-08** (Changed 2026-12-08, u1-spikes code-generation): S1 passes for passage slides, and U3 and U4 recheck its values with their own longest samples; S2 is deferred to U3; S3 passes.

### S1: text measurement

Pass for Bible passage slides, the only slide type U2 builds. The values it set are committed in AutoPPTData `config/` (commit `26a0e19`, BR1.4):

| File | Key | Value |
|---|---|---|
| `layout.yaml` | `verseGap` | 12 pt |
| `layout.yaml` | `safetyMargin` | 0 pt |
| `layout.yaml` | `referenceRightIndent` | 36 pt |
| `layout.yaml` | `sideInset` | left out, so 7.2 pt on each side |
| `layout.yaml` | `sourceIndent` | 6 pt |
| `fonts.yaml` | Century Gothic and Century Gothic Bold | measured with TeX Gyre Adventor and TeX Gyre Adventor Bold |
| `fonts.yaml` | `metrics.lineHeight` (both) | 1.23 times the font size |
| `fonts.yaml` | `metrics.widthScale` (both) | 1.0 |

**Inner padding, measured (Changed 2026-12-07, u1-spikes functional-design).** The developer measured the `{Text}` box padding in Google Slides (Format options, Text fitting, Padding) on every v3 template: top 0.05 in (3.6 pt), bottom 0.05 in (3.6 pt), left 0.1 in (7.2 pt) and right 0.1 in (7.2 pt). Left and right match the `sideInset` default of 7.2 pt, which is why `sideInset` is left out of `layout.yaml`.

**Why `safetyMargin` is 0 (Changed 2026-12-07, u1-spikes functional-design).** It is 0 on purpose. The values were tuned together on real slides, and passage slides fit with a little room to spare, so the measuring (the `lineHeight` factor of 1.23) already covers the 7.2 pt of top and bottom padding. Fitting more lines on a slide is a later tuning job on `lineHeight`, not on `safetyMargin`. `docs/layout-calibration.md` says the same. The comment in AutoPPTData `config/layout.yaml` still says the margin covers the padding; the developer updates it.

The design asks S1 to compare verses, hymns, titles and announcements (high-level-design.md §12). Only passage slides were checked, so each later Unit that builds another slide type rechecks these values with its own longest samples and adjusts them if needed: hymns and titles in U3, announcements in U4 (Q4, BR1.5). The fallback, a Google Fonts family such as Questrial or Didact Gothic measured with its own files, is not used.

### S2: the hanging indent with a superscript verse number

Not run. Only U3 uses the hanging indent (rule V5: continuation lines line up with the text after the verse number), so the spike moves into U3's design and is run there before U3 builds the full passage layout (Q2, BR1.3). Until then U2's passage slides write the superscript number and a space with no hanging indent, so continuation lines start at the left edge. The test is the one in high-level-design.md §12: one slide built through the Slides API with `indentStart` and `indentFirstLine`, trying a tab and spaces after the number, plus the source line aligned to the end. Its fallback was the other of tab or spaces; it is removed (Changed 2026-12-12, u3-layout functional-design: Google's hanging indent only, and a fail is recorded for the developer to decide).

### S3: Google sign-in as an unverified app

Pass on both parts of the design's condition (high-level-design.md §12):

- The consent screen was published In production with no homepage or privacy-policy links (Q1).
- Sign-in shows "Google hasn't verified this app", which can be clicked through with Advanced and continue; Google names the app "AutoPPT" (Q1). This result corrects high-level-design.md §10, which expected the warning to show Google's project or domain label rather than the name "AutoPPT"; that document is to be updated to match (Changed 2026-12-07, u1-spikes functional-design). It was updated on 2026-12-08 (Changed 2026-12-08, u1-spikes code-generation).
- The app still worked without signing in again 8 or more days after the first sign-in (Q3). The earlier Python app never had its sign-in expire either.

The fallback, the `drive.file` scope with the Google Picker, is not used. An expired sign-in keeps the handling already built in U2: `invalid_grant` at a refresh is `SignInExpired`, which shows "Please sign in with Google again." with the Sign in again button (FR15.5, mockup M8b). A user who needs new credentials uses Sign out of Google or Replace setup file in Settings (FR14.1, FR14.2), which U4 builds.

## Record checks

(Added 2026-12-08, u1-spikes code-generation; moved after the S3 section 2026-12-08, so S1 to S3 stay under "Spike results" (Changed 2026-12-08, u1-spikes code-generation).)

| Check | Requirement | Result | Date |
|---|---|---|---|
| Search of `construction/u1-spikes/` and `docs/manual-test-checklist.md` for the four saved values in `secrets.json`, by a 12-character prefix, run by the developer in his own terminal from the project folder; for each field it printed the field name and "not found", or "FOUND at" with file names and line numbers, and never a value (Changed 2026-12-08, u1-spikes code-generation) | NFR9.1 | Pass: `googleClientSecret` not found, `googleRefreshToken` not found, `esvKey` not found, `libraryToken` not found | 2026-12-08 |
| Search of `functional-spec.md`, `rules.md` and `entities.md`, in any case, for the word NFR18 forbids for the output | NFR18.1 | Pass: no match (this row names the rule instead of quoting the word, so it does not match itself) | 2026-12-08 |
| Read of AutoPPTData `config/fonts.yaml` | NFR15.1 | Pass: `fonts` maps only "Century Gothic" to "TeX Gyre Adventor" and "Century Gothic Bold" to "TeX Gyre Adventor Bold", and `metrics` has the same two entries | 2026-12-08 |

The secret search ran at plan Step 2, before Steps 3 to 9 added text to `construction/u1-spikes/` (the edits to `security-design.md` and `security-requirements.md`, this section, and the code-generation summary, traceability and manifest). That later text quotes no secret value: it names the four fields and describes the search, and holds none of the saved values (Changed 2026-12-08, u1-spikes code-generation).

Access tokens are not saved, so no search can find one; they are covered by the by-reference rule only (security-design NFR9.1).

## Workflow: recording a spike

1. Run the spike against the real service, as high-level-design.md §12 describes, or record that it moves to another Unit (BR1.3).
2. Record the result as pass, fail or deferred, with what it covers and where the evidence is (BR1.1, BR1.5).
3. On a fail, record the documented fallback and the Unit it changes, U2 or U3 (BR1.2).
4. Commit any value it sets to AutoPPTData's `layout.yaml` or `fonts.yaml` and name the commit here (BR1.4).

### Result states

```mermaid
stateDiagram-v2
    [*] --> NotRun
    NotRun --> Pass: run, condition met
    NotRun --> Fail: run, condition not met
    NotRun --> Deferred: moved to another Unit
    Fail --> FallbackUsed: documented fallback chosen
    Deferred --> [*]: the named Unit records its result
    Pass --> [*]
    FallbackUsed --> [*]
```

Text fallback: a spike starts not run. Running it gives pass or fail; a fail goes on to its documented fallback. Moving it gives deferred, and the Unit it moved to records the result.

How these states map to `entities.md` (Changed 2026-12-07, u1-spikes functional-design): NotRun means no SpikeResult is recorded yet. Pass, Fail and Deferred are the `status` values `pass`, `fail` and `deferred`. FallbackUsed is `status: fail` with `fallbackUsed: true`. No state needs a status value of its own.

## What U2 and U3 read

| Reader | What it reads | Where |
|---|---|---|
| U2 (built) | The S1 values; the S3 result (full `drive` scope kept) | AutoPPTData `config/layout.yaml` and `config/fonts.yaml`; `docs/google-setup.md` |
| U3 | The S1 values, to check hymns and titles against; S2, which U3 runs itself | The same files; this record |
| U4 | The S1 values, to check announcements against | The same files |

## Entity relationships (derived from entities.md)

```mermaid
erDiagram
    Spike ||--|| SpikeResult : has
    SpikeResult ||--o{ SpikeValue : sets
```

Text fallback: each Spike has one SpikeResult; a SpikeResult sets zero or more SpikeValues.

## Rules summary (derived from rules.md)

| Rule | What it says |
|---|---|
| BR1.1 | Every spike has a recorded result (pass, fail or deferred) and its evidence. |
| BR1.2 | A failed spike uses its documented fallback, named in the result. |
| BR1.3 | A deferred spike names the Unit that runs it. |
| BR1.4 | Spike values live in AutoPPTData's `layout.yaml` and `fonts.yaml`; the record names the commit. |
| BR1.5 | A partial result names what it covers; later Units check the rest. |
