# Stage 02 — Development Infrastructure Runtime Validation

- **Date:** 2026-12-15
- **Repository:** `eas-adv/enterprise-order-platform`
- **Branch:** `main`
- **Configuration commit under test:** `664537961fa74431ac353819ae778ccf1222c837`
- **Result:** Passed for the defined local infrastructure scope.

## Environment preparation

- Local `.env` was created from `.env.example`.
- Four independent credentials were generated locally for the PostgreSQL bootstrap administrator, application database role, Keycloak database role and Keycloak administrator.
- File permissions were restricted with `chmod 600`.
- `git check-ignore -q .env` confirmed the file is ignored by Git.
- No credential values were shared or committed.
- Docker Engine was initially inactive/disabled for automatic startup, consistent with the on-demand local workflow; it was started explicitly for this validation.

## Compose and container results

- `docker compose config --quiet`: passed.
- `docker compose up -d --wait --wait-timeout 300`: passed.
- PostgreSQL image: `postgres:19.0-alpine3.25`; container status: `healthy`.
- Keycloak image: `quay.io/keycloak/keycloak:26.8.3`; container status: `healthy`.
- PostgreSQL host binding: `127.0.0.1:5432`.
- Keycloak host binding: `127.0.0.1:8081`.
- PostgreSQL persistent storage: named Compose volume `postgres_data`.
- Keycloak root URL returned HTTP `302`; this is an HTTP redirect response, not an authentication or realm-configuration test.

## Database provisioning and authentication

The PostgreSQL catalog query confirmed both databases exist:

| Database | Owner |
|---|---|
| `enterprise_order_platform` | `eop_app` |
| `keycloak` | `keycloak` |

Independent TCP/password authentication checks succeeded:

| Login role | Connected database | Result |
|---|---|---|
| `eop_app` | `enterprise_order_platform` | Passed |
| `keycloak` | `keycloak` | Passed |

The tests used the local ignored `.env` values without printing them.

## Repository synchronization

After the local validation, `git status --short --branch` reported:

```text
## main...origin/main
```

No tracked or untracked repository changes were reported.

## Acceptance assessment

All Stage 02 acceptance checks for local infrastructure are satisfied: Compose configuration parses, both containers start and become healthy, the two databases and their dedicated roles are provisioned, both roles authenticate over TCP, database ownership is correct, host bindings are restricted to loopback, and local secrets remain outside version control.

## Explicit exclusions

This report does not claim that the Spring Boot application connects to PostgreSQL, that Keycloak realms/clients/users are provisioned, or that OIDC works end-to-end. It also does not establish production readiness, TLS, backup/restore, high availability, or production secret management. Those concerns belong to later stages and deployment preparation.
