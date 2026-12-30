## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-30T00:36:44Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-design/performance-design.md > D4, the `recordWritten(Hymn written)` method (and security-design.md > S6) | After a save or an add, `LibrarySync` must put a hymn file into this computer's copy whose bytes have exactly the Git blob SHA the shared library returned. `LibrarySync` checks every file the marker lists against its blob SHA (`completeMarker()` and `filesMatch()` in LibrarySync.java; contract C1's swap note). If one file does not match, the whole copy counts as not complete: `cachedHymns()` returns an empty list, so every hymn leaves the drop-down and every row looks gone until the next start runs the full download. The bytes are made only inside `HymnStore` (by `HymnFileWriter`, with today's date and the operator's name) and are never returned. `HymnStorePort.save` and `create` return only the SHA, and the operator's name travels as a separate argument, not inside `Hymn`. So `recordWritten(Hymn written)` gives `LibrarySync` neither the bytes nor what it would need to rebuild them, and following D4 as written breaks the copy after the first save. | Change the bookkeeping so the exact bytes sent reach the copy. Two ways: `HymnStorePort.save` and `create` return the written bytes with the new SHA, or `HymnStore` itself calls the bookkeeping. Then `recordWritten` takes the hymn path, those bytes and the returned SHA. State in D4 and S6 that `LibrarySync` writes those bytes unchanged, puts the returned SHA into the marker's per-file index, keeps the new marker as already checked, and clears its in-memory hymn list so the next `cachedHymns()` returns the new version (NFR3.3). Record the port change, because contract C1 says a port signature change rechecks every user. | New |
| R-02 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-design/performance-design.md > D2, the `HymnShareRequest` record | The request carries the title, blocks and unknown front-matter keys, but not the shared version's `language` and `aliases`. R6 and NFR12.1 say a save keeps the shared version's front matter, and S5 writes `language` and `aliases`. A save built only from this request would reset a hymn's aliases (used in search) and its language. | Add `language` and `aliases` to the request, or let it carry the shared version's `Hymn` that the edit is based on, so the save writes them back unchanged. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-design/security-design.md > S4, the paragraph under the table ("404 on a save or delete to `Conflict`") | Contract C11's delete row says a 404 means the hymn is already gone. S4 turns it into `Conflict`, which shows "Someone else changed this hymn first … then delete it again", although after Check for updates the hymn is gone and Delete for everyone is off. S4 also maps every 403 to `KeyRejected`, while C11 maps a 403 with rate-limit headers to `RateLimited`. With the flat rule, a rate-limited save would tell the operator to ask for a new setup file. | Follow C11: treat a 404 on a delete as already deleted (drop it from this computer's copy and show the deleted result), or record why it differs. Map a 403 with rate-limit headers to `RateLimited`, as `LibrarySync` already does. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u5-hymns-and-sharing/nfr-design/performance-design.md > D2, the `basedOnSha` field, and security-design.md > S4, the Delete row | S4 says a delete with no edit sends the SHA on screen and that `ShareHymn` uses only what the request carries. The request has only an optional `basedOnSha`, which is empty for a row with no edit, so it never says where the SHA on screen goes. | Say that for a delete the view model fills the request's SHA with the edit's `basedOnSha` or, with no edit, the SHA of the version on screen when the operator confirmed (R8). Name the field for what it holds, for example `versionSha`. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability sensor (`aidlc engine sensor fire traceability --stage nfr-design`) | passed | Every NFRx.y in U5's NFR requirements has a design target or an N/A reason |

### Summary

The design follows the confirmed answers, U5's NFR requirements and the existing `BackgroundWork`, `TaskKind` and `LibrarySync` code, and every NFR is traced. One gap needs fixing before Code Generation: the cache bookkeeping after a save cannot get the exact bytes that were written. As designed, the first save would make this computer's copy count as not complete and empty the hymn list, so the bookkeeping must take those bytes and the returned SHA.
