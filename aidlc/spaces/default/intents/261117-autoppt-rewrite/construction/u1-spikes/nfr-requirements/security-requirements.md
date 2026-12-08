# Security Requirements: u1-spikes

Unit U1 (kind `spec`) has no app code and ships nothing: it is the record of spikes S1 to S3 (`construction/u1-spikes/functional-design/functional-spec.md`). Its security requirements therefore cover only the record and the way the spikes were run. Every point below follows from the inception requirements (`inception/requirements-analysis/requirements.md`) and the project rules, as the developer confirmed in `nfr-requirements-questions.md` (Q1, and Q2, which corrects which services the spikes used; 2026-12-08). The contracts in `inception/contract-design/contract-summary.md` set no U1 boundary, because U1 owns no component.

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR9.1 | The spike record and its evidence hold no key, token or other setup-file secret: no Google client secret, refresh or access token, ESV key or library token, in the record, the questions file or any pasted output. Evidence names a checklist line, a commit or the person's answer, never a value from `secrets.json` or the setup file. | NFR9; project rule "NEVER write keys, tokens or other setup-file secrets to logs or support details" | A text search of `construction/u1-spikes/` for the known secret values finds none |
| NFR10.1 | The spikes sent data only to the services the U2 app is allowed to use: Google (Slides, Drive and sign-in, with the developer's own account), the shared library on GitHub, the ESV service (the passage text on S1's slides) and the update check. No other service received data. S1 and S3 ran in the U2 app unchanged (`./gradlew :app:run`, with `-PdevConfigDir` changing only where the configuration files are read from) (Changed 2026-12-08, u1-spikes nfr-requirements, Q2). | NFR10; Q2 | S1 and S3 ran in the U2 app unchanged, whose network use U2's own NFR10.1 (`construction/u2-first-slice/nfr-requirements/security-requirements.md`) already bounds |
| NFR15.1 | S1 keeps the template font: Century Gothic, measured with the bundled TeX Gyre Adventor. The S1 fallback (a Google Fonts family) is not used, so no other font is added. | NFR15; functional-spec S1 | `fonts.yaml` in AutoPPTData maps only Century Gothic and Century Gothic Bold, each to its TeX Gyre Adventor measurement font (Changed 2026-12-08, u1-spikes nfr-requirements) |
| NFR16.1 | The spikes need only free services: a personal Google account with Google Slides, Drive and the Google Cloud project's free OAuth client, the shared library on GitHub, the ESV service, and the update check (a fake in U2, so it received no data) (Changed 2026-12-08, u1-spikes code-generation). S3 passed without homepage or privacy-policy links, so no paid domain is needed (Changed 2026-12-08, u1-spikes nfr-requirements). | NFR16; functional-spec S3 | Every service in this row is free to use for this app (constraint-register.md C-T8); none needs payment |
| NFR18.1 | The spike results call the output "PPT" or "slides", never "deck". | NFR18; project rule | A text search of the spike results (`functional-design/functional-spec.md`, `rules.md`, `entities.md`) for "deck" finds none, ignoring lines that quote the rule itself, as inception NFR18 excludes project documents that quote it (Changed 2026-12-08, u1-spikes nfr-requirements) |

S2's network use, when U3 runs it, falls under U3's own coverage of NFR10 (Changed 2026-12-08, u1-spikes nfr-requirements).

## Threat considerations

U1 has no code, no stored data and no network endpoint, so there is no attack surface of its own. The one risk is a secret pasted into the record as evidence; NFR9.1 covers it. The sign-in risks S3 tested (an unverified app, the restricted `drive` scope) belong to U2's design, which already covers them (`construction/u2-first-slice/nfr-requirements/security-requirements.md`).

## Requirements that do not apply to U1

| Inception NFR | Why not |
|---|---|
| NFR1, NFR2, NFR3 | Speed, start-up and size are properties of the app; U1 has no code. U2 and U4 cover them. |
| NFR4 | Operating systems: U1 ships nothing. |
| NFR5, NFR6, NFR7 | Ease of use, slide quality and legacy retirement are checked on the finished app over real Sundays. |
| NFR8 | Keyboard and contrast: U1 has no screen. |
| NFR11 | Reliability of typed work: U1 stores no user data. |
| NFR12 | Data compatibility: U1 writes no app file; the values it records live in AutoPPTData, which U2 already reads with its `schemaVersion` rule. |
| NFR13, NFR14 | Testing and code style: U1 has no code. |
| NFR17 | Release safety: U1 is not released. |
