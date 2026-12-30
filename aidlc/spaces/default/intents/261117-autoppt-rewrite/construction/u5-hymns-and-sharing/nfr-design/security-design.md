# Security Design: u5-hymns-and-sharing

U5 adds no new security component (Q1 A item 6). It uses U2's `Redactor` for every log line and support text, U2's `PrivateFiles` for every local write, U2's secret store for the shared-library key and U2's HTTP set-up. Operators are trusted; this design keeps the key and the lyrics out of the log, keeps every hymn change from overwriting someone else's, keeps the app's writes inside `hymns/`, keeps typed text from being lost, and keeps the migration away from the shared library.

Inputs: U5 `security-requirements.md` (NFR8.1 to NFR18.1), `performance-requirements.md`, `tech-stack-decisions.md`, `functional-spec.md` (W2 to W9, R1 to R18, M1 to M8), `frontend-components.md`, `contract-summary.md` (C2, C6, C9, C11), U2 and U4 security design, `performance-design.md` (D1 to D8), and `nfr-design-questions.md` (Q1 A, Q2 A and the "Decided without asking" list, confirmed "Looks correct").

## Decisions

### S1. Logging (NFR9.1, NFR9.2, NFR9.3)

Every U5 log line goes through U2's logger set-up, whose converter replaces every known secret with `[removed]`. Each U5 class logs only these fixed fields:

| What | Logged as |
|---|---|
| A hymn action | `action=<save\|add\|delete\|reload> hymn=<id> result=<saved\|deleted\|reloaded\|refused\|kind> seconds=<n>` (performance-design D7; Changed 2026-12-30, u5-hymns-and-sharing code-generation, Step 9: `deleted` and `reloaded` added) |
| A failure | its kind and `PortFailure.code()`, through U2's `SafeThrowableFormatter` (no message, no response body) |
| A file in the cache | its library path (`hymns/<id>.md`) |

Lyrics, a title typed in New hymn, the operator's name and the shared library's response bodies are never passed to the logger. The migration tool prints to the console only: folder names, file names, slide numbers, hymn titles and counts, never whole lyrics.

### S2. The shared-library key (NFR9.1, NFR10.1)

`HymnStore` reads the key from U2's `SecretStore` for each call and puts it only in the request's `Authorization` header, as `LibrarySync` does. Requests go only to the library's file service, at the path `repos/<owner>/<repo>/contents/hymns/<id>.md` (contract C11), with U2's endpoints. An exception built from a failed call carries the kind and the HTTP status only, never the key, the URL with a query, or the body.

### S3. Only `hymns/` (NFR11.1)

Before any request, `HymnStore` checks the id against `[a-z0-9]+(-[a-z0-9]+)*`; any other id is refused as `Unexpected` with code `HYMN_ID_INVALID` and nothing is sent. The path is always built as `hymns/` + id + `.md`, so no save, add or delete can name a file outside `hymns/` or under `config/`. A test covers an id with a slash, a dot and an upper-case letter, and a title of only punctuation (which R7 turns into `hymn-` and random characters).

### S4. The first save wins (NFR11.2)

| Call | Sent | A stale or taken file |
|---|---|---|
| Save (`save`) | the new content and the request's `versionSha`, the row's `basedOnSha` | the service refuses it (409); mapped to `Conflict` |
| Add (`create`) | the new content and no SHA | the file already exists (422); mapped to `Conflict` |
| Delete (`delete`) | the request's `versionSha`: the `basedOnSha`, or the SHA on screen when the row has no edit (R8; performance-design D2) | the service refuses it (409); mapped to `Conflict` |

Other statuses map as contract C2 and C11 say: a 404 on a delete means the hymn is already gone, so it counts as deleted (this computer's copy drops it and the row shows the deleted result); a 404 on a save to `Conflict` (the hymn was deleted by someone else, so the change is based on a version that no longer exists); a 403 or 429 with the rate-limit headers to `RateLimited`, as `LibrarySync` does; any other 401 or 403 to `KeyRejected`; 5xx to `ServerBusy`, a timeout to `TimedOut`, a network failure to `ConnectionLost`, anything else to `Unexpected`. Nothing is retried (Changed 2026-12-30, u5-hymns-and-sharing nfr-design review-01: a 404 on a delete was `Conflict`, and every 403 was `KeyRejected`). `ShareHymn` never reads the SHA from this computer's copy for a save; it uses only what the request carries (performance-design D2).

### S5. The hymn file the app writes (NFR12.1)

A new `HymnFileWriter` in `library`, beside U2's `HymnFile` reader, writes the bytes: the front matter from an ordered Jackson YAML tree with the known keys in the order `schemaVersion` (always 1), `id`, `title`, `language`, `aliases` (left out when empty), `updated` (today's local date), `updatedBy` (the name), then every unknown key as read, in its order; then `---`, then the blocks, one blank line between them, each line as written. It encodes UTF-8 with no byte-order mark, uses `\n` only, and ends with exactly one newline. A round-trip test reads the bytes back through `HymnFile` (NFR12.1).

