# U2 manual test checklist (walking skeleton)

This checklist is for the developer's own run of the U2 walking skeleton before approving it. It checks what the automated tests cannot: real Google sign-in, the real template, the real ESV and shared-library services, real windows, keyboard use, and real file permissions.

Tick each box. Where a line says **Record**, write the value or what you saw, because it feeds a spike (S1 to S3) or a provisional setting. If a check fails, note the section and step and copy the last lines of the log (section 8).

U2 builds only the start-up screen, the four-step setup wizard and a temporary "slice" window with one passage field. The main window, hymns, Settings and the clean-up of earlier PPTs come in later units, so this checklist doesn't test them.

## 0. Before you start

- [ ] **CI is green.** The latest `Build` run on `main` passed on all three runners (`windows-2025`, `macos-15`, `macos-15-intel`).
- [ ] **AutoPPTData is pushed.** `config/` is on `main` in the AutoPPTData repository on GitHub.
- [ ] **Google project is set up** as in `docs/google-setup.md`: Slides API and Drive API on, a Desktop OAuth client, consent screen External.
- [ ] **Spike S3: publish without branding links.** Try to set the consent screen to **In production** without homepage or privacy-policy links.
  - **Record:** did Google allow it? If not, what did it say?
- [ ] **Template tags.** In the v3 template, each slide's speaker notes hold its `autoppt:` tag, as listed in §2.3 of the design doc. The slice run uses the Bible Passage slide, slide 2, tagged `autoppt:title-text 2`. That one is the minimum; add the rest now so the later "Check template" has them.
- [ ] **Setup file.** A YAML file (for example `david.autoppt`) kept outside both repositories:

  ```yaml
  schemaVersion: 1
  googleClientId: "<client id>"
  googleClientSecret: "<client secret>"
  esvKey: "<ESV key>"
  libraryToken: "<fine-grained token for AutoPPTData, Contents read/write>"
  libraryRepository: "<owner>/AutoPPTData"
  ```

  Also make four broken copies for section 2: one with a wrong `esvKey`, one with a wrong `libraryToken`, one with `schemaVersion: 2`, and any plain `.txt` file.
- [ ] **Start from nothing.** Quit any running AutoPPT, then move this folder aside if it exists: `~/Library/Application Support/AutoPPT` on macOS, or `%APPDATA%\AutoPPT` on Windows.

## 1. First start and the internet check

Run `./gradlew :app:run` in a normal terminal, in `/Users/david/Documents/AutoPPT`.

- [ ] The start-up screen shows the version, then "Checking your internet connection…", then "Checking for updates…", then opens **Step 1 of 4: Setup file**. It does not show "Getting ready…" on a first start.
- [ ] **Record:** roughly how long from launch to the wizard (target: under 10 s).
- [ ] Closing the wizard window quits the app.

## 2. Wizard step 1: setup file

In each failing case below, Next stays off and nothing is saved.

- [ ] **The `.txt` file** shows `⚠ This isn't a setup file AutoPPT can read. Ask the developer for a new setup file.`
- [ ] **`schemaVersion: 2`** shows `⚠ This setup file needs a newer version of AutoPPT. Ask the developer for the new version.`
- [ ] **A wrong `esvKey`** shows `⚠ The scripture key doesn't work. Ask the developer for a new setup file.`
- [ ] **A wrong `libraryToken`** shows `⚠ Shared library access doesn't work. Ask the developer for a new setup file.`
- [ ] **The real setup file**, by drag and drop and again by **Browse…**, shows `✔ Scripture text is ready` and `✔ Shared library access is ready`. Next turns on.
- [ ] "Delete the setup file now" deletes the file you dropped and shows `✔ The setup file was deleted.` Keep a copy elsewhere first.
- [ ] **No technical words.** Nowhere in any window do the words GitHub, repo, commit, API, token or deck appear.

## 3. Wizard step 2: your name

- [ ] The name field has the focus. Next is off while the field is empty.
- [ ] Type a name and choose Next. It is saved.
- [ ] Back, then Next again, keeps the name. Back to step 1 keeps the accepted setup file.

