# Contract Summary: AutoPPT Rewrite

Inputs: `unit-of-work.md` and `unit-of-work-dependency.md` (7 Units, 8 edges), `components.md` (33 components since `ShareHymn` was added on 2026-12-05, the Ports table, ADR-001), `requirements.md`, `high-level-design.md` sections 2.3, 8, 9, 10 and F2 to F4, and `contract-design-questions.md` (Q1 to Q8). Names say "slide(s)" and never "Ppt" or "Deck" in a component, type or tag name.

This app is one desktop program. It opens no server and exposes no API to anyone outside it (NFR10). The contracts are of three kinds:

- **Between Units:** the ports owned by `core`, the failure kinds, the run listener, the slide plan and the data types that cross them (contracts C1 to C5).
- **Data files shared with the developer and the developer's tools:** the hymn file, the configuration files, the setup file, the secrets file, the service file, the settings file (C6 to C9), and the template tags (C10).
- **Third-party calls the app depends on:** pinned so the fakes match the real services (C11).

## Contracts

| # | Provider | Consumer | Mechanism | Owner |
|---|---|---|---|---|
| C1 | `core` ports (U2 defines, U2/U3/U5/U7 implement as noted) | Every Unit that calls a port | Java interfaces in `core` | U2 |
| C2 | `core` failure kinds | Every port implementation and caller | Java type in `core` | U2 |
| C3 | `MakeSlidesRun` (U4 completes; U2 thin version) | `ScreenViews` (progress dialog) | `RunListener` callback | U2 (shape), U4 (rules) |
| C4 | Layouts (U2 thin, U3 full) | `MakeSlidesRun`, `SlideWriterPort` | `SlidePlan` data type | U2 (closed shape) |
| C5 | `LibrarySync`, `Configuration`, `HymnStore`, and others | Layouts, `ServiceBuilder`, editors, every port user | Shared data types in `core` | U2 |
| C6 | Developer and `HymnStore` | `LibrarySync` | Hymn file (Markdown with front matter) | U2 (reader); U5 owns the id and save rules |
| C7 | Developer | `Configuration` | Configuration files (YAML) | U2 |
| C8 | Developer | `SetupService`, `SecretStore` | Setup file and `secrets.json` | U2 |
| C9 | App | `ServiceStore`, `UserSettings` | Service file and settings file (JSON) | U4 (service file), U2 (settings file) |
| C10 | Developer | `TemplateReader`, `TemplateChecker`, layouts | Template tags, placeholders and fonts | U2 (reader), U6 (checker) |
| C11 | Third-party services | Port implementations in `google`, `esv`, `library` | Pinned calls and error mapping | U2 (tables), each Unit that implements a port |

## Contract ownership rules

- **One owner for each contract.** The Unit that first builds a contract owns its spec, with these decisions (Q3). U2 owns the signatures of the ports U2 builds, and of `ReleaseCheckerPort`, which U7 builds. A port or port method that only a later Unit needs is not in U2's code: the Unit that builds it adds it to `core` (U4 adds `SlidesCleanerPort`; U5 adds `HymnStorePort` and the Reload all hymns steps), and that addition is checked as a change to this contract (Changed 2026-12-06, simplification). U2 also freezes the closed `SlidePlan` shape (C4). U3, U4 and U5 own their rules (for example the hymn id, the SHA and the save message) and additive optional data only.
- **A change to a port signature is a U2 change.** It rechecks every Unit that uses or implements the port. Only an optional field in a YAML file needs no recheck. A new port or method added by the Unit that builds it is a change of this kind (Changed 2026-12-06, simplification).
- **Additive changes stay safe.** A new optional field in a data file, or a new method with a default in a Java type, needs no change in a consumer. A reader ignores a field it does not know (for a shared file or the setup file, while its `schemaVersion` is one the app knows) (Changed 2026-12-06, simplification).
- **Breaking changes are agreed by the developer** (the only decision-maker, constraint C-O1). The change is written in the owning spec first, and each Unit that uses it is rechecked.
- **Versioning of data files** is in the policy below.

## Versioning policy for data files

Only the files that are shared or handed over carry a whole-number `schemaVersion` (Q4): the hymn file, each configuration file and the setup file. `secrets.json`, the settings file and the service file carry none, and future local files have none either. (Changed 2026-12-06, simplification.) A version that is not a whole number, or is 0 or less, makes the file `Malformed`; any whole number above the known version, however large, makes it `NeedsAppUpdate`, which shows the update message (C2) (Changed 2026-12-06, S8 dropped).

- Adding an optional field keeps the version. Removing or renaming a field, or changing what a field means, raises it.
- An app that finds a version higher than it knows treats the file as too new. A newer app reads every lower version it has shipped.
- **A too-new shared-library file never replaces a cached copy the app can still read.** The refresh and the full download keep the readable cached copy and list the file in the result (`skipped`, and `tooNew` for a too-new file); a `tooNew` that is not empty makes the app tell the user a newer version is needed (C1). A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration (`NeedsAppUpdate` for both) (Changed 2026-12-06, S8 dropped), and the app shows the update-required screen. (Changed 2026-12-06, per-file refresh kept.)
- **One too-new hymn** is skipped and reported, like a malformed one; a readable cached copy of it stays, and the rest load (FR7.10) (Changed 2026-12-06, per-file refresh kept).
- A too-new setup file is refused with an update message.
- **Removed (Changed 2026-12-06, simplification):** the rule that a too-new `secrets.json` is never overwritten and refuses every `SecretStore` change. `secrets.json` has no `schemaVersion`.
- Unknown fields are ignored for reading. Jackson ignores unknown fields, so an older local file that still holds a `schemaVersion` field reads normally; no special reader exists (Changed 2026-12-06, simplification). **A file the app rewrites keeps them:** the hymn file (Save for everyone), `secrets.json`, the settings file and the service file are read with their unknown keys kept and written back with those keys unchanged, so an older app never drops a field a newer one added. (Changed 2026-12-05, review A-02.)
- **Which version a write uses (one rule; changed 2026-12-05, verification P-2; Changed 2026-12-06, simplification).** A shared file (a hymn file, or a configuration file in the shared library) is written, new or rewritten, with the lowest `schemaVersion` that can hold its content, so every older app that can read the content still can; in v1 every hymn is written as 1. A local file (`secrets.json`, the settings file, the service file) is written with no `schemaVersion`; its unknown keys are still kept.

## C1. Ports owned by `core` (U2)

All port calls block the calling thread and are never made on the Swing thread (Q6). They run on a virtual thread, and the result is delivered on the Swing thread while the UI shows status or progress. Every network request has ordinary connect and read (or request) timeouts, set as plain constants and gathered in the table after the code. They exist only so a dead connection does not wait forever. The `java.net.http` calls also end at a whole-call limit of the same value, cancelling the request. A request that times out is a `TimedOut` failure (C2) (Changed 2026-12-06, S8 dropped). (Changed 2026-12-06, standard HTTP transports) No cancel token exists, because nothing stops a call in flight: a run stops between calls. Every method may throw `PortFailure` (C2) and nothing else.

