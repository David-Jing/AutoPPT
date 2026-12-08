# Security Design: u1-spikes

Unit U1 (kind `spec`) has no app code; its product is the spike record (`construction/u1-spikes/functional-design/functional-spec.md`). This design says how the five requirements in `construction/u1-spikes/nfr-requirements/security-requirements.md` are met by the way that record is kept and the way the spikes were run, as the developer confirmed in `nfr-design-questions.md` (Q1, 2026-12-08). The tools used are those in `nfr-requirements/tech-stack-decisions.md`. U1 owns no component and crosses no contract boundary in `inception/contract-design/contract-summary.md`, so no boundary control is needed.

## Design per requirement

| Requirement | Design | How it is checked |
|---|---|---|
| NFR9.1 No secrets in the record | Evidence by reference only. Each result names where its evidence is (a checklist line, a commit, or an answer in a questions file) and never copies a value from `secrets.json`, the setup file or a log. Measured values (padding, layout and font settings) are not secrets and are written out. | Before U1's checkpoint, a text search of `construction/u1-spikes/` for the saved secret values (the Google client secret, the refresh token, the ESV key and the library token from `secrets.json`, compared by a short prefix as the manual checklist's log check does, so no secret is typed into the shell) finds none. |
| NFR10.1 Data only to the allowed services | No spike tool of its own. S1 and S3 ran in the U2 app unchanged (`./gradlew :app:run`; `-PdevConfigDir` changes only where the configuration files are read from), so their network use is exactly U2's, which U2's own NFR10.1 bounds to Google, the shared library on GitHub, the ESV service and the update check. In U2 the update check is a fake (`FakeReleaseChecker`, bound in `app/src/main/java/autoppt/app/AppModule.java`), so it received no data. The padding was read in the Google Slides editor, by hand. | The record names only the U2 app and the Google Slides editor as tools; U2's NFR10.1 check (a network capture of a full start-up and one-row run) covers the app. |
| NFR15.1 One template font | The S1 values are kept in AutoPPTData `config/fonts.yaml`, which maps only Century Gothic and Century Gothic Bold, each to its TeX Gyre Adventor measurement font. No font file is added to the app, and the Google Fonts fallback is not used. | Read `fonts.yaml`: two entries under `fonts`, the same two under `metrics`. |
| NFR16.1 Free services only | The spikes use only services already free for this app: a personal Google account with Slides, Drive and the free OAuth client, the shared library on GitHub, the ESV service, and the update check (a fake in U2). S3 passed without branding links, so no domain is bought. | Every service in this row is free (constraint-register.md C-T8). |
| NFR18.1 "PPT" or "slides", never "deck" | The spike results are written with "PPT" and "slides" only. | A text search of `functional-design/functional-spec.md`, `rules.md` and `entities.md` for "deck" finds none, ignoring lines that quote the rule. |

## Threats

U1 has no code, no stored data and no network endpoint, so it adds no attack surface. The one risk is a secret pasted into the record as evidence, which the by-reference rule and the search above cover. The sign-in risks S3 tested (an unverified app and the restricted `drive` scope) are designed in U2 (`construction/u2-first-slice/nfr-design/security-design.md`).

## Designs that do not apply

Performance, scalability, reliability, observability and logical-component designs are for running code. U1 has none (unit-of-work.md U1, "No app code"; deployment model none), so they are not written.
