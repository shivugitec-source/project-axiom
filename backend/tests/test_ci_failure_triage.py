"""Unit tests for safe CI failure triage."""
import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("ci_failure_triage", ROOT / "ci-failure-triage.py")
assert SPEC is not None and SPEC.loader is not None
TRIAGE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(TRIAGE)
classify = TRIAGE.classify
extract_failed_steps = TRIAGE.extract_failed_steps
report = TRIAGE.report


class CiFailureTriageTests(unittest.TestCase):
    def test_extracts_only_failed_steps(self):
        data = {"jobs": [{"name": "backend", "steps": [
            {"name": "compile", "conclusion": "failure"},
            {"name": "test", "conclusion": "success"}]}]}
        self.assertEqual([("backend", "compile")], extract_failed_steps(data))

    def test_classifies_without_disclosing_log_content(self):
        data = {"workflowName": "Backend CI", "headBranch": "feature/x",
                "headSha": "abc123", "conclusion": "failure",
                "url": "https://github.com/o/r/actions/runs/1",
                "jobs": [{"name": "build", "steps": [
                    {"name": "Maven verify", "conclusion": "failure"}]}]}
        rendered = report(data, "COMPILATION FAILURE: cannot find symbol SECRET_VALUE")
        self.assertIn("Java compilation", rendered)
        self.assertNotIn("SECRET_VALUE", rendered)
        self.assertNotIn("cannot find symbol", rendered)

    def test_unknown_failure_is_not_guessed(self):
        self.assertEqual(["Unclassified — human log inspection required"], classify("opaque", []))

    def test_untrusted_metadata_is_sanitized(self):
        data = {"workflowName": "CI\n|Injected|", "jobs": [
            {"name": "`bad`", "steps": [{"name": "oops\nstep", "conclusion": "failure"}]}]}
        rendered = report(data, "")
        self.assertNotIn("|Injected|", rendered)
        self.assertNotIn("`bad`", rendered)
        self.assertIn("oops step", rendered)


if __name__ == "__main__":
    unittest.main()
