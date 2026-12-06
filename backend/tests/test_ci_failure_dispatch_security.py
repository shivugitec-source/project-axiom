"""Security contract tests for the privileged CI failure dispatcher."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github" / "workflows" / "ci-failure-dispatch.yml"


class CiFailureDispatchSecurityTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.workflow = WORKFLOW.read_text(encoding="utf-8")

    def test_dispatch_only_runs_for_backend_failures_or_explicit_smoke_tests(self):
        self.assertIn('workflows: ["Backend CI"]', self.workflow)
        self.assertIn("types: [completed]", self.workflow)
        self.assertIn(
            "github.event_name == 'workflow_dispatch' || github.event.workflow_run.conclusion == 'failure'",
            self.workflow,
        )

    def test_privileged_workflow_has_read_only_repository_permission(self):
        self.assertIn("permissions:\n  contents: read", self.workflow)
        self.assertNotIn("contents: write", self.workflow)
        self.assertNotIn("pull-requests: write", self.workflow)
        self.assertNotIn("issues: write", self.workflow)

    def test_only_trusted_default_branch_validator_is_checked_out(self):
        self.assertIn("Checkout trusted validator from main", self.workflow)
        self.assertIn("uses: actions/checkout@fbc6f3992d24b796d5a048ff273f7fcc4a7b6c09", self.workflow)
        checkout = self.workflow.split("      - name: Checkout trusted validator from main", 1)[1].split(
            "      - name: Dispatch incident or receiver smoke test", 1
        )[0]
        self.assertIn("ref: main", checkout)
        self.assertIn("sparse-checkout: backend/validate-incident-webhook-url.py", checkout)
        self.assertIn("persist-credentials: false", checkout)
        self.assertNotIn("workflow_run.head_sha", checkout)
        self.assertNotIn("download-artifact", self.workflow)

    def test_both_secrets_are_required_before_dispatch(self):
        self.assertIn("secrets.AXIOM_AGENT_WEBHOOK_URL", self.workflow)
        self.assertIn("secrets.AXIOM_AGENT_WEBHOOK_TOKEN", self.workflow)
        self.assertIn('if [[ -z "${AGENT_WEBHOOK_URL}" && -z "${AGENT_WEBHOOK_TOKEN}" ]]', self.workflow)
        self.assertIn('if [[ -z "${AGENT_WEBHOOK_URL}" || -z "${AGENT_WEBHOOK_TOKEN}" ]]', self.workflow)

    def test_receiver_url_is_validated_before_bearer_token_is_sent(self):
        validation = self.workflow.index('python3 backend/validate-incident-webhook-url.py')
        request = self.workflow.index("curl --silent --show-error --fail --output /dev/null")
        self.assertLess(validation, request)
        self.assertIn("--proto '=https' --tlsv1.2", self.workflow)
        self.assertIn('Authorization: Bearer ${AGENT_WEBHOOK_TOKEN}', self.workflow)
        self.assertIn("--max-time 20", self.workflow)

    def test_incident_payload_preserves_exact_run_and_revision_identity(self):
        for argument in (
            '--arg run_id "${RUN_ID}"',
            '--arg run_attempt "${RUN_ATTEMPT}"',
            '--arg head_sha "${HEAD_SHA}"',
            '--arg head_branch "${HEAD_BRANCH}"',
            '--arg run_url "${RUN_URL}"',
            '--arg actor "${ACTOR}"',
            '--arg pr_number "${PR_NUMBER:-}"',
        ):
            self.assertIn(argument, self.workflow)
        for field in (
            "event_type:$event", "repository:$repository", "workflow:$workflow",
            "run_id:$run_id", "run_attempt:$run_attempt", "head_sha:$head_sha",
            "head_branch:$head_branch", "run_url:$run_url", "actor:$actor",
            "pull_request_number:$pr_number",
        ):
            self.assertIn(field, self.workflow)

    def test_dispatch_supplies_stable_idempotency_key_for_retries(self):
        self.assertIn('idempotency_key="${GH_REPO}:${RUN_ID}:${RUN_ATTEMPT}:${event_type}"', self.workflow)
        self.assertIn('--header "Idempotency-Key: ${idempotency_key}"', self.workflow)
        self.assertLess(
            self.workflow.index('idempotency_key="${GH_REPO}:${RUN_ID}:${RUN_ATTEMPT}:${event_type}"'),
            self.workflow.index("curl --silent --show-error --fail --output /dev/null"),
        )

    def test_smoke_test_and_real_failure_use_distinct_event_identities(self):
        self.assertIn(
            'event_type="axiom.ci.failure.test"',
            self.workflow,
        )
        self.assertIn(
            'event_type="axiom.ci.failure"',
            self.workflow,
        )
        self.assertIn(
            'idempotency_key="${GH_REPO}:${RUN_ID}:${RUN_ATTEMPT}:${event_type}"',
            self.workflow,
        )
        self.assertIn(
            "Receiver smoke test accepted. The receiver must not enqueue a repair for axiom.ci.failure.test.",
            self.workflow,
        )

    def test_dispatch_retries_only_transient_failures(self):
        self.assertIn("--retry 3 --max-time 20", self.workflow)
        self.assertNotIn("--retry-all-errors", self.workflow)
        self.assertIn("Do not retry", self.workflow)

    def test_receiver_response_body_is_never_written_to_action_logs(self):
        self.assertIn("curl --silent --show-error --fail --output /dev/null", self.workflow)
        self.assertIn("--write-out 'Incident receiver HTTP %{http_code}\\n'", self.workflow)
        self.assertNotIn("--fail-with-body", self.workflow)

    def test_unconfigured_smoke_test_fails_instead_of_reporting_success(self):
        unconfigured = self.workflow.index(
            'if [[ -z "${AGENT_WEBHOOK_URL}" && -z "${AGENT_WEBHOOK_TOKEN}" ]]'
        )
        smoke_guard = self.workflow.index(
            'if [[ "${SMOKE_TEST}" == "true" ]]; then', unconfigured
        )
        skip_exit = self.workflow.index("exit 0", unconfigured)
        self.assertLess(smoke_guard, skip_exit)
        self.assertIn(
            "Receiver smoke tests require both AXIOM_AGENT_WEBHOOK_URL and AXIOM_AGENT_WEBHOOK_TOKEN",
            self.workflow,
        )


if __name__ == "__main__":
    unittest.main()
