#!/usr/bin/env python3
"""Fail-closed checks for the deployment-neutral API/migrator container contract."""
from pathlib import Path
import re
import sys
ROOT = Path(__file__).resolve().parents[1]
def verify(root: Path = ROOT) -> list[str]:
    errors: list[str] = []
    api = (root / "deployment/containers/Dockerfile.api").read_text()
    migrator = (root / "deployment/containers/Dockerfile.migrator").read_text()
    compose = (root / "deployment/compose/docker-compose.application.yml").read_text()
    for name, dockerfile in (("API", api), ("migrator", migrator)):
        if not re.search(r"(?m)^ARG JAVA_RUNTIME_IMAGE\s*$", dockerfile):
            errors.append(f"{name}: runtime image must be an explicit build argument")
        if not re.search(r"(?m)^FROM \$\{JAVA_RUNTIME_IMAGE\}$", dockerfile):
            errors.append(f"{name}: must use the supplied runtime image")
        if "USER 65532:65532" not in dockerfile:
            errors.append(f"{name}: must run as non-root")
        if 'ENTRYPOINT ["java", "-jar", "/app/app.jar"]' not in dockerfile:
            errors.append(f"{name}: executable JAR entrypoint is missing")
        if "ARG JAR_FILE" not in dockerfile or "COPY --chown=65532:65532" not in dockerfile:
            errors.append(f"{name}: JAR must be copied with non-root ownership")
    if "AXIOM_MIGRATION_DB_" in api:
        errors.append("API image must not reference migration credentials")
    if "AXIOM_DB_PASSWORD" in migrator:
        errors.append("migrator image must not reference runtime credentials")
    if "AXIOM_JAVA_RUNTIME_IMAGE: " + "$" + "{AXIOM_JAVA_RUNTIME_IMAGE:?" not in compose:
        errors.append("Compose must require an explicit runtime image")
    if "digest-pinned Java 21 runtime image" not in compose:
        errors.append("Compose must document the digest-pinned Java 21 image requirement")
    if "service_completed_successfully" not in compose:
        errors.append("API must wait for successful migration completion")
    if "AXIOM_MIGRATION_DB_PASSWORD" not in compose or "AXIOM_DB_PASSWORD" not in compose:
        errors.append("Compose must pass database credentials separately")
    if 'profiles: ["application"]' not in compose:
        errors.append("application services must be opt-in")
    if 'restart: "no"' not in compose:
        errors.append("one-shot migrator must not be automatically restarted")
    return errors
if __name__ == "__main__":
    problems = verify()
    if problems:
        print("\n".join(f"ERROR: {problem}" for problem in problems), file=sys.stderr)
        raise SystemExit(1)
    print("Container runtime contract verified.")
