# Security Design: u4-service-builder

U4 adds no new security component (Q1 A). It uses U2's `Redactor` for every log line and the support text, U2's `PrivateFiles` for every local write, and U2's log set-up. Operators are trusted; this design keeps secrets and typed text out of the log and support details, keeps local files from being lost, and keeps Drive clean-up to the user's own marked files.

Inputs: U4 `security-requirements.md` (NFR8.1 to NFR18.1), `performance-requirements.md`, `tech-stack-decisions.md`, `functional-spec.md` (R5, R11, R13, R19, R22, R26, R28, R29), `frontend-components.md`, `contract-summary.md` (C3, C9, C11), U2 security design, and `nfr-design-questions.md` (Q1 to Q5, all A).

## Decisions

### S1. Logging (NFR9.1, NFR9.2)

Every U4 log line goes through U2's logger set-up, whose converter replaces every known secret with `[removed]` before the line reaches the file. There is no extra logging helper: each U4 class logs only these fixed fields, as U3's classes do, so typed text never reaches a log line:

| What | Logged as |
|---|---|
| A row | `row=<rowId> type=<slide-type key>` |
| A passage reference | `LogRef.of(reference)` (U2): quoted, one line, at most 100 characters (FR15.4) |
| A failure | its kind and `PortFailure.code()`, through U2's `SafeThrowableFormatter` (no message) |
| A file | its file name only (`service.json`, `settings.json`) (Changed 2026-12-25, u4-service-builder code-generation, review-01) |
| A run | D6 of performance-design: outcome, counts, seconds |

Titles, item text, quotes and sources, the speaker, schedule names and hymn lyrics are never passed to the logger. A test fills every editor kind with known text and searches the log (NFR9.2).

### S2. Support details (NFR9.3, R26)

`ErrorModel.supportText(...)` builds the text from fixed fields only: `AutoPPT <version>`, `os.name` and `os.version`, `java.version`, the error code, the exception class name, and the affected row's slide type name with its main setting in brackets, as the slide list names it (R11), for example "Hymn (Love Incarnate)", then its passage field and the reference ESV returned (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). The whole text passes through `Redactor`. For a stopped run the code, class, row and reference come from `RunOutcome.support` (contract C3): `MakeSlidesRun` fills `SupportFacts` where it catches the stop, from the caught `PortFailure` (`code()`, the class name) or, for any other exception, `UNEXPECTED` and the class name; the row it was checking or writing; and, when the run had fetched that row's passage, the canonical reference ESV returned for it. `ErrorModel` takes the row's name, main setting and passage field from the service by `RowId` (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5). For a failure outside a run (a failed save) there is no affected row. No exception message and no stack trace are ever read into it.

### S3. Local files (NFR11.1 to NFR11.3, NFR12.1)

`ServiceStore` and `UserSettings` write through `PrivateFiles.writeAtomically` (a temporary file in the same folder, then an atomic move), which also sets 0600 on macOS. Both read into a Jackson tree (`ObjectNode`) and write back every key they do not know (contract C9). On load, `ServiceStore`:

1. no file: returns empty, and a new service starts;
2. a file that parses into an object with a `rows` list: returns it; a row with no `id` or `type` is dropped and logged by its index;
3. anything else, including a file that cannot be read: deletes the file with `Files.deleteIfExists` when it can (a failed delete is logged by file name and exception class, and the next save overwrites the file) and returns "recovered", so the main window shows the one message (R5). No copy is kept. (Changed 2026-12-25, u4-service-builder code-generation, review-01.)

A failed `service.json` write is reported to the main window's view model, which opens the error dialog the first time only and then shows the bottom-bar line (R13). A failed `settings.json` write opens R28's error dialog (NFR11.1).

### S4. Older shared configuration (NFR12.2)

`SlideType` gains `name` (optional when read) and `numberedItems` (optional when read), and `editor` is read as before. `SettingsCheck` reports a missing `name` on any type in the service, a missing `numberedItems` on a type whose editor is `text-blocks`, and a missing `titleMaxLength` as today. A missing value never fails the load (FR13.3a). A fixed pre-U4 copy of `slide-types.yaml`, kept apart from the shared test copy, is the test input (NFR12.2).

### S5. Link addresses (NFR11.4)

The Link dialog's view model trims the typed address and then: refuses it with "This isn't a web address." if it holds any space; keeps it as it is if it starts with `http://` or `https://` (case ignored); otherwise puts `https://` in front. Pasted `[words](address)` is not checked. The app never opens a link it writes.

### S6. Drive clean-up (NFR10.1, NFR11.5)

`SlidesCleaner` (in `google`) implements the three `SlidesCleanerPort` methods with the Drive client U2 already has:

| Method | Drive call |
|---|---|
| `mostRecentEarlier(justMade)` | `files.list` with `'me' in owners and trashed = false and appProperties has { key='autoppt' and value='slides' }`, `orderBy=createdTime desc`, skipping `justMade` |
| `leftoversInProgress(justMade)` | the same with `value='in-progress'`, skipping `justMade` |
| `moveToTrash(id)` | `files.update` with `trashed=true`; a 404 counts as success |

It never calls `files.delete`. Errors map to the C2 kinds as contract C11 says. Each method has one WireMock success test that checks the request, plus one sign-in failure and one service failure (NFR13.2).

### S7. Keyboard and contrast (NFR8.1, NFR8.2)

Every dialog sets its default button with `JRootPane.setDefaultButton` and its Escape action with U2's existing `OrderedFocus.onEscape(JRootPane, Runnable)`, so each dialog follows interaction-spec.md's table the same way; no new helper. U4 uses FlatLaf's theme colours (`Component.accentColor`, `Label.disabledForeground`, the warning colour) and defines none of its own unless a theme has none. The setting at the right of a slide-list row is drawn in a muted grey taken from the theme, at least 4.5:1 on the list's background in both themes; on a selected row it uses the selection's text colour, like the name (functional-spec R11; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8). Make slides is filled with `Component.accentColor` and has white text: #2675bf at 4.80:1 in the light theme and #4b6eaf at 5.06:1 in the dark theme. Its hover and pressed shades move a little towards black, so the white text keeps its contrast; while it is off it takes the theme's usual disabled look; it is coloured again after a theme change (functional-spec R25; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9). The developer checks contrast by hand, the Make slides button included (NFR8.2).

### S8. Wording (NFR18.1)

Every U4 string is in `app` and `core` `messages.properties`. The existing U2 wording test that searches those files for the forbidden words also covers U4's new keys.

## Threat considerations

As `security-requirements.md`: secrets and typed text in logs (S1, S2), the clean-up touching the wrong file (S6), a local user reading `service.json` (accepted), an unsafe link (accepted, S5).

## Coverage

| Requirement | Design |
|---|---|
| NFR8.1 | S7 |
| NFR8.2 | S7 |
| NFR9.1 | S1, S2 |
| NFR9.2 | S1 |
| NFR9.3 | S2 |
| NFR10.1 | S6 |
| NFR11.1 | S3 |
| NFR11.2 | S3 |
| NFR11.3 | S3 |
| NFR11.4 | S5 |
| NFR11.5 | S6 |
| NFR12.1 | S3 |
| NFR12.2 | S4 |
| NFR13.1 | logical-components.md (which classes are test-first) |
| NFR13.2 | S6; logical-components.md (fakes) |
| NFR13.3 | The release check list; no code |
| NFR18.1 | S8 |

## Sources

- [Q1 A] No new security component.
- [scope] U4 NFR Requirements; contracts C3, C9, C11; U2 security design.

## Assumptions & Open Questions

None.
