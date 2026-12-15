# ADR 0003: Adopt a Current LTS Java and Supported Angular Baseline

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

The project needs a modern, supportable stack that demonstrates current full-stack engineering while minimizing avoidable compatibility risk. Framework and runtime versions must be checked against their official compatibility and support documentation rather than selected by popularity alone.

## Decision

Use the following baseline for the initial implementation:

| Layer | Baseline | Rationale |
|---|---|---|
| Java | Java 25 LTS | Current LTS release as of this ADR; longer support horizon than a short-term feature release |
| Backend framework | Spring Boot 4.2.x | Current Spring Boot line; official system requirements include Java 25 |
| Build | Maven Wrapper | Reproducible Maven version for contributors and CI |
| Frontend | Angular 22.x | Current actively supported Angular major |
| TypeScript | 6.0.x | Within Angular 22's documented supported range |
| Node.js | 24.15.x or a compatible supported 24.x release | Within Angular 22's documented Node.js compatibility range |
| Database | PostgreSQL | Relational transactional source of truth |
| Containers | Docker / Compose | Reproducible local dependencies and execution |

Patch versions will be pinned in the build manifests and lockfiles when the application scaffold is generated. CI will use the same major runtime baselines.

## Compatibility evidence

- Oracle's Java SE roadmap identifies Java 25 as an LTS release.
- Spring Boot 4.2.0's official system requirements specify Java 17 minimum and compatibility through Java 27.
- Angular's official version compatibility table lists Angular 22 with Node.js `^22.22.3 || ^24.15.0 || ^26.0.0`, TypeScript `>=6.0.0 <6.1.0`, and RxJS `^6.5.3 || ^7.4.0`.
- Angular's official release policy identifies v22 as actively supported.

## Consequences

### Positive
- Uses current supported framework generations.
- Java 25 aligns with a long-term support release.
- Frontend runtime and compiler versions are selected from Angular's explicit compatibility matrix.
- Compatibility assumptions are visible and reviewable.

### Negative
- Spring Boot 4 and Java 25 are newer platform generations; dependencies and build plugins must be checked before adoption.
- Some third-party libraries may lag behind the framework major release.
- Contributors need a compatible JDK and Node.js installation, or the documented containerized alternative.

## Revisit when

A selected version leaves active/LTS support, a required dependency is incompatible, or a later supported release offers a meaningful security or maintenance benefit. Upgrade decisions must include compatibility tests and release-note review.

## Official references

- [Oracle Java SE Support Roadmap](https://www.oracle.com/java/technologies/java-se-support-roadmap.html)
- [Spring Boot System Requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- [Angular Version Compatibility](https://angular.dev/reference/versions)
- [Angular Versioning and Releases](https://angular.dev/reference/releases)
