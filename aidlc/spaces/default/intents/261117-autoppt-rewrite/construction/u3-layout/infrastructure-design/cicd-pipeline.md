# CI/CD Pipeline: u3-layout

Unit U3 `u3-layout` (kind `library`) is pure layout logic in the `core` module, plus the U2-owned `SlideWriter` change in `google` (security-design D6). It has no server, no cloud resource and no screen, so the only infrastructure it touches is the build. U3 adds no workflow, no runner, no step and no secret: it is built and checked by U2's existing `.github/workflows/build.yml` [Q1].

Inputs: U3's `security-design.md` and `logical-components.md` (NFR Design; U3 has no `performance-design.md`, because for the `library` kind its performance parts D4 and D5 are in `security-design.md`), `security-requirements.md` and `tech-stack-decisions.md` (NFR Requirements), U3's `functional-spec.md` (the layout behaviour the tests check), `components.md` (the module direction, ADR-001, and the `SlideWriter` change), U2's `cicd-pipeline.md`, `team.md` (Testing Posture, Deployment), `core/build.gradle.kts`, and `infrastructure-design-questions.md` (Q1, confirmed 2026-12-13).

## The build workflow U3 uses

| Part | Design | Changed by U3 |
|---|---|---|
| File | `.github/workflows/build.yml` in the AutoPPT repository (U2) | No |
| Triggers | `push` to `main`, `pull_request` to `main`, `workflow_dispatch` | No |
| Matrix | `windows-2025` (Windows x64), `macos-15` (Apple Silicon), `macos-15-intel` (Intel); `fail-fast: false` | No |
| Java and Gradle | Temurin 21 through `actions/setup-java`; `gradle/actions/setup-gradle` with `cache-provider: basic` | No |
| Command | `./gradlew build`, the same command as the recorded verification command [Q1] | No |
| On failure | Test, JaCoCo and test-result reports uploaded per runner, kept 7 days | No |
| Time limit | 30 minutes per job | No |
| Pass rule | All three runners pass | No |
| Permissions and secrets | `permissions: contents: read`; no repository secret | No |

## What `./gradlew build` checks for U3

| Step | Gate for U3's code | Source |
|---|---|---|
| Dependency lock check | `core/gradle.lockfile` is updated in Code Generation for commonmark-java 0.33.0 (`implementation`); any other change in a resolved version fails | D8; NFR16.1 |
| Compile (Java 21) | Any compile error, including a `switch` over `LayoutKind` that leaves a kind without a branch, since it has no `default` branch | D2; NFR14.1 |
| Spotless (google-java-format) | Any formatting violation | NFR14.1 |
| `core` tests (JUnit Jupiter 6.x, AssertJ) | The layout, pagination, measurement, reference, hymn, text-block, title, date and settings-check tests, written test-first; the balancing test that checks the chosen split against every valid split of small rows by brute force; the 100-slide test with its own 60-second JUnit timeout as a guard, not a speed target (Changed 2026-12-19, u3-layout code-generation, Step 5 Q3) | D5, D7; NFR13.2, NFR13.3, NFR13.4 |
| `google` writer tests | The recorded Google requests for the speaker note after `clearNotes`, bullets last and from the last paragraph (a nested bullet followed by a bold and a link range), the 2-line title size and the `{Text}` top shift, against fakes | D6 |
| Guard tests | The wording search over U3's new messages and fixed slide strings for "deck", GitHub, repo, commit, API and token | S6; NFR18.1 |
| JaCoCo | Line coverage on `core` below 80% fails the build; U3's code is in `core` | D7; NFR13.1 |
| Font check | `checkBundledFonts` passes with no new font file | D8; NFR15.1 |

## Measurement on every system

`core`'s layout tests run on all three runners. `TextMeasurer` measures with a fixed `FontRenderContext` (anti-aliased, fractional widths) and the bundled TeX Gyre Adventor, so line breaks do not depend on a screen. The same expected breaks passing on each runner show that measurement agrees across Windows and both kinds of Mac [Q1].

## No real service in CI

U3's tests call no network service, and the `google` writer tests check recorded requests against fakes, as U2's writer tests do (team.md Testing Posture). The build needs no key or token [Q1].

## Deployment strategy, promotion and rollback

There is no server to deploy to, so there is no blue-green, canary or rolling deployment.

| Part | Design | Owner |
|---|---|---|
| Promotion | A green `main` is the only promotion step for U3 | U2's build workflow |
| Release | A pushed `vMAJOR.MINOR.PATCH` tag builds the three zips and a draft release, published by hand | U7 (team.md Deployment) |
| Rollback | Mark an earlier release as latest, or delete the bad release | U7 (team.md Deployment) |
| Shared library settings | The developer adds U3's new layout settings to AutoPPTData before the first U3 build is used (NFR12.1); a missing one stops Make slides with "A setting is missing from the shared library. Ask the developer." | Developer, by hand |
| Feature flags | None | — |

## Sources

- [Q1] The developer's answer in `infrastructure-design-questions.md`: U3 uses U2's build workflow unchanged, and every point listed there.
- [scope] U3's `security-design.md` (S1 to S6, D1 to D8), U2's `cicd-pipeline.md`, `team.md`, `core/build.gradle.kts`.

## Assumptions & Open Questions

None.
