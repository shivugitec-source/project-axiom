# ADR 0011: Zero-Cost Infrastructure and Local-First Runtime

- **Status:** Mandatory project constraint
- **Date:** 2026-12-23
- **Decision owner:** Project owner

## Decision

Project Axiom is to be designed, developed, tested and operated with no paid services and no usage charges. Self-hosted and open-source components on existing hardware are the default. Free hosted services are optional conveniences only, never hard dependencies.

The detailed enforceable policy is [Zero-Cost Infrastructure Policy](../architecture/ZERO_COST_INFRASTRUCTURE_POLICY.md).

## Consequences

- GitHub Actions and GitHub Pages may be used only within their free public-repository allowances.
- API, PostgreSQL, Flyway migrator and background workers must be runnable locally/self-hosted.
- AI functionality must have a local inference path. A paid hosted AI API is prohibited.
- No managed database, paid hosting, paid registry, paid observability, paid messaging, paid add-on, trial or automatic overage is permitted.
- Any optional external free tier must be checked for payment-method requirements, quota, privacy and overage behavior. It must fail closed at quota exhaustion.
- Container images are a packaging format, not a requirement to use a hosted container platform or registry. Direct Java 21 execution remains supported.

## Change control

No contributor or automation may enable billing, create chargeable resources, accept a paid trial, add a paid API key or switch to a paid tier without explicit project-owner approval. A free-tier change must be handled by switching to local/self-hosted operation, not by incurring cost.
