## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08T04:18:24Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR10.1 | NFR10.1 says the spikes "talk only to Google" and "No other service received data", yet the same row and tech-stack-decisions.md say S1 and S3 ran in the U2 app (`./gradlew :app:run`). Running that app contacts more than Google: docs/layout-calibration.md line 16 says that with `-PdevConfigDir` "the first start, sign-in, the library download, the update check and the hymns still come from the library", U2's own NFR10.1 (construction/u2-first-slice/nfr-requirements/security-requirements.md line 55) lists GitHub (`api.github.com`, `codeload.github.com`), the ESV service and the update check, and S1 built Bible passage slides, whose text comes from the ESV service. Inception NFR10 (requirements.md line 195) allows exactly those hosts, so the statement is both false and stricter than its source. The check ("every evidence item is a Google result or a local file") also does not test where data went. | Restate NFR10.1 to match inception NFR10: the spikes sent data only to the hosts the U2 app is allowed to use (Google, the shared library on GitHub, the ESV service and the update check) and to no other service. Change the check to something that tests it, for example that the runs used the U2 app unchanged, whose network use U2's NFR10.1 already bounds. | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR18.1, Check column | The check "A text search of `construction/u1-spikes/` for deck finds none" fails as written: the search finds the word in this file's own NFR18.1 row (line 11) and twice in nfr-requirements-questions.md (lines 11 and 23), which quote the rule. Inception NFR18 (the NFR18 bullet in inception/requirements-analysis/requirements.md) says the search "does not cover project documents, which quote the word in this rule". | Narrow the check so it can pass, for example a search of the spike results (functional-spec.md, rules.md, entities.md) and their evidence that ignores lines quoting the rule itself, in line with inception NFR18. | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR16.1 | The list of services the spikes needed names only Google ones, but S1 ran through the U2 app, which also used the shared library on GitHub and the ESV service (see the NFR10.1 finding). The check "Review of the record" gives no pass or fail criterion. Inception NFR16's check is "no paid dependency in the build". | Add GitHub and the ESV service to the list (both free), and state the check as a pass or fail test, for example that every service the spikes used is on the free list in constraint-register.md C-T8. | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR10.1, last sentence | "S2, run later in U3, follows the same rule" places a requirement on work that functional-spec.md S2 and unit-of-work.md U3 say U3 owns and records. U1's record cannot verify it. | Drop the sentence, or reword it as a note that S2's network use falls under U3's own NFR10 coverage. | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR15.1, Check column | The check says `fonts.yaml` "names only Century Gothic and Century Gothic Bold", but the file (AutoPPTData config/fonts.yaml) also names TeX Gyre Adventor and TeX Gyre Adventor Bold as measurement fonts, so the check is literally false. | Reword the check, for example that `fonts.yaml` maps only Century Gothic and Century Gothic Bold, each to its TeX Gyre Adventor measurement font. | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u1-spikes/nfr-requirements/security-requirements.md > NFR16.1, Requirement column | NFR16.1 lists the services the spikes needed (Google, the shared library on GitHub, the ESV service) but leaves out the update check, which NFR10.1 and the last paragraph of tech-stack-decisions.md say the spikes used. The free-services check therefore does not cover every service the record says was used. U2's NFR10.1 calls the update check a fake in U2, so it may in fact have sent nothing. | Either add the update check (the GitHub latest-release endpoint, free) to the NFR16.1 list, or state in NFR10.1 and tech-stack-decisions.md that the update check was a fake in the U2 app the spikes ran in and received no data. | New |

> R-01 Reviewer note: NFR10.1 now names Google, the shared library on GitHub, the ESV service and the update check, matching inception NFR10 (requirements.md line 195) and Q2 answer A. The check is that S1 and S3 ran in the U2 app unchanged, bounded by U2's NFR10.1 (u2-first-slice security-requirements.md line 55), which exists and names the same hosts.

> R-02 Reviewer note: The check now searches only functional-spec.md, rules.md and entities.md and ignores lines quoting the rule, in line with inception NFR18 (requirements.md line 203). A search of the u1 functional-design Markdown files for "deck" finds no match, so the check passes as written.

> R-03 Reviewer note: NFR16.1 now lists the shared library on GitHub and the ESV service, and its check is a pass or fail test against constraint-register.md C-T8 ("Free services and free fonts only"). See the new Minor finding on the update check.

> R-04 Reviewer note: The U3 sentence is now a note below the table that S2 falls under U3's own coverage of NFR10; it places no requirement on U3.

> R-05 Reviewer note: The check now says fonts.yaml maps only Century Gothic and Century Gothic Bold, each to its TeX Gyre Adventor measurement font, which matches AutoPPTData config/fonts.yaml (fonts and metrics sections).

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| Stage validation tools | Not run by this reviewer | The brief says they ran before this review; no build was run. Text checks were done by search: no "deck" in the u1 functional-design Markdown files, and fonts.yaml maps only the two Century Gothic fonts. |

### Summary

All five prior findings are fixed: NFR10.1 now matches inception NFR10 and Q2, and the NFR15.1, NFR16.1 and NFR18.1 checks are concrete and pass against the files they name. One Minor gap remains: NFR16.1 leaves out the update check that NFR10.1 says the spikes used.