## 4. Wizard step 3: Google sign-in

- [ ] **Waiting.** Choose Sign in with Google. The browser opens and the app shows `⟳ Waiting for you to sign in in your browser…`. Sign in and Back are off; Cancel is on and has the focus.
- [ ] **Cancel.** Choose Cancel. The wait ends at once with `⚠ If Google showed an error, ask the developer for a new setup file.` The window doesn't freeze.
- [ ] **Missing access.** Sign in again, but on Google's consent screen untick Slides or Drive access. The app shows `⚠ Please allow all the requested access and sign in again.` Nothing is saved.
- [ ] **Unverified-app warning (spike S3).** Sign in normally. Google shows "Google hasn't verified this app". Choose Advanced, continue, tick both kinds of access, and allow.
  - **Record:** what name or label Google showed for the app.
- [ ] After allowing, the browser shows a short "done" page. The app shows `✔ Signed in with Google` and Next turns on.
- [ ] **Escape** does nothing on any wizard step.

## 5. Wizard step 4: shared library

- [ ] While downloading: `Downloading the shared library…` with a progress bar. Back and Finish are off.
- [ ] Then `✔ Shared library is ready`. Finish turns on, is the default button and has the focus.
- [ ] **Record:** roughly how long the download took (target: 30 s for the first download).
- [ ] Finish opens the slice window, which greets you with "Hi <your name>".

## 6. Slice window: one passage into a real PPT

- [ ] The **?** button shows the help with the examples that work and the ones that don't.
- [ ] **An empty field.** Make slides shows `⚠ Choose a passage`. No run starts and no PPT is made.
- [ ] **A misspelt reference**, `Jhon 3:16`. The field shows `⚠ We couldn't find 'Jhon 3:16'`, the row shows `⚠ Problem: We couldn't find 'Jhon 3:16'`, and no PPT is made.
- [ ] **A short passage**, `John 3:16`. The row goes `⟳ In progress`, then `✔ Done`. Make slides is off during the run. A "Your PPT" link appears, and the PPT opens in the browser (or use **Copy link**).
  - **Record:** how long it took. U2 has no target for this; the full-service target comes in U4.
- [ ] **A long passage**, `Psalm 119:1-24`, spreads over several copies of the passage slide with no text running out of its box. U2 doesn't add a title to these slides.
- [ ] **Two passages**, `Psalm 23; Romans 8:28`. Each starts on a new slide.
- [ ] **More than 500 verses**, `Psalms`. Expected: `⚠ Problem: This passage is too long for one request. Choose a shorter passage.` and no PPT.
  - **Record:** what actually appeared. ESV's real wording for this case hasn't been confirmed yet.

## 7. Check the generated PPT in Google Slides

- [ ] It is in your Drive and opens.
  - **Record:** its file name. U2 doesn't name it after the service yet.
- [ ] **Only the generated slides.** The PPT contains only the passage slides, in order. No original template slide is left.
- [ ] **No speaker notes.** Every slide's notes are empty, so none of the `autoppt:` tags show.
- [ ] **Text fits (spike S1).** Google wraps the passage text itself. Every slide's text stays inside its box, and the split between slides looks close to what you'd expect.
  - **Record:** any slide where Google wrapped earlier than expected, or the text ran too low. This sets `safetyMargin`, `sideInset` and `verseGap`.
- [ ] **Fonts (spike S2).** The passage text is Century Gothic at the template's size.
  - **Record:** any slide at the wrong size, which would mean the size is inherited from the layout.
- [ ] **Reference.** The reference, starting with "—", is the last paragraph, set to the right, on the last slide of each passage. For `Psalm 23; Romans 8:28`, each passage has its own. It never appears on an earlier slide.
- [ ] **A second run** makes another PPT and leaves the earlier one in Drive. Clean-up of earlier PPTs comes in U4.

## 8. Files, permissions and logs

On macOS, in Terminal:

```sh
ls -la ~/Library/Application\ Support/AutoPPT
ls -la ~/Library/Application\ Support/AutoPPT/logs
```

