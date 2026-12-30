## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-30T00:19:30Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-requirements/security-requirements.md > NFR11.3 | The requirement says a local edit "is dropped only by a successful save, Discard my changes, New service or a successful Reload all hymns". The functional spec drops it in two more ways: confirming "Choose another hymn" over unsaved changes (W6 step 3, which the operator can undo) and typing the text back to the shared blocks (W1 step 3, R1). Read literally, NFR11.3 forbids behaviour the spec requires. | Add the W6 pick and the typed-back case to the list, or change "dropped only by" to say these are the drops that need no confirmation, and point to W6 and R1 for the others. | New |
| R-02 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-requirements/security-requirements.md > NFR12.1 Check | The requirement fixes the bytes of a written hymn file: UTF-8 with no byte-order mark, LF line ends, the known keys in a fixed order with unknown keys after them, and one newline at the end. The check only reads the file back through U2's `HymnFile`, which accepts a BOM and CRLF (FR7.10) and does not see key order. So the check passes even when those format rules are broken. | Extend the check to compare the written bytes with an expected file: no BOM, no CR, known keys in the stated order, the unknown key after them, and one final newline. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-requirements/security-requirements.md > NFR9.2 Check | The log line holds the hymn id. For an add, the id is the slug of the title typed in New hymn (R7). The check looks for the typed title in the log. With a one-word lower-case test title such as "amazing", the id is the same string, so the check fails even though the code is correct. With a title like "Love Incarnate" the check passes. The check only works for some test titles. | In the check, use a test title whose slug differs from the title (capitals and a space), or say that the logged id is allowed and only the title as typed must not appear. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-requirements/performance-requirements.md > NFR2.1 and NFR3.3 Checks | NFR2.1 lists six pieces of off-thread work (save, add, delete, Reload all hymns, the Check for updates started from the two dialogs, and the service save after each edit), but its check covers "each of the five actions" without naming them. NFR3.3 covers save, add and delete, but its check only tests that `cachedHymns()` holds the new version after a save, so nothing tests that a delete removes the hymn from this computer's copy. | Name the five view-model actions NFR2.1's check covers and say that the per-edit service save is covered by U4's existing off-thread test. Add a delete case to NFR3.3's check: after the delete bookkeeping, the hymn is gone from `cachedHymns()` and no request was sent. | New |
| R-05 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-requirements/tech-stack-decisions.md > NFR15.1 Check | Part of the check depends on "the U7 licence and dependency check", which U7 builds later. That part cannot run when U5 is approved. NFR16.1's check (the app's runtime dependency list is unchanged, with POI and SQLite only in the developer-only configuration) already shows the same thing within U5. | Make NFR15.1's check for U5 the runtime dependency list check, or `checkBundledFonts` plus that list, and mention the U7 check only as a later re-check. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability (`aidlc engine sensor fire traceability --stage nfr-requirements`) | passed (fire 59d8ac16) | All 18 inception NFRs are listed and covered. Each `OK` target names `NFRx.y` rows that exist in the three files. The six N/A rows (NFR1, NFR4, NFR5, NFR6, NFR7, NFR17) give valid reasons: the work belongs to another Unit or is measured after launch. |

### Summary

The three files match the confirmed answers (Q1 A, Q2 in David's words, the "Decided without asking" list), U5's functional spec (W2 to W9, R6 to R16, M1 to M8) and contracts C1, C6, C9 and C11. Every inception NFR is covered or has a valid N/A, and the U4 integration points (temporary-file-and-rename save, `Redactor`, the log rule) match U4's NFR9.1, NFR9.2 and NFR11.1. The findings are minor: one list that leaves out two ways the spec drops an edit, and four checks that do not fully verify their requirement. None blocks a developer building from these files.
