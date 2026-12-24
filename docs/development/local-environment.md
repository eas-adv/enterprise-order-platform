# Local Development Environment

## Mandatory GitHub-first working procedure

**This procedure is mandatory and non-negotiable for every project work handoff and every implementation stage.**

GitHub `main` is the single authoritative construction and maintenance environment. All project changes must be made directly in the GitHub repository: application code, tests, configuration, build scripts and documentation. Do not create or edit project files in the local checkout.

The Ubuntu workstation is the execution and validation environment only. It is used to update the checkout from GitHub and run the requested builds, tests, audits, browser checks and other validations. It is not an alternative development source.

Use this repeated cycle:

1. **Implement on GitHub:** make the complete, reviewable change directly on `main`. Keep each increment focused and commit it to GitHub before requesting local validation.
2. **Prepare one validation command:** provide the user one complete copy/paste command that first fetches and fast-forward updates the local `main` from `origin/main`, verifies that the local checkout exactly matches the remote commit and has no pending changes, and then runs the required validation commands in sequence.
3. **Run locally:** the user executes that command and returns the terminal output and any requested browser evidence.
4. **Analyze evidence:** assess the actual results against the acceptance criteria. Do not claim a build, test, audit or browser check passed unless its evidence was returned.
5. **Correct on GitHub:** make every required source, test, configuration or documentation correction directly on GitHub. Never patch the local checkout.
6. **Repeat:** provide a new single update-and-validation command and repeat the cycle until all acceptance criteria are met.
7. **Close synchronized:** confirm that GitHub `main` and local `main` point to the same commit and that the local working tree is clean.

### Mandatory safeguards

- Never run validation against a local revision that has not first been synchronized with GitHub.
- Never edit, generate, patch or manually repair project source files in the local checkout. Generated build output and other explicitly local runtime artifacts are validation results, not source-of-truth changes.
- Never silently overwrite, discard, stash, reset or clean unexpected local changes. If the branch is not `main`, the working tree is not clean, the remote has diverged, or synchronization cannot be proven, stop before validation and investigate while preserving all content.
- Use `git pull --ff-only origin main`; do not merge or rebase local work to conceal divergence.
- Every correction must be committed/published on GitHub before the next validation cycle.
- Do not close a work handoff with unvalidated changes or with local and remote content out of sync.
- This procedure supersedes any older instruction in this repository that tells the user to implement, edit, create or correct project source files locally, or to work on a feature branch. The project uses `main` as the shared working branch unless the user explicitly approves a different strategy.

A validation command must put synchronization and validation in the same execution sequence. At minimum, its synchronization preamble must enforce the equivalent of:

```bash
cd /home/evi/dev/obsidian/enterprise-order-platform || exit 1
test "$(git branch --show-current)" = "main" || exit 1
test -z "$(git status --porcelain)" || exit 1
git fetch origin || exit 1
git pull --ff-only origin main || exit 1
test "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" || exit 1
```

Only after these checks may the command run the requested build, tests, audit or other validation. Add the task-specific commands after this preamble; do not ask the user to perform a separate manual pull first.

## Execution model

The supported development and validation workstation is Ubuntu. Run backend (Java/Spring Boot) and frontend (Angular/Node.js) directly on the host. Docker Compose runs local infrastructure dependencies only: PostgreSQL 19 and Keycloak. Do not run backend or frontend in containers for the MVP.

Docker is started on demand and does not need to start automatically at system boot. A host PostgreSQL server is not required.

## Current repository baseline

- Backend: implemented modular monolith with eight business/technical modules, Spring Boot APIs, domain/application/persistence layers, and automated integration coverage.
- Frontend: Angular 22 workspace with role-aware OIDC authentication, route guards and navigation; subsequent shared API behavior and business workflows remain governed by the Stage 06 roadmap.
- Frontend runtime: Node.js 24.23.0 and npm 11.21.3, selected through the project `.nvmrc`.
- Frontend toolchain: Angular framework 22.3.4, Angular CLI/Build 22.3.2, TypeScript 6.0.3, RxJS 7.8.2, Vitest 5.1.2, jsdom 31.3.0 and angular-auth-oidc-client 22.0.3.
- Infrastructure: root `compose.yaml` defines PostgreSQL 19 and Keycloak for local development.
- Environment sample: root `.env.example` contains placeholders only; copy it to ignored local `.env` and replace every placeholder before starting services.
- Git ignore: root `.gitignore` excludes populated environment files. Never commit credentials.
- Database initialization creates separate `enterprise_order_platform` and `keycloak` databases with separate login roles.
- Flyway migrations V1–V8 are implemented and exercised by backend integration validation.

## Approved platform baseline

