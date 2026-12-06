# CI incident receiver activation runbook

## Current state

The repository contains a `CI Failure Event Dispatch` workflow. It is not an autonomous repair service by itself. A successful dispatch only proves that the workflow ran; an authenticated receiver and an independently operated agent are required for end-to-end repair.

The workflow listens for completed `Backend CI` runs and dispatches only when the conclusion is `failure`. A manual `workflow_dispatch` invokes the receiver smoke-test path.

## Required receiver contract

The receiver must:

- Be reachable through an HTTPS URL. The workflow's URL validator rejects unsupported or unsafe URL forms.
- Require the bearer token supplied in the `Authorization` header.
- Accept JSON with `Content-Type: application/json`.
- Accept and persist/deduplicate the `Idempotency-Key` value.
- Return a successful HTTP response only after it has durably accepted the event.
- Treat `axiom.ci.failure.test` as a connectivity/authentication test only. It must never enqueue or execute a repair.
- Treat `axiom.ci.failure` as an incident notification, not as permission to bypass repository review, CI, branch protections, or the project's engineering guardrails.

The payload identifies the repository, workflow, run ID and attempt, head SHA and branch, triggering event, run URL, actor, and optional pull-request number. The receiver must treat these fields as untrusted event data and independently verify repository/run state before authorizing any action.

The idempotency key is `repository:run_id:run_attempt:event_type`. Repeated delivery of the same key must not create duplicate repair work. A smoke-test key is distinct from a failure-event key.

## Authorized activation procedure

1. Select and review an HTTPS receiver implementation. Do not deploy it or incur infrastructure cost without explicit authorization.
2. Confirm its authentication, durable-acknowledgement, idempotency, replay handling, payload validation, audit logging, and smoke-event suppression behavior.
3. An authorized repository administrator configures the Actions repository secrets:
   - `AXIOM_AGENT_WEBHOOK_URL`: receiver HTTPS endpoint.
   - `AXIOM_AGENT_WEBHOOK_TOKEN`: receiver bearer credential.
4. Do not put either value in source, workflow inputs, issue comments, logs, or this document.
5. Manually run `CI Failure Event Dispatch` using `workflow_dispatch`. Confirm the receiver records an authenticated `axiom.ci.failure.test` event and creates no repair job.
6. In a controlled test window, cause a disposable Backend CI failure. Confirm the receiver records `axiom.ci.failure`, validates the run and SHA against GitHub, and invokes the authorized agent.
7. Verify the complete chain: diagnosis from actual failed job logs, isolated corrective branch, regression coverage, corrective PR, exact-head push CI, PR CI, review, expected-head merge, and post-merge CI on the resulting main SHA.
8. Verify duplicate delivery does not duplicate work, and permanent authentication/validation errors are not retried as transient failures.
9. Record run IDs, exact SHAs, receiver event IDs, corrective PR, merge SHA, and post-merge run in the operational audit record.

## Failure and safety behavior

- Missing both secrets on a real failure currently produces a warning and exits without dispatch. This is explicitly **not** evidence that an agent was awakened.
- Supplying only one secret is a configuration error and fails the dispatch.
- A manual smoke test requires both secrets and fails if they are absent.
- The workflow uses HTTPS/TLS 1.2, bearer authentication, a bounded retry policy, and discards response bodies so untrusted receiver content is not written to Actions logs.
- The `workflow_run` workflow must not checkout, execute, or download artifacts from the failed workflow. Failed-branch content is untrusted.
- A receiver acknowledgement is not proof of repair. Operational acceptance requires the full end-to-end chain above.

## Explicit non-goals

This runbook does not authorize deployment, paid infrastructure, credential creation or rotation, production migrator orchestration, tenant provisioning, platform-admin grants, production tenant API exposure, automatic merging, or bypassing branch protection. Those remain separate decisions requiring authorized approval.
