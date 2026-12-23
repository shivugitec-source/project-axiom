# Event-driven CI failure response

## Zero-cost GitHub-native failure triage

The public Project Axiom repository can use standard GitHub-hosted Actions
runners without a paid external receiver. The `local-triage` job runs whenever
Backend CI completes with a failure. It checks out the triage program from
trusted `main`, retrieves the failed run's metadata and logs using GitHub CLI,
and publishes a deterministic category and failed-step summary in the Actions
run summary.

The job uses only read-only `actions: read` and `contents: read` permissions.
It never checks out failed-branch source or downloads/executes failed-run
artifacts. Logs are treated as untrusted text and scanned for fixed signatures.
Raw log lines and matched excerpts are never included in the summary, and the
temporary log copy is removed before the runner exits.

This eliminates the need for an external service just to receive and triage CI
failures. It is not an AI agent and does not change code or merge pull requests.
Unknown failures are labelled unclassified rather than guessed.

## Optional external agent dispatch

The existing authenticated webhook dispatch remains available for a future
receiver. It is inactive until both `AXIOM_AGENT_WEBHOOK_URL` and
`AXIOM_AGENT_WEBHOOK_TOKEN` are configured. With both secrets absent, local
triage still runs and the dispatch step explicitly reports that no agent was
awakened. No paid infrastructure is needed for local triage.

## Security and repair boundary

- Only trusted triage code from `main` is executed.
- Failed-run logs are never interpolated into shell commands.
- The GitHub token is read-only; no repository write permission is granted.
- No secret, external service, database, or paid resource is needed.
- Heuristic categories are not root-cause findings. Human review remains
  required before code changes, merging, or production actions.
- Full autonomous repair still requires a separate authorized execution
  service, isolated corrective PRs, exact-head CI, review, expected-head merge,
  and post-merge CI. This change does not claim that loop is operational.
