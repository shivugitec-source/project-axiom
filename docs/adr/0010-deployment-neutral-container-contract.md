# ADR 0010: Deployment-Neutral API and Migrator Container Contract

- **Status:** Accepted for local integration and artifact packaging; production platform remains undecided
- **Date:** 2026-12-23
- **Decision owners:** Project Axiom maintainers

## Context

The backend produces two isolated executable artifacts: the API and a one-shot Flyway migrator. Migration credentials must never enter the API process or image. A production orchestrator has not been selected, and paid hosting is not an approved dependency.

## Decision

Define separate OCI build recipes for the API and migrator and an opt-in Docker Compose application overlay for local integration. This is a deployment-neutral packaging contract, not a production deployment selection.

- Both images use a caller-supplied Java 21 runtime image reference pinned by immutable OCI digest. The repository does not invent or silently default a registry image digest.
- Both processes run as numeric non-root UID/GID 65532.
- The API image contains only the API executable JAR and receives only runtime database credentials.
- The migrator image contains only the standalone migration executable JAR and receives only migration database credentials.
- Compose waits for PostgreSQL health, runs the migrator as a one-shot process, and starts the API only after successful migration completion.
- Application services are opt-in through the application Compose profile; the existing PostgreSQL-only developer workflow remains unchanged.
- The overlay is for local integration and reproducible packaging. Production secret delivery, image publication, orchestration, rollout coordination, backup/restore and runtime operations remain platform-specific and unapproved.

## Consequences

This creates a concrete local packaging path without selecting Render, Kubernetes, Cloudflare or another paid/hosted platform. A failed migration prevents API startup in the Compose application profile. The API and migrator remain separate security principals and executable artifacts.

Compose defaults are development-only credentials. Production deployments must supply secrets through a selected platform's secret manager and must not reuse these defaults. Production readiness still requires a platform decision, digest provenance/attestation, image registry policy, TLS/ingress, observability, backup/restore and operational ownership.

## Validation

Backend CI statically verifies the two Dockerfiles and Compose contract: explicit runtime-image input, non-root execution, separated credential namespaces, opt-in application profile, one-shot migration and API startup ordering. Existing artifact-boundary and PostgreSQL integration checks continue to verify that Flyway is absent from the API artifact and present only in the migrator artifact.
