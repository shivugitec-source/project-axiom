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

    def test_github_token_permissions_remain_read_only(self):
        permissions = self.workflow.split("permissions:", 1)[1].split("concurrency:", 1)[0]
        self.assertEqual(["contents: read"], [line.strip() for line in permissions.splitlines() if line.strip()])

    def test_dispatch_payload_contains_identity_and_exact_run_coordinates(self):
        for event_type in ('--arg event "${event_type}"', 'event_type:$event'):
            self.assertIn(event_type, self.workflow)
        for field in (
            "repository", "workflow", "run_id", "run_attempt", "head_sha",
            "head_branch", "event_name", "run_url", "actor",
        ):
            self.assertIn(f"--arg {field}", self.workflow)
        self.assertIn("Authorization: Bearer", self.workflow)
        self.assertIn("application/json", self.workflow)

    def test_missing_agent_configuration_is_reported_without_false_failure_or_dispatch(self):
        self.assertIn("no engineering agent was awakened", self.workflow)
        self.assertIn("::warning::", self.workflow)
        self.assertIn("Incident dispatch not configured", self.workflow)
        missing_guard = 'if [[ -z "${AGENT_WEBHOOK_URL}" && -z "${AGENT_WEBHOOK_TOKEN}" ]]'
        curl_request = "curl --silent --show-error --fail --output /dev/null"
        self.assertLess(self.workflow.index(missing_guard), self.workflow.index(curl_request))
        self.assertIn("exit 0", self.workflow[self.workflow.index(missing_guard):self.workflow.index(curl_request)])
        self.assertIn("AXIOM_AGENT_WEBHOOK_URL", self.workflow)
        self.assertIn("AXIOM_AGENT_WEBHOOK_TOKEN", self.workflow)
        self.assertIn("not active", self.documentation)

    def test_documentation_distinguishes_unconfigured_and_partial_secret_states(self):
        self.assertIn("Both secrets absent", self.documentation)
        self.assertIn("exits successfully without making an HTTP request", self.documentation)
        self.assertIn("Only one secret present", self.documentation)
        self.assertIn("fails closed before making an HTTP request", self.documentation)

    def test_partial_agent_configuration_fails_closed_before_http_dispatch(self):
        partial_guard = 'if [[ -z "${AGENT_WEBHOOK_URL}" || -z "${AGENT_WEBHOOK_TOKEN}" ]]'
        curl_request = "curl --silent --show-error --fail --output /dev/null"

        self.assertIn(partial_guard, self.workflow)
        self.assertIn("Configure both AXIOM_AGENT_WEBHOOK_URL and AXIOM_AGENT_WEBHOOK_TOKEN", self.workflow)
        self.assertLess(self.workflow.index(partial_guard), self.workflow.index(curl_request))

    def test_receiver_requires_https_and_curl_cannot_downgrade_or_follow_redirects(self):
        validator = 'python3 backend/validate-incident-webhook-url.py "${AGENT_WEBHOOK_URL}"'
        curl_request = "curl --silent --show-error --fail --output /dev/null"

        self.assertIn(validator, self.workflow)
        self.assertLess(self.workflow.index(validator), self.workflow.index(curl_request))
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
        self.assertIn("must not enqueue a repair", self.workflow)
        self.assertIn("axiom.ci.failure.test", self.documentation)

    def test_repair_contract_requires_exact_sha_validation_and_post_merge_ci(self):
        self.assertIn("POST_MERGE_VERIFY", self.documentation)
        self.assertIn("NEXT_TASK", self.documentation)
        self.assertIn("exact SHA", self.documentation)

    def test_published_event_schema_matches_the_dispatch_payload_without_secrets(self):
        import json

        schema = json.loads((ROOT / "docs" / "ci-failure-event.schema.json").read_text(encoding="utf-8"))
        expected = {
            "event_type", "repository", "workflow", "run_id", "run_attempt",
            "head_sha", "head_branch", "event_name", "run_url", "actor",
            "pull_request_number",
        }
        self.assertEqual(expected, set(schema["properties"]))
        self.assertEqual(expected, set(schema["required"]))
        self.assertTrue(schema["additionalProperties"] is False)
        self.assertEqual(
            ["axiom.ci.failure", "axiom.ci.failure.test"],
            schema["properties"]["event_type"]["enum"],
        )
        self.assertNotIn("token", schema["properties"])
        self.assertNotIn("authorization", schema["properties"])
        workflow_argument_names = {"pull_request_number": "pr_number"}
        for field in expected - {"event_type"}:
            argument = workflow_argument_names.get(field, field)
            self.assertIn(f"--arg {argument}", self.workflow)
        self.assertIn("pull_request_number:$pr_number", self.workflow)

    def test_run_url_schema_is_limited_to_github_actions_run_urls(self):
        import json

        schema = json.loads((ROOT / "docs" / "ci-failure-event.schema.json").read_text(encoding="utf-8"))
        pattern = schema["properties"]["run_url"]["pattern"]
        self.assertRegex("https://github.com/owner/repo/actions/runs/123456", pattern)
        for invalid in (
            "http://github.com/owner/repo/actions/runs/123456",
            "https://evil.example/owner/repo/actions/runs/123456",
            "https://github.com/owner/repo/actions/runs/not-a-number",
            "https://github.com/owner/repo/actions/runs/123456?redirect=elsewhere",
        ):
            self.assertIsNone(re.fullmatch(pattern, invalid))

    def test_backend_push_ci_covers_every_supported_engineering_prefix(self):
        push = self.backend_workflow.split("push:", 1)[1].split("pull_request:", 1)[0]
        for prefix in ("main", "development/**", "fix/**", "feature/**", "engineering/**", "docs/**", "test/**", "security/**", "feat/**"):
            self.assertIn(prefix, push)
        self.assertNotIn("branches-ignore:", push)


if __name__ == "__main__":
    unittest.main()
