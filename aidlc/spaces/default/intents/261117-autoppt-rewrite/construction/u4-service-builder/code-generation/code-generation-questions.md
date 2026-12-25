# Code Generation Plan Approval

AI-DLC writes this file when it asks you to approve the plan. To answer here
instead of in chat, write your answer after `[Answer]:` and tell me in chat when you are done.

## Plan Approval

Approve the code plan for u4-service-builder?

- Builds: the service builder (`ServiceBuilder`, `ServiceStore`, `ErrorModel`, the `UserSettings` additions), the completed Make slides run (early Problems, the Trash line, support facts, the time li...
- Touches: `core/src/main/java/autoppt/core/` (`config/`, `layout/`, `run/`, `settings/`, new `service/` and `errors/`), `core/src/test/resources/autopptdata/config/` (the test copies) and a new fixe...
- Tests: about 150 new or changed JUnit tests (5 to 8 per component), test-first for `ServiceBuilder`, the new `MakeSlidesRun` rules, `ErrorModel` and the pure configuration and title checks in `core...
- Unit U4 `u4-service-builder` (kind `ui`). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS.md` and `README.md` are the developer's a...
- **Each step stands on its own.** Every step below leaves the project compiling, formatted and green under the full `./gradlew build` (compile, Spotless, every module's tests, the 80% line floor on ...
- Already changed before you approved: docs/working-agreements.md.

Full plan: aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u4-service-builder/code-generation/code-generation-plan.md
Test instructions: aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u4-service-builder/code-generation/unit-test-instructions.md

[Approval Fingerprint]: sha256:v3:0f28e1c360d2f75846c0f0d5770a7ab1cd30747beba595d0199e372315270071
[Planned Source]: 592f89e4da667d4c5ba229b8028f8b088f430eb18a0a3b78306df25a4252eb24

- A. Approve Plan
- B. Request Changes
- C. I'll edit the files

[Answer]: A. Approve Plan
