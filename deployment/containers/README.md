# Local API and migrator containers

This optional profile packages the API and one-shot Flyway migrator separately. It does not change the default PostgreSQL-only developer workflow and is not a production deployment recipe.

## Zero-cost requirement

- No paid container platform, paid registry, subscription, trial or billing account is needed.
- Prefer a Java 21 runtime image already present on the local machine, built locally from open-source packages, or pulled anonymously from a public registry within its genuinely free allowance.
- Do not sign up for a paid registry plan or enable billing to obtain an image. If a public registry limit is reached, wait, use a locally available image, or run the JAR directly with the locally installed Java 21 runtime.
- The example image name below is a placeholder, not a recommended registry or a working digest.

## Prerequisites

- Podman or Docker Engine with Compose support
- Java 21 and Maven
- A Java 21 runtime image reference pinned to an immutable digest and available locally (or obtainable without payment). For example, use the form `local/axiom-java21:runtime@sha256:<64-hex-digest>` only after building and verifying that local image. Do not copy the placeholder.

## Build and start

From the repository root:

```bash
mvn -B -DskipTests package -f backend/axiom-parent/pom.xml
export AXIOM_JAVA_RUNTIME_IMAGE='local/axiom-java21:runtime@sha256:<verified-64-hex-digest>'
docker compose \
  -f deployment/compose/docker-compose.yml \
  -f deployment/compose/docker-compose.application.yml \
  --profile application up --build
```

The overlay waits for PostgreSQL health, runs the migrator once, and starts the API only when migration exits successfully. The API listens on port 8080 by default. Override the database usernames/passwords and API port through environment variables when needed.

If container tooling or a local runtime image is unavailable, run the packaged migrator and API JARs directly using the Java 21 runtime installed on the host. This project must not require a paid registry or container service.

## Credential boundary

- `AXIOM_MIGRATION_DB_USERNAME` / `AXIOM_MIGRATION_DB_PASSWORD` are passed only to the migrator container.
- `AXIOM_DB_USERNAME` / `AXIOM_DB_PASSWORD` are passed only to the API container.
- Compose defaults are local-development credentials only. Never reuse them in production.
- Do not pass migration credentials through the API service, API image, or API process.

## Stop

```bash
docker compose \
  -f deployment/compose/docker-compose.yml \
  -f deployment/compose/docker-compose.application.yml \
  --profile application down
```

The named PostgreSQL volume is retained by default. Do not use `down -v` unless you intentionally want to delete local database data.

## Production boundary

No production orchestrator, registry, secret manager, ingress/TLS, backup/restore or rollout strategy is selected by this local overlay. Any future selection must comply with [the zero-cost infrastructure policy](../../docs/architecture/ZERO_COST_INFRASTRUCTURE_POLICY.md). No paid platform is authorized.