```java
// package core.ports. Owned by U2. The implementing module is shown on each port.

/** Implemented in google (HttpsConnectivityProbe). Used by ConnectionMonitor. */
public interface ConnectivityProbe {
  /** One HTTPS request to a Google endpoint. Timeout 5 s (FR1.2; Changed 2026-12-06, simplification).
   *  Returns false on no answer, a timeout, a captive portal or a blocked network.
   *  Never throws a PortFailure: it answers yes or no. */
  boolean isConnected();
}

/** Implemented in esv (EsvClient). Used by PassageLayout and SetupService. */
public interface BibleSource {
  /** One query for one piece of the passage field (already split on ';').
   *  Sends the reference as typed. Returns the canonical reference and the verses.
   *  A reference the service cannot find is NotFound. Over a service limit is TooLarge.
   *  Timeout 10 s. (Changed 2026-12-06, S8 dropped.) */
  Passage passage(String reference) throws PortFailure;
  /** Checks a CANDIDATE key with one inexpensive request, before anything is saved (FR2.4, FR2.9).
   *  KeyRejected if refused. Timeout 10 s. (Changed 2026-12-06, S8 dropped.) */
  void checkKey(String candidateEsvKey) throws PortFailure;
}

/** Implemented in library (LibrarySyncPort's implementation, LibrarySync).
 *  Used by Startup, Configuration, ServiceBuilder and SetupService.
 *  It never writes to the shared library.
 *  (Changed 2026-12-06, per-file refresh kept: the per-file refresh, the full download, the
 *  cache marker and library/.staging/ stay. These five methods are the whole port. The U2 stubs
 *  downloadAllToTemporary, swapIn, recordWritten and recordDeleted are not in it; U5 adds what
 *  Reload all hymns and hymn-write bookkeeping need when it builds them.) */
public interface LibrarySyncPort {
  /** Refresh: every start after setup that finds a complete cache, and Check for updates.
   *  Lists the library from one snapshot: the latest commit of main, then that commit's tree.
   *  Only hymns/<id>.md and the YAML files under config/ are kept from the listing. It compares
   *  each file's SHA with the per-file SHA index in the cache marker library/complete.json.
   *  At most 20 changed files are fetched by blob SHA, up to 4 at a time, into library/.staging/.
   *  Files already staged with the listed SHA are reused, so an interrupted refresh catches up
   *  next time. Only when every changed file has arrived is the new set swapped in with its new
   *  marker, so a failure keeps the old set and the old marker. More than 20 changed files: it
   *  fetches nothing and returns fullDownloadNeeded = true; the caller then runs firstDownload.
   *  A too-new or unreadable file never replaces a readable cached copy; it is listed in the
   *  result (skipped, and tooNew for a too-new file). It throws NeedsAppUpdate only
   *  when a too-new or unreadable app.yaml or slide-types.yaml leaves no readable cached copy.
   *  Each request has a 5-minute limit (connect 10 s); there is no whole-refresh time
   *  target. Uses the saved keys. (Changed 2026-12-06, standard HTTP transports.) */
  RefreshResult refresh() throws PortFailure;
  /** Full download: the first start (wizard step 4), a start that finds no complete cache,
   *  a refresh that returned fullDownloadNeeded (start-up S1d), and Try again on the
   *  library-not-available screen. One archive request for the listed commit SHA, extracted
   *  with Apache Commons Compress into library/.staging/ (its single top-level folder stripped;
   *  only regular files under config/ and hymns/ kept), then swapped in with the marker.
   *  Reports progress 0..1 by bytes read. Timeouts: connect 10 s, each request (commit and
   *  archive) 5 minutes. Uses the saved keys. (Changed 2026-12-06, standard HTTP transports.) */
  void firstDownload(ProgressListener listener) throws PortFailure;
  /** Checks a CANDIDATE library token and repository with one inexpensive request,
   *  before anything is saved (FR2.4, FR2.9). KeyRejected if refused. Timeouts: connect 10 s,
   *  request 5 s. (Changed 2026-12-06, standard HTTP transports; overrides item 18.) */
  void checkToken(String candidateLibraryToken, String candidateLibraryRepository) throws PortFailure;
  /** Reads from the cache. No network. Empty when there is no complete cache.
   *  (Changed 2026-12-06, per-file refresh kept.) */
  List<Hymn> cachedHymns();
  Optional<LibraryFile> cachedFile(String path);
}

// The swap (Changed 2026-12-06, per-file refresh kept): only when every file has arrived, the
// marker is renamed to complete.json.swapping, the staged files are moved in, the new marker
// (commit, tree, time, per-file SHA index) is written by temporary file then rename, and the
// .swapping file is deleted. A start that finds .swapping, or a marker whose listed files are
// missing or have another SHA, treats the cache as not complete and runs the full download.

// HymnStorePort: removed from U2's contract (Changed 2026-12-06, simplification). U5 adds it to
// core when it builds HymnStore and ShareHymn. Its rules stay as C6 and C11 state them: first
// save wins, the SHA sent is the one the local edit was based on (LocalHymnEdit.basedOnSha), taken
// from the Git blob sha that Hymn carries, and the save message names the hymn and the typed user
// name (FR7.3, FR7.4, FR7.7). (Changed 2026-12-06, per-file refresh kept.)

/** Implemented in library (ReleaseChecker). U2 owns the signature, U7 builds the implementation. */
public interface ReleaseCheckerPort {
  /** One request to the public latest-release endpoint, with a short time limit,
   *  the same as the other start-up network calls (FR16.3; Changed 2026-12-31,
   *  u7-packaging nfr-design, David: no hard 5-second limit).
   *  Empty when the latest published release is not newer than currentVersion,
   *  or when it has no zip for this computer (Changed 2026-12-31,
   *  u7-packaging code-generation, Step 1).
   *  On any failure, including a timeout, the caller stays silent (FR16.5).
   *  (Changed 2026-12-06, simplification.) */
  Optional<ReleaseInfo> newerThan(Version currentVersion) throws PortFailure;
}

/** Implemented in google (GoogleAuth). Used by the wizard and by the other google implementations. */
public interface GoogleAuthPort {
  /** Opens the system browser and waits for the loopback redirect. Time limit 5 minutes, because
   *  it waits on the user. Returns CANCELLED when the user refuses the consent screen
   *  (access_denied), when cancelSignIn() is called, and when the 5 minutes pass (the caller
   *  stays on the sign-in step). After the code exchange it checks the granted scopes: when
   *  presentations or drive is missing it saves nothing and returns MISSING_ACCESS.
   *  Saves the refresh token through SecretStore only when it returns SIGNED_IN.
   *  KeyRejected when the token endpoint answers invalid_client, unauthorized_client or
   *  deleted_client, or any 401 (FR2.7; the 401 added 2026-12-06, standard HTTP transports).
   *  (Changed 2026-12-05, reviews S-01 and S-02; Changed 2026-12-06, S8 dropped.) */
  SignInResult signIn() throws PortFailure;
  /** Ends a waiting signIn() as CANCELLED and stops the loopback server. Local only; does
   *  nothing when no sign-in is waiting. (Added 2026-12-05, review S-01.) */
  void cancelSignIn();
  /** An access token that is valid now. SignInExpired when the refresh token no longer
   *  works (invalid_grant) or there is none; KeyRejected when the token endpoint answers
   *  invalid_client, unauthorized_client or deleted_client, or any 401 (S8 dropped). Timeouts: connect 10 s, read 30 s. (Changed 2026-12-06, standard HTTP
   *  transports.) */
  AccessToken accessToken() throws PortFailure;
  /** Removes the refresh token through SecretStore (FR14.2). Local only. */
  void signOut();
}
public enum SignInResult { SIGNED_IN, CANCELLED, MISSING_ACCESS }   // MISSING_ACCESS added 2026-12-05 (S-02)

/** Implemented in google (SlideWriter). Used by MakeSlidesRun. */
public interface TemplateCopyPort {
  /** Copies the template into the user's Drive. The copy is marked IN PROGRESS (an app property
   *  autoppt = in-progress) at copy time, so it is never taken for a finished file (R-05).
   *  AccessDenied or NotFound when the template is not shared or does not allow copying.
   *  NEVER RETRIED: a TimedOut or any other failure stops the run, because a lost reply could
   *  leave a second copy behind (R-13). (Changed 2026-12-06, S8 dropped.)
   *  The copy is named {@code name}, app.yaml's pptName with the service date (FR12.9).
   *  (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27.) */
  SlidesFile copyTemplate(String templateId, String name) throws PortFailure;
  /** Clears the speaker notes of every slide in the copy in one batchUpdate, right after
   *  copyTemplate and before the first writeRow, so every duplicate starts with empty notes and
   *  no tag reaches Presenter View. Retried once by RetryOnce on a rate limit or server error
   *  (C2). A failure that remains stops the run, which moves the copy to the Trash. (Added
   *  2026-12-05, reviews S-10 and A-03; Changed 2026-12-06, all or nothing.) */
  void clearNotes(SlidesFile copy) throws PortFailure;
  /** Moves a half-built copy to the Drive Trash: Drive files.update with trashed = true, never a
   *  permanent delete. Called by MakeSlidesRun when a run stops after the copy, except after a
   *  lost connection. Not retried; a failure is logged only and the copy stays in progress for
   *  the clean-up after a later finished run. (Added 2026-12-06, all or nothing.) */
  void trashCopy(SlidesFile copy) throws PortFailure;
}
public interface SlideWriterPort {
  /** Writes ALL slides of one row in ONE atomic batchUpdate: all of them or none.
   *  A failed call leaves nothing of the row in the copy; the run then stops and moves the
   *  copy to the Trash (all or nothing, Changed 2026-12-06).
   *  Every element of each new slide (the slide, each of its page elements, and the children
   *  of groups; group children added 2026-12-05, verification of S-10) gets an object id
   *  derived from the source element id, the row id and the slide's position, so later requests
   *  in the same batch can name the new shapes; replaceAllText is scoped to the row's new slides
   *  with pageObjectIds (C11). Retried once by RetryOnce on a rate limit or server error (C2).
   *  There is no duplicate-ID recovery and no re-read before the retry: if the retried write
   *  fails because the ids already exist, the run stops. Returns the object ids of the
   *  slides it wrote, in order. (Changed 2026-12-05, reviews S-10 and A-03; Changed 2026-12-06,
   *  all or nothing.) */
  List<SlideRef> writeRow(SlidesFile target, PlannedRow row) throws PortFailure;
  /** Final step. Puts the written slides in list order with one updateSlidesPosition request per
   *  slide (insertionIndex i, in row order) and deletes every original template slide.
   *  orderedSlides is the concatenation of every successful writeRow result in row order. */
  void finish(SlidesFile target, List<SlideRef> orderedSlides) throws PortFailure;
  /** Marks the copy FINISHED (app property autoppt = slides), only after a run whose every row
   *  was attempted. A STOPPED run is never marked, so it is never taken for last week's file. */
  void markFinished(SlidesFile target) throws PortFailure;
  /** The link that opens the slides in the browser. Local only. */
  URI link(SlidesFile target);
}

// SlidesCleanerPort: removed from U2's contract (Changed 2026-12-06, simplification). U4 adds it to
// core when it builds SlidesCleaner. Its rules stay as C11 (Google Drive) states them: last week's
// file is the user's newest earlier file marked autoppt = slides by createdTime; leftovers are the
// user's own files marked autoppt = in-progress other than the one just made; Move to Trash is by
// id, and an already-gone file counts as success; no file id is remembered locally (R-05, R-13,
// A-09, A-10).

/** Implemented in google (TemplateReader). Used by MakeSlidesRun, HymnLayout,
 *  SimpleSlideLayout, the Schedule editor, and the Check template program, which passes what
 *  it reads to the pure TemplateChecker (Changed 2026-12-26, u6-template-check functional-design:
 *  was TemplateChecker itself). */
public interface TemplateReaderPort {
  /** Checks the template can be read and copied. AccessDenied or NotFound (and any kind that
   *  does not stop the run, except TimedOut) gives the share-the-template message (FR12.6); a
   *  TimedOut gives "Couldn't make the slides. Try again. ..." with Try again. Run before the first
   *  run and after a failed copy. (Changed 2026-12-06, S8 dropped; item 21.) */
  void checkAccess(String templateId) throws PortFailure;
  /** Tags, placeholders, fonts in placeholder boxes, schedule roles and the hymn-background pool. */
  TemplateInfo read(String templateId) throws PortFailure;
  /** Whether people the template is shared with as Viewer may copy it (Drive's
   *  copyRequiresWriterPermission is false). Used by Check template only, FR13.5.
   *  (Added 2026-12-26, u6-template-check functional-design.) */
  boolean viewersMayCopy(String templateId) throws PortFailure;
}
```

Timeouts, plain constants (Changed 2026-12-06, standard HTTP transports). They exist only so a dead connection does not wait forever. Google clients use the Google library's standard `NetHttpTransport`, with connect and read timeouts set in the existing `HttpRequestInitializer`; its read timeout also covers a reply body that stops arriving. ESV, the library and the probe use the JDK `HttpClient.sendAsync(...).get(limit)` with a connect timeout and the same value in `HttpRequest.timeout`: the request timeout covers only the headers, so the `get(limit)` is the whole-call limit, and the request is cancelled when it is reached. Automatic redirects are off; only the archive redirect is followed, by hand, without the token.

| Port method | Timeouts | Note |
|---|---|---|
| Every network request | connect 10 s | |
| `ConnectivityProbe.isConnected` | 5 s, whole call | FR1.2 |
| `ReleaseCheckerPort.newerThan` | short, whole call: the same limit as the other start-up network calls, with no number of its own | FR16.3 (Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit) |
| `BibleSource.passage`, `BibleSource.checkKey` | 10 s, whole call | working value |
| `LibrarySyncPort.checkToken` | 5 s, whole call | one small request that only validates the connection (Changed 2026-12-06, overrides item 18) |
| `LibrarySyncPort.refresh` | 5 minutes for each request (commit, listing and blobs), whole call | a weak connection or a large repository can be slow; no whole-refresh time target (Changed 2026-12-06, standard HTTP transports) |
| `LibrarySyncPort.firstDownload` | 5 minutes for each request (commit and archive), whole call | the first download shows a progress bar by bytes read (Changed 2026-12-06, standard HTTP transports) |
| `GoogleAuthPort.accessToken` and every Google call (`copyTemplate`, `clearNotes`, `writeRow`, `finish`, `markFinished`, `checkAccess`, `read`, and `viewersMayCopy`, added 2026-12-26 by u6-template-check functional-design) | read 30 s | working value. `RetryOnce` waits between the two attempts of `writeRow` and `clearNotes` (C2) |
| `GoogleAuthPort.signIn` | 5 minutes | waits on the user in the browser; ends as `CANCELLED`. This is not a network timeout |
| `cachedHymns`, `cachedFile`, `GoogleAuthPort.signOut`, `GoogleAuthPort.cancelSignIn`, `SlideWriterPort.link` | none | local, no network |

The Units that add `HymnStorePort` (U5) and `SlidesCleanerPort` (U4) use the Google read timeout of 30 s or a library request timeout they state (Changed 2026-12-06, simplification).

Notes on the ports:

- `HymnStorePort`, when U5 adds it, is called by the core use case `ShareHymn` (U5), which owns the save and conflict rules (A-01; Changed 2026-12-06, simplification). `GoogleAuthPort` is used by the other `google` implementations and by the wizard's sign-in and sign-in-again view models, which are tested without Swing or Google against `FakeGoogleAuth`. That test seam is why it stays a port; no other port is added for a caller outside `core` (review A-09, 2026-12-05).
- A port never returns a Google, ESV or shared-library type. Every type it returns is defined in `core` (Domain Design ADR-001).
- **Setup checks use candidate values** (R-01). The wizard (FR2.4) and Replace setup file (FR2.9) pass the key, token and repository from the new file into `checkKey` and `checkToken`, so nothing is saved and the old keys stay in use until both checks pass. `SetupService` then saves through `SecretStore`.
- **A row write is atomic** (R-02). A Google `batchUpdate` is applied entirely or not at all, so a failed row leaves nothing in the copy. The derived object ids stay, because the batch needs them to name the new slide and shapes. `MakeSlidesRun` keeps each `writeRow` result and passes them in row order to `finish`, so the order of slides never depends on hidden state in `SlideWriter`. (Changed 2026-12-06, simplification: no duplicate-ID recovery.)
- **`MakeSlidesRun` is a linear pipeline** with one outer failure exit, one terminal event for each row and one run-end event (C3). A listener exception is not absorbed: it ends the run. The button that starts a task is disabled while it runs; there is no per-kind task registry. (Added 2026-12-06, simplification.)

