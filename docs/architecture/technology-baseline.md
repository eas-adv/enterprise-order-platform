# Technology Baseline

This document records the implementation baseline. The authoritative decision and rationale are in [ADR 0003](../adr/0003-platform-technology-baseline.md).

## Runtime matrix

| Component | Selected baseline | Compatibility requirement |
|---|---|---|
| JDK | 25 LTS | CI and local builds use the same major version |
| Spring Boot | 4.2.x | Use the Spring-managed dependency versions |
| Maven | Maven Wrapper, 3.9.x line | Wrapper committed with the backend |
| Node.js | 24.15.x or compatible 24.x | Must satisfy Angular 22 engine requirements |
| Angular | 22.x | Keep framework and CLI majors aligned |
| TypeScript | 6.0.x | Must remain below 6.1 for Angular 22 |
| RxJS | 7.4+ | Use a supported 7.x version |
| PostgreSQL | Current supported major, pinned in Compose | Avoid floating image tags |

## Dependency management rules

- Pin exact framework and runtime versions in manifests.
- Prefer Spring Boot's dependency management; do not override managed versions without a documented reason.
- Commit the frontend lockfile and use deterministic CI installation.
- Update dependencies in deliberate, tested changes.
- Review security advisories and compatibility notes before upgrades.
- Avoid adding a dependency for functionality available in the platform or existing stack.

## Compatibility references

- [Spring Boot 4.2 System Requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- [Angular Version Compatibility](https://angular.dev/reference/versions)
- [Angular Release and Support Policy](https://angular.dev/reference/releases)
- [Oracle Java SE Support Roadmap](https://www.oracle.com/java/technologies/java-se-support-roadmap.html)

The matrix is a baseline, not a substitute for running the build and tests on the exact pinned versions.
