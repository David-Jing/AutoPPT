# Code Generation Plan: u1-spikes

## Summary

- Builds: no app code; finishes the spike record (a widened secret search with its result recorded, the S3 app-name correction in the design document, and the last review fixes) and marks U1's results final
- Touches: `construction/u1-spikes/` record files, `aidlc/spaces/default/knowledge/documents/high-level-design.md` §10 (archived first)
- Tests: none, because U1 has no code (unit-of-work.md U1, "No app code")

## Context

Unit U1 (kind `spec`) records spikes S1 to S3; the recorded results are the product, not code (`inception/units-generation/unit-of-work.md` U1). Its design is complete: `functional-design/functional-spec.md` (the results), `nfr-requirements/security-requirements.md` and `nfr-design/security-design.md`. The developer chose to run Code Generation as a plan of finishing tasks only (2026-12-08). Every document edited below is first copied to `archive/2026-12-08-u1-spikes-code-generation/` and each change is marked "(Changed 2026-12-08, u1-spikes code-generation)" (project rule).

## Testing

There are no tests, because U1 has no code. The team's Testing Contract (custom: test-first for `core`'s pure logic, test-after elsewhere; Standard strategy; the mvp 80% line floor on `core`) applies to code, and U1 adds none, so no test runner, test file or coverage step is planned. The checks below are document checks, each with a pass or fail result written into the record. The `core` floor is unaffected and stays Build and Test's check on the full suite.

## Steps

- [x] **Step 1. Widen the NFR9.1 secret check and say where its result goes** (NFR Design finding on NFR9.1). In `nfr-design/security-design.md`, change the NFR9.1 check to:
  - search `construction/u1-spikes/` and `docs/manual-test-checklist.md` (the evidence file outside the record, which holds pasted terminal output) for the four saved values in `secrets.json` (the Google client secret, the refresh token, the ESV key and the library token), by a short prefix as the checklist's log check does, so no secret is typed into the shell;
  - state that access tokens are covered by the by-reference rule only, because none is saved and so none can be searched for;
  - state that the result is written in `functional-design/functional-spec.md`, under a new heading "Record checks".
- [x] **Step 2. Run the secret search and record its result** (NFR9.1). Run the search from Step 1, with the developer running it if the saved values cannot be read from this session, and write "found" or "not found" for each of the four values, with the date, under "Record checks" in `functional-spec.md`. A "found" stops the plan: the developer removes the value before anything else continues.
- [x] **Step 3. Name every tool the spikes used in NFR10.1** (NFR Design finding on NFR10.1). In `nfr-design/security-design.md`, replace "No spike tool of its own" with the full list: the U2 app, the Google Slides editor (the padding), the Google Cloud console (publishing the consent screen for S3) and git pushing to AutoPPTData on GitHub (the tuned values, commit `26a0e19`). Say that each reaches only a service NFR10.1 allows, and keep the note that the update check is a fake in U2.
- [x] **Step 4. Point the unverified-app reference at the right documents** (NFR Design finding on Threats). In `nfr-design/security-design.md` § Threats, point the unverified-app risk at U2's `infrastructure-design/infrastructure-design-questions.md` Q5 and `docs/google-setup.md`, and keep the reference to U2's `nfr-design/security-design.md` for the `drive` scope only.
- [x] **Step 5. Add the update check to the NFR16.1 services** (NFR Requirements finding on NFR16.1). In `nfr-requirements/security-requirements.md` NFR16.1, add the update check to the list of free services, noting that it is a fake in U2 and received no data, so the free-services check covers every service the record names.
- [x] **Step 6. Correct high-level-design.md §10 on the app name** (U1 functional spec, S3). Archive `aidlc/spaces/default/knowledge/documents/high-level-design.md` to `archive/2026-12-08-u1-spikes-code-generation/knowledge/high-level-design.md`, then change the §10 bullet that says the warning shows "Google's project or domain label rather than the name AutoPPT" to say that Google shows the app as "AutoPPT" (spike S3, `docs/manual-test-checklist.md` §4), marked "(Changed 2026-12-08, u1-spikes code-generation)". Then run `aidlc engine knowledge sync`, because the design document is in the knowledge catalog. In `functional-spec.md` S3, change "that document is to be updated to match" to say it was updated.
- [x] **Step 7. Run the other record checks and record them** (NFR15.1, NFR18.1). Under "Record checks" in `functional-spec.md`, write the result and date of:
  - the "deck" search of `functional-spec.md`, `rules.md` and `entities.md`, ignoring lines that quote the rule (NFR18.1);
  - the read of AutoPPTData `config/fonts.yaml`: only Century Gothic and Century Gothic Bold, each mapped to its TeX Gyre Adventor font (NFR15.1).
- [x] **Step 8. Mark U1's results final** (FR17.1, US17.1). In `functional-spec.md`, add a line under "Spike results" that the results are final as of the date of this step: S1 pass for passage slides (U3 and U4 recheck with their own longest samples), S2 deferred to U3, S3 pass. Tick this plan's steps.
- [x] **Step 9. Documentation and traceability.** Write `code-summary.md` (what each step changed, the check results, and that no app code was written) and `traceability.json` (FR17.1 and its criteria to the record files). Write `source-manifest.json` listing no application source path, because U1 changes no app source; the edited record files and `high-level-design.md` are AI-DLC documents, not app source.

## Story traceability

| Story | Steps |
|---|---|
| US17.1 Run the spikes first (AC17.1.1 a pass or fail for each spike; AC17.1.2 a failed spike uses its fallback) | 2, 7, 8 (the results recorded and checked), 6 (the S3 result carried into the design document) |
| Security of the record (NFR9.1, NFR10.1, NFR15.1, NFR16.1, NFR18.1; no story of its own) | 1 to 5, 7 |

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: custom\n- **Methodology evidence**: the interview (Q3) chose test-first (TDD) for the paginator and other pure logic, and test-after for the rest, so no single methodology fits.\n- These test and style practices apply to the AutoPPT repository only. The AutoPPTData repository holds only hymn Markdown and YAML config, with no code.\n- \"core\" is the Gradle module named in the design document, section 9 (the modules are core, google, esv, library and app). It holds the pure layout and pagination logic.\n- **Ordering**: Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.\n- We enforce an 80% line-coverage floor on the `core` module only (layout, pagination and other pure logic), checked in the automated build before merge. There is no coverage floor on the Swing UI or on the Google, ESV and shared-library adapters.\n- Network clients (Google, GitHub, ESV) are tested against fakes. The real services are used only in the spikes and the manual check.\n- Before each release we manually check one real PPT built in Google Drive."
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - Write each test before the code for the paginator and other pure logic in the `core` module, and for every other layer implement it first and then write and run its tests.",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:ecc79e9afa1d2c0e831efbc8c0355a85c55b36410d589d97d21b7a327b167aee",
  "contract_sha256": "sha256:743ada8f045164912af94d18137bf9edf047d04eb96b9f980cbbe33694817c73"
}
```
