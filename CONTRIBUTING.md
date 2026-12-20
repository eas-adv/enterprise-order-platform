# Contributing

## Mandatory GitHub-first working procedure

The repository's mandatory working procedure is documented in [Local Development Environment](docs/development/local-environment.md#mandatory-github-first-working-procedure). It applies to every task, stage and handoff without exception.

- GitHub `main` is the single authoritative place for constructing and changing project code, tests, configuration and documentation.
- Do not create or edit project source files in the local checkout. The local Ubuntu workstation is for synchronization, execution and validation only.
- Before every requested local validation, provide one complete command that checks the branch and clean working tree, fetches and fast-forward pulls `origin/main`, confirms local `HEAD` equals `origin/main`, and then runs the required build, tests, audit or other checks.
- The user runs the command and returns terminal/browser evidence. Analyze that evidence and make any corrections directly on GitHub.
- Repeat the update-and-validation cycle until the acceptance criteria are met. Publish corrections to GitHub before requesting the next local validation.
- At each handoff boundary, verify that local `main` and GitHub `origin/main` identify the same commit and that the local working tree is clean.
- If local changes, an unexpected branch, divergence or any risk of data loss is detected, stop and investigate. Never silently overwrite, discard, stash, reset or clean local content.

This procedure supersedes any older repository instruction that suggests implementing or correcting project files locally or working on a feature branch. Use `main` as the shared working branch unless the user explicitly approves a different strategy.

## Working agreements

- Keep changes focused and small enough to review.
- Use English for code, identifiers, comments, commit messages, issues and documentation.
- Follow existing module boundaries and document exceptions.
- Add or update tests for behavior changes.
- Never commit credentials, tokens, personal data or production datasets.
- Update architecture documentation when implementation materially changes a decision.

## Pull requests

The approved project workflow uses direct, reviewed GitHub changes on `main`. Use a pull request only when the user explicitly approves a different delivery strategy. If a pull request is used, it should include:
1. Problem and context.
2. Summary of the change.
3. Design decisions and relevant trade-offs.
4. Test evidence.
5. API, database, configuration or operational impact.
6. Follow-up work and known limitations.

## Commit messages

Use concise, imperative messages with a conventional prefix where practical, for example:
- `feat: add order placement workflow`
- `fix: prevent duplicate inventory reservations`
- `test: cover order state transitions`
- `docs: explain transactional outbox decision`

## Quality expectations

- No knowingly failing tests.
- No hidden configuration assumptions.
- No swallowed exceptions or misleading success responses.
- Validate untrusted input at system boundaries.
- Prefer explicit domain concepts over primitive-value ambiguity.
- Avoid premature abstractions and unnecessary dependencies.
