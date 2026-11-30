# Sugar Industry — First Business Capability

## Goal
Build the first sugar-mill operational workflow incrementally, beginning with supplier-linked cane weighment records. This is a bounded record-capture foundation, not a production weighbridge integration or a complete procurement workflow.

## Implemented domain invariants

### Exact net cane weight
- All input and output quantities are explicitly in kilograms.
- Gross weight and tare weight are required, nonnegative decimal quantities.
- Tare weight cannot exceed gross weight.
- Net weight equals gross weight minus tare weight, calculated exactly with `BigDecimal`.
- Zero net weight is mathematically valid at this layer; acceptance or rejection belongs to a future business workflow.

### Cane delivery weighment record
- An immutable record associates a tenant, mill organization, supplier party, weighbridge, vehicle registration, weighment and capture timestamp.
- Required identifiers, weighment and capture time cannot be null; vehicle registration cannot be blank.
- The record preserves exact decimal weighment values and the supplied capture timestamp.
- The domain record is deliberately independent of database and HTTP concerns.

## Persistence/API increment in progress
The branch `feature/sugar-delivery-persistence-api` is implementing the following bounded scope; these items are not considered delivered until exact-head CI passes and the pull request is merged.

1. Tenant-owned weighbridge master data associated with a mill organization.
2. Persisted cane weighment records with tenant-consistent foreign keys to the mill organization, supplier party and that mill's weighbridge.
3. Forced row-level security on both new tenant-owned tables, restricted to the `axiom_app` runtime role.
4. Explicit runtime DML grants and permission catalogue entries for weighbridge and cane-delivery read/manage operations.
5. Service-level checks for active mill organization, active supplier party with the SUPPLIER role, active weighbridge assigned to the selected mill, nonblank vehicle registration and valid exact weighment.
6. Local-profile-only REST endpoints:
   - `POST/GET /api/v1/tenants/{tenantId}/weighbridges` (GET requires `organizationId`)
   - `POST/GET /api/v1/tenants/{tenantId}/sugar/cane-deliveries` (GET requires `millOrganizationId`)
7. PostgreSQL integration tests for exact decimal persistence, tenant isolation, RLS and cross-tenant/reference rejection.

The controllers remain local-profile-only, matching the existing organization and party API posture. The permission annotations establish the intended permission boundary, but this branch does not claim production endpoint availability or production identity-provider onboarding.

## Explicit exclusions
No hardware/scale integration, calibration or legal-metrology evidence, delivery-ticket numbering, duplicate-ticket policy, acceptance/rejection, quality testing, recovery calculation, payable quantity, price policy, procurement settlement, farmer payment, inventory posting, sugar production or production deployment. Those require separately validated mill operating and regulatory requirements.
