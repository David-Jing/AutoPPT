# Working agreements for AI-assisted work on AutoPPT

Standing rules David set for the assistant (orchestrator), the AI-DLC CLI session and any subagents. Read this file at the start of every AutoPPT session and after a context compaction.

## Models

| Role | Model |
|---|---|
| AI-DLC CLI session (all turns, including simple ones) | `claude-opus-5.5` |
| Orchestrator (the dashboard assistant) | `claude-opus-5.5` |
| Reviewers (every pre-commit and design review) | `claude-opus-5.5` |
| Main worker for implementation and coding work | `claude-sonnet-5.6` at `xhigh` effort (Changed 2026-12-25: was `claude-opus-5.5`; effort raised from `high` to `xhigh` the same day). In AI-DLC this is the `developer` agent, set with `aidlc config models --agent developer --model claude-sonnet-5.6 --project --yes`. |
| Every other AI-DLC agent (architect, architecture-reviewer, aws-platform, compliance, composer, delivery, design, devsecops, operations, pipeline-deploy, product, product-lead, quality) | `claude-opus-5.5`, set for each agent in `aidlc.settings.json` (Added 2026-12-25) |
| Helper subagents outside the CLI session, straightforward tasks, and code reviews David asks to run on Sonnet | `claude-sonnet-5.6` at `xhigh` effort (Changed 2026-12-24: was `claude-sonnet-5.5`; effort `xhigh` from 2026-12-25) |

- Pass `--model` explicitly on every `kiro-cli` call and every subagent. Never rely on a default model.
- Effort (Changed 2026-12-25): every `claude-sonnet-5.6` use runs at `xhigh`; everything on `claude-opus-5.5` runs at `high`. Pass `--effort high` on every `kiro-cli` call to the CLI session, `reasoning_effort: xhigh` on every Sonnet subagent and `high` on every Opus subagent. Each of the 14 AI-DLC agents has its effort set for it in `aidlc.settings.json` (the `developer` agent `xhigh`, the rest `high`), because Kiro ignores a group effort.
- `gpt-5.6-sol` is no longer used for reviews (changed 2026-12-06 to save tokens).

## Design assumptions

- In every implementation phase, confirm with David any functional or non-functional design assumption that isn't clear from the task description or the design doc, before building on it. This includes behaviour choices a CLI session or reviewer proposes.
- Quote the CLI session's questions word for word, with their context, and put a recommendation under each.
- Before any simplification or refactor step, check what it removes and what users would see change. Skip a step that adds helpers or changes user-visible behaviour without David's say-so.
- Don't remove code (for example placeholder methods) that a later unit will need to add back.

## Design principle

- Users are trusted and not malicious, and the app is not performance sensitive. Build the happy path simply.
- Reviews look for correctness bugs on the normal path, not hardening, rare races or speed.

## Construction workflow

- Construction mode is "Review each checkpoint". Decide routine design questions from prior agreements, bring David only the unclear ones, and stop at the end of each construction step so he can review and commit.
- At AI-DLC approval gates, wait for David's explicit approval. Confirming a revision summary is not an approval.
- When revising a design doc, archive it first and mark each change `(Changed <date>, <step>)`; remove outdated notes rather than striking them.
- Call the output "PPT" or "slides", never "deck".

## Commits and checks

- Commit at each milestone: each completed AI-DLC stage of a unit, and each finished code step. Don't let finished stages pile up until the unit checkpoint.
- One commit per code-generation step or smaller. Each commit gets a review of the staged diff, the warranted fixes, and a green build first.
- Chain the commit after the build with `&&`, so a failed build (including Spotless) blocks it.
- Start a verifier only after the agent it checks has finished, and confirm each fix in the code before reporting it.
- From the sandbox, run Gradle with `--no-daemon`.

## Running work

- While a CLI session or subagent runs, keep the turn open and check its status at least every 5 minutes. Read the output file and changed files directly.
- When David says pause, stop the CLI session at once, confirm nothing is running, and record where work stopped.
