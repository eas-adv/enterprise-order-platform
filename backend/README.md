# Backend

Spring Boot modular monolith: one Maven project and one deployable application organized by business capability.

## Current implementation status

The initial backend build foundation is committed:

- Maven project configuration in `pom.xml`.
- Maven Wrapper scripts and wrapper JAR.
- Spring Boot application entry point.
- Base, local, and test YAML profiles.
- Initial runtime, persistence, security, migration, and test dependencies.

Business modules currently have package scaffolds; this does not mean their use cases, persistence adapters, APIs, or business rules are implemented. Flyway migrations and executable backend tests are still pending.

## Build

Run the Maven Wrapper from this directory with a project-scoped JDK 25:

```bash
./mvnw -B clean test
```

A successful build at this stage verifies compilation and dependency resolution. Until executable test classes are added, it does not demonstrate business behavior or integration correctness.

See the architecture and roadmap documents at the repository root for module ownership, persistence, security, and acceptance requirements.