## C2. Failure kinds (`core`, U2)

Every port converts what its service returns into one of these. Nothing else crosses a port (Q5). The caller decides the action from the call plus the kind, not the kind alone. (Changed 2026-12-06 (S8 dropped): the 14 kinds stay; the five-kind collapse planned by the simplification is not done, and every message below is the one the code shows.)

```java
public final class PortFailure extends Exception {
  public enum Kind {
    ConnectionLost,   // the probe failed, or a real network failure (not a timeout)
    TimedOut,         // a call exceeded its time limit; its own kind, not ConnectionLost
    SignInExpired,    // Google sign-in is no longer valid
    KeyRejected,      // ESV key, library token or Google client refused or disabled
    RateLimited,      // carries a wait hint (Retry-After or x-ratelimit-reset) when the service sent one
    ServerBusy,       // a 5xx
    NotFound,         // a passage or a single hymn or file is not there
    AccessDenied,     // the template is not shared or does not allow copying
    Conflict,         // first save wins (U5): stale SHA, or the new hymn id already exists
    DriveFull,        // Google Drive storage only; stops the run, no retry
    Malformed,        // a file or reply that cannot be parsed
    NeedsAppUpdate,   // a library, configuration, hymn or setup file parses as too new (Changed 2026-12-06, S11: local files carry no version); never raised by Google or ESV
    TooLarge,         // the request is over a service limit (for example more than 500 verses)
    Unexpected        // anything else, with a code for the support details
  }
  Kind kind();
  Optional<Duration> waitHint();  // set only for RateLimited, when the service sent a hint
  String code();                  // stable code for the error dialog and support details
  // getCause(): the exception that caused it, when there is one
}
```

Rules for the kinds (Q5, Q6; Changed 2026-12-06 (S8 dropped)):

- `NeedsAppUpdate` is distinct from `Malformed`. `SignInExpired` and `KeyRejected` stay separate. There is no `Cancelled` kind: cancelling a sign-in is the normal result `CANCELLED`, not a failure.
- `Conflict` covers a GitHub 409. Every 422 on an add is `Conflict` (U5). (Changed 2026-12-30, U5 Code Generation Step 11)
- `DriveFull` is Google Drive storage only (a 403 with reason `storageQuotaExceeded`). A local disk-full is handled inside `ServiceStore` and never crosses a port.
- A timeout is `TimedOut`, its own kind. `ConnectionLost` is used only when the probe failed or the error is a real network failure. A lost connection and a timeout are handled separately, as the table below says.
- **Insufficient scope:** a Google 403 whose reason is insufficient scope (`ACCESS_TOKEN_SCOPE_INSUFFICIENT` or `insufficientPermissions`) is `SignInExpired`, never `AccessDenied`, so the user is asked to sign in again and allow all access. The reason is matched exactly: Drive's `insufficientFilePermissions` is a file-access error and stays `AccessDenied`. The granted `scope` of a token reply is split on spaces and compared as list members against the full scope URLs, never as substrings. (Added 2026-12-05, review S-02.)
- **Retry (FR12.8):** one small `RetryOnce`. `writeRow` and `clearNotes` are retried once, after a short wait, on `RateLimited` (Google answered 429, or a 403 with a rate-limit reason) or `ServerBusy` (5xx). Any other kind, `TimedOut` included, is not retried. The wait is the `RateLimited` wait hint capped at 5 s, or 2 s when there is none. A second failure stops the run (FR12.3, all or nothing). `copyTemplate` is never retried (R-13): any failure of the copy stops the run. No other call is retried. There is no pacing of writes and no re-read of the copy before a retry; if the retried `writeRow` fails because the derived ids already exist (a 400, `Unexpected` with a code ending `_400_ID_NOT_UNIQUE`), the run stops too (Changed 2026-12-06, all or nothing).

How each caller turns a kind into what the user sees (Changed 2026-12-06 (S8 dropped): the messages are the ones the code shows; all or nothing, the one retry and the per-file refresh are kept):

