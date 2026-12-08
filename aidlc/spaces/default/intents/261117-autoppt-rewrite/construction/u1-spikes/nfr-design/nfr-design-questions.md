# NFR Design Questions: u1-spikes

Unit U1 (kind `spec`) has no app code. Its NFR Design says how the five requirements from NFR Requirements (`construction/u1-spikes/nfr-requirements/security-requirements.md`) are met by the way the spike record is kept. Your documents already settle each one. Confirm them, or say which need changing.

## Q1. What your documents already answer

1. **No secrets in the record (NFR9.1).** Evidence is kept by reference only: a checklist line, a commit, or your answer in a questions file. No value is copied from `secrets.json`, the setup file or a log. Before U1's checkpoint, the record is searched for your saved key and token values. Source: NFR9.1, and project.md "NEVER write keys, tokens or other setup-file secrets to logs or support details".
2. **Data only to the allowed services (NFR10.1).** The spikes ran in the U2 app unchanged, so their network use is exactly U2's. U2's own NFR10.1 bounds it to Google, the shared library on GitHub, the ESV service and the update check. In U2 the update check is a fake (`FakeReleaseChecker`, bound in `AppModule`), so in practice it received no data. No extra tool or script talked to a network service. Source: NFR10.1 and Q2 of NFR Requirements; U2 `security-requirements.md` NFR10.1; `app/src/main/java/autoppt/app/AppModule.java`.
3. **One template font (NFR15.1).** `fonts.yaml` keeps only the Century Gothic and Century Gothic Bold mappings to TeX Gyre Adventor, and no font file is added to the app. Source: NFR15.1; AutoPPTData `config/fonts.yaml`.
4. **Free services only (NFR16.1).** Every service the spikes used is free for this app (constraint-register.md C-T8), and no paid domain was needed. Source: NFR16.1.
5. **"PPT" or "slides", never "deck" (NFR18.1).** The spike results use only "PPT" or "slides", checked by a text search of `functional-spec.md`, `rules.md` and `entities.md` that ignores lines quoting the rule. Source: NFR18.1.
6. **The other kinds of design do not apply.** Performance, scalability, reliability, observability and logical components are designs for running code; U1 has none, so this stage writes only `security-design.md` and its traceability. Source: unit-of-work.md U1, "No app code"; the NFR Requirements record.

A. All correct
B. Some need changing (say which and how)
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- No secrets in the record (NFR9.1): evidence is kept by reference only (a checklist line, a commit or an answer), and the record is searched for the saved key and token values before U1's checkpoint.
- Data only to the allowed services (NFR10.1): the spikes ran in the U2 app unchanged, so their network use is bounded by U2's NFR10.1 (Google, the shared library on GitHub, the ESV service and the update check); the update check is a fake in U2 and received no data, and no extra tool talked to a network service.
- One template font (NFR15.1): `fonts.yaml` keeps only the Century Gothic and Century Gothic Bold mappings to TeX Gyre Adventor, and no font file is added.
- Free services only (NFR16.1): every service used is free for this app (C-T8), and no paid domain was needed.
- "PPT" or "slides", never "deck" (NFR18.1): checked by a text search of the spike results that ignores lines quoting the rule.
- Only `security-design.md` and its traceability are written; performance, scalability, reliability, observability and logical-component designs do not apply, because U1 has no code.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
