# Event-driven CI failure response

## Objective

Turn a failed GitHub Actions run into a tracked incident and, when an external
engineering-agent receiver is configured, an immediate authenticated dispatch.
This is event-driven; it does not depend on the hourly ChatGPT automation poll.

## Event path

1. `.github/workflows/ci-failure-dispatch.yml` listens for completion of the
   `Backend CI` workflow.
2. It ignores successful, cancelled and skipped runs.
3. For a failed run, it opens a GitHub issue containing the run URL, exact head
   SHA, branch, attempt and a repair checklist. GitHub notifications then follow
   the repository watch/subscription settings of collaborators.
4. If both agent webhook secrets are configured, it POSTs a compact JSON event
   to the receiver using bearer authentication. It deliberately does not send
   logs, artifacts, source code or credentials. The agent must fetch logs from
   GitHub and verify the event SHA before taking action.

The privileged `workflow_run` workflow never checks out or executes code or
artifacts from the failed workflow. Treat PR titles, branch names and other
event fields as untrusted data.

## Required repository secrets

Configure these under **Settings → Secrets and variables → Actions → New
repository secret**:

- `AXIOM_AGENT_WEBHOOK_URL`: HTTPS URL of the deployed incident receiver.
- `AXIOM_AGENT_WEBHOOK_TOKEN`: high-entropy bearer token shared with that
  receiver.

Both must be configured together. If neither is configured, the workflow still
creates the GitHub incident, but explicitly warns that no external agent was
awakened. If only one is configured, dispatch fails visibly.

## Receiver contract

The receiver must accept an HTTPS POST with
`Authorization: Bearer <token>` and JSON shaped like:

```json
{
  "event_type": "axiom.ci.failure",
  "repository": "shivugitec-source/project-axiom",
  "workflow": "Backend CI",
  "run_id": "123456789",
  "run_attempt": "1",
  "head_sha": "full-commit-sha",
  "head_branch": "feature/example",
  "event_name": "pull_request",
  "run_url": "https://github.com/...",
  "actor": "github-user",
  "pull_request_number": "123"
}
```

The receiver should validate HTTPS, authenticate the bearer token using
constant-time comparison, rate-limit requests, deduplicate by
(repository, run_id, run_attempt), persist the event before returning HTTP 202,
and enqueue the repair job. It must not trust the payload as proof of a current
head or merge eligibility.

## Autonomous repair state machine

- **RECEIVED** — authenticate and persist event; deduplicate retries.
- **TRIAGED** — fetch run metadata, jobs, steps and logs from GitHub; match exact
  SHA to current branch/PR head.
- **REPAIRING** — create a narrowly scoped branch, reproduce failure, fix cause,
  add regression test and push.
- **VALIDATING** — require exact-head CI and PR checks; return to REPAIRING on a
  code/test failure, retry only confirmed transient infrastructure failures.
- **MERGE_READY** — review diff/security invariants and verify required checks.
- **MERGED** — merge with expected-head protection, fetch resulting main SHA.
- **POST_MERGE_VERIFY** — require green CI on the exact merge SHA.
- **NEXT_TASK** — select the next bounded, evidence-backed engineering increment.

A failed validation returns to diagnosis. A pending validation blocks unrelated
work. Never weaken tests, tenant isolation, permissions or review requirements
to obtain a green check.

## Important current boundary

This repository change implements the GitHub event listener, issue notification
and authenticated outbound dispatch. It does **not** deploy the external
engineering-agent receiver, provision its runtime, create the two repository
secrets, or grant that service GitHub write permissions. Until those pieces are
configured and the receiver acknowledges a test event, automatic agent wake-up
and code repair are not active. Do not describe the workflow as end-to-end
operational before that acceptance test passes.

No cloud service, paid plan, secret, GitHub App permission or production
deployment is created by this repository change.