| Operation | Kind | What the user sees |
|---|---|---|
| Connectivity probe | (no failure) | `false` means not connected: the no-connection screen, re-checked every 5 s (FR1.2) |
| Update check | any | Nothing; the app carries on (FR16.5) |
| Library refresh at start-up (a complete cache) | `NeedsAppUpdate` (a too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy) | The update-required screen (R9) |
| Library refresh at start-up (a complete cache) | `KeyRejected` | The app opens with the cache and the note "Ask the developer for a new setup file." (FR15.5) |
| Library refresh at start-up (a complete cache) | any other kind | The app opens with the cache and the note "Couldn't check for hymn updates" (FR1.4) |
| Library refresh at start-up | (a result) `tooNew` not empty | The app opens with the cache and the note "A newer version of AutoPPT is needed…" (Changed 2026-12-06, per-file refresh kept) |
| Full download over the cache at start-up (S1d, after `fullDownloadNeeded`) | any | The app opens with the cache and the note "Couldn't check for hymn updates"; never the library-not-available or update-required screen (Changed 2026-12-06, per-file refresh kept) |
| Full download at start-up with no complete cache | `NeedsAppUpdate` | The update-required screen |
| Full download at start-up with no complete cache | `ConnectionLost` | The "library not available" screen with "The internet connection was lost. Connect, then choose Try again." and Try again |
| Full download at start-up with no complete cache | `TimedOut` | The same screen with "The download took too long. Check your connection and choose Try again." |
| Full download at start-up with no complete cache | `KeyRejected` | The same screen with "Shared library access doesn't work. Ask the developer for a new setup file." |
| Full download at start-up with no complete cache | any other kind | The same screen with "Couldn't get the shared hymn library. Check your connection and choose Try again." |
| Wizard step 4: `firstDownload` | `ConnectionLost` | The connection cover; when it closes, the download restarts by itself (FR1.6) |
| Wizard step 4: `firstDownload` | `TimedOut`, `KeyRejected`, `NeedsAppUpdate`, any other | Step 4b with the same messages as the "library not available" screen; `NeedsAppUpdate` shows "This version of AutoPPT can't read the shared library. Ask the developer for the new version." without Try again |
| Reading the setup file | `Malformed` | "This isn't a setup file AutoPPT can read. Ask the developer for a new setup file." |
| Reading the setup file | `NeedsAppUpdate` | "This setup file needs a newer version of AutoPPT. Ask the developer for the new version." |
| Reading the setup file | any other kind | "Something went wrong with the setup file. Drop it in again." |
| Make slides: the settings check (`MakeSlidesRun` calls U3's check before the template copy) | `Malformed` | The run makes no slides and shows "A setting is missing from the shared library. Ask the developer."; the log names the file, the slide type and the missing key (Changed 2026-12-12, u3-layout functional-design, u3-layout Q39, Q47) |
| `checkKey`, `checkToken` (wizard step 1) | `ConnectionLost` | The connection cover; the step stays with what was there (FR1.6) |
| `checkKey`, `checkToken` | `KeyRejected` | Name the part that failed ("The scripture key doesn't work…" or "Shared library access doesn't work…") and keep Next off; the old keys stay in use (FR2.4, FR2.9) |
| `checkKey`, `checkToken` | `TimedOut` or any other kind | "Couldn't check the setup file. Check your connection and drop it in again." and Next stays off |
| `signIn` | `ConnectionLost` | The connection cover; the step stays |
| `signIn` | `KeyRejected` | "This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." (FR2.7) |
| `signIn` | any other kind | "Couldn't sign in with Google. Choose Sign in with Google again." |
| `signIn` | `CANCELLED` (a result) | Stay on the sign-in step. When the browser was opened, show one line: "If Google showed an error, ask the developer for a new setup file." (S-01) |
| `signIn` | `MISSING_ACCESS` (a result) | Nothing is saved; stay on the sign-in step with "Please allow all the requested access and sign in again." (S-02) |
| Make slides: `checkAccess`, `read` | `ConnectionLost`, `SignInExpired`, `DriveFull`, `KeyRejected` | The run STOPS with the notice for the kind (the rows below) |
| Make slides: `checkAccess`, `read` | `TimedOut` | The run STOPS with "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and Try again; no PPT is made (Changed 2026-12-06, item 21) |
| Make slides: `checkAccess`, `read` | any other kind (`AccessDenied`, `NotFound`, `RateLimited`, `ServerBusy`, `Malformed`, `Unexpected`) | The run STOPS with "Ask the developer to share the slide template with your Google account and allow copying." (FR12.6) |
| Make slides: `BibleSource.passage` | `ConnectionLost`, `SignInExpired`, `DriveFull` | The run STOPS with the notice for the kind |
| Make slides: `BibleSource.passage` | `NotFound` | The row is Problem with "We couldn't find '…'" (FR5.10); no PPT is made (all or nothing) |
| Make slides: `BibleSource.passage` | `TooLarge` | The row is Problem with "This passage is too long for one request. Choose a shorter passage." (FR5.11); no PPT is made |
| Make slides: `BibleSource.passage` | `RateLimited` | The row is Problem with "Too many passages were asked for just now. Wait a minute and try again."; no PPT is made |
| Make slides: `BibleSource.passage` | `KeyRejected` | The row is Problem with "Ask the developer for a new setup file." (FR15.5) and Try again; no PPT is made |
| Make slides: `BibleSource.passage` | `TimedOut`, `ServerBusy` | The row is Problem with "Couldn't get the passage. Try Make slides again." (R-14); no PPT is made |
| Make slides: `BibleSource.passage` | any other kind (`Malformed`, `Unexpected`) | The row is Problem with "Something went wrong with this row. Try Make slides again."; no PPT is made |
| Make slides: `copyTemplate` | `AccessDenied`, `NotFound` | The run STOPS with the share-the-template message (FR12.6) |
| Make slides: `copyTemplate` | `ConnectionLost`, `SignInExpired`, `DriveFull`, `KeyRejected` | The run STOPS with the notice for the kind; no copy exists |
| Make slides: `copyTemplate` | any other kind, `TimedOut`, `RateLimited` and `ServerBusy` included (never retried) | The run STOPS with "Couldn't make a copy of the slide template. Try Make slides again." (FR12.3) |
| Make slides: `clearNotes`, `writeRow`, `finish`, `markFinished`, or an unexpected error after the copy | `ConnectionLost` | The run STOPS with "The internet connection was lost" and the cover; the copy is left marked in progress (Changed 2026-12-06, all or nothing) |
| Make slides: after the copy | `SignInExpired` | The run STOPS with "⚠ Please sign in with Google again." and Sign in again; the copy is moved to the Trash |
| Make slides: after the copy | `DriveFull` | The run STOPS with "Your Google Drive is full", the same message as during the copy, and no Try again; the copy is moved to the Trash (Changed 2026-12-06, item 21) |
| Make slides: after the copy | any other kind other than `ConnectionLost`, `SignInExpired` and `DriveFull`, `TimedOut` included, after `RetryOnce` where it applies, and a retried `writeRow` whose ids already exist | The run STOPS at once; the copy is moved to the Trash; "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again. A failed Trash adds nothing (FR12.3, FR12.5, FR12.8) |
| Make slides, any call (the stop notices) | `ConnectionLost` | "The internet connection was lost" and the cover (FR1.6) |
| Make slides, any call | `SignInExpired` | "⚠ Please sign in with Google again." and Sign in again (FR15.5) |
| Make slides, before or after the copy | `DriveFull` | "Your Google Drive is full" (FR12.8) (Changed 2026-12-06, item 21) |
| Make slides, a Google call before the copy (including the access-token refresh) | `KeyRejected` (the Google client was rejected) | "Ask the developer for a new setup file." with Try again (FR15.5). An ESV `KeyRejected` is a row Problem (above) |
| Make slides: in every stopped run | | The rows not yet done show Skipped and no link is shown (FR12.3) |
| End of every FINISHED run (U4) | (a step, not a failure) | `MakeSlidesRun` moves each leftover in progress to the Trash (R-13). A failure is a notice in the summary and changes nothing else |
| Hymn save, add or delete (U5) | `Conflict` | The first-save-wins messages of FR7.4 and FR7.7; the typed text stays |
| Hymn save, add or delete (U5) | `KeyRejected` | "Ask the developer for a new setup file." (FR15.5); the typed text stays |
| Hymn save, add or delete (U5) | any other kind | The action ends as Problem with a plain reason; the typed text stays; no retry |
| Reload all hymns (U5) | any | Nothing changes; "Couldn't reload the hymns. Nothing was changed." (FR14.5) |

## C3. The run listener (U2 shape, U4 rules)

`MakeSlidesRun` calls the listener from its own background thread with one event for each row and one for the end (Q6). `ScreenViews` moves each event to the Swing thread. The listener holds no run rules.

```java
public interface RunListener {
  void rowStarted(RowId row);              // when work on the row begins, before its passage is fetched and it is laid out, as U2 did (Changed 2026-12-19, u3-layout code-generation, Step 11 Q14)
  void rowDone(RowId row);
  void rowProblem(RowId row, String plainReason);
  void rowSkipped(RowId row);              // after the run has stopped, or when another row is a Problem (FR12.3; Changed 2026-12-19, u3-layout code-generation, Step 11 Q11)
  // rowToDoInGoogleSlides is gone: the Chinese Monthly Scripture row gets rowDone like any other made row, and its reminder is only in the slide's speaker notes (FR11.2; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27)
  void runEnded(RunOutcome outcome);       // FINISHED or STOPPED, with the summary
}
public record RunOutcome(
    Kind kind,
    Optional<URI> link,                        // empty for a STOPPED run
    Optional<PortFailure.Kind> stopReason,     // empty for a FINISHED run
    List<String> notices,                      // after a stop, the stop's message first; then the summary lines: the Trash line and the clean-up lines (Changed 2026-12-24, u4-service-builder functional-design, R19, R21, W7)
    boolean tryAgain,                          // offer Try again (added 2026-12-06, all or nothing)
    Optional<SupportFacts> support) {          // a STOPPED run only: the facts for "Copy details for support" (Added 2026-12-24, u4-service-builder functional-design, R26)
  public enum Kind { FINISHED, STOPPED }
}
public record SupportFacts(
    String errorCode,                          // PortFailure.code(), or UNEXPECTED for any other exception
    String exceptionClass,                     // the class name only, never the message
    Optional<RowId> row,                       // the row being checked or written when the run stopped, when there was one (Added 2026-12-24, u4-service-builder functional-design, R26; a change to a U2-owned shape, rechecked as the contract ownership rules say)
    Optional<String> canonicalReference) {}    // the reference ESV returned for that row, when the run had fetched it (Changed 2026-12-24, u4-service-builder nfr-design, review-01)
```

Rules (Changed 2026-12-06, all or nothing): the count shown equals the rows no longer waiting or in progress over all rows. Each row gets `rowStarted` once, when work on it begins (before its passage is fetched and it is laid out), so the progress view shows activity from the start; a row that then ends Problem or Skipped shows started, then its final state (Changed 2026-12-19, u3-layout code-generation, Step 11 Q14). A run that is STOPPED reports `rowSkipped` for every row not yet done, and has no link. A run that FINISHED with a link has every row Done, the Chinese Monthly Scripture row included (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: it was To do in Google Slides). A run where a row could not be made before the copy reports `rowProblem` for each such row and `rowSkipped` for every row that checked out fine, and ends `FINISHED` with no link: no PPT was made (Changed 2026-12-19, u3-layout code-generation, Step 11 Q11). A run where every row checked out but no row has anything to make (only Announcements or Supplications rows with no item that has text) reports `rowDone` for every row and ends `FINISHED` with no link, no notices and `tryAgain` false: nothing was copied, written, moved to the Trash or opened, and the progress view says "Nothing to make: every row is empty." (U4 functional-spec R37; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12). In a FINISHED run with a link, the Chinese Monthly Scripture row gets `rowDone` like any other made row; the reminder to add its picture is in its slide's speaker notes only (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: it got `rowToDoInGoogleSlides` with "add the Chinese verse picture to slide N"). A STOPPED run is never marked finished. `tryAgain` is true for "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and for "Ask the developer for a new setup file."; Try again is the same as pressing Make slides. Only a FINISHED run with a link moves last week's PPT to the Trash (FR12.4).

## C4. `SlidePlan` (U2 freezes the closed shape)

(Changed 2026-12-06, S13.) The `SlidePlan` record is not in the code: nothing in U2 used it, so it was deleted. U2's run passes `PlannedRow` values straight to `SlideWriterPort`. The shape below stays the agreed shape for the Unit that first needs a whole plan, which adds the record then.

The layouts produce it, and `SlideWriterPort` writes it (design document section 9: the seam between layout and Google). U2 fixes this shape for one passage row, and it already includes the hymn background (R-06). A field addition is a U2 change (C1 rules); U3 adds the two fields marked "added" below, as the change note after the record says (Changed 2026-12-12, u3-layout nfr-design, review-01 Minor 4).

```java
public record SlidePlan(String planId, String templateId, List<PlannedRow> rows) {}
public record PlannedRow(RowId row, List<PlannedSlide> slides) {}
public record PlannedSlide(
    String templateTag,                       // e.g. "autoppt:title-text main", "autoppt:offering", "autoppt:hymn-background"
    OptionalInt backgroundIndex,              // set only when templateTag is "autoppt:hymn-background": the index
                                              // within the pool, as TemplateInfo.hymnBackgrounds lists it
    Map<String, String> replacements,         // placeholder name -> text, e.g. "{Title}", "{Text}"
    List<StyledRange> styledRanges,           // see Style in C5
    String notes,                             // speaker notes; empty except the Chinese reminder
    OptionalDouble titleSize,                 // added: the small title size, set only on a 2-line title
    double textBoxTopShift) {}                // added: hymn slides only; 0 elsewhere
public record StyledRange(String placeholder, int start, int end, Style style) {}
```

(Changed 2026-12-12, u3-layout nfr-design, U3 NFR Design Q5 A.) U3 extends this U2-owned shape with the fields its layouts plan (U3 functional design `entities.md`, `PlannedSlide` and `PlannedParagraph`): `titleSize` (the small title size on any 2-line title, BR6.2) and `textBoxTopShift` (how far the top of a hymn slide's `{Text}` moves down for a 2-line title, its bottom staying put, BR4.5). The paragraph formatting is carried as `StyledRange`s with the `Style` values C5 adds: hanging indents with a tab after the number for verses, numbered items and bullets; a bullet at a nesting level; the right-aligned end indent of the reference and source lines; and the gap above a paragraph. U2's `SlideWriter` adapter in the `google` module is extended to write every one of them. Both changes are built in U3's Code Generation.

(Changed 2026-12-12, u3-layout nfr-design, review-01, U3 NFR Design Q8 A to Q11 A.) This record, with its `StyledRange`s, is the shape U3's layouts return; U3's `entities.md` describes the same plan field by field, and its note there maps each `PlannedSlide` and `PlannedParagraph` field to this record and to C5's `Style`. How `SlideWriter` writes the new parts is in U3's `security-design.md` (D6 and "How `SlideWriter` writes D6"):

- **Speaker notes.** `notes` is written: after `clearNotes` has emptied the copy's notes (the `autoppt:` tags in the template slides' notes are still cleared first), `SlideWriter` inserts a planned slide's non-empty `notes` into the new slide's speaker notes, after that row's batch. Today the only note U3 plans is the Chinese Monthly Scripture reminder (FR11.2, BR7.6), so it is the only note in the finished PPT. The `SLIDES_WRITE_NOTES_NOT_IN_U2` refusal is removed in U3's Code Generation.
- **Bullet levels.** A bullet paragraph's text starts with one tab per nesting level, and every `StyledRange` offset counts those tabs. `SlideWriter` applies all other ranges first, then sends the bullet requests last, from the last paragraph to the first, so the tabs Google removes never move a range still to be applied.
- **`titleSize`** is a font size on the whole `{Title}` text; **`textBoxTopShift`** moves the top of `{Text}` down with a new element transform, its bottom staying put, from the size and transform of the template's box. Because this changes a port's data shape, every Unit that uses or implements `SlideWriterPort` is rechecked then (contract ownership rules).

Rules: `replacements` keys are only placeholders the template declares (`{Title}`, `{Text}`, the schedule roles, `{Date}`). There is no `{Reference}`: the reference is the last paragraph of `{Text}` (FR5.1, FR5.12). A row of several slides has one `PlannedSlide` for each. A hymn's slides share one `backgroundIndex` chosen by `HymnLayout`, which picks at random with no repeat in a service until the pool is used up (H6). `SlideWriter` finds the slide to duplicate by the tag, and by the index within the pool for hymn backgrounds.

## C5. Shared data types (`core`, U2)

These types are defined in `core` and cross the ports (ADR-001). The owning component creates and keeps the data. Shape only; the full types are Functional Design's.

| Type | Owner component | Fields |
|---|---|---|
| `Hymn` | `LibrarySync` | `hymnId`, `title`, `language`, `aliases`, `blocks` (each only its `lines`, in file order; `arrangement` and the block `header` removed, Changed 2026-12-19, u3-layout code-generation, Step 8 Q6), `updated`, `updatedBy`, `sha` (the file's Git blob SHA from the listing; first save wins in U5 sends it), `extraFrontMatter` (every front-matter key this app does not know, kept as read and written back unchanged; added 2026-12-05, review A-02) (Changed 2026-12-06, per-file refresh kept) |
| `LibraryFile` | `LibrarySync` | `path`, `sha` (the file's Git blob SHA), `schemaVersion`, `content` (the file's UTF-8 text, so `Configuration` can read the YAML) (Changed 2026-12-06, per-file refresh kept) |
| `RefreshResult` | `LibrarySync` | `changedPaths`, `skipped` (a list of `SkippedFile`), `tooNew` (paths of files too new for this app), `fullDownloadNeeded` (true when more than 20 files changed, so the caller runs `firstDownload`; review S-04) (Changed 2026-12-06, per-file refresh kept) |
| `SkippedFile` | `LibrarySync` | `path`, `reason` (a plain reason: malformed or too new) (Changed 2026-12-06, simplification) |
| Cache marker | `LibrarySync` | `library/complete.json`, local to `LibrarySync` and never crossing a port: the commit, the tree, the time, and the per-file SHA index (path to blob SHA). During a swap it is renamed to `complete.json.swapping` (C1) (Changed 2026-12-06, per-file refresh kept) |
| `TemporaryLibrary` | — | Removed (Changed 2026-12-06, simplification): the Reload all hymns steps leave U2's contract; U5 adds what it needs |
| `ProgressListener` | `core` | `progress(double fraction)`, a fraction from 0 to 1, called from the downloading thread. `ProgressListener.NONE` ignores it, for a download that shows no progress bar (Changed 2026-12-06, per-file refresh kept) |
| `Version` | `ReleaseChecker` | `major`, `minor`, `patch`, compared in that order (FR16.3) |
| `ReleaseInfo` | `ReleaseChecker` | `version`, `downloadUrls` (one for each platform) |
| `AccessToken` | `GoogleAuth` | `value`, `expiresAt`. The value is registered as a known secret when it is obtained, so the log converter replaces it with `[removed]`; it is never logged (Changed 2026-12-06, simplification) |
| `Passage` | `EsvClient` | `reference`, `canonicalReference`, `parsedRanges` (ESV's `parsed` ranges, each a first and last verse id BBCCCVVV), `verses` (each with its chapter, taken from the ESV verse id, its number and text) (Changed 2026-12-12, u3-layout functional-design) |
| `SlidesFile` | `SlideWriter` | `slidesId`, `link`, `state` (`IN_PROGRESS` or `FINISHED`) |
| `SlideRef` | `SlideWriter` | `objectId`, the id of one slide in a copy |
| `RowId` | `ServiceBuilder` | `value`, a stable string for one row of the service |
| `TemplateInfo` | `TemplateReader` | `presentationId`, `slides` (each with `objectId`, `tags` as written, `placeholders`, `fontsInUse`, and `cellPlaceholders`, the placeholder names written in its table cells), `scheduleRoles`, `hymnBackgrounds`; each placeholder also carries its box's vertical `anchor` (top, middle, bottom or unsupported, empty when the template does not say; Changed 2026-12-26, u6-template-check functional-design: unsupported added) (Changed 2026-12-26, u6-template-check functional-design: `cellPlaceholders` and `anchor` added for Check template) |
| `HymnBackground` | `TemplateReader` | `index` (its position within the pool, from 0), `objectId` |
| `ScheduleRole` | `TemplateReader` | `label` (the left-column text), `placeholderKey` (the key `SimpleSlideLayout` uses in `PlannedSlide.replacements`) |
| `Style` | `core` | One of: `Bold`, `Italic`, `Superscript`, `HangingIndent(start, firstLine)`, `AlignEnd`, `Link(url)`, `BulletList`, `NumberedList` (FR5.8, FR5.9, FR9.1, FR9.6). Changed 2026-12-12, u3-layout nfr-design (U3 NFR Design Q5 A; corrected after review-01 Minor 4): new are `HangingIndent` written with a tab after the number, so Google's hanging indent lines up continuation lines; `BulletList` gaining its nesting `level` (written as leading tabs, Q9 A) and the indent U3 computes (BR5.3); and dropping `NumberedList`, because numbers are plain text (BR5.2). `AlignEnd(indentEnd)` and `SpaceAbove(points)` already exist in code and `SlideWriter` already writes them; U3 uses them for the reference and source lines' `referenceRightIndent` and for the gaps of BR2.1, BR4.1 and BR5.1 |
| `SlideType`, `Preset`, `LayoutSettings`, `FontMap` | `Configuration` | as C7. `SlideType` is identified by its `key`, and carries `tag` or an ordered `tags` list, its required `name`, on a type whose editor is `text-blocks` its required `numberedItems` (Changed 2026-12-24, u4-service-builder functional-design, Q9 A, Q10 A and Q13), and on a type whose editor is `sermon` its required `passageTag`, the tag of its passage slides (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) |

`TemplateInfo.slides` lists tags as written, including duplicates, so `TemplateChecker` can report a tag that is not unique (FR13.1).

## C6. The hymn file (shared with the developer; U2 reads, U5 writes)

```yaml
# shared-schema: hymns/<id>.md — front matter, then blocks. File name = <id>.md and never changes.
hymn-file:
  frontMatter:
    schemaVersion: 1            # whole number (Q4: shared files and the setup file carry it; Changed 2026-12-06, simplification)
    id: love-incarnate          # lowercase ASCII slug of the title; "hymn-" + short random id if no usable letters
    title: Love Incarnate
    language: en                # en | zh-Hant later
    aliases: []
    updated: 2026-11-16
    updatedBy: Grace            # the typed user name, not verified
    # no arrangement key (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6): a file that still has one keeps it as an unknown key, and it is not used
  blocks:                       # after the front matter, the lyrics as pasted, in sung order; blocks are separated by one or more blank lines (empty or only spaces), with no header lines; a repeated chorus is written again where it is sung (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6)
    - lines: ["Love incarnate, Love divine", "..."]
rules:
  - Read as UTF-8; tolerate a byte-order mark and CRLF line ends (FR7.10).
  - A malformed file is skipped and reported; every valid hymn still loads.
  - A file whose schemaVersion is higher than the app knows is skipped and reported like a malformed one (skipped, and tooNew); it never replaces a readable cached copy of that hymn, and the rest load (Changed 2026-12-06, per-file refresh kept).
  - The id is derived from the title; a number is added when the id exists (love-incarnate-2); clashes are checked case-insensitively (FR7.6).
  - The save message reads "Update hymn: <title> (by <name>)" (FR7.3).
  - Front-matter keys this app does not know are kept as read and written back unchanged on Save for everyone, so an older app never drops a field a newer app added. A save, new or rewrite, writes the lowest schemaVersion that can hold the content: 1 for every v1 hymn, and higher only when the hymn holds a field an older app would get wrong (FR7.9; added 2026-12-05, review A-02; changed 2026-12-05, verification P-2: one rule with the Versioning policy).
  - A save sends the SHA the local edit was based on (LocalHymnEdit.basedOnSha), never the SHA of the newest cached copy (ShareHymn and the hymn-write port U5 adds; FR7.4; added 2026-12-05, review A-01). Each SHA is the file's Git blob SHA, which Hymn carries from the listing and the cache marker's per-file SHA index (Changed 2026-12-06, per-file refresh kept). basedOnSha moves forward only when the user chooses Use my text on the newer version after seeing that version (ShareHymn.useMyTextOnNewer; changed 2026-12-05, verification P-1). A delete with no local edit sends the SHA of the version the row showed when the user confirmed (P-1b).
  - Files proposed by the one-time migration (HymnMigrator, U5) use this same format. The blocks are written in sung order, separated by a blank line, and a block sung again is written out again (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6); lyrics keep repeat marks such as "(x2)" as written. The title never carries a slide counter "(n/N)"; the counter is added when slides are made (FR6.4) (FR8.4; added 2026-12-04).
```

## C7. Configuration files (shared with the developer; U2 reads)

```yaml
# shared-schema: config/ in the shared library. Each file has schemaVersion. Read-only in the app (FR13.3).
config:
  app.yaml:
    schemaVersion: 1
    templates:                 # a list, so a Chinese template can be added later (FR13.6)
      - id: "1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E"
        language: en
        presentationId: "1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E"
    pptName: "Sunday Worship {date}"   # required: the name of each PPT made; every {date} is the service date as yyyy-MM-dd; missing or blank stops Make slides with the missing-setting message (FR12.9) (Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27)
  slide-types.yaml:
    schemaVersion: 1
    types:                     # "+ Add slide" is built from this list (FR3.5)
      - key: opening-passage   # the identity of the type: presets and the service file store this key
        name: "Opening Passage"   # required on every type: the name the app shows in the slide list and "+ Add slide"; a type without one is not offered, and its rows are a Problem at Make slides with the missing-setting message (Added 2026-12-24, u4-service-builder functional-design, Q10 A)
        tag: "autoppt:opening-passage"   # a property of the type; several types may share one layout tag
        layoutKind: passage    # passage | reference-passage | sermon | hymn | text-blocks | quote | header | static | schedule | title-only (reference-passage added 2026-12-08, u3-layout functional-design; sermon added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        editor: passage        # passage | reference-passage | sermon | hymn | text-blocks | catechism | quote | schedule | header | title-only (sermon added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: a title, a speaker and a passage, no date; it replaces sermon-header, and the app knows the Sermon Header slide by this editor, not by its tag. catechism added 2026-12-24, u4-service-builder functional-design, Q13: one title and one body, no items, laid out as text-blocks)
        defaultTitle: null
      - key: call-to-worship   # a reference-titled passage type, layoutKind and editor reference-passage; the reference-titled-passage type is removed (Changed 2026-12-24, u4-service-builder functional-design, Q11 A)
        name: "Call to Worship"
        tag: "autoppt:title-text 4"   # Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3
        layoutKind: reference-passage
        editor: reference-passage
        defaultTitle: null
        titleMaxLength: 50     # Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9
        titleSmallScale: 0.8
      - key: sermon            # one type for the Sermon Header slide and the sermon's passage slides; it replaces sermon-header and sermon-passage (Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
        name: "Sermon"
        tag: "autoppt:title-text 13"       # the Sermon Header slide: the sermon title in {Title}, the speaker in {Text}, no date
        passageTag: "autoppt:title-text 4" # required on a type whose editor is sermon and nowhere else: the passage slides, each chapter titled with its reference, no reference line; an empty passage field makes none
        layoutKind: sermon
        editor: sermon
        titleMaxLength: 120    # the sermon title, written at the template size on as many lines as it needs
        titleSmallScale: 0.8   # used only by the passage slides' reference titles; the sermon title is never made smaller
      - key: supplications     # a text-blocks type (Added 2026-12-24, u4-service-builder functional-design, Q9 A: example)
        name: "Supplications"
        tag: "autoppt:title-text 2"
        layoutKind: text-blocks
        editor: text-blocks
        defaultTitle: "Supplications"
        titleMaxLength: 50     # Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9
        titleSmallScale: 0.8
        numberedItems: true    # required on every type whose editor is text-blocks and nowhere else: true when the app numbers the items 1, 2, 3 itself (Supplications), false otherwise (Announcements); the Catechism, editor catechism, has none (Added 2026-12-24, u4-service-builder functional-design, Q9 A and Q13)
      - key: bible-passage     # a type with a {Title} (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13: example added)
        name: "Bible Passage"
        tag: "autoppt:title-text 2"
        layoutKind: passage
        editor: passage
        defaultTitle: null
        titleMaxLength: 50     # required on every type with a {Title}; 50 on every type but sermon (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9)
        titleSmallScale: 0.8   # required on every type whose title is measured: above 0, at most 1
      - key: lords-prayer      # a static type that spans several template slides
        name: "Lord's Prayer"
        tags: ["autoppt:static lords-prayer 1", "autoppt:static lords-prayer 2"]   # ordered; used instead of tag
        layoutKind: static
        editor: null
  presets/normal.yaml: { schemaVersion: 1, rows: [ { type: "opening-passage" }, { type: "call-to-worship" } ] }   # the only preset: the default slide list (FR3.3); a reference-passage row has no title of its own, and its type's name labels it in the slide list (Changed 2026-12-24, u4-service-builder functional-design, Q11 A)
  layout.yaml:
    schemaVersion: 1
    verseGap: 0                # set by spike S1; passages only (gap between verses and above the reference line) (Changed 2026-12-12, u3-layout functional-design, u3-layout Q41 A)
    blockGap: 12               # required for the hymn type: gap between hymn blocks (Changed 2026-12-12, u3-layout functional-design, u3-layout Q41 A)
    paragraphGap: 12           # required for text-block and quote types: gap between paragraphs and above the source line (Changed 2026-12-12, u3-layout functional-design, u3-layout Q41 A)
    hymnSplitFrom: 0.4         # required for the hymn type: a too-wide lyric line splits at punctuation from this fraction of its length (Changed 2026-12-12, u3-layout functional-design, u3-layout Q40 A)
    hymnSplitTo: 0.8           # required for the hymn type: to this fraction (Changed 2026-12-12, u3-layout functional-design, u3-layout Q40 A)
    safetyMargin: 0            # set by spike S1; taken off the box height; required for the passage, reference-passage, sermon, hymn, text-blocks and quote types, whose body text is paged, no fallback (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C; sermon added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: its passage slides)
    sideInset: 7.2             # required for those paged types and for every type whose title is measured (every type that has titleSmallScale), no fallback (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3) (Changed 2026-12-12, u3-layout functional-design, u3-layout Q38 C; was optional with 7.2 when absent; Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C): points taken off EACH side of the box width for Google Slides' inner text padding (spike S1)
    emptyRoleText: "N/A"     # required for the schedule type, no fallback (Changed 2026-12-12, u3-layout functional-design, u3-layout Q38 C)
    referenceRightIndent: 18   # required for passage and quote types, no fallback (Changed 2026-12-12, u3-layout functional-design, u3-layout Q38 C; was 18 when absent): the reference line's and the Spiritual Wisdom source line's distance from the right edge, written as their indentEnd
    verseNumberScale: 0.65     # required for passage types, no fallback (Added 2026-12-19, u3-layout code-generation, Step 15 Q20): the width of a raised verse number as a fraction of its width at the body size (above 0, at most 1); the verse start is max(verseTextStart, the widest verse number times this, plus one normal space)
    verseTextStart: 0          # required for passage types, no fallback (Changed 2026-12-12, u3-layout functional-design, u3-layout Q38 C): points from the inside of the box padding to the first word of each verse; the app uses the larger of this and the row's widest raised verse number plus one normal space
    # no small title size here: each slide type sets its own titleSmallScale in slide-types.yaml (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13; titleSmallSize removed)
    # slide-types.yaml: each type with a {Title} must set titleMaxLength (the hymn counter is not counted; sermon uses 120), and each type whose title is measured (every type with a {Title}; on the sermon type only its passage slides' reference titles are measured, never the sermon title) must set titleSmallScale (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3), a number above 0 and at most 1 (0.8 to start): a 2-line title is written at the {Title} box's own template size times it, rounded down to a whole point (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13); a U3 build checks it, with every other setting the service's slide types need, at Make slides; a missing one makes no slides and shows "A setting is missing from the shared library. Ask the developer." (u3-layout Q37, Q38 C, Q39) (Changed 2026-12-12, u3-layout functional-design, u3-layout Q32 A, Q35 A)
    sourceIndent: 0            # kept (Changed 2026-12-09, u3-layout functional-design): U3 and later builds ignore it, but the U2 build fails to load layout.yaml without it, so AutoPPTData keeps it until every user runs a U3 build
    # A missing layout.yaml or fonts.yaml value no longer fails the load; MakeSlidesRun reports it at Make slides through U3's settings check (Changed 2026-12-12, u3-layout functional-design, u3-layout Q47)
  fonts.yaml:
    schemaVersion: 1
    fonts:                     # every font used in a placeholder box needs an entry (FR13.4)
      "Century Gothic": "TeX Gyre Adventor"
    metrics:                   # per font named under fonts, no fallback (Changed 2026-12-12, u3-layout functional-design, u3-layout Q38 C; was optional): lineHeight is required for the paged types (passage, reference-passage, sermon, hymn, text-blocks, quote); widthScale for those and for every type whose title is measured (every type that has titleSmallScale) (Changed 2026-12-19, u3-layout code-generation, Step 3 Q1 C; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3)
      "Century Gothic": { lineHeight: 1.23, widthScale: 1.0 }   # lineHeight: line height as a multiple of the font size, replaces the measurement font's own; widthScale: multiplies measured widths; each above 0 and at most 5; provisional until spike S1
rules:
  - Every defaultTitle in slide-types.yaml and every title in presets/normal.yaml is written in title case ("Monthly Scripture", "Spiritual Wisdom and Profound Sayings"); the editors show it so, and the slides show every title in capitals (FR4.5). Text with no upper case, such as 本月金句, is unchanged. sunday-service-header has defaultTitle "Sunday Service" and worship-header has defaultTitle "Worship" (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).
  - The slide-type key is the identity of a type. Keys are unique in slide-types.yaml. A preset row and a service-file row name a type by its key; the tag (or the ordered tags list) is a property of the type, and several types may share one layout tag. Changed at U2's Functional Design (review R-13, the developer's decision; a U2-owned change).
  - A preset row whose key is not in slide-types.yaml is skipped and reported, and the rest of the preset loads.
  - presets/normal.yaml is the only preset and the default slide list for every new service; the app offers no preset choice, and it does not read any other file in presets/. The presets/ folder stays so a later Chinese template can have its own list (FR3.3, FR13.6). There is no presets/holy-communion.yaml; the Holy Communion slides are the static type holy-communion, added with "+ Add slide". Changed 2026-12-04 (the developer's decision).
  - A too-new or unreadable config/ file never replaces a readable cached copy of it; it is listed in the refresh or full-download result (skipped, and tooNew for a too-new file), and a tooNew that is not empty makes the app say a newer version is needed. A too-new or unreadable app.yaml or slide-types.yaml with no readable cached copy blocks the configuration (NeedsAppUpdate): the update-required screen (C1; S8 dropped) (Changed 2026-12-06, per-file refresh kept).
  - A font in a placeholder box with no entry in fonts.yaml is an error that Check template reports; fonts in fixed static text are not checked.
```

## C8. The setup file and `secrets.json` (U2)

```yaml
# shared-schema: the setup file the developer hands over, and the secrets file the app saves.
setup-file:
  schemaVersion: 1
  googleClientId: string
  googleClientSecret: string
  esvKey: string
  libraryToken: string          # shown to people only as "setup file"; never as the word token
  libraryRepository: string
secrets-file:                   # secrets.json in the OS app-data folder; only SecretStore writes it. No schemaVersion (Changed 2026-12-06, simplification)
  googleClientId: string
  googleClientSecret: string
  esvKey: string
  libraryToken: string
  libraryRepository: string
  googleRefreshToken: string    # added by GoogleAuth through SecretStore
rules:
  - SecretStore is the only writer: write a temporary file, then rename. macOS file mode 0600 in a 0700 folder. Windows: the file is made normally under %APPDATA%\AutoPPT and keeps the profile's inherited permissions; accepted risk: Windows administrators and SYSTEM keep their normal access (Changed 2026-12-06, simplification).
  - A rewrite keeps every key it does not know, unchanged (versioning policy; added 2026-12-05, review A-02). It is written with no schemaVersion; an older file that still holds the field reads normally, because unknown fields are ignored (Changed 2026-12-06, simplification).
  - secrets.json is loaded right after the single-copy lock and the temporary-file clean-up, before any call that uses a key, and every value is registered as it is loaded so the log file's converter replaces it with [removed] (functional-spec W1; changed 2026-12-05, review S-07; Changed 2026-12-06, simplification).
  - A setup file with a higher schemaVersion is refused with the update message (NeedsAppUpdate) (Changed 2026-12-06, S8 dropped).
  - Removed (Changed 2026-12-06, simplification): the rule that a too-new secrets.json is never overwritten and that every SecretStore mutation then fails. secrets.json has no schemaVersion; a missing or unreadable file may be replaced.
  - Every secret value is registered before it is used, and the log converter replaces each known secret value with [removed]. No secret reaches the log or the support details (Changed 2026-12-06, simplification).
```

## C9. The service file and the settings file (`core`; app-data folder)

```yaml
# shared-schema: local files, never shared. Written by temporary file and rename. A full disk keeps the previous good file (NFR11).
service-file:                   # owner: U4 (ServiceStore). No schemaVersion (Changed 2026-12-06, simplification)
  serviceDate: date               # no preset field: removed 2026-12-04 before the file shipped
  rows:
    - id: string
      type: string              # a slide-type key (the identity of the type, C7); not a tag
      settings: object          # hymn id plus local edits, reference, text blocks, quote and source, schedule names, or a title
settings-file:                  # owner: U2 holds the name, U4 adds the rest (UserSettings). No schemaVersion (Changed 2026-12-06, simplification)
  userName: string
  theme: light | dark
  deleteLastWeeks: boolean      # on by default
  windowBounds: { x: int, y: int, width: int, height: int }
  # no nameSuggestions: the schedule name suggestions are removed (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8)
rules:
  - A nameSuggestions key written by an earlier build is a key this app does not know, so it is kept unchanged by the rule below and not used (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).
  - Neither file carries a schemaVersion, and there is no too-new rule. An older file that still holds the field reads normally, because unknown fields are ignored (Changed 2026-12-06, simplification).
  - A rewrite keeps every key it does not know, unchanged (versioning policy; added 2026-12-05, review A-02). It is written with no schemaVersion (Changed 2026-12-06, simplification).
  - In the service file, a value of the wrong type under a key the app knows (a non-text entry in items or names, a non-text hymnCopy line, settings that are not an object) is dropped on load and logged with the row's place and the key, never the value, so the next save writes the row without it. The app is the file's only writer (Changed 2026-12-26, u4-service-builder code-generation, review-02).
  - macOS: folder 0700, files 0600. Windows: made normally under %APPDATA%\AutoPPT with the profile's inherited permissions (Added 2026-12-06, simplification).
  - A hymn row's local edit carries basedOnSha, the SHA of the shared version it was edited from; Save for everyone sends it (C6, FR7.4; added 2026-12-05, review A-01).
  - The service file does not remember half-built copies: a half-built copy is found again in Drive by leftoversInProgress (changed 2026-12-05, review A-09).
  - A local disk-full is handled inside ServiceStore and never crosses a port.
```

## C10. The template contract (U2 reads, U6 checks)

The template (Google Slides v3, id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E`, 34 slides) is edited by hand by the developer. The tags are not in its speaker notes yet. `slide-types.yaml` holds this list, and `Check template` tests it (Q8; FR13.1, FR13.2, FR13.4).

| Slides | Purpose | Tag | Required placeholders |
|---|---|---|---|
| 0 | Opening Passage | `autoppt:opening-passage` | `{Text}` (28 pt, left). No title. The reference is the last paragraph of `{Text}`. |
| 1 to 5, 13 | Title plus text layouts: `1` the headers; `2` Bible passages, Monthly Scripture (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5), the Bible Verse Memorization passages, Chinese Monthly Scripture, announcements, supplications, catechism and Spiritual Wisdom; `3` a dynamic Apostles' Creed layout that no slide type uses, because the static creed is used; `4` the reference-titled passages: Call to Worship and the Sermon's passage slides (the sermon type's `passageTag`); `5` Prayer of Confession only; `13` the Sermon Header slide only (the sermon type's `tag`) (Changed 2026-12-19, u3-layout code-generation, Step 15 Q18 and Q19; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3: catechism moved to `2`, Call to Worship and the Sermon's passage slides to `4`) | `autoppt:title-text <layout>`: the words `autoppt:title-text`, a space, and a layout name, one tag for each layout | `{Title}`, `{Text}` |
| 6 to 12, 15, 16 | Static slides (Lord's Prayer, Holy Communion, Apostles' Creed, Doxology, Benediction) | `autoppt:static <name>`: the words `autoppt:static`, a space, and a name | none |
| 14 | Offering: a title and a passage box | `autoppt:offering` | `{Title}`, `{Text}` (Changed 2026-12-26, u6-template-check functional-design: was `{Text}` only, with a fixed "OFFERING" heading; the developer's updated template has a `{Title}` on this slide since 2026-12-08, and `slide-types.yaml` and the settings check already follow it) |
| 17 | Next Week's Schedule table | `autoppt:schedule` | `{Date}` and the role placeholders |
| 18 to 33 | Hymn backgrounds | `autoppt:hymn-background` | `{Title}`, `{Text}`, styled like the title plus text layouts |

Rules for the template contract:

- **Tags** are unique, except `autoppt:hymn-background`, which marks a pool (FR13.1). One spelling is used everywhere: `autoppt:<kind>` or `autoppt:<kind> <name>`, with one space before the name.
- **A hymn background is identified by its index within the pool** (0 to 15 for slides 18 to 33), in template order. `TemplateReader` lists them with their slide object ids in `TemplateInfo.hymnBackgrounds`, and `PlannedSlide.backgroundIndex` names the chosen one (C4, R-06).
- **Placeholders:** each tagged slide has the placeholders its layout kind needs. There is no `{Reference}` placeholder (FR13.2).
- **Schedule roles are read from the template's schedule table** and are not a closed list (FR10.1). Today's names (the left-column text of slide 17) are only the current example. A new role in the template becomes a new field in the Schedule editor with no code change. Each role is read with its label and its placeholder key (`ScheduleRole`, C5).
- **Measurement fonts:** every font used in a placeholder box needs a measurement font in `fonts.yaml`, and a font without one is an error. Fonts in fixed static text are never measured and are not checked (FR13.4; NFR15).
- **Notes:** the app clears the speaker notes of every slide in the copy once, right after the copy (`TemplateCopyPort.clearNotes`), so every duplicate starts with empty notes and tags never reach Presenter View. The tags were already read from the template. The Chinese Monthly Scripture reminder (U3/U4) is written in a later call after reading that slide's `speakerNotesObjectId` (FR12.2; changed 2026-12-05, reviews S-10 and A-03).
- **Sharing of template versions:** every template version lives in one Drive folder shared as Viewer with every operator, and each version keeps "Viewers and commenters can see the option to download, print, and copy" on (`copyRequiresWriterPermission=false`). A Drive copy does not carry the original's sharing, only what it inherits from its folder, so a template edited on a copy outside that folder would stop every operator's run (FR13.5; added 2026-12-05, review A-06).
- **Marker on made slides:** the copy carries a Drive app property with key `autoppt`. At copy time its value is `in-progress`, and only after a run whose every row was attempted does the app set the value to `slides` (the app marker). A stopped run's copy stays `in-progress`, so it is never taken for last week's file (R-05, FR12.5). The design document names the value `deck`; this contract uses `slides` to follow the wording rule. See Assumptions.

## C11. Third-party calls the app depends on (U2 pins the tables; each Unit that implements a port keeps its table true)

Each row states what we send, what we read, how an error maps to a failure kind (by response reason or body, not by status alone), and what the user sees (C2). A fake must behave as the row says. Sources are the providers' own documentation. The timeouts are the ordinary ones in C1. In every table a network error is `ConnectionLost`, a timeout is `TimedOut`, a 429 is `RateLimited` (with the service's wait hint when it sent one), a 5xx is `ServerBusy`, and an answer that cannot be read is `Malformed`. (Changed 2026-12-06, S8 dropped: every error mapping uses the 14 kinds of C2; reply-size caps stay removed.)

### ESV passage text service (`esv`; source: api.esv.org)

| Call | We send | We read | Error mapping | Caller's action |
|---|---|---|---|---|
| Passage text | `GET /v3/passage/text/` with the header `Authorization: Token <key>`, `q=<one piece of the field>`, headings, footnotes, passage references, short copyright and Selahs off, verse numbers on, `indent-poetry` off, `line-length=0` | `passage_meta[].canonical` (the reference line) and the passage text | An empty `passages` list, a reply with no passage text, a 404, or a 400 whose body says the reference was not understood is `NotFound`. A reply saying the query is over 500 verses or half a book, a whole book asked for by name, or a reply that holds less than the parsed range is `TooLarge`. 401 or 403 is `KeyRejected`. 429 is `RateLimited` with the `Retry-After` or throttle-message wait. 5xx is `ServerBusy`. A reply that cannot be read is `Malformed`. Any other status is `Unexpected`. (Changed 2026-12-06, S8 dropped) | As C2 says for `BibleSource.passage`: each kind gives its own row message, and no PPT is made; `ConnectionLost` stops the run. ESV calls are not retried. (Changed 2026-12-06, S8 dropped) |
| Key check (a candidate key) | One inexpensive passage request with the candidate key | Any 200 | 401 or 403 is `KeyRejected` (Changed 2026-12-06, S8 dropped) | Names the failing part in the wizard (FR2.4) |

Pinned limits (FR5.11): 500 verses per query or half a book, 5,000 queries a day, 1,000 an hour, 60 a minute. Passage text is kept in memory for the session only and never stored.

### Google sign-in (`google`; source: Google OAuth documentation)

| Call | We send | We read | Error mapping | Caller's action |
|---|---|---|---|---|
| Sign in | Opens the system browser; a loopback redirect on `127.0.0.1`; scopes `presentations` and `drive` | An authorization code, then from the token endpoint an access token, a refresh token and the granted `scope` | A deleted, disabled or invalid client, or a redirect mismatch, is shown by Google as an error page in the browser and never reaches the loopback (RFC 6749 §4.1.2.1), so the wait ends by the user's **Cancel**, by `access_denied`, or after 5 minutes, all as the result `CANCELLED`. At the token endpoint (the code exchange), `invalid_client`, `unauthorized_client` and `deleted_client` are `KeyRejected`. Google sends these with a 401, and the standard transport does not pass a 401's body on, so any 401 from the token endpoint is `KeyRejected`, logged with the code `…_401`; RFC 6749 §5.2 uses 401 there only for a client that fails to authenticate (Changed 2026-12-06, standard HTTP transports). When the granted `scope` lacks `presentations` or `drive`, nothing is saved and the result is `MISSING_ACCESS`. (Changed 2026-12-06, S8 dropped) | `KeyRejected`: "This setup file doesn't work with Google sign-in. Ask the developer for a new setup file." (FR2.7). `CANCELLED`: stay on the sign-in step; after an opened browser, one line "If Google showed an error, ask the developer for a new setup file." `MISSING_ACCESS`: "Please allow all the requested access and sign in again." (Changed 2026-12-05, reviews S-01 and S-02.) |
| Refresh the access token | The refresh token | A new access token | `invalid_grant` (revoked, expired or signed out) is `SignInExpired`. `invalid_client`, `unauthorized_client` and `deleted_client`, and any 401 (whose body the standard transport does not pass on), are `KeyRejected`. A 429 is `RateLimited` and a 5xx `ServerBusy`. A network failure is `ConnectionLost` and a timeout `TimedOut`. (Changed 2026-12-06, S8 dropped) | `SignInExpired`: a run stops and asks the user to sign in again (FR15.5). `KeyRejected`: "Ask the developer for a new setup file." (S-01) |
| Any Drive or Slides call | | | A 403 whose reason is insufficient scope (`ACCESS_TOKEN_SCOPE_INSUFFICIENT`, `insufficientPermissions`) is `SignInExpired`, checked before the template-not-shared mapping below (added 2026-12-05, S-02). 401 is `SignInExpired`. (Changed 2026-12-06, S8 dropped) | Sign in again and allow all access |

### Google Drive (`google`; source: Drive API documentation)

| Call | We send | We read | Error mapping | Caller's action |
|---|---|---|---|---|
| Copy the template | `files.copy` of the template id, setting the copy's name to app.yaml's `pptName` with the service date (FR12.9; Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27) and the app property `autoppt` to `in-progress` on the copy | The new file id and link | 403 (other than insufficient scope, storage or a rate limit) is `AccessDenied` and 404 is `NotFound`. 403 with reason `storageQuotaExceeded` is `DriveFull`. 403 with reason `rateLimitExceeded` or `userRateLimitExceeded`, and 429, are `RateLimited`; 5xx is `ServerBusy`. (Changed 2026-12-06, S8 dropped) | A failed copy STOPS the run (FR12.3). `AccessDenied` and `NotFound` give the share-the-template message (FR12.6). `DriveFull` shows "Your Google Drive is full". The copy is never retried, so a rate limit, a 5xx or a timeout also stops the run, with "Couldn't make a copy of the slide template. Try Make slides again." (R-13). (Changed 2026-12-06, S8 dropped) |
| Mark finished | `files.update` setting the app property `autoppt` to `slides` | Confirmation | As above | Failure stops the run's finish and is reported; the copy stays `in-progress` and is not taken for last week's file |
| Viewers may copy (U6) | `files.get` of the template id with `fields=copyRequiresWriterPermission` and `supportsAllDrives=true`, as the access check sends it | `copyRequiresWriterPermission`; missing counts as false (Drive's default) | As above | Check template only: a template viewers may not copy is a problem in the report; a failure ends the check as a template that cannot be read (Added 2026-12-26, u6-template-check functional-design) |
| Find last week's (U4) | `files.list` for files owned by the user with the app property `autoppt` equal to `slides`, `orderBy=createdTime desc` (changed 2026-12-05, A-10: `modifiedTime` would pick a PPT someone edited later), excluding the one just made | File ids and names | As above | A failure never changes the outcome of a finished run; the summary says last week's slides were not moved |
| Find leftovers (U4) | `files.list` for files owned by the user with the app property `autoppt` equal to `in-progress`, excluding the one just made | File ids and names | As above | Each file is moved to the Trash by id at the end of a FINISHED run. A failure is a notice and changes nothing else (R-13). |
| Move to Trash (U4) | `files.update` setting `trashed` on one file id | Confirmation | As above. 404 means already gone and counts as success. | A failure never changes the outcome of a finished run. A leftover that cannot be trashed stays marked in progress and is found again by "Find leftovers" at the end of the next FINISHED run; no id is remembered locally (FR12.5; changed 2026-12-05, A-09). |

### Google Slides (`google`; source: Slides API documentation)

| Call | We send | We read | Error mapping | Caller's action |
|---|---|---|---|---|
| Read the template | `presentations.get` | Slides, speaker notes, placeholders and fonts in placeholder boxes | 403 is `AccessDenied` and 404 is `NotFound`; a template that does not allow copying is `AccessDenied` (Changed 2026-12-06, S8 dropped) | Template message (FR12.6) |
| Clear the notes | Right after the copy: one `batchUpdate` with `deleteText` (type `ALL`) on the notes body shape (`speakerNotesObjectId`) of every slide in the copy that has notes text | The reply | As for "Write one row" | Retried once by `RetryOnce` on `RateLimited` or `ServerBusy`; a failure that remains stops the run with the copy left in progress (added 2026-12-05, S-10, A-03; Changed 2026-12-06, simplification) |
| Write one row | One `batchUpdate` for the whole row: `duplicateObject` of the tagged slide with `objectIds` mapping the slide **and every page element on it, including the children of groups** (changed 2026-12-05, verification of S-10) to ids derived from the source element id, the row id and the slide index (5 to 50 characters, pattern `[a-zA-Z0-9_][a-zA-Z0-9_-:]*`; a longer source id is shortened by a stable hash); then `replaceAllText` for each placeholder with `pageObjectIds` set to the row's new slides only, so the template slide keeps its placeholders; then text style and paragraph style requests naming the derived shape ids. A batchUpdate is applied entirely or not at all. | The reply for each request | A Slides quota 429 is `RateLimited` and 5xx is `ServerBusy`. 401 is `SignInExpired`. A 400 saying an object id is not unique is `Unexpected` with a code ending `_400_ID_NOT_UNIQUE`; any other 400 is `Unexpected`. (Changed 2026-12-06, S8 dropped) | Retried once by `RetryOnce` on `RateLimited` or `ServerBusy`, after the hint capped at 5 s, or 2 s without one. No pacing, no re-read before the retry, no duplicate-ID recovery. A second failure stops the run and moves the copy to the Trash (FR12.8; all or nothing). Spike S2 proves one full row batch (duplicate with mapped child ids, scoped replace, text and paragraph styles) against the real template. (Changed 2026-12-05, S-10, A-03; Changed 2026-12-06, simplification.) |
| Finish | One `batchUpdate`: one `updateSlidesPosition` request per written slide, in row order, each moving one slide to `insertionIndex` i (a request with several slides must list them in their current order, so one slide per request); then `deleteObject` for each original template slide | Confirmation | As above | A failure stops the run (FR12.3) (changed 2026-12-05, A-03) |

### Shared library file service (`library`; source: the file service's contents documentation)

| Call | We send | We read | Error mapping | Caller's action |
|---|---|---|---|---|
| List the library (refresh and full download) | The latest commit of `main` (`GET /repos/{owner}/{repo}/commits/main`), then that commit's tree (`GET /repos/{owner}/{repo}/git/trees/{tree sha}?recursive=1`), so the listing and a full download come from one snapshot. (Changed 2026-12-06, per-file refresh kept.) | The commit SHA, and each file's path and blob SHA. Only `hymns/<id>.md` and the YAML files under `config/` are kept; the refresh compares them with the per-file SHA index in the cache marker `library/complete.json` (C1). (Changed 2026-12-06, per-file refresh kept.) | 401, a 404 on the listing, and a 403 saying the token cannot reach the repository are `KeyRejected`. A 403 with rate-limit headers and a 429 are `RateLimited`, with `x-ratelimit-reset` or `Retry-After` as the wait hint where given; 5xx is `ServerBusy`. A reply that cannot be read is `Malformed`. (Changed 2026-12-06, S8 dropped) | As C2 says for the library at start-up: with a complete cache, the app opens with it and "Couldn't check for hymn updates" (`KeyRejected`: "Ask the developer for a new setup file."); with no complete cache, the "library not available" screen with Try again (FR1.4). Not retried. (Changed 2026-12-06, per-file refresh kept.) |
| Read a file (refresh only) | The file's blob by SHA (`GET /repos/{owner}/{repo}/git/blobs/{sha}`), only for files whose SHA changed, at most 20 per refresh, up to 4 at a time, into `library/.staging/`; staged files that already have the listed SHA are reused. (Changed 2026-12-06, per-file refresh kept.) | The file content | A 404 for one blob while the listing works skips that file. A file that cannot be read (`Malformed`) or is too new (`NeedsAppUpdate`) is skipped and reported in `skipped` (S8 dropped). Others as for the listing. (Changed 2026-12-06, per-file refresh kept.) | A skipped hymn is reported and the rest load; a readable cached copy stays. More than 20 changed files: no blob is read and the result says `fullDownloadNeeded`, so the caller runs the full download (S-04). (Changed 2026-12-06, per-file refresh kept.) |
| Full download (the first start in wizard step 4, a start with no complete cache, a refresh that returned `fullDownloadNeeded`, and Try again on the library-not-available screen) | `GET /repos/{owner}/{repo}/tarball/{commit sha}` with the token, where the commit SHA is the one just listed. GitHub answers with a redirect; the app follows it **by hand, only to `codeload.github.com`, without the `Authorization` header**. The link is temporary (5 minutes for a private repository). (Changed 2026-12-06, per-file refresh kept.) | The repository archive, read with Apache Commons Compress (`TarArchiveInputStream` over `GZIPInputStream`). The archive's single top-level folder (`<owner>-<repo>-<sha>/`) is stripped; only regular files under `config/` and `hymns/` are kept; links and every other entry are skipped; each destination must resolve inside `library/.staging/`. Then the swap with the new marker (C1). The first download shows a progress bar by bytes read. (Changed 2026-12-06, per-file refresh kept.) | 401, a 404 on the archive, and a 403 saying the token cannot reach the repository are `KeyRejected`. A 403 with rate-limit headers and a 429 are `RateLimited` with the hint where given; 5xx is `ServerBusy`. A redirect to any other host is `Unexpected` and is not followed. An archive that cannot be read, or one with a second top-level folder, is `Malformed`. A blocking too-new or unreadable configuration is `NeedsAppUpdate`. A timeout is `TimedOut`. (Changed 2026-12-06, S8 dropped) | As C2 says: with no complete cache, the "library not available" screen with the message for the kind and Try again, or the update-required screen for `NeedsAppUpdate`; over a complete cache (S1d), the app opens with the cache and "Couldn't check for hymn updates". Not retried. (Changed 2026-12-06, per-file refresh kept.) |
| Write or add a hymn (U5) | A contents write with the SHA the edit was based on, the Git blob SHA that `Hymn.sha` carried (none for a new hymn), and a message naming the hymn and the user (Changed 2026-12-06, per-file refresh kept) | The new SHA | 409 is `Conflict`. Every 422 on an add is `Conflict` (Changed 2026-12-30, U5 Code Generation Step 11). 401 and a 403 saying the token cannot access the resource are `KeyRejected`. 403 with rate-limit headers and 429 are `RateLimited`; 5xx is `ServerBusy`. (Changed 2026-12-06, S8 dropped) | `Conflict`: "Someone else saved this hymn first…" (FR7.4). `KeyRejected`: "Ask the developer for a new setup file." U5 decides how the cache shows the new version. (Changed 2026-12-06, simplification.) |
| Delete a hymn (U5) | A contents delete with the SHA `ShareHymn` chose: the edit's `basedOnSha`, or the version the row showed when the user confirmed (changed 2026-12-05, P-1b) | Confirmation | 409 is `Conflict`. 404 means already gone. Others as above. (Changed 2026-12-06, S8 dropped) | Its own refusal message (C2; FR7.7) |
| Key check (a candidate token and repository) | One inexpensive request for the repository with the candidate values | Any 200 | 401, 404, and 403 saying the token cannot access the resource are `KeyRejected` (Changed 2026-12-06, S8 dropped) | Names the failing part in the wizard (FR2.4) |

### Update check and connectivity (`library`, `google`)

| Call | We send | We read | Error mapping | Caller's action |
|---|---|---|---|---|
| Latest release | One unauthenticated request to the public latest-release endpoint of the app's repository | The version and the download links | Any failure, including a timeout, is ignored. (Changed 2026-12-06, simplification.) | Silent (FR16.5). Only a published release counts, and newer means a higher major.minor.patch (FR16.3). |
| Connectivity | One HTTPS request to a Google endpoint | Any answer | No answer, a captive portal or a blocked network is "not connected". | `ConnectionMonitor` re-checks every 5 s (FR1.2, FR1.3) |

## Sources

- [Q1] The documents' answers: no public API, the ten ports, the hymn file, the library layout, file versioning, the setup file, the template tags, first-save-wins, and the retry rule.
- [Q2] Each contract is a fenced block: `java` for ports and types, `yaml` for data files.
- [Q3] The Unit that first builds a contract owns it. U2 owns every port signature and the closed `SlidePlan` shape.
- [Q4] A whole-number `schemaVersion`, with the too-new rules. Narrowed on 2026-12-06 to the shared files and the setup file (Changed 2026-12-06, simplification).
- [Q5] The failure kinds, with the 409 and 422 rules and the wait hint. The planned five-kind collapse was dropped on 2026-12-06; the 14 kinds stay (Changed 2026-12-06, S8 dropped).
- [Q6] Blocking calls and the `RunListener`. A timeout keeps its own kind, `TimedOut` (Changed 2026-12-06, S8 dropped).
- [simplification] The approved simplification of 2026-12-06 (HLD D27: all users are trusted and the app is not performance sensitive). Its decisions win over earlier answers where they differ (Changed 2026-12-06, simplification).
- [Q7] The third-party call tables with reason-based error mapping and the caller's action.
- [Q8] The template tags, schedule roles read from the template, and the measurement-font rule.
- [scope] Requirement ids come from requirements.md; component and port names from components.md. The fixes for R-01 to R-12 of the first review are the developer's confirmed change request.

## Assumptions & Open Questions

- [assumption] The timeouts are plain working values: connect 10 s; 5 s for the probe (FR1.2); the update check's short limit is the same as the other start-up network calls, with no number of its own (FR16.3; Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit); 10 s for an ESV call and the key check; 5 s for the library token check; a 30 s read timeout for Google calls; 5 minutes for every other library request (commit, listing, each file, archive); and 5 minutes of waiting on the user for sign-in. They exist only so a dead connection does not wait forever, and Construction may change them. (Changed 2026-12-06, per-file refresh kept.)
- [assumption] `copyTemplate` is never retried (developer's decision, R-13). FR12.8's one retry is about making a row, and a copy has no row (Changed 2026-12-06, simplification). So a rate limit or a 5xx on the copy stops the run, and the operator presses Make slides again. The orphan-copy cleanup at the end of every FINISHED run covers a copy that a lost reply left behind. A FINISHED run is one where every row was attempted and `markFinished` succeeded.
- [assumption] Reload all hymns (U5) uses the same archive download and the same timeouts as `LibrarySyncPort.firstDownload`; U5 adds its port methods, and the hymn-write bookkeeping, when it builds them (Changed 2026-12-06, per-file refresh kept).
- [assumption] The port method names and types are working names that Functional Design and Construction refine. A change to a signature is a U2 change (ownership rules).
- [assumption] The Drive app property is key `autoppt`, value `in-progress` while a copy is being built and `slides` once a run has finished. The design document used the value `deck`; this contract uses `slides` to follow the wording rule. No release has shipped, so no existing file is affected.
- [assumption] A Drive app property is visible only to the OAuth client ID that wrote it (Drive documentation). So the marker is tied to the Google client in the setup file, not to the app alone: a new setup file with a different client ID would stop the app finding slides made under the old one, and last week's file would not be moved. The developer asked for this to be noted as tied to the app and not the client ID, but the provider documentation says otherwise, so this contract states the limit. If it matters, the shared `properties` field, which every client can read, can be used instead; that is a change to this contract.
- [assumption] `SlidePlan` here is a record with `planId`, `templateId` and a list of nested `PlannedRow` and `PlannedSlide`, and `PlannedSlide` carries `backgroundIndex`. `components.md` lists the `SlidePlan` entity with identifier `planId` and a flat list of attributes (`rows`, `slides`, `templateId`, `templateTag`, `replacements`, `styledRanges`, `notes`). The nesting is the same data, and `planId` is kept. Functional Design updates the entity listing to match.
- [assumption] `TooLarge` carries the FR5.11 plain reason for a request over 500 verses, which no other kind fits (Changed 2026-12-06, S8 dropped).
- [assumption] `refresh` and `firstDownload` keep every readable file. A too-new or unreadable file never replaces a readable cached copy and is listed in the result; only a too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration (Changed 2026-12-06, per-file refresh kept).
- Open: the exact request bodies for the Slides `batchUpdate` depend on spike S2 (the hanging indent and superscript method) and S1 (line spacing and padding). They are set when U1 records its results, and the contract for `SlideWriterPort` is unchanged. Spike S2 must also prove one full row batch: a `duplicateObject` whose `objectIds` names every child element, `replaceAllText` scoped by `pageObjectIds`, and text and paragraph styles on the derived shape ids (added 2026-12-05, S-10, A-03).
- [decided] The shared-library token (Contents read/write on `AutoPPTData`) can also force-push or delete branches, and branch protection needs GitHub Pro on a private repository. **Accepted risk** (the developer's decision, 2026-12-05, review A-04): the users are trusted; there is no backup mirror and no GitHub Pro; the developer backs `AutoPPTData` up locally now and then. Git history is therefore not a guaranteed undo.
- [decided] `HymnMigrator` stays in U5. U4 gets a read-only hymn picker (choose a hymn, its lyrics shown; no editing or saving) and a test subset of about 5 hymns hand-picked from the archive, committed to `AutoPPTData` before B5, so the U4 demo can run (the developer's decision, 2026-12-05, review A-05).
- [decided] The duplicate half-built tracking (a locally remembered file id, `PendingTrash`) is dropped: `leftoversInProgress` finds every half-built copy in Drive, also when the local file is lost. No port is added for a caller outside `core`; the hymn-write port U5 adds has `ShareHymn` as its core caller and `GoogleAuthPort` stays for the view-model test seam (2026-12-05, review A-09; Changed 2026-12-06, simplification).
- Open: which Unit owns the failure code strings in the error dialog (`PortFailure.code`). `ErrorModel` (U4) uses them. U2 defines the field only.

| Contract | Question | Blocks |
|---|---|---|
| C11 Slides | The exact `batchUpdate` requests for the hanging indent | U3, after spike S2 |
