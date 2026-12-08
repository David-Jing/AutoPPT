# Code Summary: u1-spikes

Unit U1 (kind `spec`) has no app code. This stage carried out the approved plan of finishing tasks for the spike record (`code-generation-plan.md`, approved 2026-12-08). No application source file was created, changed or deleted, and no test was written, because U1 has no code.

## What each step changed

| Step | Change | File |
|---|---|---|
| 1 | The NFR9.1 check now searches `construction/u1-spikes/` and `docs/manual-test-checklist.md`, says access tokens are covered by the by-reference rule only, and says the result goes under "Record checks" | `nfr-design/security-design.md` |
| 2 | The developer ran the secret search in his own terminal; all four saved values not found; recorded | `functional-design/functional-spec.md`, "Record checks" |
| 3 | NFR10.1 now names all four tools the spikes used (the U2 app, the Google Slides editor, the Google Cloud console and git pushing to AutoPPTData), each reaching only an allowed service | `nfr-design/security-design.md` |
| 4 | The unverified-app reference now points at U2's infrastructure-design Q5 and `docs/google-setup.md`; the U2 security design is kept for the `drive` scope | `nfr-design/security-design.md` |
| 5 | NFR16.1 lists the update check (a fake in U2) among the free services | `nfr-requirements/security-requirements.md` |
| 6 | §10 now says Google shows the app as "AutoPPT" (spike S3); knowledge catalog synced (1 change); the U1 record says the document was updated | `aidlc/spaces/default/knowledge/documents/high-level-design.md`; `functional-design/functional-spec.md` |
| 7 | The NFR18.1 search (no match) and the NFR15.1 read of `fonts.yaml` (only the two Century Gothic mappings) recorded | `functional-design/functional-spec.md`, "Record checks" |
| 8 | U1's results marked final as of 2026-12-08 | `functional-design/functional-spec.md` |
| 9 | This file, `traceability.json` and an empty `source-manifest.json` | `code-generation/` |

Every edited document was first copied to `archive/2026-12-08-u1-spikes-code-generation/`, and each change is marked "(Changed 2026-12-08, u1-spikes code-generation)".

## Record check results (2026-12-08)

- NFR9.1 secret search: `googleClientSecret`, `googleRefreshToken`, `esvKey` and `libraryToken` not found.
- NFR18.1 word search: no match in `functional-spec.md`, `rules.md` or `entities.md`.
- NFR15.1 `fonts.yaml`: only Century Gothic and Century Gothic Bold, each mapped to its TeX Gyre Adventor font.

## Verification

No build or test command applies to U1 (`unit-test-instructions.md`). The `core` 80% line floor is unaffected and stays Build and Test's check on the full suite.

## Open items for later Units

- S2 (the hanging indent) is run by U3 before its full passage layout (`inception/units-generation/unit-of-work.md` U3).
- U3 and U4 recheck the S1 values with their own longest samples (hymns and titles in U3, announcements in U4).
