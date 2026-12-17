# Frontend

The Angular application is the scope of Stage 06 and has not yet been initialized. This directory currently contains only this placeholder README; there is no Angular workspace, package manifest, lockfile, routing, application source, or frontend test suite.

The approved baseline is Node.js 24.x, Angular 22.x, TypeScript 6.0.x and an Angular-supported RxJS 7.x release. Exact package versions, OIDC client and test tooling must be selected and pinned during the relevant Stage 06 steps after official compatibility review.

The authoritative implementation sequence, 13-step matrix, role workflows, backend endpoint inventory, acceptance criteria, risks and exclusions are documented in [Stage 06 — Angular Frontend](../docs/roadmap/stage-06-frontend.md).

Browser authentication must use OIDC Authorization Code Flow with PKCE through the local Keycloak realm. Access tokens must remain in memory and must not be persisted in localStorage or sessionStorage. Backend authorization remains authoritative; route guards are navigation aids only.
