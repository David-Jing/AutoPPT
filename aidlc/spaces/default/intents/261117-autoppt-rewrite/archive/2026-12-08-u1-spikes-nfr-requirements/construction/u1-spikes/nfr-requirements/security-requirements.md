# Security Requirements: u1-spikes

Unit U1 (kind `spec`) has no app code and ships nothing: it is the record of spikes S1 to S3 (`construction/u1-spikes/functional-design/functional-spec.md`). Its security requirements therefore cover only the record and the way the spikes were run. Every point below follows from the inception requirements (`inception/requirements-analysis/requirements.md`) and the project rules, as the developer confirmed in `nfr-requirements-questions.md` (Q1, 2026-12-08). The contracts in `inception/contract-design/contract-summary.md` set no U1 boundary, because U1 owns no component.

| ID | Requirement | Source | Check |
|---|---|---|---|
| NFR9.1 | The spike record and its evidence hold no key, token or other setup-file secret: no Google client secret, refresh or access token, ESV key or library token, in the record, the questions file or any pasted output. Evidence names a checklist line, a commit or the person's answer, never a value from `secrets.json` or the setup file. | NFR9; project rule "NEVER write keys, tokens or other setup-file secrets to logs or support details" | A text search of `construction/u1-spikes/` for the known secret values finds none |
| NFR10.1 | The spikes talk only to Google: S1 and S3 used the developer's own Google account with the real Slides, Drive and sign-in services, through the app U2 built. No other service received data. S2, run later in U3, follows the same rule. | NFR10 | Review of the record: every evidence item is a Google result or a local file |
| NFR15.1 | S1 keeps the template font: Century Gothic, measured with the bundled TeX Gyre Adventor. The S1 fallback (a Google Fonts family) is not used, so no other font is added. | NFR15; functional-spec S1 | `fonts.yaml` in AutoPPTData names only Century Gothic and Century Gothic Bold |
| NFR16.1 | The spikes need only free services: a personal Google account, Google Slides and Drive, and the Google Cloud project's free OAuth client. S3 passed without homepage or privacy-policy links, so no paid domain is needed. | NFR16; functional-spec S3 | Review of the record |
| NFR18.1 | The record calls the output "PPT" or "slides", never "deck". | NFR18; project rule | A text search of `construction/u1-spikes/` for "deck" finds none |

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
