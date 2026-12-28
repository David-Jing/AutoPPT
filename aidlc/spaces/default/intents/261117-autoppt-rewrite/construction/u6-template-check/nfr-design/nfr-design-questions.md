# NFR Design Questions: u6-template-check

Unit U6 (kind `library`) is the developer-only Check template command (`./gradlew :app:checkTemplate -PtemplateId=<id>`). Your NFR answers (the check may run while AutoPPT is open, as a preference; no time target) and the Functional Design settle almost all of its design. The two questions below are the only ones left that change what the check does on your computer.

## Carried forward (not asked)

- The check's start-up does only what it needs of AutoPPT's own start-up: it sets up the hiding of secret values, starts logging, loads the saved sign-in and builds the app's parts. It never takes AutoPPT's single-copy lock and never cleans up AutoPPT's leftover temporary files, so it cannot disturb a running AutoPPT (NFR9.4, NFR11.1).
- If Code Generation finds a technical problem with running beside AutoPPT, the check refuses while AutoPPT is open with "Close AutoPPT first, then run the check again." (your Q1 answer in NFR Requirements).
- Its log goes to its own `check-template.log` in the usual logs folder (NFR9.5); no secret value and no slide text is printed or logged (NFR9.1, NFR9.2); no crash dump (NFR9.3).
- It talks only to Google: the sign-in refresh when needed, one read of the template and one of its sharing setting (NFR10.1); each read keeps the usual 30-second limit, with no retry and no time target (NFR1.1).

## Settled in the design (low-level, not asked)

Decided under your delegation; each with a one-line reason:

- The task ends with exit code 0 when the check passed, 1 when it found problems and 2 when it could not run. Reason: the NFR answers already said both failures are non-zero; separate codes cost nothing and let a script tell them apart.
- The log file's name is set by a new setting of the app's log set-up that accepts only letters, digits and hyphens. Reason: it can then never point the log outside the logs folder.
- The new code sits in `autoppt.core.check` (the comparison) and `autoppt.app.check` (the program and the report printer). Reason: one package per part, beside the code each part uses.

## Q1. [Developer] What should the check do on a computer where AutoPPT has never been set up?

AutoPPT makes its private app-data and logs folders at start-up, readable by your user only, before it writes its first log line. The check needs the setup file and the saved sign-in from that app-data folder, so on a computer where AutoPPT was never opened it cannot run either way; the question is only whether it leaves the empty folders behind.

A. Make the missing folders the same way AutoPPT does (readable by your user only), then print "Open AutoPPT and sign in first." and fail. (Recommended: the check reuses AutoPPT's own start-up step, so there is one way the folders are made, and AutoPPT later finds them as it would have made them.)
B. Make nothing: when the app-data folder is missing, print "Open AutoPPT and sign in first." and fail, with no log file written.
X. Other (please specify)

[Answer]: A. David's words: "Go with both recommendations"

## Q2. [Developer] What if AutoPPT updates its copy of the shared library while a check runs?

The check reads the configuration files one after another from this computer's copy of the shared library (unless you give `-PdevConfigDir`). If AutoPPT is open and syncs the library at that moment, one check could read some files from before the sync and some from after. This can only happen when you run the check beside an open AutoPPT.

A. Accept it: a check that reads a mix may report a problem that is not really there; run the check again after the sync. (Recommended: the check is run by hand, a sync takes seconds, and preventing it would mean taking AutoPPT's lock, which your NFR answer chose to avoid.)
B. Prevent it: while a check runs, an open AutoPPT waits to sync until the check ends. This adds a shared lock between the check and the library sync.
X. Other (please specify)

[Answer]: A. David's words: "Go with both recommendations"

## Consolidated Summary Confirmation

- Q1: On a computer where AutoPPT was never set up, the check makes the missing app-data and logs folders the same way AutoPPT does (readable by your user only), then prints "Open AutoPPT and sign in first." and fails.
- Q2: If an open AutoPPT syncs the shared library while a check runs, a check that reads a mix of old and new files is accepted; it may report a problem that is not really there, and you run the check again after the sync. No shared lock is added.

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
