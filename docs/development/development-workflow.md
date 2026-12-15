# Development Workflow

## Repository working agreement

This project currently has one maintainer. The agreed default is to work directly on `main`, without creating feature branches or pull requests by default. This is a project-specific workflow decision; revisit it if additional contributors join or repository governance changes.

Development alternates strictly between two environments:

- **GitHub phase:** edit and commit repository files through GitHub. The local Ubuntu checkout remains untouched.
- **Ubuntu phase:** synchronize the local checkout to the exact GitHub commit, then build, test, run, and debug locally. Do not edit the same files in GitHub during this phase.

Before switching environments, verify local and remote commit SHAs and ensure there are no uncommitted changes or unpushed commits. After a local phase, commit and push coherent changes, then verify both environments are synchronized before resuming GitHub work.

Do not use force pushes, history rewrites, or destructive cleanup as routine workflow steps. If divergence occurs, inspect and reconcile it before proceeding.

## Work sequence

1. Identify requirement and acceptance criterion.
2. Read owning module architecture and business rules.
3. Identify affected contracts, persistence, API, security, and tests.
4. Implement the smallest vertical slice.
5. Add/update tests alongside behavior.
6. Run focused and full validation in the appropriate environment.
7. Update docs, acceptance matrix, execution log, and ADRs when decisions/behavior change.
8. Verify the final commit and environment synchronization before switching phases.

## Language

Repository code, maintainer comments, commit messages, API names, and documentation are in English. Mentoring and technical discussion may be in Portuguese.

## Quality expectations

- No knowingly failing tests.
- No hidden configuration assumptions.
- No swallowed exceptions or misleading success responses.
- Validate untrusted input at system boundaries.
- Prefer explicit domain concepts over primitive-value ambiguity.
- Never mark acceptance criteria complete without executable or reproducible evidence.
- Do not claim production readiness based only on a portfolio MVP's local build/test results.

## Architecture changes

A lasting decision requires an ADR. Update related architecture, requirements, roadmap, API/development docs in the same change. Preserve ADR history by marking replaced decisions superseded.
