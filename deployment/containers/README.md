# Local API and migrator containers

This optional profile packages the API and one-shot Flyway migrator separately. It does not change the default PostgreSQL-only developer workflow and is not a production deployment recipe.

## Prerequisites

- Docker Engine and Docker Compose v2
- Java 21 and Maven
- A Java 21 runtime image reference verified by you and pinned to an immutable digest, for example the form registry.example/java-runtime:21@sha256:<64-hex-digest>. Replace the illustrative registry and digest with a real trusted image reference; do not copy the placeholder.

## Build and start

From the repository root:

    mvn -B -DskipTests package -f backend/axiom-parent/pom.xml
    export AXIOM_JAVA_RUNTIME_IMAGE='registry.example/java-runtime:21@sha256:<verified-64-hex-digest>'
    docker compose \
      -f deployment/compose/docker-compose.yml \
      -f deployment/compose/docker-compose.application.yml \
      --profile application up --build

The overlay waits for PostgreSQL health, runs the migrator once, and starts the API only when migration exits successfully. The API listens on port 8080 by default. Override the database usernames/passwords and API port through environment variables when needed.

## Credential boundary

- AXIOM_MIGRATION_DB_USERNAME / AXIOM_MIGRATION_DB_PASSWORD are passed only to the migrator container.
- AXIOM_DB_USERNAME / AXIOM_DB_PASSWORD are passed only to the API container.
- Compose defaults are local-development credentials only. Never reuse them in production.
- Do not pass migration credentials through the API service, API image, or API process.

## Stop

    docker compose \
      -f deployment/compose/docker-compose.yml \
      -f deployment/compose/docker-compose.application.yml \
      --profile application down

The named PostgreSQL volume is retained by default. Do not use down -v unless you intentionally want to delete local database data.

## Production boundary

No production orchestrator, registry, secret manager, ingress/TLS, backup/restore or rollout strategy is selected by this local overlay. Those decisions require a separate deployment ADR and operational ownership.
