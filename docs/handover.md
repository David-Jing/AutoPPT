# Handover: AutoPPT rewrite, AI-DLC Construction

Written 2026-12-28 for a fresh orchestrator and a fresh AI-DLC CLI session. Read this file and `docs/working-agreements.md` first; the working agreements are the standing rules and outrank this file where they differ. `README.md` has the project overview and commands.

## Where things stand

- Intent: `aidlc/spaces/default/intents/261117-autoppt-rewrite/` (scope `mvp`, Unit ownership solo, Construction mode "Review each checkpoint").
- Units done and approved at their checkpoints: U1 spikes, U2 first slice, U3 layout, U4 service builder, U6 template check (approve U6 first if not yet recorded: see "First steps").
- U6's checkpoint is approved ("Approve U6, no extra check", 2026-12-28).
- Next, by AI-DLC: `aidlc engine orchestrate next` now points at **U7 u7-packaging, NFR Requirements** (packaging Units start there; it has no Functional Design). The bolt plan (`inception/delivery-planning/bolt-plan.md`) lists U5 (B6) before U7 (B7), but the engine picks by the dependency graph, and U7 depends only on U2. Ask David whether to follow the engine (U7 first) or jump to U5 through AI-DLC's jump route; do not re-route it yourself.
- Remaining Units: **U5 u5-hymns-and-sharing** (ui, L: hymn editor, save, add, delete, Reload all hymns, newer-version badge, the one-time `HymnMigrator` tool) and **U7 u7-packaging** (release build, update-check screen, licences, first-run guide), then Build and Test, then the CI work.
- Build at the last commit: `./gradlew build` green, 1,253 tests (core 736, app 376, google 82, library 31, esv 26), core line coverage about 96% (floor 80%).
- Repos: `/Users/david/Documents/AutoPPT` (app) and `/Users/david/Documents/AutoPPTData` (shared config and hymns; push to `origin main`). David pushes AutoPPT's `main` himself.

## First steps for the new agent

1. Ask David: U7 first (AI-DLC's pick) or U5 first (the bolt plan's order).
2. For U7, have the new CLI session run `aidlc engine orchestrate next` and do U7's NFR Requirements up to its questions. For U5, report David's words with the jump route so AI-DLC moves to U5, then follow what it prints.
3. Before U5's design questions, read U5 in `inception/units-generation/unit-of-work.md` and the U4 code it extends (`HymnPicker`, `LibrarySync`, `ServiceBuilder`). For U7, read U7 there and the release items in `team.md` Deployment.

## How the work runs

- Two layers: the orchestrator (dashboard chat) briefs an AI-DLC CLI session, reviews what it did, builds, commits and talks to David. The CLI session does the stage work; its `aidlc-developer-agent` writes code.
- CLI call (new session; afterwards add `--resume-id <session id>` to every call):
  `kiro-cli chat --agent-engine v3 --trust-workspace --no-interactive --trust-all-tools --model claude-opus-5.5 --effort high "<brief>"`
  Run it with the working directory set to `/Users/david/Documents/AutoPPT`. Always pass `--model` and `--effort high`. After the first call, `kiro-cli chat --list-sessions` (run in the same folder) shows the new session's id. The old session was `sess_b8b58952-502d-4961-836d-434a456051ea`; don't reuse it.
- Gradle builds for the session run only in the scratch copy `/Users/david/Documents/AutoPPT-u3-scratch` (`--no-daemon --rerun-tasks`, one build at a time, `--stop` on its own afterwards).
- The orchestrator's own check before each commit: a clean git worktree of `HEAD` with the uncommitted diff applied, `./gradlew build --no-daemon`, read the per-module test counts, then `git add -A -- core app google esv aidlc` and commit as separate commands. Never commit before the build of the same state finishes.
- AutoPPTData: when a test copy under `core/src/test/resources/autopptdata/config/` changes (`app.yaml`, `slide-types.yaml`, `presets/normal.yaml`, `layout.yaml`, `fonts.yaml`, `README.md`), copy it to `AutoPPTData/config/`, commit and push. Push new required keys before or with the app that needs them, or Make slides stops with "A setting is missing from the shared library".
- Keep each CLI run small (one stage, or two or three code steps). Long runs time out at the 1 to 2 hour limit or stall on reviewers; give reviewers a short brief and a narrow file list, and tell the session to stop and report anything that waits over 10 minutes.
- When a background run ends, handle it in the same turn: read the result, build, commit, start the next step, tell David.

## AI-DLC mechanics learned

