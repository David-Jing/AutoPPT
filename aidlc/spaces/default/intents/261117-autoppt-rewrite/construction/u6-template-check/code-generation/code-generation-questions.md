# Code Generation Plan Approval

AI-DLC writes this file when it asks you to approve the plan. To answer here
instead of in chat, write your answer after `[Answer]:` and tell me in chat when you are done.

## Plan Approval

Approve the code plan for u6-template-check?

- Builds: the developer-only Check template command: `TemplateChecker` and the table of what each layout kind needs in `core`, the reader's three small additions in `google`, the check's own log file...
- Touches: U6 `functional-spec.md` and `rules.md`, `unit-of-work.md`, `components.md` (each archived first); `core/src/main/java/autoppt/core/` (`model/Placeholder`, `model/TemplateSlide`, `ports/Tem...
- Tests: about 45 new JUnit tests: test-first for `KindNeeds` and `TemplateChecker` in `core`; test-after for the reader additions (WireMock), the log file name, the report printer and the program (f...
- Unit U6 `u6-template-check` (kind `library`), story US13.3 (AC13.3.1 to AC13.3.3). Application code goes to the workspace root, `/Users/david/Documents/AutoPPT`. The existing `.gitignore`, `AGENTS....
- **Each step stands on its own.** Every step leaves the project compiling, formatted and green under the full `./gradlew build` (compile, Spotless, every module's tests, the 80% line floor on `core`...
- Already changed before you approved: docs/working-agreements.md.

Full plan: aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u6-template-check/code-generation/code-generation-plan.md
Test instructions: aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u6-template-check/code-generation/unit-test-instructions.md

[Approval Fingerprint]: sha256:v3:63f0ff520aa071b37fcafb0f13005d5a274e8cab3b296c0778055ff8596ea8c3
[Planned Source]: 436fc1ab5e714115b8e7d4d021d238bd6611bd1f06ba07011ce48a0c4725a114

- A. Approve Plan
- B. Request Changes
- C. I'll edit the files

[Answer]: A. Approve Plan
