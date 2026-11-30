"""Guardrails for the privileged workflow_run incident dispatcher."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github" / "workflows" / "ci-failure-dispatch.yml"
DOC = ROOT / "docs" / "CI_EVENT_DRIVEN_REPAIR.md"


class CiFailureDispatchTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.workflow = WORKFLOW.read_text(encoding="utf-8")
        cls.documentation = DOC.read_text(encoding="utf-8")

    def test_dispatch_is_triggered_by_backend_ci_completion(self):
        self.assertIn("workflow_run:", self.workflow)
        self.assertIn('workflows: ["Backend CI"]', self.workflow)
        self.assertIn("types: [completed]", self.workflow)
        self.assertIn("if: github.event.workflow_run.conclusion == 'failure'", self.workflow)

    def test_privileged_workflow_does_not_execute_untrusted_run_content(self):
        self.assertNotIn("actions/checkout", self.workflow)
        self.assertNotIn("download-artifact", self.workflow)
        self.assertNotIn("workflow_run.head_sha", self.workflow.split("run: |", 1)[-1].split(
            "      - name: Dispatch incident", 1
        )[0])

    def test_permissions_are_least_privilege_for_incident_creation(self):
        permissions = self.workflow.split("permissions:", 1)[1].split("concurrency:", 1)[0]
        self.assertIn("actions: read", permissions)
        self.assertIn("contents: read", permissions)
        self.assertIn("issues: write", permissions)
        self.assertNotIn("contents: write", permissions)
        self.assertNotIn("pull-requests: write", permissions)

    def test_dispatch_payload_contains_identity_and_exact_run_coordinates(self):
        self.assertIn("--arg event ", self.workflow)
        for field in (
            "repository", "workflow", "run_id", "run_attempt", "head_sha",
            "head_branch", "event_name", "run_url", "actor",
        ):
            self.assertIn(f"--arg {field}", self.workflow)
        self.assertIn("Authorization: Bearer", self.workflow)
        self.assertIn("application/json", self.workflow)

    def test_unconfigured_agent_is_never_reported_as_awakened(self):
        self.assertIn("no external engineering agent was awakened", self.workflow)
        self.assertIn("AXIOM_AGENT_WEBHOOK_URL", self.documentation)
        self.assertIn("AXIOM_AGENT_WEBHOOK_TOKEN", self.documentation)
        self.assertIn("not active", self.documentation)

    def test_issue_is_an_incident_notice_not_a_false_repair_claim(self):
        self.assertIn("This issue is an incident notification, not proof", self.workflow)
        self.assertIn("POST_MERGE_VERIFY", self.documentation)
        self.assertIn("NEXT_TASK", self.documentation)


if __name__ == "__main__":
    unittest.main()