- Global host Java default: Java 21. Preserve it; never change the system-wide Java alternative solely for this project.
- Backend validation: Java 25, selected per Maven process using `JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64` and a prepended `PATH`.
- Maven Wrapper: wrapper implementation 3.3.4; `backend/.mvn/wrapper/maven-wrapper.properties` selects Maven distribution 3.10.3, aligned with ADR 0003.
- Frontend: Node.js 24.23.0 and npm 11.21.3, selected through `.nvmrc`.
- Angular 22.3.4, TypeScript 6.0.3 and RxJS 7.8.2.
- PostgreSQL image `postgres:19.0-alpine3.25`.
- Keycloak image `quay.io/keycloak/keycloak:26.8.3`, development mode only.
- Flyway for application database migrations.

Do not change the operating system's global Java or Node.js defaults solely for this project. Use process-scoped Java settings and the project-scoped Node version.

## Infrastructure setup

From the repository root:

```bash
cp .env.example .env
```

Edit `.env` locally and replace every placeholder with a different, strong local-only secret. Never paste secrets into chat or commit them. Then validate and start the infrastructure:

```bash
docker compose config --quiet
docker compose up -d
docker compose ps
```

Expected local endpoints:

- PostgreSQL: `127.0.0.1:5432`.
- Keycloak: `http://localhost:8081`.

Both published ports bind to loopback. Compose includes health checks for PostgreSQL and Keycloak; Keycloak readiness is checked through its internal management endpoint.

The PostgreSQL initialization script runs only on an empty data volume. Editing credentials in `.env` after initialization does not rotate passwords already stored in PostgreSQL. Database reset procedures must be deliberate and account for data loss; do not delete the volume as routine troubleshooting.

## Local Keycloak test users

The local Keycloak realm is `enterprise-order-platform`, available at `http://localhost:8081`. The following human test accounts are maintained manually in that realm for local application authentication and role-authorization checks:

| Username | Email | First name | Last name | Expected realm role |
|---|---|---|---|---|
| `admin` | `admin@localhost.local` | Admin | Test | `ADMINISTRATOR` |
| `customer` | `customer@localhost.local` | Customer | Test | `CUSTOMER` |
| `inventory` | `inventory@localhost.local` | Inventory | Test | `INVENTORY_OPERATOR` |
| `fulfillment` | `fulfillment@localhost.local` | Fulfillment | Test | `FULFILLMENT_OPERATOR` |

Account conventions and safeguards:

- Keep one dedicated account per application role. Assign only the corresponding realm role shown above; do not grant all roles to a single test account.
- Keep all four accounts enabled. Set a separate local-only password for each account and disable the temporary-password requirement after setting it, so interactive OIDC login does not stop at a forced password update.
- These are local development identities, not production users. Never reuse their passwords elsewhere or commit/store passwords in repository files, environment samples, scripts, fixtures, screenshots, or chat.
- The Keycloak bootstrap administrator configured by `KEYCLOAK_ADMIN_USERNAME` and `KEYCLOAK_ADMIN_PASSWORD` in the ignored local `.env` is an infrastructure administrator for the Keycloak `master` realm. It is distinct from the application account `admin` and its `ADMINISTRATOR` realm role.
- The realm export at `infrastructure/docker/keycloak/realm-export/enterprise-order-platform-realm.json` defines the realm, client, and realm roles; it intentionally does not export these local human accounts or their credentials. After recreating the Keycloak realm/database from a clean environment, recreate the four accounts and assign their roles in the Keycloak Admin Console.
- The `CUSTOMER` role alone does not create or activate an application customer. The `customer` identity must also be linked to an active customer record in the application database using the authenticated Keycloak subject (`sub`). Do not assume a Keycloak user ID remains stable if the account is deleted and recreated; obtain the current subject before provisioning or troubleshooting the mapping.
- The `INVENTORY_OPERATOR` and `FULFILLMENT_OPERATOR` accounts may likewise require domain data or workflow state before their respective business operations can be exercised.

To inspect or maintain these accounts, open **Users** in the `enterprise-order-platform` realm, select the account, and verify its **Details**, **Credentials**, and **Role mapping** tabs. A user-list entry proves only that the account exists; verify the expected realm role under **Role mapping** before treating the account as ready for authorization testing.

## Daily infrastructure lifecycle

Start Docker on demand, then use:

```bash
docker compose start
docker compose ps
```

To stop services without deleting persistent data:

```bash
docker compose stop
```

Do not use `docker compose down -v` as a routine stop command. It removes the named PostgreSQL volume.

## Starting the backend after a reboot or terminal restart

The backend runs directly on the Ubuntu host, not inside Docker. **Docker Compose reads the root `.env` file for Compose interpolation, but that does not export those variables into a host shell or into a Maven process started from that shell.** Spring Boot therefore will not automatically receive `APP_DB_PASSWORD` merely because the file exists.

