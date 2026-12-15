# ADR 0003: Adopt the Java 25 and Angular 22 Platform Baseline

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The project needs a current, supportable full-stack platform. Runtime and framework versions must be compatible and reproducible across local development and CI.

## Decision
Adopt Java 25 LTS, Spring Boot 4.2.x, Maven Wrapper (3.9.x line), Node.js 24.x, Angular 22.x, TypeScript 6.0.x, supported RxJS 7.x, PostgreSQL 19, Docker Compose for local dependencies, and Flyway migrations. Use project-scoped runtime configuration. Pin exact patch versions in manifests and lockfiles when introduced.

## Compatibility gate
Before adding dependencies, verify Spring Boot 4.2 with selected JPA/security/validation/test libraries; Flyway with PostgreSQL 19; Testcontainers with PostgreSQL 19; Angular 22 with the OIDC client; and ArchUnit with Java 25/Spring. Record exact versions and evidence.

## Consequences
**Positive:** modern LTS Java and supported Angular; reproducible builds; explicit compatibility assumptions.
**Negative:** new framework generations may have ecosystem lag; compatibility must be verified; contributors need project runtimes or a documented containerized alternative.

## Revisit when
A baseline leaves support, a required dependency proves incompatible, or a newer supported release provides meaningful security/maintenance benefit. Upgrade with release-note review and compatibility tests.

## Official references
- [Oracle Java SE Support Roadmap](https://www.oracle.com/java/technologies/java-se-support-roadmap.html)
- [Spring Boot System Requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- [Angular Version Compatibility](https://angular.dev/reference/versions)
- [Angular Release and Support Policy](https://angular.dev/reference/releases)
