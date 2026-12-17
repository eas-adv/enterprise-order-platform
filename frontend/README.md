# Enterprise Order Platform — Frontend

Angular browser application for the Enterprise Order Platform.

This workspace is the toolchain foundation for Stage 06. Business features, browser OIDC integration and API workflows are implemented in subsequent steps.

The authoritative scope, architecture, execution sequence and acceptance criteria are documented in the [Stage 06 — Angular Frontend plan](../docs/roadmap/stage-06-frontend.md).

## Technology baseline

| Component | Version |
|---|---:|
| Node.js | 24.23.0 |
| npm | 11.21.3 |
| Angular framework | 22.3.4 |
| Angular CLI | 22.3.2 |
| Angular Build | 22.3.2 |
| Angular compiler-cli | 22.3.4 |
| TypeScript | 6.0.3 |
| RxJS | 7.8.2 |
| Vitest | 5.1.2 |
| jsdom | 31.3.0 |

Exact direct dependency versions are declared in `package.json`. The committed `package-lock.json` records the complete resolved dependency graph.

## Requirements

Use the project-scoped Node.js version declared in `.nvmrc`.

```bash
nvm install
nvm use
node --version
npm --version
```

Expected runtime:

- Node.js `v24.23.0`
- npm `11.21.3`

Do not change the machine-wide Node.js or Java defaults.

## Installation

Run commands from this directory:

```bash
npm ci
```

Use `npm ci` for reproducible installations. Do not use a different package manager.

## Development server

```bash
npm start
```

The development server is available at:

`http://localhost:4200`

## Production build

```bash
npm run build
```

## Development build

```bash
npm run watch
```

## Tests

```bash
npm test -- --no-watch --no-progress
```

The workspace uses Angular's supported unit-test builder with Vitest and jsdom.

The initial scaffold tests verify workspace creation and basic rendering only. They are not evidence of completed business workflows or feature-level coverage.

## Dependency security audit

```bash
npm audit
```

Review dependency advisories before introducing or upgrading packages.

## Architecture guidelines

- Angular standalone components.
- TypeScript strict mode.
- Angular strict template checking.
- Feature-oriented application organization.
- Angular-native state for the initial implementation.
- Vitest with jsdom for unit/component tests.
- No server-side rendering in this stage.
- No global state framework or visual component framework in the initial baseline.
- Browser OIDC and API integration are implemented in their designated Stage 06 steps.

## Runtime and infrastructure boundary

The frontend runs natively on Ubuntu, outside Docker.

Docker Compose is reserved for the project's local infrastructure dependencies, PostgreSQL and Keycloak. Do not introduce a containerized frontend runtime.
