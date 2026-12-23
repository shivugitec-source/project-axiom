# Zero-Cost Infrastructure Policy

- **Status:** Mandatory project constraint
- **Date:** 2026-12-23
- **Applies to:** Development, CI, test, demo, staging and production architecture

## Non-negotiable rule

Project Axiom must operate without paid services or usage charges. Do not provision, activate, or depend on a paid plan, paid trial, usage-metered service, or service that automatically upgrades to a paid tier. No spending is authorized by this policy.

A free tier is acceptable only when its limits are understood, its use does not require a paid subscription, and exceeding a limit fails safely rather than generating a bill. If a provider requires a payment method, enables automatic overages, or makes free access conditional on a trial, do not use it unless the project owner explicitly reviews and approves that exact condition. Default is reject.

## Preferred architecture

1. **Self-hosted first:** Run the API, PostgreSQL, migration job, background workers and local development stack on hardware already available to the project. Use open-source components with permissive/free licensing.
2. **CI and source control:** Use the public GitHub repository and GitHub Actions' free standard-runner allowance for public repositories. Do not enable paid larger runners, paid add-ons or private-repository billing.
3. **Static Control Center:** GitHub Pages for the public repository, subject to its free-plan limits. Do not introduce paid hosting for the dashboard.
4. **Database:** PostgreSQL hosted by the project on its own machine or existing free infrastructure. No managed database subscription or paid storage.
5. **AI:** Prefer local/open-weight inference on hardware already available. Do not call a paid hosted LLM API. A hosted free inference quota may be considered only after checking current terms, card requirements, retention/privacy and hard quota behavior; it is optional, never required for core operations.
6. **Containers:** Build and run containers locally with open-source tooling. Public images may be used only when their use is free and does not create an account billing dependency. Local JAR execution on Java 21 is an acceptable fallback; containers are not a hosting requirement.
7. **Observability and messaging:** Prefer self-hosted logs, metrics and in-app notifications. External email/SMS/push providers must not be used if they charge per message or require a paid account. SMS is not assumed to be free.

## Mandatory safeguards

- No cloud resource creation, paid-plan activation, billing enablement, trial activation, or subscription upgrade without explicit owner approval.
- No payment method, billing account, credit card, or paid API key is required for a clean installation.
- No automatic overage, scale-to-zero-to-paid, paid fallback, or surprise upgrade.
- Free-tier quotas must be documented and monitored. At quota exhaustion, degrade gracefully or stop the optional feature; never silently switch to a paid provider.
- Core application functionality must remain runnable locally without third-party hosted APIs.
- Keep secrets out of Git. Do not request or store payment credentials.
- Review provider terms and quotas at implementation time; free tiers can change. If a free tier changes or disappears, fall back to local/self-hosted operation rather than incur charges.

## Explicitly out of scope unless separately approved

Paid Render, AWS, Azure, Google Cloud, Cloudflare paid plans, paid managed databases, paid registries, paid observability, commercial AI APIs, paid SMS/email, and any provider's paid add-ons. A provider having a free tier does not authorize use of its paid tier.

## Acceptance test for every new dependency

Before adding an external service, answer all of these in the PR:
- Can the feature run without the provider?
- Is the selected tier genuinely free, not a trial?
- Is a payment method or billing account required?
- What are the exact quota and retention/privacy limits?
- What happens at quota exhaustion?
- Can the provider charge automatically or upgrade the account?

Reject the dependency if any answer is unclear or if a bill can be generated without explicit owner action.