- Questions are answered in the stage's questions file; then AI-DLC shows a summary confirmation, which David must answer ("Looks correct"); only then are the documents written. Changing an answer after a confirmation reopens the confirmation.
- Gates, plan approvals, summary confirmations and checkpoint approvals are recorded only from David's own words, relayed verbatim. The orchestrator never answers them.
- While a plan waits for approval, the guard hook blocks every file write, including scratch files: pass the brief inline.
- The hook blocks shell redirects to files and pipes in commands that name `aidlc/spaces` paths, and any command that copies or writes under an `audit/` path.
- After a Unit's checkpoint is approved, its code is closed. To change it, reopen through AI-DLC: `aidlc engine orchestrate report --result resumed --choice jump --target code-generation --unit <unit> --user-input '<David's words>'`, then the `next --change` and `jump reopen` commands it names. AI-DLC then asks for a revised plan, one recovery review, Unit complete again, and David's verify and approval again.
- A review file must have the exact layout AI-DLC expects, including an empty `**Prior findings**` table on round 1; otherwise recording the verdict is refused (use `--retry-pending`).
- A change made after a READY verdict voids it: fold such fixes into the next revision and ask for one re-check.
- "Your approved plan changed" keeps showing after David answered "Keep the current plan"; it needs no new answer.
- The checkpoint ask returns one line ("Do you want me to have the new approach checked before you decide?"); David's reply both declines the extra check and approves.
- Unit checkpoint: `aidlc engine state unit complete --stage code-generation --unit <unit>`, then David runs `aidlc engine bolt checkpoint --unit <unit> --kind unit --action verify` in his terminal, then `--action ask`, then `--action approve --user-input '<David's words>'`.

## David's standing rulings (also see `docs/working-agreements.md` and `aidlc/spaces/default/memory/`)

- Delegation: the orchestrator decides low-level design (code structure, threading, tests, wiring) itself and brings David only decisions with a functional, behavioural or user-visible impact, each with a recommendation. Approvals and summary confirmations stay with David.
- Happy path first; no overengineering; skip obscure edge cases. Reviews block only on real correctness bugs.
- No hidden settings: every value a slide type needs is a required setting in AutoPPTData, with no fallback; a missing one stops Make slides with a clear message. Fixed numbers buried in rules become settings.
- Never show technical terms (GitHub, repo, commit, API, token) in the UI; call the output "PPT" or "slides", never "deck".
- Never read `secrets.json`, the setup file or other secret files; give David a command that prints only file names and line numbers.
- Never write keys or tokens to logs or support details.
- Before changing a design document, archive it in the intent's `archive/` folder and mark each change `(Changed <date>, <step>)`; remove outdated text rather than striking it.
- Fix a stage review's findings before a Unit checkpoint's verify, so the verify covers the final files.
- Commit at each finished stage and each code step; David pushes `main`.
- Models: Opus 5.5 at high effort for the orchestrator, the CLI session, reviewers and every AI-DLC agent except the developer, which is Sonnet 5.6 at high effort.

## Product decisions worth knowing for U5 and U7

- One-item-per-slide Announcements and Supplications; "Edit all…" dialog edits the whole list; blank items make no slides; the app numbers Supplications.
- Slide list rows: name left, setting right in a muted grey, cut at 20 characters; the progress dialog rows match it; all notices sit under the progress bar with their icons and a hanging indent.
- Colour status icons are Java2D-painted, not emoji characters.
- Each editor uses one spacing scale (12 px between groups, 4 px within); the row's ⚠ line sits under the heading in every editor; no editor or dialog scrolls sideways, and the editor narrows with the window.
- Text box warnings: unpaired `**`/`__` give "will appear as plain text"; parts with no words and horizontal lines give "won't show on the slides".
- PPT name comes from `app.yaml` `pptName: "Sunday Worship {date}"` (yyyy-MM-dd); the clean-up finds old PPTs by the app's file property, not the name.
- Passage layout: `verseNumberGap: 2` spaces after the verse number (`wideVerseNumberGap: 1` when a row has a 3-digit verse); a blank line replaces the gap above a passage's reference line and a Spiritual Wisdom source line when it fits, never changing pagination.
- Schedule roles preload when the main window opens; a failed preload is silent and retried when the row opens.
- Template check: `./gradlew :app:checkTemplate -PtemplateId=<id>`; unknown or unused `autoppt:` tags are heads-ups only; a measurement font the app does not bundle fails; an unset title alignment counts as top.

## Open items

- U6 template check: it checks every font anywhere in a placeholder's box, while Make slides measures only the font where each placeholder starts. If it ever reports a font that sits only in an empty line, switch it to the placeholder's own font (David has not decided).
- `inception/units-generation/unit-of-work-dependency.md` still lists U6 as depending on U2 only; `unit-of-work.md` says U2, U3 and U4. Update it only if it does not reorder the remaining Units.
- U3 `construction/u3-layout/functional-design/rules.md`: the YAML block does not parse because BR1.1's logic line has an unquoted `: ` ("review-01 R-03: ..."). A one-line quoting fix.
- U4 review Minor findings left on purpose: two logger-failure paths in `MakeSlidesRun` (only when writing a log line throws).
- Manual checks for the next real run: one Bible Passage slide and one Spiritual Wisdom slide where the blank line only just fits (the reference or source must stay inside the box).
