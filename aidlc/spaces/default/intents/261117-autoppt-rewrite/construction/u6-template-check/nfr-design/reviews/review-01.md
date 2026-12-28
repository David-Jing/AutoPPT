## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Iteration:** 1
**Verdict Dictated:** no
**Date:** 2026-12-28

The design covers every NFR in security-requirements.md, follows David's Q1 A and Q2 A, and is mostly implementable: the start-up steps, exit codes 0/1/2, the S7 lock fall-back and the S5 log file name all fit today's `Main`, `AutoPptLogConfigurator` (`FILE_NAME`, `autoppt.%i.log`) and `FileSecretStore`. Two gaps block it. S1 drops `Main`'s java.util.logging bridge step, so S2's claim that every log line goes through the redacting Logback pipeline does not hold. The run order also reads the configuration before the sign-in check, so on a computer where AutoPPT was never set up the developer does not see the line David chose in Q1 A. A smaller gap: the design does not say how `-PdevConfigDir` reaches the injector. No embedded instructions were found in the artifacts.

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u6-template-check/nfr-design/security-design.md > S1 and S2 | S1 keeps six of `Main`'s start-up steps and says the check "skips every other step". One of the skipped steps is `Main` step 8, which removes the JDK console handler and installs `SLF4JBridgeHandler` (Main.java, after the secrets load). The Google HTTP client and Guice log through java.util.logging. Without the bridge, their warnings go through the JDK console handler to the terminal and never pass the `Redactor`, so S2's claim that every log line goes through U2's Logback pipeline is false, and NFR9.1 and NFR9.2 are not met for those lines. This changes what the developer can see in the terminal when something goes wrong. | Add `Main` step 8 (remove the root JUL handlers, then install the bridge) to S1, after step 5 and before any Google call, and add it to the run-order block. Name it in the NFR9.1 test in D3 so a java.util.logging line is checked as well. | New |
| R-02 | Major | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u6-template-check/nfr-design/security-design.md > The check's run order; S1 last sentence; logical-components.md > Failure domains, "AutoPPT was never set up" row | The run order reads the configuration (from `-PdevConfigDir`, else the library cache) before the sign-in check. On a computer where AutoPPT was never set up, S1 step 3 has just made an empty library folder, so without `-PdevConfigDir` the configuration read fails first. The developer then sees the BR5.2 line naming a missing file, not "Open AutoPPT and sign in first.", which S1, the failure-domain row and David's confirmed Q1 A answer promise. This changes what the developer sees and does not match David's choice. | Make the never-set-up case print "Open AutoPPT and sign in first." and exit 2 before the configuration is read. For example: when S1 step 3 had to make the app-data folder, or when the setup file or saved sign-in is missing after step 5, stop with that line. Keep W1's order for every other case, and update the run-order block and the failure-domain rows to match. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u6-template-check/nfr-design/security-design.md > S1 step 6 and S4; logical-components.md > app/build.gradle.kts row | S1 step 6 builds the injector with the app's own modules. In `Main`, `AppModule` is given the `Optional<DevConfigFolder>` from `DevConfigFolder.open` (`Main` step 9, the `autoppt.dev.configDir` property), but S1 says that step is skipped. The design does not say how the task's `-PdevConfigDir` becomes that value, which system property name the task sets, or what the check prints on a `DevConfigProblem` (in `Main` it shows a dialog and exits 1). A developer has to guess. | State that the task passes `-PdevConfigDir` as the `autoppt.dev.configDir` system property and that the check calls `DevConfigFolder.open` before building the injector. On a `DevConfigProblem`, the check prints the BR5.2 one-line message naming the file and exits 2, with no dialog. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability, upstream-coverage | Not run here: the brief says both already passed | traceability.json maps all ten NFR ids to S1 to S7 and D1 to D4, which matches what I read |

### Summary

The design is close. It needs the java.util.logging bridge added to the start-up steps and the never-set-up case ordered so the developer sees David's chosen sign-in line. Saying how `-PdevConfigDir` reaches the injector is a small clarification.
