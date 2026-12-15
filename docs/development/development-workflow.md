# Development Workflow

## Branching
Use short-lived, purpose-specific branches from the agreed integration branch. Keep changes focused and reviewable. Do not commit directly to the default branch unless repository policy explicitly allows it and the change is trivial.

## Work sequence
1. Identify requirement and acceptance criterion.
2. Read owning module architecture and business rules.
3. Identify affected contracts, persistence, API, security, and tests.
4. Implement the smallest vertical slice.
5. Add/update tests before treating behavior as complete.
6. Run focused and full local validation.
7. Update docs, acceptance matrix, and ADRs when decisions/behavior change.
8. Open a PR with scope, rationale, evidence, and known limitations.

## Language
Repository code, maintainer comments, commit messages, API names, and documentation are in English. Mentoring and technical discussion may be in Portuguese.

## Pull request expectations
State problem, scope/non-goals, affected modules/contracts, design decisions/ADR references, tests/results, migration/API compatibility impact, security/privacy considerations, frontend evidence, and known limitations/follow-up.

## Quality gates
Do not merge changes that break build, critical tests, module boundaries, migrations, or security checks. Never mark acceptance criteria complete without evidence. Review generated files and dependency changes deliberately.

## Architecture changes
A lasting decision requires an ADR. Update related architecture, requirements, roadmap, API/development docs in the same change. Preserve ADR history by marking replaced decisions superseded.
