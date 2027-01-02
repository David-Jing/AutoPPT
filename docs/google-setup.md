# Setting up Google, the template and the shared library

This note is for the developer. It says how to set up the Google Cloud project, the template folder in Drive and the shared-library token that AutoPPT needs, and how to keep them working. Operators never see any of this: they only get the setup file.

No secret value belongs in this file or anywhere else in this repository. The Google client id and secret, the ESV key and the shared-library token go only into the setup file you hand to each operator, and from there into each operator's own `secrets.json`. Name every setup file with the `.autoppt` ending (for example `AutoPPT setup.autoppt`). Both repositories ignore that ending, so a setup file is never committed by accident. The app accepts any file name.

## 1. The Google Cloud project

Use your own Google Cloud project. It costs nothing.

1. In the [Google Cloud console](https://console.cloud.google.com/), create a project (for example "AutoPPT").
2. Under **APIs & Services → Library**, turn on two APIs:
   - **Google Slides API**
   - **Google Drive API**

No other API is needed.

## 2. The consent screen

The consent screen is what Google shows an operator the first time they sign in. Set it up under **Google Auth Platform** (older consoles call it **APIs & Services → OAuth consent screen**).

1. **Audience / User type: External.** Operators sign in with their personal Gmail accounts, so the app cannot be Internal.
2. **App name and support e-mail**: anything the operators will recognise, for example "AutoPPT" and your own address.
3. **Branding links (only if the console asks for them).** Google's help says a **homepage** and a **privacy policy** link are required for External apps in production, but ties that to submitting for verification, which AutoPPT never does ([Manage OAuth App Branding](https://support.google.com/cloud/answer/15549049)). It is not clear whether the console blocks publishing without them. So:
   1. **First**, leave the links empty and try to publish to In production (step 5). If the console accepts it, you are done with branding.
   2. **Only if the console refuses**, put two short pages on a free GitHub Pages site for the project owner's account (`<user>.github.io`): a homepage that says what AutoPPT is, and a privacy policy. The policy should say that AutoPPT runs on each operator's own computer; that it uses the Slides and Drive access only to copy the church template into the operator's own Drive, fill in the week's slides and move the operator's previous PPT made by the app to the Trash; that the sign-in, the keys and the settings stay in a private file on that computer; and that no Google data is sent anywhere except to Google itself. Verify the site in [Google Search Console](https://search.google.com/search-console) with the Google account that owns the Cloud project, add it under **Branding → Authorized domains**, and enter the two links.
   3. **Last resort:** if Google will not accept the GitHub Pages site, use a paid domain. That would be the app's only running cost (the app is meant to cost nothing to run), so record it in `docs/decisions.md` first.
4. **Scopes (Data Access)**: add exactly these two:
   - `https://www.googleapis.com/auth/presentations` (Slides)
   - `https://www.googleapis.com/auth/drive` (Drive)

   The app needs the full `drive` scope because it copies a template it did not create. `drive.file` cannot do that. The app checks after each sign-in that both were granted; if an operator unticks one, nothing is saved and they are asked to allow all access and sign in again.
5. **Publishing status: In production.** Press **Publish app** and do **not** submit the app for verification.
   - In *Testing* status, Google ends every sign-in after 7 days, so operators would have to sign in again every week. In production, sign-ins last.
   - Because the app is not verified, Google shows a "Google hasn't verified this app" warning when an operator grants access ([Unverified apps](https://support.google.com/cloud/answer/7454865)). The warning names the app "AutoPPT". Tell operators to choose **Advanced**, then continue to AutoPPT, then check that both kinds of access (Slides and Drive) are ticked and allow them. They see the warning again whenever access has to be granted again, for example after they remove the app's access or after a sign-in ended.
   - An unverified app that asks for the `drive` scope is capped at **100 users for the life of the project**. AutoPPT has fewer than 10 operators, so this is far from the limit, but every new Google account that signs in counts towards it, test accounts included.

Verification is not pursued. AutoPPT is used by a small group of operators you know personally, who accept the warning and the 100-user cap, which is the personal-use case Google allows without verification ([Restricted-scope verification](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification)). Removing the warning and the cap would need Google's restricted-scope review, because `drive` is a restricted scope. A yearly third-party security assessment would apply only if AutoPPT ever stored or sent restricted Google data through a server of its own, which it does not: it runs on each operator's computer and talks only to Google.

## 3. The OAuth client

1. Under **Google Auth Platform → Clients** (older consoles: **APIs & Services → Credentials → Create credentials → OAuth client ID**), create **one** client of type **Desktop app**.
2. No redirect address needs to be entered. A Desktop client accepts the app's sign-in reply on `127.0.0.1`, which is how AutoPPT receives it.
3. Copy the **client id** and **client secret** straight into the setup file (`googleClientId` and `googleClientSecret`). Do not paste them anywhere else: not in this repository, not in a CI secret, not in an e-mail.

All operators share this one client. The client id and secret are the same in every operator's setup file.

### Keeping the client alive

- **Google deletes an OAuth client after 6 months with no sign-ins and no token use.** Normal weekly use of the app keeps it active. If the app is not used for a long stretch (for example over a summer break), sign in once yourself, or make one PPT, at least every few months.
- A deleted client shows up for operators as "Ask the developer for a new setup file." when the app refreshes its sign-in, and as Google's own error page at sign-in (the app then shows that the sign-in was cancelled, with the same advice). To fix it, create a new Desktop client in the same project and hand out a new setup file.
- An operator who signs in more than 100 times with the same client loses their oldest sign-in. This only matters if someone keeps signing out and in again.
- An operator's sign-in also ends if they remove AutoPPT's access in their Google account, or if it goes unused for 6 months. The app then asks them to sign in again.

## 4. The template folder in Drive

Every operator copies the template into their own Drive each week, so each of them needs to be able to see it and copy it.

1. Keep **every template version in one Drive folder**. Share the folder (not just one file) as **Viewer** with every operator's Google account.
2. On each template file, leave **"Viewers and commenters can see the option to download, print, and copy"** turned on (under **Share → settings**). If it is off, the copy fails and the operator sees that the template can't be used.
3. **Edit the template on a copy**, never on the version in use:
   1. Make a copy of the current template.
   2. Edit the copy and run `./gradlew :app:checkTemplate -PtemplateId=<copy id>` on it until it passes, then make one PPT from the copy and look at it. The check compares the template with this computer's copy of the shared library as last synced and downloads nothing; after pushing a configuration change, open AutoPPT or choose Check for updates first, or add `-PdevConfigDir=../AutoPPTData/config`.
   3. **Check the new copy is inside the shared template folder.** A Drive copy does not keep the original's sharing; it only gets the sharing of the folder it sits in. A copy left in "My Drive" outside that folder would stop every operator's run.
   4. Only then put the new copy's id in place of the old one in `config/app.yaml` in `AutoPPTData` (the template's `presentationId` in the `templates` list; `id` is only the template's name in the configuration and is used when `presentationId` is left out), and commit it there.
4. Keep the older versions in the folder until the new one has been used on a Sunday, so you can swap the id back if something is wrong.

The operators' finished PPTs are made in each operator's own Drive, not in this folder.

## 5. The shared-library token

The app reads hymns and configuration from the private `AutoPPTData` repository, and saves new and edited hymns there. It uses one GitHub token, shared by every operator through the setup file. Operators need no GitHub account, and the app never shows them the word.

Create it in GitHub under **Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**:

| Setting | Value |
|---|---|
| Resource owner | The account that owns `AutoPPTData` |
| Expiration | **No expiration** |
| Repository access | **Only select repositories**: `AutoPPTData` |
| Repository permissions | **Contents: Read and write**. Nothing else (GitHub adds Metadata: Read-only by itself) |

Put the token in the setup file as `libraryToken`, and the repository (`<owner>/AutoPPTData`) as `libraryRepository`. Do not store the token anywhere else.

What to know about this token:

- GitHub cannot limit a token to one folder, so it can change anything in `AutoPPTData`, `config/` included. The app itself only writes `hymns/`.
- **It can also rewrite the repository's history**: force-push or delete branches. Branch protection that would stop this needs GitHub Pro on a private repository. **This is an accepted risk**: the operators are trusted, there is no backup mirror and no GitHub Pro. Git history is therefore not a guaranteed undo. Back `AutoPPTData` up locally now and then (for example a fresh `git clone --mirror` into a dated folder).
- Because it never expires, a lost setup file stays usable until you revoke the token. If a setup file is lost, revoke the token in the same GitHub page, create a new one, and hand every operator a new setup file. Until they load it, their app can't get hymn updates.
- Keep `AutoPPTData` to `hymns/` and `config/` only. The app's first download fetches the whole repository as one archive, with a 5-minute time limit and no size limit, so extra files only make it slower.

## 6. Handing out the setup file

The setup file holds the Google client id and secret, the ESV key, the shared-library token and the repository name. Whoever has it can use all of them.

- Hand it over in person or through an encrypted channel, never by plain e-mail.
- The app offers to delete it after loading it. Encourage operators to accept.
- When you replace any value, make a new setup file and give it to every operator. They load it through **Settings → Replace setup file**.
- If you replace the Google client (its id and secret) with one from a different Google Cloud project, AutoPPT can no longer find the PPTs it made before: the app marks its files with a private Drive property (`appProperties`), which Google restricts to "your app". Whether a new client in the same project still sees them is not confirmed. If old PPTs stop being cleaned up after a client change, ask each operator to delete their old AutoPPT PPTs by hand once; after that, clean-up works as before.
