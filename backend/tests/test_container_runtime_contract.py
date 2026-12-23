import tempfile
import unittest
from pathlib import Path
from importlib.util import module_from_spec, spec_from_file_location

SCRIPT = Path(__file__).resolve().parents[1] / "verify-container-runtime-contract.py"
SPEC = spec_from_file_location("verify_container_runtime_contract", SCRIPT)
MODULE = module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class ContainerRuntimeContractTest(unittest.TestCase):
    def write_fixture(self, root, api, migrator, compose):
        (root / "deployment/containers").mkdir(parents=True)
        (root / "deployment/compose").mkdir(parents=True)
        (root / "deployment/containers/Dockerfile.api").write_text(api)
        (root / "deployment/containers/Dockerfile.migrator").write_text(migrator)
        (root / "deployment/compose/docker-compose.application.yml").write_text(compose)

    def test_accepts_secure_separated_runtime_contract(self):
        dockerfile = "\n".join([
            "ARG JAVA_RUNTIME_IMAGE",
            "FROM " + "$" + "{JAVA_RUNTIME_IMAGE}",
            "ARG JAR_FILE",
            "COPY --chown=65532:65532 " + "$" + "{JAR_FILE} /app/app.jar",
            "USER 65532:65532",
            'ENTRYPOINT ["java", "-jar", "/app/app.jar"]',
        ])
        compose = "\n".join([
            "# digest-pinned Java 21 runtime image required",
            'profiles: ["application"]',
            "JAVA_RUNTIME_IMAGE: " + "$" + "{AXIOM_JAVA_RUNTIME_IMAGE:?required}",
            "AXIOM_MIGRATION_DB_PASSWORD",
            "AXIOM_DB_PASSWORD",
            "service_completed_successfully",
            'restart: "no"',
        ])
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.write_fixture(root, dockerfile, dockerfile, compose)
            self.assertEqual([], MODULE.verify(root))

    def test_rejects_unpinned_shared_or_unordered_contract(self):
        unsafe = "FROM eclipse-temurin:21-jre\nENTRYPOINT [\"java\"]"
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.write_fixture(root, unsafe, unsafe, "AXIOM_DB_PASSWORD")
            errors = MODULE.verify(root)
            self.assertGreaterEqual(len(errors), 7)
            self.assertTrue(any("runtime image" in error for error in errors))
            self.assertTrue(any("successful migration" in error for error in errors))


if __name__ == "__main__":
    unittest.main()
