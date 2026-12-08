## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08T03:37:37Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/functional-design/functional-spec.md > S1: text measurement, values table (row `safetyMargin` 0 pt) | The record has no inner padding value, although unit-of-work.md U1 lists "the inner padding" among the values U1 records, and high-level-design.md §12 S1 says to derive the inner padding first and only then set the safety margin. The recorded `safetyMargin` of 0 pt also contradicts what the same setting is documented to mean: docs/layout-calibration.md line 32 and the comment in AutoPPTData `config/layout.yaml` both say it must cover the text box's top and bottom padding (3.6 pt each in the v3 template). As written, U3 and U4 are told to check hymns, titles and announcements "against these values", but nothing explains why a margin that leaves 7.2 pt of documented padding uncovered is right. The only evidence is the ticked "Text fits (spike S1)" line in docs/manual-test-checklist.md §7, whose Record line is blank. | Record the top and bottom inner padding S1 found (or that it was not measured), and say in one or two sentences why 0 pt is correct: for example, passage text fit with the padding inside the measured line height, or the padding is accounted for elsewhere. If 0 pt only held for passage slides with room to spare, say so under BR1.5 so U3 and U4 know to recheck it first. If the layout.yaml comment and layout-calibration.md are now out of date, say so in the record. | New |
| R-02 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/functional-design/functional-spec.md > Result states (state diagram) | The diagram has the states NotRun and FallbackUsed, but entities.md defines SpikeResult `status` as only `[pass, fail, deferred]`, with `fallbackUsed` as a separate true or false value. The spec is the source of truth for state transitions, so the two documents describe different lifecycles. | Either add `not-run` to the status values in entities.md, or say under the diagram that NotRun means no result is recorded yet and FallbackUsed means `status: fail` with `fallbackUsed: true`. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/functional-design/functional-spec.md > S3: Google sign-in as an unverified app, second bullet | The record says Google names the app "AutoPPT" on the warning page (from docs/manual-test-checklist.md §4). high-level-design.md §10 line 597 says the warning shows "Google's project or domain label rather than the name AutoPPT". The record does not say that the spike result overrides the design document, so a reader of the design document gets the old statement. | Add one line saying the S3 result corrects high-level-design.md §10 on the app label, so the design document can be updated (copied to the archive folder first and marked as changed, as the project rule requires). | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/functional-design/functional-spec.md > Spike results table | entities.md makes `recordedOn` a required date on every SpikeResult, but the results table has no date for each result. Only the opening paragraph gives the date of the answers (2026-12-08), and the S1 and S3 checks were run earlier, during the U2 manual test. | Add a "Recorded on" column, or say that 2026-12-08 is the recorded date for all three results. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| required-sections, upstream-coverage, linter, type-check, traceability | Not re-run by this reviewer (the brief says they ran before this review) | traceability.json was read by hand: AC17.1.1 and AC17.1.2 are both covered by rules that exist in rules.md (BR1.1, BR1.3, BR1.5; BR1.2), and BR1.4 is explained in `reverse`. No broken rule targets were found. |
| Manual check of the S1 values against AutoPPTData `config/layout.yaml` and `config/fonts.yaml` | Match | verseGap 12, safetyMargin 0, sourceIndent 6, referenceRightIndent 36, sideInset left out (7.2 pt), TeX Gyre Adventor and Adventor Bold, lineHeight 1.23, widthScale 1.0 are all as recorded. |

### Summary

The record states the settled decisions correctly and consistently: S2 is deferred to U3, S1 covers passage slides only, and later Units check their own slide types. Its references (FR5.8, FR14.1, FR14.2, FR15.5, M8b, U4 building Settings) all resolve. The one real gap is that S1's inner padding is not recorded and the 0 pt safety margin contradicts what the setting is documented to cover. U3 and U4 will build on that value, so it should be explained before they do.
