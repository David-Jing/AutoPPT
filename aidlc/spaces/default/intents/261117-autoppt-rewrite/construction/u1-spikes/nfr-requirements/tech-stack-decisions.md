# Tech Stack Decisions: u1-spikes

Unit U1 (kind `spec`) has no app code, so it adds no language, framework or library (`construction/u1-spikes/functional-design/functional-spec.md`). This file records what the spikes were run with, so a later rerun uses the same tools (confirmed in `nfr-requirements-questions.md`, Q1 item 7).

| Concern | Choice | Rationale |
|---|---|---|
| Running S1 and S3 | The U2 app itself (`./gradlew :app:run`), with the developer's real setup file and Google account | The spikes test what the real app does against the real services; U2 was built first for this reason (unit-of-work.md U1 depends on U2 as an ordering edge). No separate throwaway program was needed. |
| Tuning S1 values | `./gradlew :app:run -PdevConfigDir=../AutoPPTData/config`, editing `layout.yaml` and `fonts.yaml` in the AutoPPTData checkout | Lets a value be tried on real slides with no commit (`docs/layout-calibration.md`). The tuned values were then committed in AutoPPTData (`26a0e19`). |
| Measuring the padding | Google Slides, Format options, Text fitting, Padding, on each v3 template | The Slides API does not report a text box's inner padding (layout-calibration.md). |
| Measurement font | TeX Gyre Adventor and Adventor Bold, already bundled in `core` | Keeps the one-font rule (NFR15.1 in `security-requirements.md`); the S1 fallback font was not needed. |
| Where results live | This record (`construction/u1-spikes/`) and the AutoPPTData `config/` files | A `spec` Unit's product is its record (unit-of-work.md U1). |
| S2 | Run later by U3 with the same approach: one slide built through the Slides API | Deferred to U3 (functional-spec S2). |

No new dependency, service or paid tool is added (NFR16.1). Running the spikes in the U2 app means they used the services that app uses: Google, the shared library on GitHub, the ESV service and the update check (NFR10.1; Changed 2026-12-08, u1-spikes nfr-requirements).
