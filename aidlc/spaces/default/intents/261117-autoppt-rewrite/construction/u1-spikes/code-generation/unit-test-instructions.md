# Unit Test Instructions: u1-spikes

Unit U1 (kind `spec`) has no app code, so it has no unit tests (unit-of-work.md U1, "No app code"; `code-generation-plan.md` § Testing).

## Test framework setup

None. U1 adds no source file, so no test runner or configuration is needed.

## How to run THIS UNIT's tests

There is no test command for this Unit. Build and Test has nothing to run for U1. U1's checks are document checks, run once in plan Steps 2 and 7, with their results written under "Record checks" in `construction/u1-spikes/functional-design/functional-spec.md`:

- the secret search of `construction/u1-spikes/` and `docs/manual-test-checklist.md` for the four saved values in `secrets.json`, by prefix (NFR9.1);
- the "deck" search of the spike results, ignoring lines that quote the rule (NFR18.1);
- the read of AutoPPTData `config/fonts.yaml` (NFR15.1).

## Expected coverage targets

None for U1. The team's 80% line-coverage floor applies to the `core` module and is checked by Build and Test on the full suite of the assembled project; U1 changes no `core` code.

## Mocking and stubbing guidance

Not applicable: there is no code to test.

## Test data management

Not applicable. The secret search compares against the values in the developer's own `secrets.json` by a short prefix; for each field it prints the field name and "not found", or "FOUND at" with file names and line numbers, and never a value, so no secret is written to a file or the shell history (Changed 2026-12-08, u1-spikes code-generation).
