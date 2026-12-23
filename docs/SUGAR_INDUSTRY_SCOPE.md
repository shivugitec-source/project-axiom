# Sugar Industry — First Business Capability

## Goal
Build the first sugar-mill operational workflow incrementally, beginning with supplier-linked cane weighment records. The current delivery is a bounded record-capture foundation, not a production weighbridge integration or a complete procurement workflow.

## Implemented domain invariants

### Exact net cane weight
- All input and output quantities are explicitly in kilograms.
- Gross weight and tare weight are required, nonnegative decimal quantities.
- Tare weight cannot exceed gross weight.
- Net weight equals gross weight minus tare weight, calculated exactly with `BigDecimal`.
- Zero net weight is mathematically valid at this layer; acceptance or rejection belongs to a future business workflow.

### Persisted cane delivery weighment
- An immutable record associates a tenant, mill organization, supplier party, weighbridge, vehicle registration, exact weighment and capture timestamp.
- Tenant-owned weighbridge and delivery tables enforce same-tenant and same-mill foreign-key relationships.
- Both tables have forced row-level security restricted to the `axiom_app` runtime role; explicit DML grants are scoped to these tables.
- Service validation requires an active mill organization, an active supplier party with the SUPPLIER role, and an active weighbridge assigned to the selected mill.
- Persisted cane delivery weighments are append-only for the axiom_app runtime role: it may read and insert records but cannot update or delete them. No correction or reversal workflow is defined; that requires separately validated mill operating and audit requirements.
- Mill delivery listing is ordered by `weighed_at DESC, id ASC`; the UUID tie-breaker makes equal-timestamp results deterministic and does not imply a business-priority sequence.
- Gross/tare values are stored as PostgreSQL NUMERIC without forced scale rounding; tare cannot exceed gross.
- Local-profile-only REST endpoints support weighbridge creation/listing and cane delivery registration/listing.
- OIDC HTTP integration tests validate read/manage permission checks, membership and tenant-context denial paths while the local profile is configured with OIDC and development bypass disabled.

### Capture-time normalization and validation
- Registration trims leading and trailing Unicode whitespace, including separator spaces such as non-breaking space, from the vehicle-registration value and requires 1–32 Unicode code points after trimming. The same normalization and limit are enforced by the domain model and service boundary; supplementary Unicode characters count as one code point. Internal characters are preserved; registration text is not otherwise canonicalized.
- Gross and tare values are validated by the shared `Weighment` value object before persistence. Database constraints independently reject negative values, tare above gross, and blank vehicle registration when writes bypass the service.
- A capture timestamp is mandatory. The service stores the supplied instant as an explicit UTC offset timestamp; it does not infer a local time zone or rewrite the instant.
- The current implementation does not uppercase or otherwise canonicalize registration text, and it does not establish a duplicate-vehicle or duplicate-ticket policy. Those remain mill requirements, not assumptions of this record-capture layer.

## Delivery evidence
- PR [#72](https://github.com/shivugitec-source/project-axiom/pull/72): immutable supplier-linked cane delivery domain record.
- PR [#75](https://github.com/shivugitec-source/project-axiom/pull/75): Flyway V8 persistence, tenant-owned weighbridge master, services, local-profile APIs and PostgreSQL integration tests. Merged to main at `958433d0af74e35b1592aa435464d3d4ed2f317e`; exact-head push CI #530 and PR CI #531 passed.
- PR [#76](https://github.com/shivugitec-source/project-axiom/pull/76): OIDC permission integration coverage for sugar APIs. Merged to main at `8eb5b400db84b9260ce3753a072831b1dbe83c39`; PR CI #533 passed.

## Production boundary
The sugar controllers remain local-profile-only, matching the existing Party and Organization API posture. The OIDC tests prove the permission checks work when OIDC is configured under the local profile; they do not establish production-profile endpoint availability, production identity-provider onboarding or tenant-administration workflows.

## Next requirements gate
Before implementing the mill delivery lifecycle, validate with mill operators:
1. Delivery ticket identity and duplicate-prevention rules.
2. Gross/tare capture sequence, corrections and audit events.
3. Delivery status and acceptance/rejection states.
4. Quality sampling, recovery and payable quantity rules.
5. Pricing, settlement and farmer-payment boundaries.

## Explicit exclusions
No hardware/scale integration, calibration or legal-metrology evidence, duplicate-ticket policy, acceptance/rejection, quality testing, recovery calculation, payable quantity, price policy, procurement settlement, farmer payment, inventory posting, sugar production or production deployment is delivered. Those require separately validated mill operating and regulatory requirements.

## Current local-profile API contract

These endpoints are implemented for local-profile development and integration testing. They are **not exposed as production tenant APIs**. OIDC permission checks are covered by integration tests when OIDC is configured, but the controllers remain restricted to the `local` Spring profile.

### Weighbridge master

Base path: `/api/v1/tenants/{tenantId}/weighbridges`

- `POST /` — create a weighbridge. Requires `weighbridge:manage`; request fields: `organizationId`, `code`, `name`; returns HTTP 201 and the created record.
- `GET /?organizationId={uuid}` — list weighbridges for one organization. Requires `weighbridge:read`; results are ordered by code then UUID.

### Cane delivery weighments

Base path: `/api/v1/tenants/{tenantId}/sugar/cane-deliveries`

- `POST /` — register a captured weighment. Requires `cane-delivery:manage`; request fields: `millOrganizationId`, `supplierPartyId`, `weighbridgeId`, `vehicleRegistration`, `grossKilograms`, `tareKilograms`, `weighedAt`; returns HTTP 201.
- `GET /?millOrganizationId={uuid}` — list all captured weighments for one mill. Requires `cane-delivery:read`. This compatibility endpoint is unpaged.
- `GET /page?millOrganizationId={uuid}&page={zeroBased}&size={1To100}` — bounded history page. Defaults are page 0 and size 50; maximum size is 100. The response includes `items`, `totalElements`, `page`, and `size`. Ordering is `weighed_at DESC, id ASC`; count and page rows are read in one repeatable-read, read-only transaction.

### Request and validation semantics

- Weight values are decimal kilograms. Gross and tare must be nonnegative and tare cannot exceed gross. Net kilograms are computed exactly as gross minus tare; no scale rounding is applied by the domain value object.
- Vehicle registration is trimmed for leading/trailing Unicode whitespace and must contain 1–32 Unicode code points. Internal characters are preserved; the current contract does not uppercase or otherwise canonicalize registration values.
- `weighedAt` is a required ISO-8601 instant. The supplied instant is preserved; no local time zone is inferred.
- Weighbridge code and name are trimmed for leading/trailing Unicode whitespace and limited to 64 and 160 Unicode code points respectively.
- Invalid request/domain values are returned as HTTP 400. Missing or invalid authentication/authorization is handled by the security chain.

### Explicit interpretation boundary

A successful registration means only that an immutable weighment capture record was stored. It does not mean the delivery was accepted, quality-approved, eligible for payment, or settled. The API does not currently define duplicate ticket or vehicle rules, correction/reversal, calibration evidence, quality sampling, recovery, pricing, payable quantity or farmer payment. Those semantics must be agreed with mill operators before the lifecycle is extended.