- [ ] The `AutoPPT` folder and `logs/` are `drwx------` (owner only). `secrets.json` and `settings.json` are `-rw-------`.
- [ ] `library/` holds `config/` and `complete.json`. It holds `hymns/` only once AutoPPTData has at least one hymn.
- [ ] **No secrets or passage text in any log file.** Run this script. It reads the saved secrets and checks every `autoppt*.log`, printing only names and counts, so no secret ends up in your shell history:

  ```sh
  python3 - <<'EOF'
  import json, glob, os
  d = os.path.expanduser("~/Library/Application Support/AutoPPT")
  s = json.load(open(f"{d}/secrets.json"))
  logs = "".join(open(p, errors="replace").read() for p in glob.glob(f"{d}/logs/autoppt*.log"))
  for k in ("googleClientSecret", "esvKey", "libraryToken", "googleRefreshToken"):
      v = s.get(k) or ""
      print(k, "found" if v and v[:12] in logs else "not found")
  print("passage text", "found" if "For God so loved the world" in logs else "not found")
  EOF
  ```

  Every line should say `not found`.
- [ ] Each start-up step in the log shows how long it took.

## 9. Failure cases

- [ ] **Already open.** Start the app a second time while it runs. It shows "AutoPPT is already open." and the second copy quits after OK.
- [ ] **Lost connection.** With text typed in the passage field, turn Wi-Fi off. Within about 5 seconds a cover appears: `⚠ You're not connected to the internet. Connect, then choose Try again.`
  - [ ] The cover blocks the window behind it, has Try again and Quit, and Escape does nothing.
  - [ ] Try again with Wi-Fi still off checks at once and the cover stays.
  - [ ] Turn Wi-Fi on. The cover goes away by itself within about 5 seconds, and the typed passage is still there.
- [ ] **Offline at start-up.** Start the app with Wi-Fi off. The not-connected screen appears, and Escape does nothing.
- [ ] **Lost connection during Make slides.** Turn Wi-Fi off just after Make slides starts. The run stops with "The internet connection was lost". If a copy had already been made, the app reports it as incomplete with its link and leaves it in Drive.
- [ ] **No access to the template.** Temporarily remove your own access to the template, or put a wrong template id in a local copy of `app.yaml`. Make slides shows "Ask the developer to share the slide template with your Google account and allow copying." and no PPT is made. Put it back afterwards.
- [ ] **Sign-in expired.** Remove AutoPPT's access at [Google account permissions](https://myaccount.google.com/permissions), then run Make slides. Expect `⚠ Please sign in with Google again.` and a Sign in again button. Choose it: the sign-in step opens on its own, and after signing in you're back in the slice window with your passage kept.
- [ ] **Second start.** Quit and start again. It shows "Getting ready…", goes straight to the slice window with no wizard, and the hymn library refreshes quickly.
- [ ] **Interrupted first download.** With a fresh app-data folder, quit the app during the shared-library download (section 5). The next start downloads it again instead of treating the half download as complete.
- [ ] **Crash recovery.** Force-quit the app (Activity Monitor → Force Quit) and start it again. It starts normally, because the lock was released.

## 10. Keyboard and contrast (one pass)

- [ ] Go through the start-up screen, every wizard step, the cover and the slice window using only Tab, Shift-Tab, Enter and Space. Every control can be reached, the focus order is sensible, and Enter triggers the default button.
- [ ] All text is easy to read on the light theme. The target is at least 4.5:1 contrast.

## 11. Windows (one pass, if a Windows PC is available)

From the AutoPPT checkout, on a PC with Java 21: in PowerShell run `.\gradlew.bat :app:run`; in `cmd.exe` run `gradlew.bat :app:run`.

- [ ] Sections 1 to 6 work.
- [ ] In PowerShell, `icacls "$env:APPDATA\AutoPPT"` lists only your own account, with no inherited entry. SYSTEM or any other account counts as a failure.
  - **Record:** the exact output.

## 12. When you're done

- [ ] Send me the **Record** items and any failures. I'll update `layout.yaml`, record the spike results and make any fixes.
- [ ] If everything passes, approve the walking-skeleton checkpoint.
