# Local Docker infrastructure

This directory contains local-only infrastructure configuration. Docker Compose runs PostgreSQL and Keycloak; backend and Angular run directly on Ubuntu.

## Services

| Service | Image | Host binding | Purpose |
|---|---|---|---|
| PostgreSQL | `postgres:19.0-alpine3.25` | `127.0.0.1:5432` | Application and Keycloak databases |
| Keycloak | `quay.io/keycloak/keycloak:26.8.3` | `127.0.0.1:8081` | Local OIDC identity provider |

Both images use explicit version tags. PostgreSQL data is persisted in `postgres_data`. PostgreSQL 18+ uses a version-specific data directory under `/var/lib/postgresql`; do not use the pre-18 `/var/lib/postgresql/data` mount for this image.


## Customer Keycloak registration theme

The customer realm export selects the versioned `eop-customer` login theme. Compose mounts `infrastructure/docker/keycloak/themes` read-only at `/opt/keycloak/themes`; the theme extends the official Keycloak 26.8.3 `keycloak.v2` login theme and changes only customer registration feedback for duplicate username/email errors. Those two field errors are suppressed together and replaced by one non-enumerating message with Sign in and password-recovery links. Other profile validation errors remain field-specific.

The theme files are source-controlled. **The realm import is not a runtime reconciliation mechanism for an already-existing realm.** After updating the local checkout, recreate only the Keycloak container so the read-only theme mount is present, then select `eop-customer` as the customer realm's Login theme in the Keycloak Admin Console if the existing realm does not already use it. Do not delete realms, users, PostgreSQL volumes, or run `docker compose down -v`. The staff realm must retain its existing login theme.

Validate duplicate username, duplicate email, both duplicates, and ordinary invalid-field submissions in the browser before marking the registration-feedback acceptance criterion complete. The generic message is a presentation control; Keycloak's uniqueness enforcement remains authoritative.

## Database isolation

The initialization script creates two logical databases and separate login roles:

- `enterprise_order_platform`, owned by `eop_app`.
- `keycloak`, owned by `keycloak`.

The PostgreSQL bootstrap superuser is for initialization/administration only. Application and Keycloak connections use their own credentials. Application Flyway migrations must target only `enterprise_order_platform`.

Initialization scripts run only when the PostgreSQL data directory is empty. Changing `.env` after initialization does not recreate users, passwords, or databases in an existing volume.

## First startup

From the repository root:

1. Copy `.env.example` to `.env`.
2. Replace every placeholder with a different, strong local-only secret. Do not commit `.env`.
3. Validate Compose interpolation and syntax.
4. Start the two infrastructure services.

```bash
cp .env.example .env
# Edit .env and replace all placeholder values before continuing.
docker compose config --quiet
docker compose up -d
docker compose ps
```

Wait until both services report healthy. Keycloak is available at `http://localhost:8081`. It uses development mode and is not a production configuration.

## Local Keycloak application test accounts

The `enterprise-order-platform` realm uses four dedicated local application test accounts: `admin` (`ADMINISTRATOR`), `customer` (`CUSTOMER`), `inventory` (`INVENTORY_OPERATOR`), and `fulfillment` (`FULFILLMENT_OPERATOR`). Each account has its own local-only password and should receive only its corresponding realm role.

These human accounts are created manually in the Keycloak Admin Console; they are not included in the realm export. The bootstrap administrator configured through `.env` belongs to Keycloak's `master` realm and is not the application's `admin` account. The customer account also requires an active application customer record linked to its current Keycloak subject (`sub`).

See [Local Development Environment — Local Keycloak test users](../../docs/development/local-environment.md#local-keycloak-test-users) for the complete account directory, naming convention, and recreation/verification procedure. Never document or commit test passwords.

## Useful commands

```bash
docker compose logs --tail=100 postgres
docker compose logs --tail=100 keycloak
docker compose ps
docker compose stop
docker compose start
```

Do not use `docker compose down -v` as a routine stop command: it deletes the persistent PostgreSQL volume and all local database contents.

## References

- [PostgreSQL Official Image](https://hub.docker.com/_/postgres) — PostgreSQL 19 tags, volume layout for PostgreSQL 18+, initialization-script behavior.
- [Keycloak container guide](https://www.keycloak.org/server/containers) — development mode, database configuration and health endpoints.
- [Keycloak downloads](https://www.keycloak.org/downloads) — release version used.

This Compose configuration is for local development only. It does not establish production secrets management, TLS, backup/restore, high availability, or production Keycloak hardening.
