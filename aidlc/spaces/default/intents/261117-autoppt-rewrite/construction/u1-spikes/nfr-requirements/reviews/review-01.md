## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08T04:07:49Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR10.1 | NFR10.1 says the spikes "talk only to Google" and "No other service received data", yet the same row and tech-stack-decisions.md say S1 and S3 ran in the U2 app (`./gradlew :app:run`). Running that app contacts more than Google: docs/layout-calibration.md line 16 says that with `-PdevConfigDir` "the first start, sign-in, the library download, the update check and the hymns still come from the library", U2's own NFR10.1 (construction/u2-first-slice/nfr-requirements/security-requirements.md line 55) lists GitHub (`api.github.com`, `codeload.github.com`), the ESV service and the update check, and S1 built Bible passage slides, whose text comes from the ESV service. Inception NFR10 (requirements.md line 195) allows exactly those hosts, so the statement is both false and stricter than its source. The check ("every evidence item is a Google result or a local file") also does not test where data went. | Restate NFR10.1 to match inception NFR10: the spikes sent data only to the hosts the U2 app is allowed to use (Google, the shared library on GitHub, the ESV service and the update check) and to no other service. Change the check to something that tests it, for example that the runs used the U2 app unchanged, whose network use U2's NFR10.1 already bounds. | New |
| R-02 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR18.1, Check column | The check "A text search of `construction/u1-spikes/` for deck finds none" fails as written: the search finds the word in this file's own NFR18.1 row (line 11) and twice in nfr-requirements-questions.md (lines 11 and 23), which quote the rule. Inception NFR18 (the NFR18 bullet in inception/requirements-analysis/requirements.md) says the search "does not cover project documents, which quote the word in this rule". | Narrow the check so it can pass, for example a search of the spike results (functional-spec.md, rules.md, entities.md) and their evidence that ignores lines quoting the rule itself, in line with inception NFR18. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR16.1 | The list of services the spikes needed names only Google ones, but S1 ran through the U2 app, which also used the shared library on GitHub and the ESV service (see the NFR10.1 finding). The check "Review of the record" gives no pass or fail criterion. Inception NFR16's check is "no paid dependency in the build". | Add GitHub and the ESV service to the list (both free), and state the check as a pass or fail test, for example that every service the spikes used is on the free list in constraint-register.md C-T8. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR10.1, last sentence | "S2, run later in U3, follows the same rule" places a requirement on work that functional-spec.md S2 and unit-of-work.md U3 say U3 owns and records. U1's record cannot verify it. | Drop the sentence, or reword it as a note that S2's network use falls under U3's own NFR10 coverage. | New |
| R-05 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR15.1, Check column | The check says `fonts.yaml` "names only Century Gothic and Century Gothic Bold", but the file (AutoPPTData config/fonts.yaml) also names TeX Gyre Adventor and TeX Gyre Adventor Bold as measurement fonts, so the check is literally false. | Reword the check, for example that `fonts.yaml` maps only Century Gothic and Century Gothic Bold, each to its TeX Gyre Adventor measurement font. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| required-sections, upstream-coverage, linter, type-check, traceability | Run before this review, as the brief says; not re-run | traceability.json was checked by hand: all 18 inception NFRs are listed, NFR9, NFR10, NFR15, NFR16 and NFR18 point to NFR9.1, NFR10.1, NFR15.1, NFR16.1 and NFR18.1, which exist, and the other thirteen are N/A with reasons that match the "do not apply" table in security-requirements.md and Q1 item 6. |
| Manual text search for "deck" in construction/u1-spikes/ | 3 hits (security-requirements.md line 11; nfr-requirements-questions.md lines 11 and 23) | Confirms the NFR18.1 finding. |

### Summary

The settled split (five NFRs apply, thirteen N/A because U1 has no code and is not released) is stated the same way in security-requirements.md, traceability.json and the Q&A, and every ID resolves. Two derived requirements need correcting: NFR10.1 claims the spikes used only Google, which contradicts the U2 app they ran in, and the NFR18.1 check fails by its own wording. With no Critical and two Major findings, this is READY under the verdict rules, but both Majors should be fixed before approval.
