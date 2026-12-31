## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-31T04:11:33Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/infrastructure-design/cicd-pipeline.md > The release workflow, job 3 Draft release | The draft-release job only downloads the three zips and runs `gh release create`. It has no checkout, so `gh` cannot tell which project to write to, and the built-in token is not given to `gh` by itself. Written exactly as described, the job fails on the first real release, after all three zips are built. | Say that the job passes the built-in token to `gh` (`GH_TOKEN` set from the workflow token) and names the project (`--repo` with the workflow's repository name, or a checkout step first). | New |
| R-02 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/infrastructure-design/cicd-pipeline.md > The release workflow, job 1 Check tag; Deployment step 1 | Job 1 "reads the build's `version`", but today `version = "0.1.0"` is set inside the `subprojects {}` block of the root `build.gradle.kts`, so the root project's own version is unspecified. The design does not say which project's version the job reads, or that the job needs a checkout and Java and Gradle set up before it can ask Gradle. A check that reads the root project would always stop the release. | Name the source of the version the tag is compared with (for example `:app`'s version, or one version line that both the build and the check read), and list the checkout and set-up steps job 1 needs. | New |
| R-03 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/infrastructure-design/cicd-pipeline.md > Verification command | The packaging task (jpackage, the added files, the ad-hoc signature with its check, and the zip) runs only in `release.yml`. The recorded check `./gradlew build` never runs it, so U7 can be approved with a packaging task that has never run, and the first sign of a problem is a failed release run. | Add one step before the first tag: the developer runs the packaging task by hand on the Mac (and, if possible, on Windows) during Code Generation or Build and Test, and opens the zip it makes. | New |
| R-04 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/infrastructure-design/monitoring-design.md > Logs and Tracing, release check list | The check list written here leaves out two items that NFR Design S8 and NFR17.1 and NFR17.2 name for the first release: reading the release workflow's tag check, and reading its permissions. `cicd-pipeline.md` says instead that the workflow "is checked by its first real run, as the release check list says". The two documents describe the first-release check differently. | Add the two first-release reads (the tag check, and that only the draft-release job can write) to the check list here, and make the sentence in `cicd-pipeline.md` match. | New |
| R-05 | Minor | aidlc/spaces/default/intents/261117-autoppt-rewrite/construction/u7-packaging/infrastructure-design/traceability.json > upstream_ids and coverage | The file traces the ids from `security-requirements.md` but none of the three from `tech-stack-decisions.md`: NFR14.1 (Spotless, named in the cicd stages table), NFR15.2 (no font added to the app image) and NFR16.2 (no paid tool). All three are covered in the design text. | Add NFR14.1, NFR15.2 and NFR16.2 to `upstream_ids` and `coverage`, with the cicd stage or the release-tool list as each target. | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| None listed for this stage | Not run | The brief asked for no build or command. The findings come from reading the artifacts against the NFR Design, the NFR Requirements, the contract, team.md and the existing `build.yml`, `build.gradle.kts`, `app/build.gradle.kts`, `core/build.gradle.kts`, `libs.versions.toml`, `HttpsConnectivityProbe.java` and `FakeReleaseChecker.java`. |

**What was checked and holds**

- The release workflow matches NFR Design S5 and NFR17.1 to NFR17.3: it runs on a `v*.*.*` tag, checks the tag before any zip, has three build jobs on the same pinned images as `build.yml`, each running `./gradlew build` first, then the ad-hoc signature and `codesign --verify` on macOS, and finally a draft made by `gh` in the one job with `contents: write`. `build.yml` is unchanged, and the team.md Deployment flow (build on every push, draft on a tag, publish by hand, rollback by marking an earlier release as latest) is followed.
- The shared start-up time limit agrees with the owner's rule and the contract's time-limits table (`ReleaseCheckerPort.newerThan`: short whole-call limit, no number of its own). Today's limit is `HttpsConnectivityProbe.TIMEOUT` (5 s) in `google`, which already depends on `core`, so moving the constant to `core` works for both `google` and `library`.
- The licence check targets `:app`'s runtime classpath, which leaves out the migration's libraries (POI and SQLite live only in the `migration` source set in `app/build.gradle.kts`). The font check already runs from `core`'s `check`.
- The zip names, the zip layout, an outbound-only update check, drafts that the update check never sees, and no new secret all agree with S1 to S8 and NFR4.1, NFR9.1 and NFR10.1. Addresses appear in the documents only, never on screen.

### Summary

The release design is sound and matches the approved NFR Design, the contract and team.md. The remaining points are details that a developer would otherwise find on the first release run: what `gh` needs in the draft job, which version the tag check reads, and running the packaging task once before the first tag. There are also two small mismatches between documents.
