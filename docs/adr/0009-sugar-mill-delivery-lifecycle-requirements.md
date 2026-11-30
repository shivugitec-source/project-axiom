# ADR 0009: Sugar Mill Delivery Lifecycle — Requirements Before Implementation

- **Status:** Proposed requirements boundary; no mill operating policy approved
- **Date:** 2026-11-30
- **Decision owners:** Sugar mill operations, weighbridge operations, procurement/accounts, platform product owner
- **Scope:** First sugar-industry workflow in Project Axiom

## Context

Project Axiom currently captures supplier-linked cane delivery weighments. The persisted source record associates a tenant, mill organization, supplier party, weighbridge, vehicle registration, exact gross/tare/net quantities and capture timestamp. Tenant-consistent foreign keys, forced row-level security and append-only runtime privileges protect that record.

A captured weighment is not, by itself, proof that a delivery has been accepted, that its cane quality has been assessed, that a payable quantity has been calculated, or that a farmer/supplier is owed a payment. Those are separate business decisions and must not be inferred from the existence of a weighment row.

## Proposed architectural boundary

Keep three concerns distinct:

1. **Capture facts** — immutable observations from the weighbridge, including who/what captured them, when, where, and the exact measured values. The existing append-only weighment record belongs here.
2. **Delivery case / operational disposition** — a business process that associates capture facts with a delivery reference and records an authorized operational decision. Its identity, statuses and transition rules remain undecided.
3. **Commercial settlement** — quality/recovery, payable quantity, price, deductions, settlement and payment. These must not be derived from gross/tare alone and are outside the current capture capability.

If a captured fact is wrong, do not edit or delete the source record. A future correction process must be separately specified, authorized and auditable. Whether it uses a superseding observation, a reversal/compensating record, or another mechanism is an open decision.

## Candidate workflow shape (illustrative only)

The following is a discussion aid, **not an approved state machine**:

`Capture → Validate → Operational review → Disposition → (if accepted) Commercial assessment → Settlement`

Possible disposition labels such as `PENDING`, `ACCEPTED`, `REJECTED`, `CANCELLED` or `REVERSED` are examples only. Do not add these enums, transitions, APIs, database columns or user-interface controls until the mill confirms their meaning, allowed transitions, roles and audit requirements.

## Decisions required from mill operators

| Decision area | Questions that must be answered | Why it matters |
|---|---|---|
| Delivery identity | Is there a mill-issued ticket/token? Who issues it? What is its uniqueness scope and lifecycle? | Prevents incorrect duplicate detection and cross-season collisions |
| Duplicate handling | Can one ticket have multiple weighments, split loads, re-weighs or multiple vehicles? What constitutes a duplicate? | Determines idempotency and aggregate boundaries |
| Weighing sequence | Is gross-first or tare-first allowed? Can weights be captured on separate visits or weighbridges? | Determines valid capture sequences |
| Corrections | Who may request, approve and execute a correction? What evidence is retained? Is a second weighment required? | Protects immutable measurement evidence and auditability |
| Instrument controls | What calibration, scale identity, operator identity, timestamp source and legal-metrology evidence are mandatory? | Determines compliance and hardware integration scope |
| Disposition | What statuses exist? Which roles can transition them? Can a decision be reopened? | Defines workflow state and authorization policy |
| Quality | Which samples, tests, grading and rejection reasons apply? Who records and approves them? | Prevents unsupported quality assumptions |
| Recovery / payable quantity | Which formulas, deductions, tolerances and rounding rules are authoritative? | Prevents incorrect farmer/supplier accounting |
| Price and settlement | Which price schedule, effective date, deductions, settlement cycle and dispute process apply? | Separates operational acceptance from financial liability |
| Integration | Which mill ERP, weighbridge, laboratory, accounting or payment systems are authoritative? | Establishes system-of-record and reconciliation boundaries |

## Engineering acceptance gates

Implementation of each lifecycle increment requires:

- A named mill process owner and approved answer for the affected decision area.
- Explicit entity ownership and tenant/mill boundaries.
- A documented transition table: source state, target state, actor/permission, preconditions, side effects and audit event.
- Defined duplicate/idempotency semantics before introducing unique constraints or retry behavior.
- A correction/reversal model that preserves original capture facts.
- PostgreSQL integration tests for tenant isolation and transaction behavior.
- Authorization tests for allowed and denied actors/transitions.
- Migration immutability and API/migrator artifact-isolation checks.
- End-to-end tests for the accepted mill workflow, including rejected and recovery paths.

## Non-goals and guardrails

This ADR does not approve ticket numbering, duplicate policy, delivery statuses, acceptance/rejection, sampling, quality grades, recovery formula, payable quantity, cane price, deductions, settlement, farmer payments, legal-metrology compliance or hardware integration.

Do not use sample values as production defaults. Do not expose production tenant APIs or financial actions based on this ADR. Continue safe work on the existing capture foundation and platform infrastructure while mill decisions are pending.

## Next action

Run a structured requirements review with a weighbridge operator, cane procurement/yard supervisor, quality/laboratory representative and accounts/settlement owner. Record each answer, decision owner and effective date before converting any candidate workflow into executable domain rules.
