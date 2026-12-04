# Event-driven CI failure response

## Objective

Turn a failed GitHub Actions run into an authenticated, event-driven dispatch to
an external engineering agent. This does not depend on the hourly ChatGPT
automation poll.

## Event path

1. `.github/workflows/ci-failure-dispatch.yml` listens for completion of the
   `Backend CI` workflow and ignores successful, cancelled and skipped runs.
2. For a failed run, it sends a compact JSON event to the configured receiver
   over HTTPS using bearer authentication.
3. The event contains repository, workflow, run ID and attempt, exact head SHA,
   branch, trigger, run URL, actor and optional PR number. It deliberately does
   not send logs, artifacts, source code or credentials.
4. The agent fetches run metadata, jobs, steps and logs directly from GitHub and
   independently verifies that the failed SHA is still relevant before acting.

The privileged `workflow_run` workflow never checks out or executes code or
artifacts from the failed workflow. The GitHub token is deliberately restricted
to `contents: read`, matching the repository's security guard. Do not broaden
that permission to create issues or modify pull requests.

## Required repository secrets

Configure these under **Settings → Secrets and variables → Actions → New
repository secret**:

- `AXIOM_AGENT_WEBHOOK_URL`: HTTPS URL of the deployed incident receiver.
- `AXIOM_AGENT_WEBHOOK_TOKEN`: high-entropy bearer token shared with that
  receiver.

Configure both secrets together. The workflow distinguishes two states:

- **Both secrets absent:** it emits a warning and exits successfully without making an HTTP request. This is an intentional unconfigured state; it does not report that an agent was awakened.
- **Only one secret present:** it fails closed before making an HTTP request, because partial configuration is an error.

After configuring both secrets, use the manual receiver smoke test below to verify reachability and authentication.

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
(repository, run_id, run_attempt, event_type), persist the event before returning
HTTP 202, and enqueue repair work only for `axiom.ci.failure`. The distinct
`axiom.ci.failure.test` event type must be acknowledged without enqueueing repair
work, and must not collide with a real failure event for the same workflow run.
It must not trust the payload as proof of a current head or merge eligibility.

### Manual receiver smoke test

The dispatcher also supports **Actions → CI Failure Event Dispatch → Run
workflow**. This sends an authenticated `axiom.ci.failure.test` event using the
current workflow run metadata. A correctly configured receiver must return a
successful HTTP response and acknowledge the event. It must classify this
event as a connectivity/authentication test and **must not enqueue a repair**.
This verifies secret pairing, HTTPS reachability, bearer authentication and
receiver acknowledgement without manufacturing a failed Backend CI run.

The smoke test does not prove the AI repair loop. That still requires a
separate controlled failure simulation and the full acceptance test below.

## Autonomous repair state machine

- **RECEIVED** — authenticate and persist event; deduplicate retries.
- **TRIAGED** — fetch run metadata, jobs, steps and logs; match exact SHA to
  current branch/PR head.
- **REPAIRING** — create a narrowly scoped branch, reproduce failure, fix cause,
  add regression test and push.
- **VALIDATING** — require exact-head CI and PR checks; return to REPAIRING on a
  code/test failure, retry only confirmed transient infrastructure failures.
- **MERGE_READY** — review diff/security invariants and verify required checks.
- **MERGED** — merge with expected-head protection, fetch resulting main SHA.
- **POST_MERGE_VERIFY** — require green CI on the exact merge SHA.
- **NEXT_TASK** — select the next bounded, evidence-backed engineering increment.

A failed validation returns to diagnosis. A pending validation blocks only work
that depends on that branch or shared files. Independent workstreams may continue
on isolated branches. Never weaken tests, tenant isolation, permissions or
review requirements to obtain a green check.

## Activation boundary

This repository change implements the GitHub event listener, authenticated
outbound dispatch and a manual receiver smoke-test trigger. It does **not**
deploy the external engineering-agent receiver, provision its runtime, create
the two repository secrets, or grant that service GitHub write permissions.
Until those pieces are configured and the receiver acknowledges a test event,
automatic agent wake-up and code repair are not active. Do not describe the
feature as end-to-end operational before the full acceptance test passes.

No cloud service, paid plan, secret, GitHub App permission or production
deployment is created by this repository change.
