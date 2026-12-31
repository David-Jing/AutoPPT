# Code Generation Plan Approval

AI-DLC writes this file when it asks you to approve the plan. To answer here
instead of in chat, write your answer after `[Answer]:` and tell me in chat when you are done.

## Plan Approval

Approve the code plan for u7-packaging?

- Builds: the real update check (`ReleaseChecker` replacing U2's fake, with the version and zip rules in `core` and one shared start-up time limit), the "new version" start-up screen with Download an...
- Touches: `core/src/main/java/autoppt/core/` (new `update/` with `Platform` and `ReleaseChoice`; new `startup/StartupTimeLimit`; `startup/Startup`, `startup/StartupResult`; the `ReleaseCheckerPort` ...
- Tests: about 30 new or changed JUnit tests: test-first for `Platform` and `ReleaseChoice` in `core`; test-after for `ReleaseChecker` (WireMock), `Startup`, the start-up screen's view model, `AppInf...
- Already changed before you approved: docs/handover.md.

Full plan: aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/code-generation/code-generation-plan.md
Test instructions: aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/code-generation/unit-test-instructions.md

[Approval Fingerprint]: sha256:v3:592f5f44c3ce2e91aeb94a59cfa93a29450def7f6bad4293d9663f274bc0d611
[Planned Source]: 2a5adeda45daf9acb8393936c79d227ecd13cc36b9b23e03c72c755b4b3ab877

- A. Approve Plan
- B. Request Changes
- C. I'll edit the files

[Answer]: A. Approve Plan
