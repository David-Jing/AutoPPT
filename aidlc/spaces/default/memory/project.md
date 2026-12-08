# Project-Level Rules

> Project-specific specialisation and corrections. Loaded after `org.md` and
> `team.md` as strict-additive guidance.
> Populated by practices-discovery and the self-learning loop.
>
> Use sparingly: most teams don't need a project layer. Reach for it
> only when this specific project needs stable, durable guidance beyond the
> team practice (for example, package-specific release checks or an additional
> regression suite for a legacy component).

## Way of Working

<!-- Project-specific specialisation. Example: -->
<!-- This monorepo requires package-scoped branch names and a package owner -->
<!-- review in addition to the team's normal merge policy. -->
<!-- A project that merges into another branch than team.md names says so on its own line, read before team.md's: -->
<!-- - **Integration branch**: develop -->

## Walking Skeleton

<!-- Project-specific specialisation. Example: -->
<!-- The walking skeleton must exercise the legacy service adapter as well -->
<!-- as the new service boundary. -->

## Testing Posture

<!-- Project-specific specialisation. -->

## Guard Policy

<!-- Project-specific. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

<!-- Project-specific specialisation. -->

## Code Style

<!-- Project-specific specialisation. -->

## Tech Stack

<!-- Technology choices locked for this project. -->

## Decided

<!-- Decisions made in earlier stages that should not be re-asked. -->
<!-- Format: DECIDED: [decision] (Stage [slug], [date]) -->

## Scope Overrides

<!-- Custom scope rules for this project. -->

## Forbidden

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: - NEVER [behavior] (affirmed [date]) -->
<!-- Example: - NEVER throw exceptions across service layer boundaries (affirmed 2026-05-17) -->

- NEVER write keys, tokens or other setup-file secrets to logs or support details. (affirmed 2026-11-18)

- NEVER show technical terms (GitHub, repo, commit, API, token) in the UI. (affirmed 2026-11-18)

- NEVER read secrets.json, the setup file or any other file holding secret values; give the developer one command to run in his own terminal that searches for them and prints only file names and line numbers, never the values. (learned 2026-12-08) <!-- cid:261117-autoppt-rewrite:code-generation:46c083d12b918af351ade9719be864d5e13f6329a045951862a0f743fc52ba4b -->

## Mandated

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: - ALWAYS [behavior] (affirmed [date]) -->
<!-- Example: - ALWAYS use Result<T,E> for fallible operations in service layer (affirmed 2026-05-17) -->

- ALWAYS call the generated output "PPT" or "slides", never "deck". (affirmed 2026-11-18)

## Corrections

<!-- Project-specific corrections from human feedback. -->
<!-- Format: NEVER/ALWAYS [behavior] (learned [date]) -->
- ALWAYS copy each design document into the intent's archive folder before changing it, and mark each change in the text with (Changed <date>, <step>). (learned 2026-12-07) <!-- cid:261117-autoppt-rewrite:code-generation:232d384230b3242d9685f2d45a42c19c908ff95a586be6de8e7d2c304a345d6f -->
- ALWAYS fix a stage review's findings before a Unit checkpoint's verify, so the verify proof covers the final files. (learned 2026-12-08) <!-- cid:261117-autoppt-rewrite:code-generation:2f870ccda904e02f81e33abbeba681a7dc77860040ba4827d4c1a561f7bc1d32 -->
