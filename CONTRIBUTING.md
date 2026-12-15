# Contributing

## Working agreements

- Keep changes focused and small enough to review.
- Use English for code, identifiers, comments, commit messages, issues, and documentation.
- Follow existing module boundaries and document exceptions.
- Add or update tests for behavior changes.
- Never commit credentials, tokens, personal data, or production datasets.
- Update architecture documentation when implementation materially changes a decision.

## Pull requests

A pull request should include:
1. Problem and context.
2. Summary of the change.
3. Design decisions and relevant trade-offs.
4. Test evidence.
5. API, database, configuration, or operational impact.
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
