# AutoPPT: High-Level Design (Draft v0.5)

Status: draft for review. Input to AI-DLC Inception (requirements, user stories, application design).
Legacy reference: [David-Jing/AutoPPTMaker](https://github.com/David-Jing/AutoPPTMaker) (Python, v2.4.0).
App repo: `AutoPPT` (this repo, public). Data repo: `AutoPPTData` (`/Users/david/Documents/AutoPPTData`, private).
Reference PPTs: "Sunday Worship Slides September 27th 2026 – Regular" (60 slides) and "October 4th 2026 – Regular" (58 slides).

---

## 0. Decisions

| # | Decision |
|---|---|
| D1 | Java 21 (LTS), Gradle 9.x, Swing + FlatLaf. Windows and macOS. Java 21 rather than 25 because Guice 7 runs on it without warnings or workarounds (§9.1). |
| D2 | One output: the **Regular** template. Projected and Stream are deprecated. |
| D3 | Scripture always uses the multi-slide layout. Passages are flattened into running text (no poetry line breaks). |
| D4 | Next Week's Schedule takes a name for each role, as well as the date. An empty role prints "N/A". |
| D5 | Users are not technical. The UI never says "GitHub", "repo", "commit", "API" or "token" (§5). |
| D6 | English Bible text comes from the **ESV API**. No "(ESV)" mark is shown. **Accepted risk:** the [ESV conditions of use](https://api.esv.org/) require "ESV" with each quotation, so Crossway could revoke the key. |
| D7 | The developer hands each user a **setup file** containing every key. The app asks for it on first start. All users share one ESV key. **Accepted risk:** the ESV conditions forbid sharing a key, and revoking it stops scripture for every user at once. |
| D8 | Hymns and config live in the separate private repo `AutoPPTData`. |
| D9 | Announcements, supplications, catechism and Spiritual Wisdom are written by the user in the app (title + Markdown text). Nothing for them is stored centrally. Google Sheets is not used. |
| D10 | Users sign in with personal Gmail accounts. |
| D11 | No CCLI numbers, copyright lines or other song credits on hymn slides, and no credits slide. |
| D12 | "Delete last week's slides" is on by default and can be turned off. It only removes the user's previous PPT, never the one just made (F2). |
| D13 | Hymn "Discard my changes" only discards unsaved local edits. Users cannot restore older versions. |
| D14 | Chinese defaults to **Traditional**: Chinese UI text, plus a separate Chinese template (possibly bilingual). Designed now, built later (§11). |
| D15 | No preview in the app. After generation the PPT opens in the browser for checking. |
| D16 | No installer: each platform ships as an unsigned, zipped app that runs on double-click, with Java bundled. macOS builds for both Apple Silicon and Intel (F11). |
| D17 | Built-in Google Slides features are used wherever they meet a formatting rule. Only the gaps get custom code (§7). |
| D18 | No remote logging. Errors are shown to the user, who contacts the developer. |
| D19 | The template and slide types are maintained by the developer and are read-only in the app. |
| D20 | The template may only use fonts the app can measure (§7.4). Century Gothic stays, measured with TeX Gyre Adventor, a free font expected to have matching widths; spike S1 confirms it. |
| D21 | The Chinese Monthly Scripture picture is not generated. The app makes the slide with its title and an empty body, and tells the user to add the picture after generation. |
| D22 | Dependency injection uses Google Guice 7, with constructor injection only and no method interception (§9.1). |
| D23 | Each service is built from the template and its own inputs only. Nothing carries over from earlier services or PPTs; the user enters every week's settings, including "next week" rows. |
| D24 | Hymn saves: the first save wins. A later save based on an older copy is refused, and the user is told to check for updates (§8.3). |
| D25 | Keys and the Google refresh token are saved in a file in the app-data folder. On macOS only the user can read it; on Windows it keeps the profile's normal permissions (D33). No OS keychain is used (Changed 2026-12-06, simplification). |
| D26 | The legacy Python app is a reference, not a specification. Its business logic and heuristics (pagination, line splitting, lyric cleanup, ordering) may be changed or replaced wherever a better approach meets the same goals. The rules in this doc and the reference PPTs define the expected result, not the legacy code. |
| D27 | All users are trusted (fewer than 10 operators, no hostile local users) and the app is not performance sensitive: waiting is fine as long as the UI shows that work is in progress. Build the happy path simply. Do not add defences against attacks by users, rare edge cases or slow paths. What stays is what prevents ordinary data loss, UI freezes, Google-account mistakes, token leakage into logs, writing outside the cache, duplicate PPTs and layout errors (Changed 2026-12-06, simplification). |
| D28 | The shared library is kept in a local cache and refreshed file by file. Every start after setup that finds a complete cache, and Check for updates, compares the latest commit's file list with the per-file SHA index in the cache marker and downloads at most 20 changed files. More changes, a missing or incomplete cache, and the first start use one full download of that commit's archive instead. New files are staged and swapped in only when every file has arrived. If a refresh, or a full download over the cache, fails, the app opens with the cache and a note; with no cache the "library not available" screen offers Try again (Changed 2026-12-06, per-file refresh kept). |
| D29 | HTTP uses the standard transports (Google's `NetHttpTransport`, the JDK `HttpClient`) with ordinary connect and read timeouts, only so a dead connection does not wait forever. The JDK calls (ESV, the library, the probe) also end at a whole-call limit of the same value, `sendAsync(...).get(limit)`, cancelling the request, because the JDK's request timeout covers only the headers. Values: probe 5 s, ESV 10 s, library token check 5 s, every other library request 5 minutes, Google read 30 s. A 401 from Google's token endpoint means the setup file's client was rejected. There are no reply-size caps and no shared deadline class (Changed 2026-12-06, standard HTTP transports). |
| D30 | Only `clearNotes` and `writeRow` are retried, once, after a short wait when Google answers 429 or 5xx. There is no write pacing; the template copy is never retried (Changed 2026-12-06, simplification). |
| D31 | A failure keeps its 14 kinds (contract C2: `ConnectionLost`, `TimedOut`, `SignInExpired`, `KeyRejected`, `RateLimited`, `ServerBusy`, `NotFound`, `AccessDenied`, `Conflict`, `DriveFull`, `Malformed`, `NeedsAppUpdate`, `TooLarge`, `Unexpected`) and a stable code, and the operation that failed chooses the message from the kind. The planned collapse to five kinds was dropped: it moved the distinctions into code endings without saving code, and lost messages such as "Your Google Drive is full" (Changed 2026-12-06, S8 dropped). |
| D32 | The log removes every known secret value (setup file, `secrets.json`, tokens as obtained); there is no pattern-based redaction. References are logged as one line, and an exception is logged as its code, kind and class names only (Changed 2026-12-06, simplification). |
| D33 | On macOS the app-data folders are `0700` and its files `0600`. On Windows they are made normally under `%APPDATA%\AutoPPT` with the profile's inherited permissions. **Accepted risk:** Windows administrators and SYSTEM keep their normal access (Changed 2026-12-06, simplification). |
| D34 | Only shared files (hymns, configuration) and the setup file carry `schemaVersion`. `secrets.json`, `settings.json` and other local files have none (Changed 2026-12-06, simplification). |
| D35 | Tests are compact: thorough layout tests, and for each adapter and view model a success and its main failures. There are no source-guard tests; the `core` 80% line-coverage floor stays (Changed 2026-12-06, simplification). |
| D36 | After the behaviour changes, the code layout is simplified: tiny files and near-empty packages are merged, one- or two-class packages flattened and forward-only layers removed, keeping the five modules and the core ports. A reader should follow "Make slides" from the button to Google in a handful of files (Changed 2026-12-06, simplification). |
| D37 | Make slides is all or nothing. Every row is checked before the copy, and any row problem stops the run with no PPT. Any failure after the copy stops the run at once and moves the copy to the Drive Trash (except after a lost connection), with "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and Try again. There are no Problem rows in a finished PPT, no incomplete-PPT link and no duplicate-id recovery (Changed 2026-12-06, all or nothing). |

---

## 1. Purpose

AutoPPT builds the weekly Sunday worship PPT for FCNABC's English congregation. The operator enters the week's details, and the app produces a finished Google Slides PPT from the church's template. The details include:
- passages, hymns, announcements and catechism;
- the sermon title and speaker;
- next week's roster.

The rewrite replaces the legacy Python console app, which was driven by a hand-edited `.ini` file.

---

## 2. Legacy behaviour and the target PPT

### 2.1 Kept, changed, dropped

| Legacy behaviour | New design |
|---|---|
| Three output variants | **Changed:** Regular only (D2) |
| Ordering presets `0` Normal and `1` Holy Communion | **Changed:** one default slide list, today's order (the order used since mid-2024). There is no Holy Communion preset; its slides are slide types the user adds anywhere (F1). Users can reorder, add and remove slides. |
| Fixed Hymn 1–4 slots | **Changed:** any number of hymns |
| Title + date headers with a superscript ordinal ("September 27th, 2026", with "th" raised) | **Kept** (§7.1) |
| Single-slide scripture (Monthly Scripture) | **Changed:** multi-slide only (D3) |
| ESV API, key hard-coded | **Kept** the API; the key moves into the setup file |
| Hymns in SQLite on Google Drive | **Changed:** one file per hymn in `AutoPPTData` |
| Announcements and supplications from a Google Sheet | **Changed:** written in the app (D9) |
| Catechism slide with a title only | **Changed:** user-written title plus Q&A body (F4a) |
| Static slides copied from the template | **Kept** |
| Schedule fills only `{Date}` | **Changed:** every role is filled (F7) |
| Random hymn backgrounds | **Kept** |
| Template slides found by numeric index | **Changed:** found by a tag (F6) |
| Style values set by code from `.ini` files | **Changed:** the template supplies the styles (§7) |
| Text measured with Times-Roman metrics, although the template is in Century Gothic | **Changed:** measured with a font whose widths match the template's font (§7.4) |
| Generated PPT IDs kept in `SlideIDList.txt` and deleted next run | **Changed:** the previous PPT is found through a Drive file property and moved to Trash; optional (D12) |
| Logging to a Google Sheet | **Dropped** |

### 2.2 Slides added by hand today (now generated)

| PPT slide | Content | New slide type |
|---|---|---|
| 0 | Optional title ("PLEASE KEEP SILENT AND PREPARE YOUR HEARTS FOR WORSHIP"), a passage with verse numbers ("12 Again Jesus spoke…"), and the reference in its own box ("John 8:12") | **Opening Passage** (F1). Chosen by hand; can be several verses. |
| 3 | Chinese Monthly Scripture: a pinyin picture pasted from christunite.com (4 Oct), or plain Chinese text under 本月金句 (27 Sep) | **Chinese Monthly Scripture** (F12): the title only, with a reminder to add the content after generation |
| 11–14 | Catechism title plus Q&A body ("Q71: What is required…" / answer) | **Catechism** (F4a): the user writes the title and body |
| 15 | "SPIRITUAL WISDOM AND PROFOUND SAYINGS": quote paragraphs, then the source ("— Imitation of Christ by Thomas Kempis") pushed to the right. It can run over several slides. It is missing from the 4 Oct PPT by mistake. | **Spiritual Wisdom** (F5a) |

Other conventions taken from the PPTs:
- long announcements continue on a second slide between whole paragraphs, a paragraph taller than a slide at a sentence boundary (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7);
- Psalm poetry is flattened (D3);
- empty schedule roles print "N/A";
- a hymn's slide count covers all its slides. In the 4 Oct PPT, "HE WILL HOLD ME FAST (1/1)" on five slides was a manual error; it should read (1/5)…(5/5) (H5). A one-slide hymn has no counter.

### 2.3 Regular template slides after the developer's update

Template: [Source Worship Slide – Regular (v3)](https://docs.google.com/presentation/d/1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E/edit), presentation id `1Njchznjkd2toS1DqIvAStjP0w4gyMNq9S8j1q8v9U_E` (set in `config/app.yaml`). 34 slides, 16:9. The app finds slides by tag (F6), so moving slides needs no code change. The `autoppt:` tags are not in the speaker notes yet; the developer adds them, and "Check template" reports any that are missing.

| Slides | Purpose | Tag | Required placeholders |
|---|---|---|---|
| 0 | Opening Passage | `autoppt:opening-passage` | `{Text}` (28 pt, left). No title; the reference is the last paragraph of `{Text}` (F1). |
| 1–5, 13 | Title + text layouts used by headers, scripture, announcements, catechism, Spiritual Wisdom, Chinese Monthly Scripture and others | `autoppt:title-text …` (one tag per layout) | `{Title}`, `{Text}` |
| 6–7, 8–10, 11–12, 15, 16 | Static: Lord's Prayer, Holy Communion (8 heading, 9–10 1 Corinthians 11:23-29), Apostles' Creed, Doxology, Benediction | `autoppt:static <name>` | none |
| 14 | Offering: a title the app fills (default "Offering") plus a passage box (Changed 2026-12-08, u3-layout functional-design: the fixed heading became a placeholder). Slide numbers in this table count from 0, so this is the 15th slide (Changed 2026-12-09, u3-layout functional-design) | `autoppt:offering` | `{Title}`, `{Text}` (one font size) |
| 17 | Next Week's Schedule table | `autoppt:schedule` | `{Date}` and the role placeholders (F7) |
| 18–33 | Hymn backgrounds | `autoppt:hymn-background` | `{Title}`, `{Text}`, styled like the title + text layouts |

Every hymn background carries its own styled `{Title}` and `{Text}` boxes, so hymn styles come from the template too (D17). Tags are unique, except `autoppt:hymn-background`, which marks a pool.

---

## 3. Goals and non-goals

**Goals**
- G1. A non-technical operator builds the Sunday PPT in under 10 minutes. Only the Chinese Monthly Scripture picture is added by hand.
- G2. Verse, hymn and text slides follow §7 and need no touch-up in most weeks.
- G3. Users can edit and add hymns and share them with everyone from inside the app.
- G4. Template changes (moving slides, new backgrounds, new schedule roles) need no code change.
- G5. One codebase builds a ready-to-run app for Windows and macOS.
- G6. The design allows a Traditional-Chinese UI and template to be added without restructuring.

**Non-goals (v1)**
- Presenting, or editing slides after generation (done in Google Slides).
- Previewing slides in the app.
- Generating the Chinese pinyin picture.
- Creating slide types or editing the template in the app.
- Built-out Chinese support (§11 is the design only).
- Restoring older hymn versions, merging concurrent edits, remote logging, Google Sheets input, code signing.

---

## 4. Users and roles

| Role | Does | Where |
|---|---|---|
| Operator | Builds the weekly service, makes the slides, and adds the Chinese scripture picture | App and Google Slides (fewer than 10 people) |
| Hymn editor | Edits and adds hymns and shares them | App; the same people as Operators |
| Developer | Maintains the template, slide types, presets, measurement fonts and setup files; fixes reported errors | Google Slides, `AutoPPTData`, this repo |

---

## 5. Plain-language vocabulary

| Internal | Shown to users |
|---|---|
| Data repo / GitHub | "shared library" |
| Pull / sync | "Check for updates" (also runs automatically on start) |
| Commit + push | "Save for everyone" |
| Delete file + push | "Delete for everyone" |
| Revert local edits | "Discard my changes" |
| Edited locally, not pushed | "Only on this computer" badge |
| Push rejected (sha mismatch) | "Someone else saved this hymn first. Choose Check for updates to see their version, then choose Use my text on the newer version, or Discard my changes." (changed 2026-12-05, P-1) |
| Push rejected (file exists, new hymn) | "Someone else added a hymn with this title first. Choose Check for updates, then Save for everyone again to add yours as a separate hymn." (changed 2026-12-05, P-1) |
| Delete rejected (sha mismatch) | "Someone else changed this hymn first. Choose Check for updates to see their version, then delete it again if you still want to." (changed 2026-12-05, P-1b) |
| Rebase a local edit on the newer shared version | "Use my text on the newer version" (added 2026-12-05, P-1) |
| Key file | "Setup file" |
| OAuth sign-in | "Sign in with Google" |
| Section / section type | "Slide" / "Slide type" ("Add slide → Hymn") |
| Error details | "Copy details for support" |

---

## 6. Features

Priority: **M** = MVP, **L** = later.

### F0. Start-up and internet connection (M)

An internet connection is required to use the app. Google Slides, the ESV API and the shared library are all online, so there is no offline mode.

- **Start-up screen.** Every launch opens a small start-up screen with the app name, the version, and one status line at a time:
  1. "Checking your internet connection…"
  2. "Checking for updates…": a newer app version (F11), and, except on first start, the shared library. On first start there are no keys yet, so the shared library is loaded in the wizard's last step (F8).
  3. "Getting ready…" (loading the saved keys; skipped on first start)

  It then opens the first-start wizard (F8) on first start, or the main window otherwise.
- **No connection at start-up.** The start-up screen stops at step 1 and shows "You're not connected to the internet. Connect, then choose Try again." with **Try again** (the default button) and **Quit**; Escape does nothing. Nothing else opens until the check passes, and the app re-checks by itself every 5 seconds.
- **Connection lost while the app is open.** The main window is covered by the same message. Typed work stays where it is (the service autosaves locally, F1). Any action that was running (making slides, a hymn save) reports Problem with "The internet connection was lost" instead of a generic error. When the connection returns, the cover closes by itself.
- **During the first-start wizard,** a lost connection shows the same cover; the wizard stays on the same step and keeps what was typed.
- **How it checks.** A short HTTPS request to a Google endpoint with a 5-second timeout; while not connected, it re-checks every 5 seconds. A captive portal or blocked network counts as "not connected".

### F1. Service builder (M)

The main window is a master–detail view. The left side lists the service's slides in the order they will be generated. Selecting one shows its settings on the right.

```
┌ AutoPPT ─────────────────────────────────────────────────────────────────────┐
│ Hi Grace   Sunday 22 Nov 2026 ▾                               [Make slides ▸]│
├──────────────────────────────┬───────────────────────────────────────────────┤
│ ≡ Opening Passage  John 8:12 │ Hymn                                          │
│ ≡ Sunday Service Header      │ ┌───────────────────────────────────────────┐ │
│ ≡ Monthly Scripture          │ │ Love Incarnate                         ▾  │ │
│ ≡ Chinese Monthly Scripture ✎│ └───────────────────────────────────────────┘ │
│ ≡ Announcements          (5) │ Lyrics              ● Only on this computer   │
│ ≡ Catechism                  │ ┌───────────────────────────────────────────┐ │
│ ≡ Spiritual Wisdom           │ │ Love incarnate, Love divine …             │ │
│ ≡ Worship Header             │ │ …                                         │ │
│▶≡ Hymn: Love Incarnate       │ └───────────────────────────────────────────┘ │
│ ⚠ Hymn: (none chosen)        │ [Discard my changes]   [Save for everyone]    │
│ ≡ Next Week's Schedule       │                                               │
│ [+ Add slide ▾]  [Remove]    │                                               │
└──────────────────────────────┴───────────────────────────────────────────────┘
```
(✎ = the user finishes this slide in Google Slides.)

- **Greeting.** The top bar greets the user by the name entered at first start ("Hi Grace"). The name can be changed in Settings (F10).
- **Service.** The date defaults to the coming Sunday: today if today is Sunday, otherwise the next Sunday. A new service starts with the default slide list (F6). There is no order or preset choice.
- **Reorder.** Drag a row by its ≡ handle, or use Move up / Move down (Alt+↑/↓).
- **Add.** "+ Add slide" lists the slide types from config. Any type can appear more than once. The Holy Communion slides (heading, and 1 Corinthians 11:23-29) are not in the default list; the user adds them where that service needs them.
- **Remove.** Removes a row from this service only. New slide types cannot be created (D19).
- **Row status.** Each row shows a short summary. A row that cannot be generated shows ⚠ with a plain reason ("Choose a hymn", "We couldn't find 'Jhon 3:16'").
- **Autosave.** The service being edited is saved locally, so closing the app loses nothing. "New service" first asks "Start a new service? Everything typed in this service will be cleared." (Cancel the default; Changed 2026-12-24, u4-service-builder functional-design, Q3 A), then starts again from the default slide list with empty settings. Nothing is copied from earlier services or PPTs (D23).
- **Settings for each slide type:**

| Slide type | Settings |
|---|---|
| Opening Passage | Passage field (one or more verses). No title. The passage and then its reference ("—John 8:12") go in the single `{Text}` box; the reference is the last paragraph, placed toward the right (V6). Long passages continue onto more copies of slide 0, with the reference on the last one only. |
| Offering | Title field (default "Offering") and a passage field (any verses, same rules and tooltip as Bible Passage). The title goes in the slide's `{Title}` on every slide, and the text in `{Text}` with each chapter's reference line after it (V6). Long passages continue onto more copies of slide 14 (counting from 0, §2.3) (Changed 2026-12-08 and 2026-12-09, u3-layout functional-design). |
| Reference-titled passage (Call to Worship, Sermon Passage: two slide types, `call-to-worship` and `sermon-passage`; Changed 2026-12-24, u4-service-builder functional-design, Q11 A) | Passage field only; the slide type's name shows in the slide list. Each chapter's slides are titled with that chapter's reference ("GENESIS 1:1-31"), with no reference line (V3; Added 2026-12-08, u3-layout functional-design). |
| Bible Passage (Monthly Scripture, Memorization this/next week) and Prayer of Confession (its own slide type on `autoppt:title-text 5`; Changed 2026-12-19, u3-layout code-generation, Step 15 Q19) | Passage field and title (Changed 2026-12-08, u3-layout functional-design: the "show the reference after the passage" toggle is removed; the reference line is always shown). Shows a plain error under the field when the reference is checked and not found; the passage text is not shown (Changed 2026-12-24, u4-service-builder functional-design, Q2 B). Separate passages are split with `;` only (F4). A `?` help button next to the field, reachable by keyboard, opens a pop-up that shows what works (Changed 2026-12-24, u4-service-builder functional-design: was a hover tooltip, as FR5.2 already says) ("Genesis 1:1-10", "John 3:16, 18", "Psalm 23; Romans 8:28") and what doesn't (Chinese book names, other translations). |
| Chinese Monthly Scripture | Title only (default 本月金句). Note in the panel: "This slide is made with an empty body. Add the Chinese verse picture in Google Slides after making the slides." (F12) |
| Hymn | Searchable dropdown of shared hymns (title, alternate titles, first line). Selecting one fills the lyrics editor (F3). |
| Announcements / Supplications | An ordered list of text blocks, one per item, with add, remove and reorder; a title; formatting buttons for bold, italic, list and link (F5). |
| Next Week rows (Memorization next week, Catechism next week) | Entered each week like any other row. |
| Catechism | Title and body, written by the user (F4a). |
| Spiritual Wisdom | Title, quote text (several paragraphs) and source line (F5a). |
| Header | Title. The date fills in automatically, in `{Text}`. |
| Sermon Header | Sermon title and speaker, on `autoppt:title-text 13` (`{Title}` and `{Text}`). No date (Changed 2026-12-08, u3-layout functional-design). Its slide type's editor is `sermon-header`, which is how the app knows it, not by its tag (Changed 2026-12-24, u4-service-builder functional-design, Q12 A). |
| Next Week's Schedule | The date, plus one name field per role in the template (F7). |
| Static (Lord's Prayer, Creed, Holy Communion, Doxology, Benediction) | No settings: "This slide is copied as-is." |

### F2. Make slides (M)
- "Make slides" builds a new PPT from the template every time, then opens it in the default browser (D15). The link can also be copied. The button is disabled while a run is in progress.
- **Assembly order.**
  1. Drive `files.copy` copies the template into the user's Drive and sets `appProperties.autoppt=in-progress` on the copy; only after a finished run is it set to `slides` (contract C10; changed 2026-12-05, A-10).
  2. The speaker notes of every slide in the copy are cleared once, right after the copy, so every duplicate starts with empty notes and tags don't show in Presenter View. Only the F12 reminder is written afterwards (changed 2026-12-05, S-10, A-03).
  3. For each row in list order, one atomic `batchUpdate`: the slide with the row's tag is duplicated (`duplicateObject`, with ids derived for the slide and every element on it), placeholders are filled with `replaceAllText` scoped to the row's new slides (`pageObjectIds`), and styles are applied to the derived shapes. A row that spans several slides gets one duplicate per slide. Hymns use one background per hymn (H6). Writes are not paced (Changed 2026-12-06, simplification).
  4. A row write that Google answers with a rate limit (429) or a server error (5xx) is retried once after a short wait: the service's hint capped at 5 seconds, or 2 seconds without one. If the retry fails, including because the derived ids already exist, the run stops as "A run that stops after the copy" says below; there is no duplicate-id recovery (Changed 2026-12-06, all or nothing).
  5. `updateSlidesPosition`, one slide per request in list order, puts the generated slides in list order.
  6. Every original template slide (layouts, static slides and hymn backgrounds) is deleted, leaving only the service.
- **All or nothing (Changed 2026-12-06).** A run makes the whole PPT or none; there is no PPT with rows left out and no link to an incomplete PPT.
- The progress view shows each row as Done, Problem (plain reason), Skipped, or **To do in Google Slides**. The last one is used for the Chinese Monthly Scripture, with the slide number.
- **Before the copy**, the app reads the template and checks every row: it gets each passage and lays out each row. Every row that cannot be made (a passage not found or too long, a slide that cannot be measured) shows Problem with its reason, so all of them can be fixed at once, and then the run stops with no PPT. Any other failure before the copy also stops with its own message and no PPT (Changed 2026-12-06, all or nothing).
- **Try again.** "Couldn't make the slides. Try again. If it keeps happening, contact the developer." and "Ask the developer for a new setup file." come with a Try again button, which is the same as pressing Make slides with what is in the passage field now (Changed 2026-12-06, all or nothing).
- **"Delete last week's slides when I make new ones"** (D12), on by default.
  - Only when the run finished, so every row is Done (Changed 2026-12-06, all or nothing), the app looks for the user's most recent earlier PPT by `createdTime` (`orderBy=createdTime desc`, so a PPT someone edited later is not picked): owned by the user, with `appProperties.autoppt=slides`, and not the PPT just made (changed 2026-12-05, A-10). Only that one PPT is moved to the Drive Trash. PPTs shared by others are never touched.
  - The end-of-run summary names it: "Last week's slides ('…') were moved to the Trash. You can restore them from there for 30 days."
- **A run that stops after the copy (Changed 2026-12-06, all or nothing).** Any failure after the copy (any row, any call, including a retried write whose ids already exist) stops the run at once. The app moves the half-built PPT to the Drive Trash with `files.update` and `trashed=true` (never a permanent delete) and shows "Couldn't make the slides. Try again. If it keeps happening, contact the developer." with Try again. A lost connection instead keeps "The internet connection was lost" with the cover and leaves the copy marked `in-progress`; an expired sign-in keeps "Please sign in with Google again." with Sign in again, and the copy is still moved to the Trash. If the Trash call fails, nothing extra is shown and the copy stays marked `in-progress`. The next successful run finds every file of the user's still marked `in-progress` in Drive and moves it to the Trash; nothing is remembered locally (changed 2026-12-05, A-09). A stopped run never deletes last week's PPT, and a half-built PPT is never treated as last week's.
- **Template access.** Before the first run, and when a copy fails, the app checks it can read the template. A 403/404 maps to "Ask the developer to share the slide template with your Google account and allow copying."

### F3. Hymn editing and sharing (M)
- Choosing a hymn fills the editor with the shared version. Edits apply to this service immediately, shared or not.
- **Confirmations.** "Save for everyone", "Discard my changes" and "Delete for everyone" each ask first, naming the hymn and what will happen (for example "Save your changes to 'Love Incarnate' for everyone?"). **Cancel** is the default button and Escape cancels, so a stray Enter never saves, discards or deletes. Cancel leaves everything as it was.
- **Save for everyone.** Writes the hymn to `AutoPPTData` with a message such as "Update hymn: Love Incarnate (by Grace)".
- **Discard my changes.** Returns to the shared version (D13).
- **New hymn….** The last dropdown entry. Takes a title and pasted lyrics, split into blocks on blank lines, every line kept as written (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).
- **Reload all hymns** (Settings, F10). Throws away this computer's copy of the shared library and every unsaved hymn edit (including edits kept in the current service's rows), then downloads every hymn again from the shared library. It asks first: "Replace every hymn on this computer with the shared version? Changes you haven't saved for everyone will be lost." Cancel is the default button. It downloads into a temporary copy first; only when every hymn has arrived does it replace the local copy and clear the unsaved edits. If the download fails, nothing changes and the app says "Couldn't reload the hymns. Nothing was changed." It never changes the shared library itself.
- **Updates.** The shared library is refreshed on every start after setup and on "Check for updates" (D28). Only the hymn and configuration files that changed are downloaded; when more than 20 changed, or the local copy is not complete, the whole library is downloaded again. The local copy is a cache the app falls back to when a refresh fails, with "Couldn't check for hymn updates" on the start-up screen; the app does not run offline (F0). When a shared file needs a newer app, the start-up screen says "A newer version of AutoPPT is needed…". While a full download runs, the start-up screen shows that it is checking for updates, with a progress bar (Changed 2026-12-06, per-file refresh kept).
- **Conflict.** The first save wins (D24). A later save based on an older copy is refused with "Someone else saved this hymn first. Choose Check for updates to see their version, then choose Use my text on the newer version, or Discard my changes." A new hymn whose id already exists is refused with "Someone else added a hymn with this title first. Choose Check for updates, then Save for everyone again to add yours as a separate hymn."; the next save makes the id again (`love-incarnate-2`) (§8.3). "Older copy" is the version the edit was made from (the row's `basedOnSha`), not the cache's current version, so a refresh never lets an old edit overwrite a newer save. After a successful save the row's local edit is dropped; after a refused one it stays (changed 2026-12-05, A-01). Once Check for updates has brought the newer version, it shows read-only under the edit with **Use my text on the newer version**, which keeps the typed text and bases the edit on the version shown, so the next confirmed save deliberately replaces it; a third person's save in between is still refused (changed 2026-12-05, P-1). A save writes back every front-matter field the app does not know (A-02), with the lowest `schemaVersion` that can hold the content (P-2).
- **New hymn id.** Derived from the title (`love-incarnate`). If that id already exists in the library, a number is added (`love-incarnate-2`).
- **Migration.** A one-time developer tool, run on the developer's Mac, builds the first shared library. Nothing is saved to `AutoPPTData` until the developer has reviewed the result.
  - **Source.** The archive of past services (OneDrive `FCNABC/Sunday Service`, one folder per Sunday since 2020) is the source of truth. Every PPT in each folder is read except the Stream, Projected and Announcements files and Office lock files, because the week's main PPT has had many names; the Stream and Projected variants have the same content. A folder with no PPT to read is listed in the report (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A). The folder must be downloaded first ("Always Keep on This Device").
  - **Newest wins.** Every PPT read is scanned. When a hymn appears in several PPTs, the newest PPT's lyrics are used.
  - **Finding hymns.** A hymn slide has a title ending in "(n/N)" (or a one-slide hymn's bare title, matched against titles seen elsewhere). Consecutive slides with the same title, ignoring the counter, form one hymn, so manual counter mistakes such as "(1/1)" on five slides don't matter. Older PPTs (before the order change in mid-2024) may lay hymns out differently; the tool finds hymns by title, not slide position.
  - **Blocks.** Within a slide, an empty paragraph separates blocks, and a slide can hold more than one. The blocks are written in the order they were sung, separated by a blank line, and a block sung again is written out again (§8.2; Changed 2026-12-19, u3-layout code-generation, Step 8 Q6). Lyrics are kept as written, including "(x2)".
  - **Fallback.** Hymns in the legacy `HymnDatabase.db` (116 hymns) that never appear in a PPT the tool reads are taken from the database (Changed 2026-12-29, u5-hymns-and-sharing nfr-design Q2 A).
  - **Review report.** Before anything is saved, the tool writes a report and the proposed `hymns/*.md` files to a local folder. The report lists every hymn with its source (PPT date or database), title variants merged together, possible duplicates, blocks that differ slightly between occurrences, and slides it could not read. The developer edits or deletes files as needed, then commits them to `AutoPPTData`.
- **Delete for everyone.** Removes a hymn from the shared library after a confirmation ("Delete 'Love Incarnate' for everyone?"). It is a Contents API `DELETE` with the `sha` of the version the row showed when the user confirmed (the local edit's base when there is one; changed 2026-12-05, P-1b), so the first-save-wins rule (D24) applies: if someone changed the hymn first, the delete is refused with "Someone else changed this hymn first. Choose Check for updates to see their version, then delete it again if you still want to." A service row already using the hymn keeps its lyrics for that service. Users cannot undo a delete (D13); the developer can restore it from history.

### F4. Bible passages (M)
- Text comes from the ESV API `/v3/passage/text/`. The API parses references itself (`John 1:1`, `jn11.35`, `Genesis 1-3`, `John 3:16, 18`) and returns the canonical reference, so the app does not build an English reference parser.
- The passage field is split on `;` only. Each piece is sent as one `q`, and its `passage_meta[].canonical` becomes the reference line. Commas stay inside a piece, where the ESV API reads them as a verse list.
- Request options:
  - headings, footnotes, passage references, short copyright and Selahs off;
  - verse numbers on;
  - `indent-poetry` off and `line-length=0`. The app collapses the remaining line breaks within a verse (D3).
- **ESV limits:**
  - 500 verses per query, or half a book;
  - 5,000 queries a day, 1,000 an hour, 60 a minute;
  - no more than 500 verses stored locally ([ESV API](https://api.esv.org/)).

  So passage text is kept in memory for the session only. The service file stores references, not text.

### F4a. Catechism (M)
- The user writes the full title (e.g. "THE WESTMINSTER SHORTER CATECHISM Q&A #71") and the body, in the same block editor as announcements. For example:
  - "Q71: What is required in the seventh commandment?"
  - then the answer.
- Nothing is stored centrally, so any catechism can be used.
- There are two slide rows: Catechism (this week) and Catechism (next week). Both are written each week (D23).
- Overflow continues on the next slide (T1).

### F5. Announcements and supplications (M)
- Ordered text blocks, one per item. Supported formatting: bold, italic, bullet and numbered lists, line breaks and links, stored as CommonMark. Underline is not offered, because CommonMark has no syntax for it. Anything else is shown on the slide as plain text, and the editor warns about it while the user types (Changed 2026-12-19, u3-layout code-generation, Step 9 Q8).
- **Announcements**: one per slide. A long one continues onto another slide with the same title, split between whole paragraphs; a paragraph taller than a slide is split at sentences into even parts, otherwise at a word (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7).
- **Supplications**: numbered items on as few slides as possible.

### F5a. Spiritual Wisdom (M)
- Fields: title (default "SPIRITUAL WISDOM AND PROFOUND SAYINGS"), quote (several paragraphs, same editor as announcements) and source ("Imitation of Christ by Thomas Kempis").
- Quote paragraphs are separated by a gap and continue onto more slides when needed.
- The source line goes after the last paragraph on the last slide, prefixed with "— ", placed toward the right (§7.1). Today this is done with five tab characters.

### F6. Template and configuration (M; developer-maintained)
- `config/app.yaml` names the template presentation ID. It holds a `templates` list so a Chinese template can be added later (§11).
- Template slides are found by a **tag** in their speaker notes (§2.3). The app clears notes in the generated PPT (F2), so tags never reach Presenter View. The placeholders `{Title}`, `{Text}` and the schedule roles stay as they are.
- `slide-types.yaml` defines each slide type: its template tag, layout kind, default title and editor. Layout kinds: passage, reference-passage, hymn, text-blocks, quote, header, static, schedule, title-only (reference-passage added 2026-12-09, u3-layout functional-design). "+ Add slide" is built from this file.
- `presets/normal.yaml` is the default slide list for a new service, in today's order. It includes Opening Passage, Chinese Monthly Scripture, the catechism rows, Spiritual Wisdom and Offering, and not the Holy Communion slides. It is the only preset; the folder stays so a Chinese template can have its own list later (§11).
- `layout.yaml` holds values the template cannot express: the gap between verses (`verseGap`), between hymn blocks (`blockGap`) and between text paragraphs (`paragraphGap`), the hymn line split range (`hymnSplitFrom`, `hymnSplitTo`), the side padding (`sideInset`) (Changed 2026-12-12, u3-layout functional-design), the measurement safety margin, the "N/A" text, the reference and source-line right indent (`referenceRightIndent`), and the verse text start (`verseTextStart`) (Changed 2026-12-08, u3-layout functional-design), the width of a raised verse number as a fraction of its width at the body size (`verseNumberScale`; Changed 2026-12-19, u3-layout code-generation, Step 15 Q20). The small size for 2-line titles is not here: each slide type in `slide-types.yaml` sets its `titleSmallScale`, and a 2-line title is written at its `{Title}` box's template size times that scale, rounded down to a whole point (Changed 2026-12-19, u3-layout code-generation, Step 14 Q13). `sourceIndent` stays in the file until every user runs a U3 build, because U2 fails to load the file without it; U3 ignores it (Changed 2026-12-12, u3-layout functional-design).
- `fonts.yaml` maps each template font to its measurement font (§7.4).
- No setting in these files has a hidden fallback or default: each is required for the slide types it applies to, and a missing one stops Make slides with "A setting is missing from the shared library. Ask the developer." (Changed 2026-12-12, u3-layout functional-design).
- A developer-only "Check template" command confirms that:
  - every tag in `slide-types.yaml` exists, and is unique except the hymn-background pool;
  - each tagged slide has the placeholders its layout kind needs (§2.3);
  - there is at least one hymn background;
  - the hymn slide's `{Title}` box is top-anchored, so a second title line grows downward (Changed 2026-12-12, u3-layout functional-design);
  - **every font used in a placeholder box has a measurement font**. A font without one is an error. Fonts in static slides are never measured, so they are not checked.
- Template edits are made on a copy. Once "Check template" passes, the copy's id replaces the old one in `app.yaml`, so no one generates from a half-edited template. A Drive copy does not carry the original's sharing, so every template version is kept in one Drive folder shared as Viewer with every operator (copying allowed for viewers), and the developer checks the new copy is in it before swapping the id (added 2026-12-05, A-06).

### F7. Next Week's Schedule (M)
- The table has role labels in the left column and placeholders in the right: `{Speaker}`, `{Leader}`, `{Accompanist}`, `{Audio}`, `{Streaming}`, `{Announcer}`, `{UsherAltar}`, `{Offering}`, `{Welcome}`.
- The editor is **built from the template**: one name field per placeholder, labelled with the left-column text. A new role in the template becomes a new field automatically.
- `{Date}` is the Sunday after the service date, with the superscript ordinal (§7.1).
- Fields suggest names used before. An empty field prints "N/A".
- Values are written with `replaceAllText`, which keeps the cell formatting.

### F8. First start and setup file (M)
The setup screens appear only on first start, or when the saved keys are missing or replaced. They are a step-by-step wizard: one step per screen, with Back and Next and a "Step n of N" marker (setup file, your name, sign in with Google, getting the shared library ready). Checking and saving the keys happen within the setup-file step. Later starts open the main window directly.

1. "Drop your setup file here" (drag and drop or Browse). The file (e.g. `fcnabc.autoppt`) holds:
   - the Google OAuth client ID and secret;
   - the ESV API key;
   - the shared-library token and its repo name.
2. The app checks the ESV key and the shared-library token with a cheap call each, and names the one that failed, in plain words. The Google client can only be checked by signing in (step 5); a failure there maps to "This setup file doesn't work with Google sign-in. Ask the developer for a new one."
3. Keys are saved to `secrets.json` in the app-data folder (D25). On macOS the file is set to `0600`; on Windows it keeps the inherited permissions of `%APPDATA%\AutoPPT`, so administrators and SYSTEM keep their normal access (accepted risk, D33) (Changed 2026-12-06, simplification). The app then offers "Delete the setup file now". Settings → "Replace setup file" accepts a new one.
4. The user enters their name, used in hymn save messages.
5. "Sign in with Google" opens the browser (loopback redirect). The refresh token is saved in the same `secrets.json`. While it waits, a **Cancel** button ends the wait: a bad client is shown by Google as an error page and never returns to the app, so after a cancel the step says "If Google showed an error, ask the developer for a new setup file." `invalid_client`, `unauthorized_client` and `deleted_client` from the token endpoint map to that message. The granted scopes are checked: if Slides or Drive access was unticked, nothing is saved and the user is asked to allow all access and sign in again (changed 2026-12-05, S-01, S-02).
6. The app downloads the shared library.

### F9. Errors (M)
- A local rolling log file sits in the OS app-data folder. Nothing is sent anywhere.
- Problems with what the user typed show on the row (⚠) before "Make slides".
- Runtime problems open a dialog with:
  - a plain summary and what to try;
  - "Copy details for support": version, OS, Java version, error code, exception class and the affected row (Changed 2026-12-06, simplification);
  - "Open log folder".
- **Secrets in the log.** The log file's appender replaces every known secret value with `[removed]`: the values loaded from the setup file and `secrets.json`, and tokens as they are obtained. There is no pattern-based redaction. A typed reference and the canonical reference ESV returned are logged as they are, with line breaks removed. An exception is logged as its failure code, kind and exception class names only, with no message and no stack frames. Passage text and reply bodies are not logged (Changed 2026-12-06, simplification).
- **Keys that stop working.** No key is set to expire (§10), but any can be revoked or disabled. The app maps each case to one plain message instead of a generic error:
  - ESV key or shared-library token rejected (401/403): "Ask the developer for a new setup file."
  - Google sign-in no longer valid (`invalid_grant`): the app asks the user to sign in with Google again.
  - Google OAuth client disabled or deleted (`invalid_client` / `disabled_client`): "Ask the developer for a new setup file."

### F10. Settings (M)
- Delete last week's slides (on/off).
- Replace setup file; Sign out of Google; Your name.
- Reload all hymns (F3).
- Theme (light / dark).
- Language: the selector is hidden until §11 is built.
- **About:** the app version (e.g. "AutoPPT 1.0.0"), shown at the bottom of Settings. The same version appears on the start-up screen and in "Copy details for support" (F9).

### F11. Distribution and update check (M)
- `jpackage --type app-image` (JDK 21) builds a ready-to-run app with a bundled, trimmed Java runtime. Nothing is installed:
  - **Windows:** an `AutoPPT/` folder holding `AutoPPT.exe`, `app/` and `runtime/`, shipped as `AutoPPT-<version>-windows-x64.zip`. The user unzips it once and double-clicks `AutoPPT.exe` (a desktop shortcut works; the `.exe` alone does not run without its folder).
  - **macOS:** `AutoPPT.app`, shipped as `AutoPPT-<version>-macos-<arm64|x64>.zip`. The user unzips it and double-clicks the app.
- No `.msi` or `.dmg`, so no WiX Toolset is needed. Settings and secrets live in the OS app-data folder, not next to the app, so replacing the folder with a new version keeps them.
- `jpackage` cannot cross-compile, so each target runs on its own GitHub Actions runner:

  | Target | Runner |
  |---|---|
  | Windows x64 | `windows-2025` |
  | macOS Apple Silicon | `macos-15` |
  | macOS Intel | `macos-15-intel` |

  The runners are pinned to the images CI uses (Changed 2026-12-06, simplification). `macos-15-intel` is GitHub's last x86_64 image and is available until August 2027 ([actions/runner-images#13045](https://github.com/actions/runner-images/issues/13045)). After that, Intel builds stop and Apple Silicon remains (D16).
- Unsigned. A short "first run" guide covers Windows SmartScreen ("More info → Run anyway") and macOS (open once, then Privacy & Security → "Open Anyway").
- **Update check.** During start-up (F0) the app makes one unauthenticated request to GitHub's public "latest release" endpoint for `AutoPPT` and compares its version tag with its own. If the release is newer, the start-up screen shows "A new version of AutoPPT is available (1.1.0)" with **Download** and **Continue**. Download opens the release's zip for this computer (Windows, Apple Silicon or Intel Mac, chosen from `os.name` and `os.arch`) in the browser; the user unzips it and replaces the old app by hand. Continue opens the app as usual. The check has a short time limit, the same as the app's other start-up network calls, so start-up never waits long on it; if the check fails or reaches that limit, start-up carries on silently (Changed 2026-12-31, u7-packaging nfr-design, David: no hard 5-second limit). Only the latest published release counts (the endpoint already ignores drafts and pre-releases), and "newer" means a higher `major.minor.patch` version. On this screen **Continue** is the default button and Escape means Continue.
- The app never downloads or replaces itself.

### F12. Chinese Monthly Scripture (M)
- The app creates the slide from a title + text layout. The title is set (default 本月金句) and the body is left empty (D21).
- The progress view and the end-of-run summary list it as "To do in Google Slides: add the Chinese verse picture to slide N", and a reminder is placed in the slide's speaker notes.
- The layout kind is **title-only**. It uses `autoppt:title-text 2`. There is no separate Title-only slide type (Changed 2026-12-08, u3-layout functional-design).

---

## 7. Formatting rules: built-in vs. custom

### 7.1 Built into Google Slides (use it, don't rebuild it)

| Need | Built-in feature | Replaces legacy code |
|---|---|---|
| Fonts, sizes, bold, colour, alignment and line spacing | Template formatting. `replaceAllText` keeps the placeholder's style, and new paragraphs inherit it. | Every `*TextSize`, `*Bolded` and `*Alignment` `.ini` key, plus the style calls |
| Gaps between verses, hymn blocks, items and quote paragraphs | `updateParagraphStyle` `spaceAbove` / `spaceBelow` | Blank-line spacing |
| Superscript verse numbers and date ordinals | `updateTextStyle` `baselineOffset: SUPERSCRIPT` on plain characters. Unicode superscript letters such as `ᵗʰ` are not used: the template font may not have them, and a fallback font would break measurement. The suffix is "th" for 11–13 and any number ending 0 or 4–9, otherwise "st" (1), "nd" (2) or "rd" (3): 1st, 2nd, 3rd, 4th, 11th, 12th, 13th, 21st, 22nd, 23rd. | Kept, simplified |
| Hanging indent so the verse number stands out, and so wrapped numbered-list lines line up | `updateParagraphStyle` `indentStart` + `indentFirstLine`, with a tab after the number (S2) | Superscripted-space padding (no longer used: Google's hanging indent only; Changed 2026-12-12, u3-layout functional-design) |
| Reference and source lines toward the right ("—Hebrews 11:6", "— Imitation of Christ…") | `updateParagraphStyle` `alignment: END` with `indentEnd` = `layout.yaml` `referenceRightIndent` for both lines (Changed 2026-12-08, u3-layout functional-design) | Computed padding spaces; tab characters |
| Bullets in announcements | `createParagraphBullets` (`BULLET_DISC_CIRCLE_SQUARE`). Numbered lists are not built in: Google's numbering restarts at 1 in each text box and has no start number, so numbers are written as plain text (T2; Changed 2026-12-08, u3-layout functional-design) | `ListMaker` numbering and indent |
| Capital-letter titles | none: the API has no all-caps text style, so the app writes the title text in capitals (A1; Added 2026-12-08, u3-layout functional-design) | n/a |
| Bold, italic and links | `updateTextStyle` | n/a |
| Copying, duplicating, reordering and deleting slides | Drive `files.copy`; Slides `duplicateObject`, `updateSlidesPosition`, `deleteObject` | Kept |
| Schedule table | `replaceAllText` limited to the schedule slide | `setTextInTable` and its style calls |
| Reminder for slides finished by hand | Speaker notes text | n/a |
| Finding the previous PPT | Drive `appProperties` + `files.list` (owned by the user, `orderBy=createdTime desc`); move to Trash | `SlideIDList.txt` |
| Parsing English Bible references | ESV API `q` parsing and `canonical` | n/a |

### 7.2 No built-in; custom code

| Need | Why no built-in fits | Custom piece |
|---|---|---|
| **Overflow to the next slide** (passages, hymns, announcements, catechism, quotes) | "Shrink on overflow" is reset to off by any API text change ([Apps Script Autofit](https://developers.google.com/apps-script/reference/slides/autofit)). The API never reports line counts or overflow. | **Paginator**: measures text locally with the measurement font (§7.4), with kerning on (`TextAttribute.KERNING`). It reads `lineSpacing`, `spaceAbove` and `spaceBelow` from the template, and measures against the text-box size minus Slides' fixed inner padding, which the API does not expose (S1 measures it). It then picks the slide breaks. |
| **Balanced slides** (14 lines with room for 10 → 7 + 7) | none | Part of the paginator: fill in order with the fewest slides, then choose the split of whole units into that many slides with the smallest sum of squared line counts, earlier slides fuller on a tie (FR5.7; Changed 2026-12-19, u3-layout code-generation, Step 5 Q3) |
| **Uniform hymn line length** | Slides only soft-wraps | Line splitter, for a line too wide for the box only: split at `,` `;` `!` `.` between `layout.yaml` `hymnSplitFrom` and `hymnSplitTo` (0.4 to 0.8), otherwise at the space nearest the middle (Changed 2026-12-12, u3-layout functional-design) |
| **Long hymn titles** | none | Measure the title once, before layout, in capitals with the counter "(9/9)"; if it does not fit on one line, write it on 2 lines at the small title size and move the top of the body down by one title line (A2; Changed 2026-12-08, 2026-12-09 and 2026-12-12, u3-layout functional-design) |
| **Markdown → styled text** | Slides has no Markdown import | commonmark-java parses it; the result maps onto §7.1 requests |

### 7.3 Rules

**Passages** (Opening Passage, all Bible Passage types)
- V1. Each verse is one paragraph, flattened (D3). A gap separates verses.
- V2. A verse that does not fit starts on the next slide. A verse is only split if it alone is taller than a slide, and then at a line boundary; the exception is a chapter's last verse that does not fit on one slide with the reference line, whose last lines are split off to share a slide with it, so the reference line never starts a slide on its own (Changed 2026-12-19, u3-layout code-generation, Step 5 Q4).
- V3. Slides are balanced: the most even split into the fewest slides (FR5.7; Changed 2026-12-19, u3-layout code-generation, Step 5 Q3). A Bible Passage or Offering row shows its title on every slide, even across chapters. A reference-titled passage row (Call to Worship, Sermon Passage) titles each chapter's slides with that chapter's reference ("GENESIS 1:1-31", then "GENESIS 2:1-25") and has no reference line (Changed 2026-12-08, u3-layout functional-design).
- V4. Verse numbers are superscript.
- V5. Hanging indent: continuation lines line up with the start of the first line's text. Spike S2 checks Google's hanging indent with a tab after the number; there is no spacing fallback, and nothing inserts line breaks or padding (Changed 2026-12-12, u3-layout functional-design). Every verse of a row starts its text at the larger of `layout.yaml` `verseTextStart` and the widest verse number in the row times `layout.yaml` `verseNumberScale` (the raised number is drawn smaller), plus one normal space (Changed 2026-12-08, u3-layout functional-design; Changed 2026-12-19, u3-layout code-generation, Step 15 Q20).
- V6. The reference line ("—Romans 8:13–14", en dash (Changed 2026-12-12, u3-layout functional-design)) follows the last verse as its own paragraph in the same text box, aligned to the right and kept a small distance from the right edge (layout.yaml `referenceRightIndent`, a required setting with no default, written as the paragraph's end indent; Changed 2026-12-12, u3-layout functional-design). It is always shown for Bible Passage rows, Opening Passage and Offering, and never for reference-titled passage rows (Changed 2026-12-08, u3-layout functional-design). It appears on the last slide of each passage, and of each chapter (V7) (Changed 2026-12-05).
- V7. Several passages in one field each start a new slide. Within one passage, the first verse of a new chapter also starts a new slide, for example Genesis 1:30-2:3 or Psalm 23-24. Each chapter then ends with its own reference line on its last slide, so "Psalms 1-2" reads like "Psalm 1; Psalm 2" ("—Psalm 1:1–6", then "—Psalm 2:1–12"). Every reference gives the full chapter and verses: a chapter's verse range, also for a whole chapter ("—Genesis 1:30–31", then "—Genesis 2:1–3"), and one verse is chapter:verse. A piece within one chapter that is not one continuous range keeps ESV's own reference ("—John 3:16, 18"), and a chapter with a gap in a piece that crosses chapters uses the list form ("—Genesis 2:1–3, 5"). Reference lines use an en dash between verse numbers, titles a hyphen (Changed 2026-12-05, the developer's rules after the manual test; Changed 2026-12-09, u3-layout functional-design: a whole chapter was named by its chapter alone).

**Hymns**
- H1. A gap separates blocks that share a slide.
- H2. A block that does not fit moves to the next slide. A block taller than a slide is split evenly.
- H3. Lines are split so their lengths on a slide stay similar. Text is never left to soft-wrap.
- H4. Removed (Changed 2026-12-08, u3-layout functional-design): repeats are not collapsed and short blocks are not merged. Each block is shown as written, in file order; the user writes repeats into the hymn (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6). H3 splits only a line too wide for the box.
- H5. Slide titles read "TITLE (n/N)", where N is the total number of slides for that hymn: (1/5), (2/5) … (5/5). A hymn that fits on one slide shows the title only, with no counter. Long titles are handled as in §7.2.
- H6. Each hymn gets one background, chosen at random and shared by all its slides. No background repeats within a service until every one in the pool has been used; after that, picks start again from the full pool.

**Text blocks** (announcements, supplications, catechism, Spiritual Wisdom)
- T1. A gap separates paragraphs. Overflow continues on the next slide between whole paragraphs; only a paragraph taller than a slide is split, at sentence boundaries, otherwise at a word, and the title repeats (Changed 2026-12-19, u3-layout code-generation, Step 9 Q7).
- T2. Bullets use Google's bullets. Every numbered list is written as plain-text numbers with a hanging indent, so numbering carries on across slides; each item keeps the number written before it, except that a list of all-equal numbers counts up (Changed 2026-12-08, u3-layout functional-design).
- T3. The Spiritual Wisdom source line comes last, aligned to the right and kept `referenceRightIndent` from the right edge, like the reference line (F5a; Changed 2026-12-08, u3-layout functional-design).

**All slide types**
- A1. Every title is written in capitals by the app; text with no upper case (本月金句) is unchanged; body text, dates and speakers keep their case (Added 2026-12-08, u3-layout functional-design).
- A2. Every title is at most 2 lines, kept so by `titleMaxLength` per slide type, which the editors enforce; a title still too long at layout is cut at the last whole word with "…"; the small title size is used only on a 2-line title; only hymn slides move `{Text}` for a 2-line title; the Sermon Header's sermon title has a generous limit and its wrapping does not matter (Changed 2026-12-12, u3-layout functional-design).

### 7.4 Fonts: what can be measured

The paginator is only as accurate as its font metrics. A font is **measurable** when both of these hold:
1. Google Slides offers it, so the template can use it.
2. The app can legally bundle either the same font file or a free font designed to the **same advance widths**. A clone's match is a hypothesis until S1 confirms it against Slides.

The measurement font is bundled in the app (`app/src/main/resources/fonts/`) and selected through `fonts.yaml`. The OS's installed fonts are never used, because they differ between machines. Only fonts the template uses today are bundled; the table below is the rule for adding more.

| Template font (in Slides) | Measured with | Licence | Notes |
|---|---|---|---|
| **Century Gothic** (current; bundled) | **TeX Gyre Adventor** (regular, bold, italic, bold italic) | GUST Font License (free; redistribution allowed) | Monotype drew Century Gothic to match the widths of ITC Avant Garde Gothic, so documents could switch between them with no change to copyfit ([Wikipedia](https://en.wikipedia.org/wiki/Century_Gothic)). TeX Gyre Adventor is based on URW Gothic L, the standard Avant Garde substitute ([CTAN](https://ctan.org/pkg/tex-gyre-adventor)). Bold mapping (Century Gothic Bold ↔ Adventor Bold, which is Avant Garde Demi) and kerning are checked in S1. |
| Arial (not bundled) | Arimo (or Liberation Sans) | Apache 2.0 / OFL | Metric-compatible clone. The v3 template uses Arial only in fixed static text (Creed) and empty paragraph settings, which the app never measures; bundle Arimo if a placeholder starts using it |
| Times New Roman (not bundled) | Tinos (or Liberation Serif) | Apache 2.0 / OFL | Metric-compatible clone; not used in the v3 template |
| Calibri / Cambria / Georgia (not bundled) | Carlito / Caladea / Gelasio | OFL | Metric-compatible clones; bundle if the template starts using them |
| Any Google Fonts family (e.g. Questrial, Montserrat, Poppins) | The same file from Google Fonts | OFL / Apache 2.0 | Exact match; the safest choice for new slide types |
| **Noto Sans TC / Noto Serif TC** (Chinese template, later) | The same file | OFL | Traditional Chinese (§11) |
| Other commercial fonts without a free metric clone | – | – | **Not allowed** in the template. "Check template" flags them (F6). |

**Fallback.** If S1 shows Adventor drifting too far from Century Gothic in Slides, the template's text boxes switch to a Google Fonts family with a similar look, such as Questrial or Didact Gothic. Those are measured with their exact files.

---

## 8. Data

### 8.1 `AutoPPTData` layout

```
AutoPPTData/                          (private)
  hymns/<id>.md                       # one file per hymn
  config/
    app.yaml                          # schemaVersion, templates[{id, language, presentationId}]
    slide-types.yaml                  # tag, layout kind, editor, default titles
    presets/normal.yaml               # the default slide list (the only preset)
    layout.yaml                       # verse gap, safety margin, "N/A", right indent, verse text start, hymn title size
    fonts.yaml                        # template font → bundled measurement font (§7.4)
  README.md                           # for the developer
```

Shared files (hymns and configuration) and the setup file carry `schemaVersion`. An older app refuses files newer than it understands and tells the user to update. A shared file is written with the lowest version that can hold its content, so older apps keep reading it (changed 2026-12-05, P-2). Local files (`secrets.json`, `settings.json`, the service file) carry no `schemaVersion`; unknown fields are ignored, so an older local file that still has the field reads normally (Changed 2026-12-06, simplification). `AutoPPTData` holds only `hymns/` and `config/` (changed 2026-12-05, N-3).

### 8.2 Hymn file

```markdown
---
id: love-incarnate          # file name = <id>.md, never changes
title: Love Incarnate
language: en                # en | zh-Hant later (§11)
aliases: []
updated: 2026-11-16
updatedBy: Grace
---
Love incarnate, Love divine
...

(the chorus)
...

(the next verse)
...

(the chorus again, written out where it is sung)
...
```

The lyrics follow the front matter as the user pastes them, in sung order. One or more blank lines (empty or only spaces) separate blocks; there are no block headers such as `[v1]` and no `arrangement` key, and each hymn has one set of lyrics (Changed 2026-12-19, u3-layout code-generation, Step 8 Q6).

### 8.3 Local files and sync
- **Service file** (JSON, app-data folder, never shared). It holds the date and ordered `{id, type, settings}` rows. Row settings can be:
  - a hymn id plus local edits;
  - a reference;
  - text blocks (announcements, supplications, catechism);
  - a quote and source;
  - schedule names;
  - a title.
- **Library cache**: a copy of `hymns/` and `config/` with their Git blob SHAs. The cache marker `library/complete.json` records the commit, the tree, the time and a per-file SHA index. Each `Hymn` and `LibraryFile` carries its file's `sha`, which the first-save-wins check sends when U5 saves (Changed 2026-12-06, per-file refresh kept).
- **Name suggestions** for the schedule.
- **Read** (D28): the app reads the latest commit of `main` (`commits/main`), then that commit's tree (`git/trees/{tree sha}?recursive=1`), so the file list and a full download come from one snapshot. Only `hymns/<id>.md` and the YAML files under `config/` are kept (Changed 2026-12-06, per-file refresh kept).
  - **Refresh** (every start after setup that finds a complete cache, and Check for updates): the list is compared with the SHA index in the cache marker. At most 20 changed files are fetched by blob SHA, up to 4 at a time, into `library/.staging/`. A staged file that already has the listed SHA is reused, so an interrupted refresh catches up next time. With more than 20 changed files the refresh fetches nothing and asks for the full download (`fullDownloadNeeded`) (Changed 2026-12-06, per-file refresh kept).
  - **Full download** (the first start in the wizard's last step, a start that finds no complete cache, a refresh that asked for it, Try again on the library-not-available screen, and Reload all hymns, F3): one `tarball` request for the listed commit. The app follows GitHub's redirect by hand, only to `codeload.github.com` and without the token. Apache Commons Compress reads the archive. Its single top-level folder is stripped, and only regular files under `config/` and `hymns/` are kept; links and anything else are skipped, a second top-level folder fails the archive, and every destination must stay inside `library/.staging/`. The first download shows a progress bar by bytes read (Changed 2026-12-06, per-file refresh kept).
  - **Swap**: only when every file has arrived, the marker is renamed to `complete.json.swapping`, the staged files are moved in, the new marker is written by temporary file then rename, and the `.swapping` file is deleted. A start that finds `.swapping`, or a marker whose listed files are missing or have another SHA, treats the cache as not complete and runs the full download, so the cache never holds a mixed set (Changed 2026-12-06, per-file refresh kept).
  - **Bad files**: a too-new or unreadable file never replaces a readable cached copy; it is reported, and one bad hymn does not stop the rest from loading. A too-new or unreadable `app.yaml` or `slide-types.yaml` with no readable cached copy blocks the configuration and shows the update-required screen (Changed 2026-12-06, per-file refresh kept).
  - Each request has a 5-minute limit, the token check 5 s (D29; Changed 2026-12-06, standard HTTP transports).
- **Write**: a Contents API `PUT` with the `sha` of the version the edit was made from (the row's `basedOnSha`, not the cache's current one; none for a new hymn), through the `ShareHymn` use case (changed 2026-12-05, A-01). The first save wins (D24). GitHub rejects a stale update (409) or a new file whose name already exists (422), and both map to the same plain message (§5). The user's text stays in this service's row, so nothing typed is lost. No git tooling is needed.

---

## 9. Architecture

```
┌──────────────────────────── app (Swing + FlatLaf) ───────────────────────────┐
│ SlideListView · Editors (Passage, Hymn, TextBlocks, Quote, Schedule,         │
│   Header, TitleOnly) · MakeSlidesView · ErrorDialog                          │
│ SetupWizard · Settings · i18n ResourceBundles                                │
└───────────────┬──────────────────────────────────────────────────────────────┘
                │ view models; background work on virtual threads
┌───────────────▼────────────── core (pure Java, unit-tested) ──────────────────┐
│ Service, SlideRow · SlideTypeRegistry · Presets                             │
│ Paginator + TextMeasurer (bundled fonts via fonts.yaml) + LineBreaker       │
│ PassageLayout · HymnLayout (LyricsCleaner, LineSplitter) · TextBlockLayout  │
│ SlidePlan ← slides {templateTag, replacements, styled ranges, notes}       │
│ ErrorModel (user message, support details, secret removal)                  │
└──────┬─────────────────────────┬──────────────────────────┬──────────────────┘
┌──────▼──────── google ───────┐ ┌───────▼──── esv ────────┐ ┌───▼──── library ─────┐
│ GoogleAuth (loopback)        │ │ EsvClient (session cache │ │ LibrarySync (trees,  │
│ TemplateReader (tags, boxes, │ │  ≤500 verses)            │ │  blobs, cache)       │
│  fonts in use)               │ └──────────────────────────┘ │ HymnStore (PUT+sha)  │
│ SlideWriter (batchUpdate)    │                              │ ReleaseChecker       │
│ SlidesCleaner (Trash)        │  secrets: SetupFile →        └──────────────────────┘
└──────────────────────────────┘    secrets.json (user-only)
```

- `core` has no network or Swing dependencies. Layout rules (§7.3) become unit tests, with cases from the two reference PPTs. Tests check the rules' intended result, not exact legacy output (D26).
- `SlidePlan` is the seam: layout produces it, and `SlideWriter` turns it into a `batchUpdate`.
- Blocking work never runs on the Swing thread. It runs on a virtual thread, and its result is delivered on the Swing thread; the UI shows status or progress while it waits. The button that starts a task is disabled while it runs (Changed 2026-12-06, simplification; the diagram above is updated to match).
- `TextMeasurer` uses AWT `TextLayout` / `LineBreakMeasurer` with fonts loaded through `Font.createFont` from bundled resources.
- Gradle (Kotlin DSL) with the wrapper pinned to a 9.x release and a Java 21 toolchain. Modules: `core`, `google`, `esv`, `library`, `app`.
- Libraries:
  - FlatLaf;
  - Google Guice 7 (§9.1);
  - Google API clients for Slides and Drive and `google-oauth-client` for the token exchange, running over the Google library's standard `NetHttpTransport`, with connect and read timeouts set in the `HttpRequestInitializer` (D29; Changed 2026-12-06, simplification); the sign-in loopback is the app's own JDK HTTP server, not `google-oauth-client-jetty` (changed 2026-12-05, S-03);
  - Jackson (JSON / YAML);
  - commonmark-java;
  - SLF4J + Logback (file only), configured by a Logback `Configurator` service file so it applies before the first logger (changed 2026-12-05, S-06), with a converter in the file appender that replaces known secret values (D32; Changed 2026-12-06, simplification);
  - Apache Commons Compress, for reading the archive of a full library download (D28; Changed 2026-12-06, per-file refresh kept; the diagram's LibrarySync label is updated to match);
  - `java.net.http`, used through `HttpClient.sendAsync(...).get(limit)` with a connect timeout and `HttpRequest.timeout` for ESV, the library and the probe (D29; Changed 2026-12-06, standard HTTP transports).

### 9.1 Dependency injection (Guice)

- **Wiring.**
  - Each Gradle module ships one Guice module: `CoreModule`, `GoogleModule`, `EsvModule`, `LibraryModule`, `AppModule`.
  - `app` builds the injector once at startup, in `Main`, and the Swing frame, views and services come from it.
  - `core` uses only `jakarta.inject` annotations (`@Inject`, `@Singleton`), so it does not depend on Guice itself.
- **Seams that get bindings.** These are the parts tests swap for fakes:
  - Google, ESV and library clients;
  - `TextMeasurer`;
  - `LineBreaker` (Chinese later);
  - `BibleSource` (§11);
  - `SecretStore` (the `secrets.json` file);
  - `Clock`, so date logic such as "the coming Sunday" can be tested.

  Unit tests in `core` construct classes directly. Integration tests build the injector with `Modules.override(...)` to replace network clients.
- **Swing threading.** Guice creates objects on the main thread before `SwingUtilities.invokeLater`. Views are constructed on the EDT through `Provider<View>`.
- **Java 21 compatibility.** Guice 7.0.0 (May 2023, latest release) bundles ASM 9.5, which reads Java 21 class files. Tested on this machine with Temurin 21.0.13 and Guice 7.0.0 with its default dependencies (Guava 31.0.1-jre):

  | Check | Result |
  |---|---|
  | Constructor injection, singletons, records and sealed types | Work |
  | Runtime warnings | None. No JVM flags or dependency pins needed. |
  | Configuration-error messages | Correct, with source line numbers. |

  The same test on JDK 25 printed `sun.misc.Unsafe` deprecation warnings from Guava and Guice and needed workarounds, which is why D1 picks Java 21. Moving to a later LTS is gated on a Guice release that supports it. The fallback is Dagger 2 (compile-time injection, no runtime bytecode), with the same module boundaries.

---

## 10. Integrations and security

**Google**
- Scopes: `presentations` and `drive`. `drive` is a *restricted* scope. `drive.file` cannot copy a template the app did not create, even one shared by link.
- The OAuth client is a *Desktop* client using a loopback redirect on `127.0.0.1`.
- With personal Gmail accounts (D10), the OAuth app must be *External*. In *Testing* status, refresh tokens expire after 7 days. So the app is set to *In production* without verification:
  - users see a "Google hasn't verified this app" warning when they grant access, showing the app as "AutoPPT" (spike S3, `docs/manual-test-checklist.md` §4; Changed 2026-12-08, u1-spikes code-generation), and again whenever access must be granted again (changed 2026-12-05, review R10-02);
  - homepage and privacy-policy links: Google's help calls them required for External production apps but ties that to verification, which is not pursued, so spike S3 first publishes without them; only if the console refuses are they added on a free GitHub Pages site of the project owner, verified in Search Console and added as an authorized domain; a paid domain is the last resort and would be the app's only running cost (NFR16.1). Open question for S3 (changed 2026-12-05, review R10-01; source: [Manage OAuth App Branding](https://support.google.com/cloud/answer/15549049));
  - unverified apps, including those asking for restricted scopes, are capped at 100 users for the life of the project, well above fewer than 10;
  - tokens then last.

  Source: [Google OAuth verification](https://developers.google.com/identity/protocols/oauth2/production-readiness/overview), [unverified apps](https://support.google.com/cloud/answer/13464323). Spike S3 confirms this.
- **Fallback if S3 fails** (sign-in blocked instead of warned, or tokens still expire): drop `drive` for `drive.file` plus the Google Picker. Each user picks the church template once, which grants the app access to it; copies, Trash and `appProperties` then work on files the app created. Full Google verification of the restricted scope is not pursued: a small group of operators known to the developer, who accept the warning and the 100-user cap, is Google's personal-use case. Removing those limits would need restricted-scope review; a third-party security assessment would apply only if the app stored or sent restricted data through its own server, which it does not (changed 2026-12-05, review R10-03; source: [Restricted-scope verification](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification)).
- The template is shared with each user as a viewer, with **"Viewers and commenters can see the option to download, print, and copy"** left on (`copyRequiresWriterPermission=false`); otherwise `files.copy` fails (F2). Every template version sits in one Drive folder shared that way, because a copy inherits its folder's sharing, not the original's (F6; added 2026-12-05, A-06). PPTs are created in each user's own Drive.
- The consent screen lets a user untick a scope, so the app checks the granted scopes after sign-in; a Drive or Slides 403 for insufficient scope asks the user to sign in again (added 2026-12-05, S-02). The `drive.file` plus Picker fallback is heavier than it looks: the Picker is a web widget the app would serve on the loopback address.
- **Slides write quota**: 60 write requests per minute per user. The app does not pace its writes; a rate-limited row write is retried once (D30, F2) (Changed 2026-12-06, simplification).

**ESV.** The key is in the setup file, and usage stays within the F4 limits. ESV keys have no expiry date.

**Expiry of each key** (all configured not to expire):

| Key | Expiry | Can still stop working when |
|---|---|---|
| Shared-library token (GitHub fine-grained PAT) | Set to **No expiration** at creation | The developer revokes it, or the token owner loses access to `AutoPPTData` |
| ESV API key | None | Crossway revokes it (D6, D7) |
| Google OAuth client ID and secret | None | The developer deletes or resets it, or Google deletes it after 6 months with no sign-ins or token use. Weekly use keeps it active. |
| Google refresh token (per user) | None once the app is *In production* (7 days in *Testing*) | The user revokes access or signs out; it goes 6 months unused; or the user signs in more than 100 times with the same client, which drops the oldest token. |

**Shared library**
- A fine-grained personal access token limited to `AutoPPTData` with *Contents: read/write* only, created with **No expiration** ([GitHub credential types](https://docs.github.com/en/organizations/managing-programmatic-access-to-your-organization/github-credential-types)). GitHub cannot limit a token to one folder, so it can write anything in `AutoPPTData`, including `config/`. The app itself only writes `hymns/`.
- Users need no GitHub accounts. Commits are made by the token owner, with the user's typed name in the message; that name is not verified. Git history is the undo for a bad write by the app, but not a guaranteed one: the same token can force-push or delete branches, and branch protection on a private repository needs GitHub Pro. **Accepted risk** (2026-12-05, review A-04): the users are trusted, there is no backup mirror and no GitHub Pro, and the developer backs `AutoPPTData` up locally now and then.

**Setup file**
- Whoever holds the file can:
  - change anything in `AutoPPTData`, including its history (an accepted risk, see Shared library above; not guaranteed recoverable);
  - use the shared ESV key and its quota (D7);
  - start a Google sign-in as this app, without access to anyone else's Drive.
- Mitigations: a token limited to one repo, the developer can revoke and reissue, and the app offers to delete the file after import (F8). The developer hands the file over in person or through an encrypted channel, not plain email.
- After import the same secrets, plus the user's Google refresh token, sit unencrypted in `secrets.json` (D25). Anyone who can log in as that user on that computer can read them. Accepted for fewer than 10 users; "Sign out of Google" and "Replace setup file" rewrite the file.
- Because nothing expires, a leaked file stays usable until the developer revokes its keys. Revoking the shared-library token stops "Save for everyone" and updates for every user until each gets a new setup file.
- Never committed: add `*.autoppt` to both repos' `.gitignore`.

**Bundled fonts.** Each font's licence file ships next to it in the app zip, as the GUST, OFL and Apache licences require.

---

## 11. Chinese support: design considerations (built later)

Expected scope (D14): Traditional-Chinese UI text, plus a separate Chinese template, possibly bilingual. v1 builds only the items marked **now**.

| Area | Consideration | v1 |
|---|---|---|
| UI text | Every string in UTF-8 `ResourceBundle`s; `messages_zh_TW` added later. The FlatLaf font falls back to a CJK font on both OSes. | **now**: no hard-coded strings |
| Templates | `app.yaml` lists templates with a `language`. Slide types and presets can be template-specific. | **now**: list-shaped config |
| Bible text | ESV is English-only and may not be translated. Chinese text needs another source, e.g. the public-domain 和合本 (CUV) in Traditional script, stored locally. A `BibleSource` interface lets ESV (remote) and CUV (local) coexist, and bilingual slides pair verses by number. Chinese references (約翰福音 3:16 / 約 3:16) need a local parser. | **now**: `BibleSource` interface |
| Hymns | A `language` field. Bilingual hymns need paired lines or blocks; the format is decided with the requirements. | **now**: field only |
| Line breaking | `BreakIterator` plus Chinese punctuation rules (no line starting with `，。；：！？、）」』`). The hymn splitter adds `，；！。`. | **now**: `LineBreaker` interface |
| Fonts | Noto Sans TC / Noto Serif TC, bundled and measured with the exact file (§7.4). | later |
| Dates | "2026年11月22日", with no ordinal superscript. | later |

---

## 12. Risks and spikes

| # | Risk | Spike (do first) |
|---|---|---|
| S1 | Measurement drifts from what Slides renders, so slides overflow or are under-filled. Sources: Century Gothic vs. TeX Gyre Adventor widths (regular and bold) and kerning; line spacing; the text box's inner padding. | Write sample verses, hymns, titles and announcements through the API into a test copy of the template. Compare Slides' line breaks and text heights (via the exported PDF) with the paginator's predictions. Derive the inner padding, check the line-spacing model, and only then set the safety margin in `layout.yaml`. If Adventor drifts too far, use the §7.4 fallback. |
| S2 | The hanging indent with a superscript number renders unevenly. | U3 builds the real hanging indent (`indentStart` / `indentFirstLine` at the verse text start, a tab after the number), then the first real Make slides run with a long passage is the test, judged by the developer in Google Slides: the first word of every verse (1-, 2- and 3-digit numbers) and every continuation line start at the same place. On failure, S2 is recorded as a fail and U3's Code Generation waits for the developer's decision; there is no spacing fallback (Changed 2026-12-12, u3-layout functional-design). The right-aligned source line and one numbered list (items 9 and 10, one that wraps) are checked in the same run (Changed 2026-12-08 and 2026-12-09, u3-layout functional-design). |
| S3 | Restricted `drive` scope in an unverified production app behaves differently than expected. | Sign in with a Gmail account that is not listed as a test user. Pass if the "unverified app" warning can be clicked through (fail if access is blocked) and the app still works on day 8. On failure, use the §10 fallback. |
| S4 | Users are confused by the unsigned-app warnings on first run. | First-run guide with screenshots. |

---

## 13. Open questions

- **For spike S3 (added 2026-12-05, review R10-01):** does the Google console publish an External app to In production without homepage and privacy-policy links? If not, is a free GitHub Pages site of the project owner accepted as a verified authorized domain? A paid domain is the last resort and would be the app's only running cost (NFR16.1). See §10 and `docs/google-setup.md`.

---

## 14. Next steps (AI-DLC)

1. Review this draft.
2. Run spikes S1–S3. They confirm measured pagination with bundled fonts, the indent and alignment built-ins, and the sign-in model.
3. AI-DLC Inception: requirements and user stories from §6–§7, application design from §8–§9, then a delivery plan. Suggested units:
   - `core-layout` (paginator, fonts, passage, hymn, text blocks);
   - `esv`;
   - `library` (hymn sync and save);
   - `google` (template reader, slide writer, cleanup);
   - `app-shell` (slide list, editors, setup wizard, errors, i18n bundles);
   - `packaging`.

   (Changed 2026-12-05, A-05.) The units actually planned are U1 to U7 in the units-generation record. Hymn migration stays in U5; the service-builder unit (U4) gets a read-only hymn picker (choose a hymn, its lyrics shown, no editing or saving) and a test set of about 5 hymns hand-picked from the archive, so its demo runs before U5.