### S6. Local writes (NFR11.3, NFR12.2)

- The local hymn edit is the row's `hymnEdit` key in `service.json`, written by U4's `ServiceStore` through `PrivateFiles.writeAtomically`. It carries no `schemaVersion`; U4's reader keeps a key it does not know.
- `recordWritten` and `recordDeleted` (performance-design D4) change this computer's copy with `PrivateFiles.writeAtomically` for the hymn file (the exact bytes `HymnStore` sent) and the cache marker (with the returned SHA), in that order, under the same lock `LibrarySync` already holds for a refresh, then keep the new marker as checked and clear the in-memory hymn list (Changed 2026-12-30, u5-hymns-and-sharing nfr-design review-01). A crash between the two leaves a file whose SHA does not match the marker, which U2's start-up already treats as an incomplete cache and repairs with the full download.
- Reload all hymns uses U2's staging and swap unchanged (performance-design D5).

### S7. The migration tool (NFR9.3, NFR11.5)

The `migrateHymns` task has no access to `secrets.json` and makes no network call: it is a developer-only main class wired without Guice's network modules. Before reading, it checks that the archive and the database exist and that the output folder is missing or empty, and stops with one plain line otherwise. It writes only `hymns/<id>.md` files and `report.md` inside the output folder, with plain `Files.write`; it never opens AutoPPTData or the app's library cache. It opens the database with the JDBC URL option `mode=ro`.

### S8. Keyboard and contrast (NFR8.1, NFR8.2)

Every U5 dialog sets its default button with `JRootPane.setDefaultButton` and its Escape action with U2's `OrderedFocus.onEscape`, as U4's dialogs do (U4 S7). The lyrics boxes move the focus on Tab with U4's existing focus-key setting for text areas. "● Only on this computer" paints its dot like the sign-in dot (U4 R35); the badge uses U4's painted amber triangle and the success line U4's green tick (U4 R33). Text colours come from the FlatLaf theme; U5 defines none of its own. The developer checks contrast by hand (NFR8.2).

### S9. Plain words (NFR18.1)

Every U5 line is in `messages.properties`. The commit messages ("Update hymn: …", "Add hymn: …", "Delete hymn: …") are built in `ShareHymn` from fixed patterns and are not screen text. U2's existing word-search test, `app/src/test/java/autoppt/app/ui/WordingTest.java`, covers the new strings (Changed 2026-12-30, u5-hymns-and-sharing infrastructure-design review-01: it said U4's).

## Threat considerations

| Risk | Decision |
|---|---|
| The key reaching a log line or a shown message | S1, S2 |
| A save overwriting someone else's | S4: the version sent is the row's, never the cache's |
| A save writing outside `hymns/` | S3 |
| A crash while the copy is updated | S6: atomic writes and U2's existing repair of an incomplete cache |
| The migration touching the shared library | S7 |

## Requirements that do not apply

| ID | Why |
|---|---|
| NFR1.1, NFR5.1 | U4's requirements, named in U5's performance requirements only to say U5 does not change them |

## Sources

- [Q1 A] The security pieces stay where U2 put them; view models without Swing.
- "Decided without asking" in `nfr-design-questions.md`: the id check before any request; the copy updated by a temporary file and a rename.
- [scope] U5 NFR requirements and functional spec; U2 and U4 security design; contracts C2, C6, C9, C11.

## Assumptions & Open Questions

- [assumption] The shared library's file service answers a stale update or delete with 409 and a create over an existing file with 422, as high-level-design.md §8.3 says; `HymnStore`'s tests pin these statuses, and the first real save in the U5 demo confirms them.
- None otherwise.