Always load the root `.env` into the shell before starting the backend. Use this complete command from any terminal; it also selects Java 25 only for this backend process and supplies the local database host/port defaults:

```bash
cd /home/evi/dev/obsidian/enterprise-order-platform &&
set -a &&
source .env &&
set +a &&
: "${APP_DB_PASSWORD:?APP_DB_PASSWORD ausente}" &&
: "${APP_DB_USER:?APP_DB_USER ausente}" &&
: "${APP_DB_NAME:?APP_DB_NAME ausente}" &&
export DB_HOST="${DB_HOST:-localhost}" &&
export DB_PORT="${DB_PORT:-5432}" &&
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 &&
export PATH="$JAVA_HOME/bin:$PATH" &&
cd backend &&
./mvnw -B spring-boot:run -Dspring-boot.run.profiles=local
```

Keep this terminal open while the backend is running. In another terminal, verify the application:

```bash
curl -i http://localhost:8080/actuator/health
```

Expected result: HTTP 200 with status `UP`.

Operational notes:

- Start infrastructure first with `docker compose up -d` from the repository root and confirm PostgreSQL is healthy with `docker compose ps`.
- Run the backend startup command in a shell where the root `.env` is present. Re-run the full command in every new terminal/session; shell exports do not survive terminal closure or reboot.
- Do not print, paste, or commit `.env` values. Do not use `cat .env`, `env`, or `printenv` without filtering when collecting diagnostics.
- A PostgreSQL `password authentication failed` error (SQLSTATE `28P01`) after a reboot should first trigger a check that the Maven process received the current `APP_DB_PASSWORD`. It does not by itself prove the database password is wrong.
- The PostgreSQL initialization script runs only when the data volume is empty. Do not delete/recreate the volume or rotate the database password as the first response to this error. First test the current `.env` credential safely against the existing database, then verify the backend was started with the environment-loading command above.
- Docker Compose's automatic `.env` handling and the host process environment are separate mechanisms. Loading `.env` with `source` plus `set -a` is intentional and required for this host-run backend workflow.

## Backend validation runtime

The Java 25 environment is assigned independently to each Maven process. It must not change the interactive shell's persistent environment or the host's global Java 21 default.

From the repository root, after the mandatory GitHub synchronization preamble above, a backend validation can use:

```bash
cd backend || exit 1
java_home="/usr/lib/jvm/java-25-openjdk-amd64"
JAVA_HOME="$java_home" PATH="$java_home/bin:$PATH" ./mvnw -B clean verify
```

Start Docker on demand before tests that use Testcontainers:

```bash
sudo systemctl start docker
docker info
docker version
```

A successful Docker server response is required before starting container-dependent Maven validation. Docker may be stopped again after validation is complete, provided no other project activity needs it.

## Frontend validation runtime

After the mandatory GitHub synchronization preamble, run frontend validation from the workspace:

```bash
cd frontend || exit 1
nvm use || exit 1
node --version
npm --version
npm ci
npm test -- --watch=false
npm run build
npm audit
```

Use the exact project-scoped Node/npm versions and the committed lockfile. Include only the validations relevant to the current acceptance gate, but keep synchronization and all requested checks in the same command.

## Validation evidence and acceptance

For long-running validations, use `nohup` only when needed so closing the terminal does not terminate the process. Persist logs and exit codes outside `/tmp`, in:

```text
~/.local/state/enterprise-order-platform/validation/
```

Use a distinct log and exit-code file for each execution. Do not delete previous validation evidence before inspecting and recording its result. A Maven validation is successful only when the process exit code is zero and Maven reports `BUILD SUCCESS`; inspect test reports to confirm that required integration tests actually ran. Apply equivalent explicit exit-code and test/build evidence checks to frontend validation.

Healthy Compose status proves only that infrastructure containers report healthy. It does not prove Flyway migrations, backend connectivity, Keycloak realm/client configuration, Angular integration or OIDC login. Validate each concern at its respective roadmap acceptance gate.

Local validation evidence must be returned by the user and recorded in the relevant roadmap/acceptance documentation through the GitHub-first workflow. These procedures do not authorize local source changes, production configuration changes or machine-wide runtime changes.


## Keycloak identity realm topology

The accepted target uses the existing single Keycloak 26.8.3 Compose service and its existing Keycloak logical database, with two application realms: `enterprise-order-platform-customers` for public customer registration and `enterprise-order-platform` for staff identities. The `master` realm remains infrastructure-only. This does not require a second Keycloak container or a new PostgreSQL volume in the current implementation. Do not edit realm imports and assume they reconcile an already-existing realm: inspect effective runtime state and follow a controlled, documented update procedure. Do not delete or recreate the PostgreSQL named volume as a realm-configuration shortcut. See [ADR 0013](../architecture/adr/0013-keycloak-customer-and-staff-realm-separation.md).
