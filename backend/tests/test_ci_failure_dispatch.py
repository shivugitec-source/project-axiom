"""Guardrails for the privileged workflow_run incident dispatcher."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github" / "workflows" / "ci-failure-dispatch.yml"
BACKEND_WORKFLOW = ROOT / ".github" / "workflows" / "backend-ci.yml"
DOC = ROOT / "docs" / "CI_EVENT_DRIVEN_REPAIR.md"


class CiFailureDispatchTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.workflow = WORKFLOW.read_text(encoding="utf-8")
        cls.backend_workflow = BACKEND_WORKFLOW.read_text(encoding="utf-8")
        cls.documentation = DOC.read_text(encoding="utf-8")

    def test_dispatch_is_triggered_only_for_failed_backend_ci_completion(self):
        self.assertIn("workflow_run:", self.workflow)
        self.assertIn('workflows: ["Backend CI"]', self.workflow)
        self.assertIn("types: [completed]", self.workflow)
        self.assertIn("if: github.event_name == 'workflow_dispatch' || github.event.workflow_run.conclusion == 'failure'", self.workflow)

    def test_privileged_workflow_checks_out_only_trusted_validator(self):
        checkout = self.workflow.split("      - name: Checkout trusted validator from main", 1)[1].split(
            "      - name: Dispatch incident or receiver smoke test", 1
        )[0]
        self.assertIn("ref: main", checkout)
        self.assertIn("sparse-checkout: backend/validate-incident-webhook-url.py", checkout)
        self.assertIn("persist-credentials: false", checkout)
        self.assertNotIn("workflow_run.head_sha", checkout)
        self.assertNotIn("download-artifact", self.workflow)
        self.assertNotIn("workflow_run.head_sha", self.workflow.split("run: |", 1)[-1])

    def test_local_triage_uses_trusted_main_and_read_only_metadata_permissions(self):
        self.assertIn("actions: read", self.workflow)
        self.assertIn("contents: read", self.workflow)
        self.assertIn("Checkout trusted triage code from main", self.workflow)
        self.assertIn("sparse-checkout: backend/ci-failure-triage.py", self.workflow)
        self.assertIn("gh run view", self.workflow)
        self.assertIn("GITHUB_STEP_SUMMARY", self.workflow)
        self.assertIn("Remove temporary untrusted logs", self.workflow)

    def test_dispatch_payload_contains_identity_and_exact_run_coordinates(self):
        for field in ("repository", "workflow", "run_id", "run_attempt", "head_sha",
                      "head_branch", "event_name", "run_url", "actor"):
            self.assertIn(f"--arg {field}", self.workflow)
        self.assertIn("Authorization: Bearer", self.workflow)
        self.assertIn("application/json", self.workflow)

    def test_missing_agent_configuration_is_reported_without_false_dispatch(self):
        self.assertIn("no engineering agent was awakened", self.workflow)
        self.assertIn("::warning::", self.workflow)
        self.assertIn("AXIOM_AGENT_WEBHOOK_URL", self.workflow)
        self.assertIn("AXIOM_AGENT_WEBHOOK_TOKEN", self.workflow)

    def test_partial_agent_configuration_fails_closed_before_http_dispatch(self):
        self.assertIn('if [[ -z "${AGENT_WEBHOOK_URL}" || -z "${AGENT_WEBHOOK_TOKEN}" ]]', self.workflow)
        self.assertIn("Configure both AXIOM_AGENT_WEBHOOK_URL and AXIOM_AGENT_WEBHOOK_TOKEN", self.workflow)

    def test_receiver_requires_https_and_does_not_follow_redirects(self):
        self.assertIn('python3 backend/validate-incident-webhook-url.py "${AGENT_WEBHOOK_URL}"', self.workflow)
        self.assertIn("--proto '=https' --tlsv1.2", self.workflow)
        self.assertNotIn("--location", self.workflow)

    def test_bearer_token_is_not_included_in_incident_payload(self):
        payload = self.workflow.split("payload=$(jq -n", 1)[1].split("curl --silent", 1)[0]
        self.assertNotIn("AGENT_WEBHOOK_TOKEN", payload)
        self.assertNotIn("Authorization", payload)
        self.assertIn('--header "Authorization: Bearer ${AGENT_WEBHOOK_TOKEN}"', self.workflow)

    def test_manual_smoke_test_uses_non_repair_event_type(self):
        self.assertIn("workflow_dispatch:", self.workflow)
        self.assertIn('event_type="axiom.ci.failure.test"', self.workflow)
        self.assertIn("axiom.ci.failure.test", self.workflow)

    def test_documentation_explains_unconfigured_external_receiver(self):
        self.assertIn("not an AI agent", self.documentation)
        self.assertIn("no agent was", self.documentation)

    def test_backend_push_ci_covers_every_supported_engineering_prefix(self):
        push = self.backend_workflow.split("push:", 1)[1].split("pull_request:", 1)[0]
        for prefix in ("main", "development/**", "fix/**", "feature/**", "engineering/**",
                       "docs/**", "test/**", "security/**", "feat/**"):
            self.assertIn(prefix, push)
        self.assertNotIn("branches-ignore:", push)


if __name__ == "__main__":
    unittest.main()
