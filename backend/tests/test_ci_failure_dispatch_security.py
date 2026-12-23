"""Security contract tests for the privileged CI failure dispatcher."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github" / "workflows" / "ci-failure-dispatch.yml"


class CiFailureDispatchSecurityTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.workflow = WORKFLOW.read_text(encoding="utf-8")

    def test_only_backend_failure_or_manual_smoke_event_runs_dispatch(self):
        self.assertIn('workflows: ["Backend CI"]', self.workflow)
        self.assertIn("types: [completed]", self.workflow)
        self.assertIn("github.event.workflow_run.conclusion == 'failure'", self.workflow)
        self.assertIn("workflow_dispatch:", self.workflow)

    def test_token_permissions_are_read_only(self):
        self.assertIn("permissions:\n  actions: read\n  contents: read", self.workflow)
        for forbidden in ("contents: write", "pull-requests: write", "issues: write", "actions: write"):
            self.assertNotIn(forbidden, self.workflow)

    def test_triage_checks_out_only_trusted_main_code(self):
        self.assertIn("Checkout trusted triage code from main", self.workflow)
        self.assertIn("ref: main", self.workflow)
        self.assertIn("sparse-checkout: backend/ci-failure-triage.py", self.workflow)
        self.assertIn("persist-credentials: false", self.workflow)
        self.assertNotIn("download-artifact", self.workflow)

    def test_logs_are_scanned_without_printing_or_executing_them(self):
        self.assertIn("--log-failed > failed-run.log", self.workflow)
        self.assertIn("GITHUB_STEP_SUMMARY", self.workflow)
        self.assertIn("Remove temporary untrusted logs", self.workflow)
        self.assertNotIn("cat failed-run.log", self.workflow)
        self.assertNotIn("bash failed-run.log", self.workflow)

    def test_optional_receiver_stays_authenticated_and_https_only(self):
        self.assertIn("secrets.AXIOM_AGENT_WEBHOOK_URL", self.workflow)
        self.assertIn("secrets.AXIOM_AGENT_WEBHOOK_TOKEN", self.workflow)
        self.assertIn('Authorization: Bearer ${AGENT_WEBHOOK_TOKEN}', self.workflow)
        self.assertIn("--proto '=https' --tlsv1.2", self.workflow)
        self.assertIn("--retry 3 --max-time 20", self.workflow)
        self.assertIn("Do not retry permanent receiver responses", self.workflow)

    def test_smoke_event_is_distinct_and_never_claimed_as_repair(self):
        self.assertIn('event_type="axiom.ci.failure.test"', self.workflow)
        self.assertIn('event_type="axiom.ci.failure"', self.workflow)
        self.assertIn("must not enqueue a repair for axiom.ci.failure.test", self.workflow)


if __name__ == "__main__":
    unittest.main()
