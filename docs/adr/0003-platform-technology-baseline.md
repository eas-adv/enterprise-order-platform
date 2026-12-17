# ADR 0003: Adopt the Java 25 and Angular 22 Platform Baseline

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
The project needs a current, supportable full-stack platform. Runtime and framework versions must be compatible and reproducible across local development and CI. The selected development workflow runs Java/Spring Boot and Angular directly on Ubuntu; Docker Compose is reserved for local infrastructure dependencies.

## Decision
Adopt Java 25 LTS, Spring Boot 4.2.x, Maven Wrapper distribution 3.10.3, Node.js 24.x, Angular 22.x, TypeScript 6.0.x, supported RxJS 7.x, PostgreSQL 19, Docker Compose for local PostgreSQL/Keycloak dependencies, and Flyway migrations. Use project-scoped runtime configuration. Pin exact patch versions in manifests, lockfiles, wrapper configuration, and container image tags when executable files are introduced.

## Compatibility and version control
The major/minor platform baseline and local runtime availability are accepted. The committed Maven Wrapper distribution is 3.10.3; the wrapper implementation version 3.3.4 is a separate component version and is not the Maven distribution. The selected distribution is retained because the complete JDK 25 backend verification passed with it (174 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS, 2026-12-16). This is project execution evidence, not a claim of independent compatibility certification. Pin exact dependency versions in Maven and Angular manifests/lockfiles and verify selected libraries against framework-supported compatibility ranges. In particular, validate Spring Boot with JPA/security/validation/test libraries; Flyway and Testcontainers with PostgreSQL 19; the Angular OIDC client and test tooling with Angular 22; and ArchUnit with Java 25/Spring. Record concrete version evidence in executable manifests and CI rather than inventing patch numbers in prose.

## Consequences
**Positive:** modern LTS Java and supported Angular; reproducible builds; explicit host-native development model; infrastructure isolated in Compose.
**Negative:** new framework generations may have ecosystem lag; exact dependency pins still require executable verification; contributors need the approved host runtimes.

## Revisit when
A baseline leaves support, a required dependency proves incompatible, or a newer supported release provides meaningful security/maintenance benefit. Upgrade with release-note review and compatibility tests.

## Official references
- [Oracle Java SE Support Roadmap](https://www.oracle.com/java/technologies/java-se-support-roadmap.html)
- [Spring Boot System Requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- [Angular Version Compatibility](https://angular.dev/reference/versions)
- [Angular Release and Support Policy](https://angular.dev/reference/releases)
