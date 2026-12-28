## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Iteration:** 1
**Verdict Dictated:** no
**Date:** 2026-12-28

The Check template code matches the rules and the report's lines. `TemplateChecker` covers BR1.1 to BR4.2. Its report order uses the group, then the lowest slide number, then file, slide type, subject and kind, and the `Problem.Kind` order keeps each group in the order its rules appear in `rules.md`. Every `check.` line in `messages.properties` matches the table in functional-spec "The report's lines" word for word. `CheckTemplateMain` runs the start-up in the security-design S1 and S1a order: no id, then secrets.json, then the sign-in check, then the `java.util.logging` bridge, then the developer folder, the injector, the configuration, the template read and the copy-setting read. It takes no lock and deletes no temporary file. It calls only `read` and `viewersMayCopy`, never `checkAccess`, and it returns 0, 1 or 2 as D1 says. The `checkTemplate` task sets `-PtemplateId` and `-PdevConfigDir` only when they are given, and nothing depends on it, so `./gradlew build` without them is unaffected. The program tests can fail: they check the exact lines, the exit codes, the fake's call list, byte-for-byte unchanged app files while the lock is held, and that secrets and slide text are absent from the report, the log and standard error, including a line logged through `java.util.logging`. I found one Minor point. I did not run builds or tests, as the brief asked. I did not confirm that a token refresh by `GoogleAuth` never writes secrets.json; the NFR9.4 test uses a fake template reader, so it never refreshes a token.

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | app/src/main/resources/autoppt/app/messages.properties > check.configUnreadable; app/src/main/java/autoppt/app/check/CheckTemplateMain.java > compare | This changes what the developer sees. When the configuration cannot be read, the line also shows the failure's internal code, for example "Check template can't read fonts.yaml (CONFIG_MISSING).". BR5.2 and W1 step 4 ask for one line naming the file, and BR5.5 lists what the report may name: slide numbers, tags, placeholder names, font names, file names, slide type keys and setting keys. An error code is not on that list. The code holds no secret, so this is wording only. | Drop the code from the line, leaving "Check template can't read fonts.yaml." (the log already records it). Otherwise, add a dated note to rules.md BR5.2 that the code is shown. Update the expected lines in CheckTemplateMainTest to match. | New |
