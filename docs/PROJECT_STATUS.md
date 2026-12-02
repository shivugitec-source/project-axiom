# Project Axiom — Project Status

> Source of truth for the next development session. Update this file at the end of each implementation session.

## Project
- Version: 0.1.0-SNAPSHOT
- Architecture: Modular monolith
- Repository: https://github.com/shivugitec-source/project-axiom
- Status: Infrastructure, Organization, Party, IAM data, OIDC authentication and tenant permission foundations, Party contact points, modular-monolith dependency enforcement with regression tests and Maven source-layout enforcement, forced tenant-scoped RLS enforcement with exact policy-predicate verification, restricted runtime/migration database identities, read-only default privileges for future runtime tables, a process-isolated Flyway migration executable, packaged API/migrator artifact-boundary verification, committed Flyway migration immutability enforcement, tenant request-context selector/scope lifecycle hardening, runtime-role-only tenant RLS policy scope, and runtime/migration role-membership isolation are merged. The integration suite also exercises direct and transitive role-membership traversal with a test-only role graph. The API artifact has no Flyway dependency/configuration and uses only the `axiom_app` runtime identity; `axiom-migrator` receives migration credentials only in its one-shot process. The migration identity owns the pre-created `axiom` schema and has schema CREATE but no database-wide CREATE. New installations baseline the immutable V1 schema-only migration at version 1; existing Flyway histories continue normally. A production orchestrator-specific pre-start Job remains to be wired after a deployment platform is selected. Tenant controllers remain local-profile only pending platform tenant-provisioning authorization and production OIDC readiness.

## Completed foundations

### Sprint I-1 — Backend and infrastructure
- Maven parent and five API modules: common, core, business, api, bootstrap; plus the standalone `axiom-migrator` executable with no internal module dependencies.
- Spring Boot application entry point, system information endpoint and Actuator health endpoint.
- PostgreSQL 17 local Compose service, Flyway bootstrap migration and PostgreSQL-backed GitHub Actions verification.
- PR #2 merged; main CI run #30 passed.

### Sprint O-1 — Organization and tenant
- Tenant is the customer/account isolation boundary; Organization is a business hierarchy node inside a tenant.
- Shared PostgreSQL database/schema; composite foreign keys prevent cross-tenant parent references.
- Forced PostgreSQL RLS; service transactions set transaction-local `axiom.tenant_id`.
- Tenant/organization APIs remain local-profile only until trusted authentication and authorization exist.
- PR #3 merged as `82c77e46575f321d4cf977404e022b207d5b4a95`; main CI run #49 passed.

### Sprint P-1 — Party
- Party represents a person or organization; its business roles are independent, allowing one party to be both CUSTOMER and SUPPLIER.
- Initial roles: CUSTOMER, SUPPLIER, EMPLOYEE, OWNER, CONTACT, PARTNER.
- Party and role rows are tenant-owned and protected by forced RLS and tenant-consistent constraints.
- PR #4 merged as `e629e79fd5bde8f5ff0c401971854e1f2e0be78a`.
- CI run #58 passed on exact PR head `9d929d7f980ed2c3b6f695f7d36176a30f96994a`; main CI run #60 passed on the merge commit.

### Sprint IAM-1 — Identity and access data foundation
- Global identity keyed by OIDC `issuer` + `subject`; credentials remain with the external provider.
- One global identity can have independent tenant memberships.
- Roles are tenant-defined; the permission catalogue is platform-owned; grants are tenant-specific.
- Forced RLS and tenant-consistent composite foreign keys protect memberships, roles and role assignments.
- Flyway V4 creates user_identity, tenant_membership, tenant_role, permission, role_permission and membership_role.
- IdentityService resolves external identities, manages memberships/roles and evaluates permissions.
- PR #5 merged as `fc3b37544e7580076f7822d23e5a59841906e9b5`; main CI run #97 passed on that exact merge commit.

### Sprint IAM-2 — OIDC resource-server authentication
- PR #6 merged as `0c7e9841869905a3349f399d395d3488e4874fcc`.
- PR CI run #105 passed on exact PR head `bc1fe8c7118db17abeb981cfb65219a23d6eed56`.
- Main CI run #106 passed on exact merge commit `0c7e9841869905a3349f399d395d3488e4874fcc`.
- PostgreSQL 17.12 and the restricted non-superuser application role were used in CI; Maven reported BUILD SUCCESS. The bootstrap integration, audience-validator and system-information test classes all passed.
- Spring Security validates issuer-discovered JWT signatures, issuer, standard time claims and the required API audience.
- Requests are stateless. Health, info and system-information routes are public; other non-local routes fail closed without OIDC and require a valid bearer token when OIDC is configured.
- The local profile remains a development-only bypass. Tenant-controlled controllers remain local-profile only.
- This is token authentication only, not tenant authorization.

### OIDC configuration hardening
- PR #7 merged as `4d0c3ebcb9624f4a76b81cbac21ddaa075e576fd`.
- PR CI run #112 passed on exact PR head `4aff8cf30b635e50988a4b7c6c2888e0dd14f3c8`.
- Main CI run #113 passed on exact merge commit `4d0c3ebcb9624f4a76b81cbac21ddaa075e576fd`.
- CI used PostgreSQL 17.12 and the restricted non-superuser application role; four OIDC configuration tests passed and Maven reported BUILD SUCCESS.
- The exact documented `AXIOM_OIDC_ISSUER_URI` and `AXIOM_OIDC_AUDIENCE` variables are now resolved explicitly, with fallback to the Spring properties `axiom.security.oidc.issuer-uri` and `axiom.security.oidc.audience`. Partial configuration does not activate OIDC.

### Sprint IAM-3 — OIDC principal to Axiom identity mapping
- PR #8 merged as `fcb53057af5e85d4565243990423b1ca7e525275`.
- PR CI run #126 passed on exact PR head `b5fe78926969e28db385f5e0571bb50bd318591d`.
- Main CI run #127 passed on exact merge commit `fcb53057af5e85d4565243990423b1ca7e525275`.
- CI used PostgreSQL 17.12 and the restricted non-superuser application role. Maven reported BUILD SUCCESS; 18 tests passed with zero failures or errors.
- The resource-server authentication converter maps validated `(issuer, subject)` claims to the idempotent global Axiom identity.
- The principal exposes only identity UUID, issuer and subject. Missing identity claims and disabled Axiom identities are rejected.
- No IdP group/role claims are translated into tenant authorities. A global identity record grants no tenant membership.
- Tenant-controlled controllers remain local-profile only; no tenant context or production tenant authorization is claimed.

### Sprint IAM-4 — active tenant membership verification
- PR #10 merged as `3d7b738d12c554b900aacb3ae3d788a6294a197b`.
- PR CI run #134 passed on exact PR head `1846fc261857bd93fd40f4c7dce6fea54a4a6a4f`.
- Main CI run #135 passed on exact merge commit `3d7b738d12c554b900aacb3ae3d788a6294a197b`.
- CI used PostgreSQL 17.12 and the restricted non-superuser application role. Maven reported BUILD SUCCESS; 19 tests passed with zero failures or errors.
- `IdentityService.hasActiveMembership(tenantId, identityId)` requires an ACTIVE membership and ACTIVE global identity, scopes the lookup to the requested tenant, and establishes transaction-local tenant context before reading forced-RLS membership rows.
- Integration coverage verifies active membership, no cross-tenant membership, suspended membership and disabled identity.
- This is a reusable authorization primitive only. No HTTP tenant context filter, tenant permission enforcement or production tenant endpoint is enabled in this slice.
- Tenant-controlled controllers remain local-profile only.

### Sprint IAM-5 — Membership-verified request tenant context
- An optional `X-Tenant-ID` request header is parsed as a UUID and checked against the authenticated Axiom identity's active membership.
- The filter binds a request-scoped tenant context only after membership verification and always clears it after request processing.
- Tenant-aware Organization, Party and IAM services reject tenant arguments that differ from the verified request context and continue to establish transaction-local PostgreSQL `axiom.tenant_id` for forced RLS.
- Tenant context is enabled only in the OIDC security chain; local-profile development behavior is unchanged.
- Added unit tests for context lifecycle, tenant mismatch, malformed selectors, missing membership and request cleanup, plus PostgreSQL integration coverage for service-level tenant mismatch.
- The initial CI attempts exposed incorrect Spring Security/Spring Web filter imports; corrected in commit `37a2104251c1d9b480c691d56e13f0b9d6d0a4f8`.
- Final push CI run #161 and pull-request CI run #162 passed on exact PR head `a7259f502afd4b80fcc1c03967d1286679a02931`.
- PR #12 was squash-merged as `328944158d39aafa90da23515d8efc275463e404` after the exact PR head passed both CI runs and the reviewed diff contained no unresolved security or correctness issue.
- PostgreSQL 17-backed Maven verification used the restricted non-superuser application role; BUILD SUCCESS, 26 tests, zero failures, errors or skips.
- Tenant-controlled controllers remain local-profile only; HTTP permission enforcement is not included.

### Sprint IAM-6 — Tenant permission authorization
- Add a method-security authorization component that requires an authenticated `AxiomPrincipal`, a non-null verified request tenant matching the controller tenant argument, and the requested permission granted by that tenant's active membership roles.
- Enable Spring method security and declare explicit `organization:read`, `organization:manage`, `party:read` and `party:manage` requirements on the tenant-aware controller methods.
- Keep tenant creation platform-level and local-development-only until platform provisioning authorization is designed.
- Preserve the local development bypass only when the `local` profile is active and OIDC is not configured; OIDC-configured requests must pass permission checks even under the local profile.
- Add unit tests for fail-closed behavior and an integration test that exercises method security against PostgreSQL-backed tenant role grants and forced RLS.
- Tenant controllers remain `@Profile("local")`; this slice does not enable production tenant APIs.
- Initial CI runs #168 and #169 exposed the missing direct Spring Security Core dependency in `axiom-api`; added `spring-security-core` in commit `1fe4b589d0898736eff1c60b47f691b1bebcebe7`.
- Push CI run #170 and PR CI run #171 passed on exact PR head `1fe4b589d0898736eff1c60b47f691b1bebcebe7`; PostgreSQL 17-backed Maven verification reported BUILD SUCCESS with 32 tests and zero failures, errors or skips.
- PR #14 was squash-merged as `c72b616247de39fa6c5ea26eb717f33f02e6cf66`; main CI run #172 passed on that exact merge commit with the same 32-test result.

### Sprint IAM-7 — End-to-end OIDC tenant authorization tests
- Make the resource-server decoder injectable while retaining the production Nimbus issuer-discovery decoder and issuer/time/audience validators as the default.
- Add a test-only decoder and HTTP integration coverage for bearer authentication, OIDC identity mapping, active tenant membership, `X-Tenant-ID` context, method-level permission checks and PostgreSQL forced RLS.
- Verify an authorized `party:read` request succeeds and requests with no token, no tenant selector, a mismatched tenant, no active membership or no `party:read` grant are denied.
- Keep Organization and Party controllers local-profile only; no production tenant API exposure is included.
- Initial CI runs #176, #177 and #178 exposed the Spring Boot 4 MVC test package/starter mismatch; fixed with `spring-boot-starter-webmvc-test` and the Boot 4 `AutoConfigureMockMvc` package in commit `dfd27386d7346c4802eab580fcc1c5cc7a76d16d`.
- Push CI run #179 and PR CI run #180 passed on exact PR head `dfd27386d7346c4802eab580fcc1c5cc7a76d16d`; PostgreSQL 17-backed Maven verification reported BUILD SUCCESS with 33 tests and zero failures, errors or skips.
- PR #16 was squash-merged as `104e89e1edce581083f72c483d72309abef39e28`; main CI run #181 passed on that exact merge commit with the same 33-test result.

### Engineering E-1 — Modular-monolith dependency guard
- Added `backend/verify-module-dependencies.py`, using only the Python standard library, to verify the parent Maven module list, each module artifact ID and the allowed inward-only internal dependency graph: common <- core <- business <- api <- bootstrap.
- Backend CI runs this check before Java setup and the PostgreSQL-backed Maven verification, so accidental reverse dependencies or skipped layers fail fast.
- PR #20 was squash-merged as `6cb5fb98ded7a8c4723c531957b06d4e094d3f06` after PR CI #199 passed on exact head `4af1e3e26cf721759a6f9f44a8929c386a046721`.
- Main CI #200 passed on merge commit `6cb5fb98ded7a8c4723c531957b06d4e094d3f06`.
- PR #21 was squash-merged as `7f777c9c23c22d417d6643c19d71d66a56d1a9a9` after PR CI #201 passed on exact head `cdd1d0a981b920da8549e04f9d9151a13cd6beae`; main CI #202 passed on that merge commit.

### Engineering E-2 — Regression-tested module dependency guard
- Refactored the standard-library verifier into a testable repository-validation function. It checks project and profile dependency declarations in the parent and child POMs; all profile declarations are checked conservatively so activation cannot introduce an unreviewed reverse edge. Parent-inherited internal dependencies, duplicate edges within a dependency container, unknown/reverse dependencies, missing module POMs, artifact mismatches and malformed POM XML fail validation.
- Added 12 `unittest` fixture tests covering the approved graph and the failure cases above. Backend CI executes the verifier and its regression suite before Java setup and PostgreSQL-backed Maven verification.
- PR #22 was squash-merged as `b53ae35f403f50be57ac7b8ccc8d64fd1df15569` after PR CI #207 passed on exact head `27987b9eff447061309226023bb16f97c49d8026`; push CI #206 also passed on that exact head.
- Both exact-head runs reported 12 Python tests passing and Maven `BUILD SUCCESS`; main CI #208 passed on merge commit `b53ae35f403f50be57ac7b8ccc8d64fd1df15569`.

### Engineering E-3 — Tenant-table forced-RLS invariant
- Added a PostgreSQL integration invariant that discovers all base tables in schema `axiom` with a `tenant_id` column and keeps the expected tenant-owned table set explicit.
- For every discovered tenant-owned table, the test requires both RLS enabled and FORCE RLS enabled, at least one policy, and rejects policies whose applicable `USING` or `WITH CHECK` expression omits the transaction-local `axiom.tenant_id` context. This protects future tenant-owned tables against accidental omission or an additional unscoped policy.
- PR #24 was squash-merged as `740d12c1581f7b0c8b38bb9bcdb4667cd1e78b89` after PR CI #211 passed on exact head `3195924f56f66b411a08f51c74ac7a8f47b0ee63`.
- Main CI #212 passed on merge commit `740d12c1581f7b0c8b38bb9bcdb4667cd1e78b89`; PostgreSQL 17-backed Maven verification reported 35 tests with zero failures, errors or skips and `BUILD SUCCESS`. The new invariant ran inside `AxiomApplicationIntegrationTest`.

### Engineering E-4 — Restricted application database role invariant
- Added a PostgreSQL integration assertion against the actual JDBC `current_user` used by the application.
- The runtime role must be a login and must not have SUPERUSER, CREATEROLE, CREATEDB, REPLICATION, BYPASSRLS or INHERIT attributes.
- The test also verifies the role retains the database CONNECT and CREATE privileges required by the documented connection and Flyway schema bootstrap.
- PR #26 was squash-merged as `532cd0b20084f4fc638e644d25cb5c844740fac4` after PR CI #215 passed on exact head `a7d7ae4badef311f41e9752e6c065179665b4197`; PostgreSQL 17-backed Maven verification reported 36 tests with zero failures, errors or skips and `BUILD SUCCESS`.
- Main CI #216 passed on merge commit `532cd0b20084f4fc638e644d25cb5c844740fac4` with the same 36-test result.
- PR #28 was squash-merged as `7ff9d3aca61e2b0a0f93731c00defa18640b98d2` after PR CI #219 passed on exact head `57cddf03eded2eb1a7daec72be2633dbee0940fa`; the integration invariant also rejects direct membership in another PostgreSQL role, preventing `SET ROLE` privilege escalation.
- Main CI #220 passed on merge commit `7ff9d3aca61e2b0a0f93731c00defa18640b98d2`; PostgreSQL 17-backed Maven verification reported 36 tests with zero failures, errors or skips and `BUILD SUCCESS`.
- At the time of PR #26, the same datasource identity performed Flyway migrations and runtime queries. PR #31 resolves the database-role ownership boundary; see Engineering E-5 for exact evidence.
- Remaining limitation after PR #31 is process-level: Spring Boot still loads both credential sets for startup Flyway, and the migration identity retains database CREATE because of the immutable V1 schema statement. Do not treat database-role separation as process isolation.

### Engineering E-5 — Separate Flyway migration owner and runtime database role
- The Spring datasource now connects as `axiom_app`; Flyway uses the distinct `axiom_migrator` login. The migration identity owns the `axiom` schema and its relations.
- The runtime role receives database CONNECT, schema USAGE and explicit SELECT/INSERT/UPDATE/DELETE grants on operational tables. The platform permission catalogue is read-only; runtime has no access to `flyway_schema_history`.
- New migration-created tables receive SELECT only by default. Each migration must explicitly grant write privileges to the runtime role for its new table.
- PostgreSQL integration coverage verifies the runtime role has no database/schema CREATE, no role memberships, no schema/table ownership, and cannot execute `ALTER TABLE axiom.party DISABLE ROW LEVEL SECURITY`. It also verifies migration ownership, restricted role attributes, read-only permission catalogue access and runtime DML.
- The migration role is non-superuser and has no CREATEDB, CREATEROLE, REPLICATION, BYPASSRLS, INHERIT or role memberships. PR #35 removes its database-wide CREATE privilege; it owns the `axiom` schema and retains schema CREATE only. The runtime role never receives database or schema CREATE.
- Flyway history is inspected only by the standalone migrator, not through the runtime JDBC identity.
- Local Compose initialization pre-creates the schema as `axiom_migrator`; Backend CI provisions the same roles and runs the migrator in a step-scoped process. The backend README documents a one-time ownership transfer and database-CREATE revocation for existing local volumes without deleting data.
- PR #31 was squash-merged as `47ff60d092ad105edf3810a505b2aea07f1229b5` after exact-head PR CI #229 passed on `1b1f8da3d9fa943deb85e85450c9358ad3a56064`.
- Main CI #230 passed on merge commit `47ff60d092ad105edf3810a505b2aea07f1229b5`; PostgreSQL 17.12-backed Maven verification reported 37 tests with zero failures, errors or skips and `BUILD SUCCESS`.
- PR #35 resolves the process-level limitation by moving Flyway dependencies and resources into `axiom-migrator` and removing Flyway from the API artifact. The remaining deployment task is to run this artifact as a pre-start Job in the selected production platform; do not inject migration credentials into API workloads.

### Engineering E-6 — Read-only default privileges for future tables
- Added a PostgreSQL integration invariant over `pg_default_acl` for the `axiom_migrator` role.
- Requires future tables in schema `axiom` to grant only non-grantable SELECT to `axiom_app` by default. It rejects any other default privilege for the runtime role and any default table privilege granted to PUBLIC, including global defaults.
- This protects the least-privilege pattern established by PR #31: every new runtime-managed table must receive explicit write grants in its own migration.
- PR #33 was squash-merged as `a180c78acfc7ef6de6160423ed32dec61fb70796` after exact-head PR CI #239 passed on `ec67ad36eadc099a485b7b0853f2aa8752026232`.
- Main CI #240 passed on merge commit `a180c78acfc7ef6de6160423ed32dec61fb70796`; PostgreSQL 17.12-backed Maven verification reported 38 tests with zero failures, errors or skips and `BUILD SUCCESS`.
- PR #34 recorded the read-only default-privilege invariant; it was squash-merged as `163509017260dc8438bf1a3159dd9ddad124f18e` after exact-head PR CI #241 passed on `fca8040996e69b0fe144b8084a0588e3e452b00d`. Main CI #242 passed on that merge commit.

### Engineering E-7 — Process-isolated Flyway migration job
- Added the standalone `axiom-migrator` executable Maven module. It owns all Flyway dependencies and migration resources and has no internal module dependencies.
- Removed Flyway dependencies and configuration from `axiom-bootstrap`; API startup now uses only the restricted `axiom_app` datasource and does not load migration credentials.
- The migrator requires a dedicated `AXIOM_MIGRATION_DB_URL`, `AXIOM_MIGRATION_DB_USERNAME` and `AXIOM_MIGRATION_DB_PASSWORD` environment. Startup preflight requires the configured login to own schema `axiom`, have database CONNECT and schema CREATE, and have no database CREATE, administrative attributes or role memberships.
- New installations pre-create the empty `axiom` schema as `axiom_migrator`. To preserve the immutable V1 statement/checksum, the migrator explicitly baselines an empty schema at version 1 and applies V2 onward. It fails closed if history is absent but schema objects already exist. Databases with existing Flyway history continue from that history.
- The migration role no longer needs database-wide CREATE. Existing databases must have that grant revoked by a database administrator before running the new migrator; the backend README documents the non-destructive transition.
- Backend CI scopes migration credentials only to the migration process, runs it twice to verify idempotence, then starts the API integration suite with runtime credentials only. Static regression tests protect the API/migrator artifact boundary and CI environment scoping.
- PR #35 was squash-merged as `d37520f1ba6b6c2dfe8e89a66f6fd95086544987` after exact-head PR CI #244 passed on `54ca4895a4b16111af6401a0b004a24d322e6de6`.
- Main CI #245 passed on that merge commit. PostgreSQL 17-backed verification reported 17 Python regression tests, 44 Maven tests, zero failures/errors/skips and `BUILD SUCCESS`; the migration job successfully baselined a clean schema and completed a second idempotent run.

### Engineering E-8 — Packaged API/migrator artifact boundary
- Added `backend/verify-migration-artifacts.py` to inspect the actual executable JARs after Maven packaging, rather than relying only on source/POM declarations.
- The API archive is rejected if it contains Flyway libraries, migration SQL or migration-only environment references. The standalone migrator must contain exactly one Flyway core library and PostgreSQL adapter, versioned SQL resources with unique versions, and the expected `AxiomMigratorApplication` entry point; it must not package internal API modules.
- Added 14 standard-library fixture tests for accepted packaging and failure cases. Backend CI now runs the verifier against both built JARs before executing the migrator.
- This is a packaged-artifact invariant only; it complements, and does not replace, CI step-scoped migration credentials, migrator database-role preflight and deployment-platform secret isolation.
- PR #37 was squash-merged as `8ddc5d04b05cd804c25924c45a18f02f1bf52c01` after exact-head PR CI #259 passed on `7b42e9eca99024a5d7337d37498620c43b89a8e2`; push CI #258 also passed on that exact head.
- Main CI #260 passed on merge commit `8ddc5d04b05cd804c25924c45a18f02f1bf52c01`. Verification reported 31 Python regression tests, 44 Maven tests, zero failures/errors/skips and `BUILD SUCCESS`; the packaged-artifact verifier passed, and the standalone migration ran twice before runtime-only API verification.
- PR #38 recorded the E-8 evidence and deployment-platform dependency; it was squash-merged as `fe3256caa4b50f0269745c95b5fab0736c1cc9d1` after exact-head PR CI #261 passed on `305340590ac7969caa98fa5d2a7d2d0ca9a0d7da`.
- Main CI #262 passed on merge commit `fe3256caa4b50f0269745c95b5fab0736c1cc9d1`; it again reported 31 Python regression tests and 44 Maven tests with zero failures, errors or skips, plus successful packaged-artifact and double-migration checks.
- PR #39 recorded the PR #38 validation and clarified that artifact inspection complements, but does not replace, process-level credential scoping and database-role preflight. It was squash-merged as `6ccbdea5ebba936bcba2c46701bbd456ebf7f6e5` after exact-head PR CI #264 passed on `48ef35be6a50f0355ac69f3388b1ccb01aed1394`.
- Main CI #265 passed on merge commit `6ccbdea5ebba936bcba2c46701bbd456ebf7f6e5`; 31 Python regression tests and 44 Maven tests passed with zero failures, errors or skips, and packaged-artifact verification plus both migration executions succeeded.
- PR #40 recorded the latest packaged-boundary validation; it was squash-merged as `60537c1741f1730b52b4ace2c01d6d926756e7de` after exact-head PR CI #266 passed on `2927a80fed7ce096ce854f8fced7af84aff9e9f5`.
- Main CI #267 passed on merge commit `60537c1741f1730b52b4ace2c01d6d926756e7de`; the immutable migration/artifact checks, double migration execution and PostgreSQL-backed runtime verification all passed.

### Engineering E-9 — Immutable Flyway migration history
- Added `backend/verify-migration-immutability.py` to compare the base and head commits for every push and pull request. The guard permits new migration resources but rejects modifications, deletions and renames of migration resources already present in the base commit; invalid revisions and unrecognized Git change statuses fail closed.
- Added six standard-library Git-fixture regression tests for additive migration files, historical edits, deletion, rename, unrelated changes and invalid revisions. Added ADR 0002 and documented the additive-only migration rule in the backend README.
- Backend CI now fetches full Git history and runs the immutability guard before the existing architecture, package and PostgreSQL checks.
- Initial CI attempts exposed that the default shallow checkout did not contain the base commit. The workflow was corrected to use `fetch-depth: 0`; the exact final head then passed both push and PR validation.
- PR #41 was squash-merged as `e5342d1d7b2acc1ff7fb3b3f21fadf7069a28ce5` after exact-head PR CI #277 passed on `b34923d54e74d9fadf53cfeb268d5c38d12f037a`; push CI #276 also passed on that exact head.
- Main CI #278 passed on merge commit `e5342d1d7b2acc1ff7fb3b3f21fadf7069a28ce5`; verification reported 37 Python regression tests, 38 Maven tests, zero failures/errors/skips, successful packaged-artifact verification and two successful migration executions.

### Engineering E-10 — Maven source-layout enforcement
- Extended the modular-monolith verifier to reject files under backend `src` trees that are outside the six declared Maven modules. This prevents orphan Java tests and migration resources from appearing in the repository without being built by the Maven reactor.
- Removed the stale `backend/axiom-migrator` source tree left behind by the migration-module move. Its duplicate V1 SQL resource and duplicate migrator test were outside the active reactor and were not executed by Maven.
- Added regression tests proving that source files inside declared Maven modules are allowed and unmanaged Java/resource trees are rejected. Documented the invariant in the backend README.
- Initial fixture validation exposed that the new allowed-source test had not populated the approved dependency graph; the fixture was corrected to isolate the source-layout assertion.
- PR #43 was merged as `3ef03c72f0021f98e79d9f8eafb79a729e4f6b77` after exact-head PR CI #289 passed on `8530506ea81492d40d8435e3f1950a97016a2d17`; push CI #288 also passed on that exact head.
- Main CI #290 passed on merge commit `3ef03c72f0021f98e79d9f8eafb79a729e4f6b77`; verification reported 39 Python regression tests and 38 Maven tests with zero failures, errors or skips. Packaged API/migrator verification passed and the migrator completed both the initial and idempotent second execution.

### Engineering E-11 — Exact tenant RLS policy verification
- Strengthened the PostgreSQL integration invariant for all eight tenant-owned tables. Each table must retain forced RLS and exactly one permissive `ALL` policy named `<table>_tenant_isolation`.
- Both `USING` and `WITH CHECK` must normalize to the approved equality between the row's `tenant_id` and transaction-local `current_setting('axiom.tenant_id', true)`. Additional policies, wrong setting keys and tautological expressions that merely mention the GUC are rejected.
- The previous check only searched policy text for the tenant-setting name; that could accept a predicate which did not actually compare the row tenant. This change hardens the test invariant only; it does not modify production RLS migrations or broaden access.
- Added regression coverage for the approved PostgreSQL expression form, a tautology and a wrong setting key. Backend README documents the invariant.
- Initial exact-head runs #296 and #297 failed because the expected normalized expression used uppercase `NULLIF` while the normalizer lowercases SQL. Corrected the expected value in commit `3bb6f5f8f4693a5be33bab75048fc7ae3d909933`.
- PR #46 was squash-merged as `9912336c648a533901acd588ca2374d43bc18579` after exact-head PR CI #299 passed on `3bb6f5f8f4693a5be33bab75048fc7ae3d909933`; push CI #298 also passed on that exact head. Both reported 39 Python regression tests and 39 Maven tests with zero failures, errors or skips.
- Main CI #300 passed on merge commit `9912336c648a533901acd588ca2374d43bc18579` with the same test counts, successful packaged API/migrator verification and two successful migrator executions.

## Not yet implemented
- Integrate the standalone migrator artifact into a production deployment platform. This remains blocked on selecting the platform and its deployment contract: OCI image build/publication target, pre-start Job syntax, secret-manager credential delivery, API startup ordering, retry/backoff behavior and rollout coordination. No production container image or orchestrator-specific Job manifest exists; do not assume Kubernetes or another orchestrator.
- Define and document the next business-domain capability (business purpose, actors, lifecycle, invariants, fields, workflows and API acceptance) before adding speculative domain entities. The current README lists target industries but no detailed business requirements or ADRs define the next slice.
- Define and implement platform-level tenant provisioning authorization only after its authority, approval and audit policy is established.
- Review real OIDC issuer/audience configuration and operational readiness before considering production tenant API exposure.

## Development rules
- Keep the modular-monolith architecture.
- Do not create a universal transaction table for unrelated business domains.
- Keep business rules in their owning modules; bootstrap is wiring and runtime configuration.
- Never commit production secrets. Compose defaults are local-development only.
- Never treat a caller-supplied tenant ID as proof of authorization.


### Sprint P-2 — Party contact points (completed)
- Add tenant-owned EMAIL and PHONE contact points linked to a Party; this is a separate capability and does not expand Party identity or role semantics.
- Flyway V5 creates `axiom.party_contact_point` with a tenant-consistent composite foreign key to Party, constrained contact type, nonblank value, lookup index and forced RLS.
- Add PartyContactPoint domain record, tenant-scoped JDBC service and local-profile API to add/list contact points. API operations reuse the existing `party:manage` and `party:read` permissions.
- Contact values are stored as supplied after trimming; this slice does not claim email/phone ownership verification, normalization, uniqueness, or consent management.
- PostgreSQL integration coverage checks forced RLS, tenant isolation, cross-tenant party binding rejection, and EMAIL/PHONE persistence.
- PR #18 was squash-merged as `13b766dcb12e08457ec56496f8dacb52c54f2df7` after PR CI #193 passed on exact head `d8e4bc920f62d249a7130684cb706c8854e12947`.
- Main CI #194 passed on merge commit `13b766dcb12e08457ec56496f8dacb52c54f2df7`.
- PR #19 (documentation correction) was squash-merged as `32783236d093fcc323dad8a88fd3f9dc4e0f616d` after PR CI #196 passed on exact head `71edb2d4b5d8f32dff3f1cbd677af4b0607ed745`.
- Main CI #197 passed on merge commit `32783236d093fcc323dad8a88fd3f9dc4e0f616d`.
- Tenant controllers remain local-profile only. No production endpoint exposure is added.

## Next implementation sequence
1. Select the production deployment platform and wire the standalone `axiom-migrator` artifact into a pre-start Job without passing migration credentials to API instances. Define image packaging, ordering, retries and rollout coordination.
2. Select the next business-domain capability only when its lifecycle, invariants and API contract are supported by documented requirements. The current README lists target industries but does not define their business rules; do not invent a domain slice.
3. Define platform-level tenant-provisioning authorization, including authority, approval and audit requirements, before implementing tenant creation.
4. Review real production OIDC issuer/audience configuration and operational readiness before any production tenant API exposure.

### Engineering E-12 — Verify tenant RLS policy applicability to the runtime role
- Extended the PostgreSQL catalog invariant to inspect `pg_policies.roles` and require the single approved tenant-isolation policy to apply to `axiom_app`, either directly or through `PUBLIC`. A correct predicate attached only to a different role is no longer accepted as sufficient runtime protection.
- PR #48 was squash-merged as `464a06d5ee70deaf1de1ecbbd946ad8ff4f7d27e` after exact-head push CI #302 and PR CI #303 passed on `6884b7e1a208e1ebecaf8d0dc7e3510f94ad30d3`.
- Main CI #304 passed on merge commit `464a06d5ee70deaf1de1ecbbd946ad8ff4f7d27e`. PostgreSQL-backed verification reported 39 Python regression tests, 14 tenant/RLS integration tests, successful Maven `BUILD SUCCESS`, and zero test failures, errors or skips.

### Engineering E-13 — Require explicit global-versus-tenant table classification
- Added a PostgreSQL catalog integration invariant that enumerates every application base table other than Flyway history and requires the only tables without `tenant_id` to be the explicitly approved global tables: `tenant`, `user_identity` and `permission`.
- This closes a discovery blind spot: a newly added table without `tenant_id` would previously be absent from the tenant-table RLS inventory. New tenant-owned tables remain subject to the existing exact table inventory, forced-RLS, predicate and runtime-role applicability checks.
- The invariant is test-only and does not change production schema, database privileges, RLS policies or API exposure.

### Engineering E-14 — Enforce tenant-consistent foreign keys
- Extended PostgreSQL catalog integration coverage so every tenant-owned table must declare `tenant_id NOT NULL`.
- Added a catalog invariant for every foreign key targeting an application table with `tenant_id`: the referencing `tenant_id` must map to the referenced `tenant_id` at the same ordinal position in the composite key. Merely having a tenant column somewhere on both sides is insufficient because a misordered pair could bind it to a different target column.
- Added a PostgreSQL temporary-table regression fixture with a deliberately misordered composite foreign key; the catalog check must identify it as unsafe. The check also covers organization hierarchy, Party relationships, tenant memberships/roles and contact points without imposing tenant columns on intentional references to global identity or permission catalogues.
- Test-only invariant; no production schema, migration, database privilege, RLS policy or API behavior changed.
- Initial validation on SHA `26aed1325ec0488f49988332518ebe8446249af0` failed in push run [45048879328](https://github.com/shivugitec-source/project-axiom/actions/runs/45048879328) and PR run [45048884970](https://github.com/shivugitec-source/project-axiom/actions/runs/45048884970): the regression fixture hard-coded PostgreSQL temporary schema `pg_temp_3`, while CI sessions used `pg_temp_12` and `pg_temp_13`. Corrective commit `aec749e82adbf8d0a884d40ebdb86bb1d5262be5` discovers the active temporary schema through `pg_my_temp_schema()`; final exact head `ae3a023a76a995800f932b432f46a17dd095ea22` passed push run [45048913051](https://github.com/shivugitec-source/project-axiom/actions/runs/45048913051) and PR run [45048917933](https://github.com/shivugitec-source/project-axiom/actions/runs/45048917933). PR #50 merged as `bf45dfdb75a64d5ee17d8d95dca5a0e3cefb7000`; main run [45049503002](https://github.com/shivugitec-source/project-axiom/actions/runs/45049503002) passed.


### Engineering E-15 — Prove transaction-local tenant scope is cleared on connection reuse
- Added PostgreSQL integration coverage using one physical JDBC connection: it sets `axiom.tenant_id` transaction-locally, confirms the tenant's rows are visible, commits, and confirms the same connection sees no tenant rows in the next transaction.
- Repeats the assertion across rollback, verifying both transaction completion paths clear tenant scope before the connection can be reused by another request.
- This is test-only coverage of the existing `set_config(..., true)` contract; it does not change production RLS policies, migrations, credentials, database grants or API behavior.


### Engineering E-16 — Reject ambiguous tenant selector headers
- Hardened the OIDC tenant-context filter to enumerate all `X-Tenant-ID` header values instead of reading only the first value. A request with multiple values is rejected with HTTP 400 before membership lookup; an explicitly present but blank value is also rejected rather than treated as an absent selector.
- Added regression tests for duplicate and blank header values and asserted that neither request reaches tenant membership verification or the downstream filter chain.
- This closes a request-parsing ambiguity at the tenant boundary without changing valid single-UUID selection, membership authorization, RLS behavior, database schema or API permissions.


### Engineering E-17 — Enforce tenant-context scope thread ownership
- Bound each `TenantContext.Scope` to the thread that opened it. A close attempt from another thread now fails fast without marking the scope closed, allowing the owning thread to perform the cleanup.
- Added a regression test that attempts cross-thread closure, verifies the original thread still has its tenant context, then closes the scope on its owner and verifies cleanup.
- Documented that the ThreadLocal tenant context is not implicitly propagated to asynchronous work; each executing thread must establish and close its own verified context.
- This is a defensive lifecycle invariant for the existing request-scoped context. It does not change tenant selection, membership authorization, PostgreSQL RLS, migrations, database grants or API permissions.


### Engineering E-18 — Require canonical tenant selector UUIDs
- Tightened the OIDC `X-Tenant-ID` parser to require the standard 36-character UUID representation, allowing hexadecimal case differences but rejecting noncanonical spellings that Java 21's `UUID.fromString` accepts (including shortened groups and leading plus signs).
- Added regression coverage proving noncanonical values return HTTP 400 before membership lookup, while canonical uppercase UUID values remain accepted.
- This closes a parser-normalization ambiguity at the tenant boundary; it does not change tenant membership, authorization, RLS, database schema, migrations or API permissions.

### Engineering E-19 — Pin GitHub Actions to immutable revisions
- Replaced mutable `v5` references for `actions/checkout` and `actions/setup-java` with the exact upstream commit SHAs for their v5 releases; release labels remain as comments for maintainability.
- Added a standard-library workflow verifier that scans every `.yml` and `.yaml` file under `.github/workflows`. External actions require full 40-character commit SHAs, container actions require SHA-256 digests, and local actions/reusable workflows are limited to repository-relative paths without parent-directory traversal. The verifier recognizes block-style and flow-style YAML mappings.
- Added fixture regression coverage for pinned references, mutable tags/branches, abbreviated SHAs, block- and flow-style mappings, escaped double-quoted key rejection, explicit/anchored/aliased/tagged mapping-key rejection, safe local workflows, rejected local path traversal, container digests, nested workflow files and missing workflow directories.
- The verifier fails closed on YAML key indirection rather than trying to resolve explicit keys, anchors, aliases or tags with a line-oriented standard-library scanner.
- This is a CI supply-chain boundary; it does not change application runtime behavior, database roles, migrations, RLS or deployment infrastructure.

### Engineering E-20 — Reject combined YAML anchor and tag mapping-key properties
- A follow-up review found that YAML permits an anchor and a tag to decorate the same mapping key in either order. The previous workflow verifier rejected anchored and tagged keys individually but did not recognize their combined forms, allowing the actual decoded `uses` key to evade the line-oriented scan.
- Extended the fail-closed mapping-key guard to recognize one or more anchor/tag node properties before a key, regardless of property order.
- Added regression fixtures for all four valid flow/block-style and anchor/tag ordering combinations; each contains a mutable external action reference and must be rejected.
- This is CI supply-chain verification only. It does not change application runtime behavior, database roles, migrations, RLS, credentials or deployment infrastructure.

### Engineering E-21 — Reject non-specific YAML tag properties on action keys
- An adversarial YAML-parser check found that YAML's bare non-specific `!` tag is a valid node property without a suffix. A tagged `uses` mapping key such as `! uses:` decodes to the actual key, but the verifier's prior property recognizer only matched named tag spellings.
- Extended the fail-closed node-property recognizer to include the bare `!` form, both alone and combined with an anchor.
- Added six regression fixtures covering block and flow mappings, bare tags, and both anchor/tag property orders. Each fixture was independently parsed as valid YAML and confirmed to decode to a mutable external action reference under the actual `uses` key.
- The test suite remains Python-standard-library-only; parser validation was performed during review and adds no runtime or CI dependency.
- CI supply-chain verifier only; no application runtime, schema, migration, RLS, database privilege, credential or deployment change.


### Validation recovery ledger — Engineering E-19 through E-21
- PR #55's escaped-key regression initially failed on heads `25de582d489edacd8db23468df1ac3550a6b1bc9`, `b34886afaf1ad5d02398fe65475ce693a6f8e48a` and `0d2c277497c33dfb86dbe94ef6fed48b8683a4bf` (push/PR runs #357–#361). The raw-string `USES_KEY` expression over-escaped backslashes and did not match YAML's escaped double-quoted key. Corrective SHA `8403e9164aa368e3f419190d4a464cb2e4b55e79` passed push #362 and PR #363; final PR head `e2a898abd950b72a05dd7eea0a3cc5e6727dfe37` passed push #364 and PR #365. PR #55 merged as `5826bf476fadfaecd319c7e1a68e6afb69bc8a74`; main CI #366 passed.
- PR #56's intermediate heads `3c0b0f32235b4820580459ab0e38465e3b8c87a2`, `5925a982c08a2153f14786f499541e5e5f7e237e`, `281b2c5ede1eb6547effc314725a7a3cf4dc28d9`, `3e5f6bfcb36b36b572cd4696152d983a86d5d9ee`, `4915672998111e47f2f30b53843e75ec0cb337ad` and `cbe58e8037f580c47259a862898ea2ec290ada5d` failed because an intermediate f-string regular-expression edit produced invalid Python syntax at line 26. Corrective SHA `821a63aafd72422dcbf610e8293256195f2018a9` passed push #376 and PR #377.
- PR #56 then failed on `8ca860fe9b44aa57730d094f09709cf85f621ed9` in push #378 and PR #379: the six-case fixture contained literal escaped newline sequences, so only one violation was detected. Corrective SHA `a04d925776f4d5a69fcdd5625c063415ba8228c1` used actual multiline YAML and passed exact-head push #380 and PR #381. PR #56 merged as `605fd063ecdcb5cb48143401ab8d3d47ad874212`; main CI #382 passed.


### Engineering E-22 — Scope tenant RLS policies to the runtime role
- Review found that V2–V5 created each tenant policy without a `TO` clause, which PostgreSQL interprets as `PUBLIC`. The existing test accepted either `PUBLIC` or `axiom_app`, so it proved that the runtime role was covered but did not prove least-privilege policy scope.
- Added immutable-history-preserving V7 to replace all eight tenant policies with the same permissive ALL command and exact USING/WITH CHECK predicates, explicitly targeted only to `axiom_app`.
- Tightened the PostgreSQL catalog integration assertion to require the policy role array to equal exactly `{axiom_app}`; a PUBLIC or additional-role policy now fails validation.
- This narrows policy applicability without changing table grants, tenant membership/authorization, forced RLS, schema ownership, API exposure or runtime query behavior. The migrator remains the trusted schema owner; future data migrations must handle forced RLS explicitly without widening the runtime policy.

- Initial push CI #385 on SHA `7a93a5e9fa557ca5569a35c8770cb850a0278863` failed before application validation because the force-push event supplied previous head `00427cafd9a85ab993aaf195e3060aff5fee3603` as its migration-comparison base, but that superseded commit was no longer reachable/fetchable (`fatal: bad object`). No migration content was changed; the immutable-history verifier correctly failed closed. The corrective follow-up preserves the current head as a fast-forward parent so the push event's `before` revision remains available.


### Validation recovery — Engineering E-22
- PR #57 head `00427cafd9a85ab993aaf195e3060aff5fee3603` failed push CI #384 because `test_migration_artifact_owns_flyway_and_all_migration_resources` expected only V1–V6 while the artifact correctly contained the additive V7 migration. The same stale inventory assertion failed on SHA `7a93a5e9fa557ca5569a35c8770cb850a0278863` in PR CI #386. This was a regression-test inventory defect, not a migration packaging defect. The corrective change adds V7 to the expected inventory and retains the complete artifact ownership assertions.
- Push CI #385 on SHA `7a93a5e9fa557ca5569a35c8770cb850a0278863` separately failed the migration-immutability check because the force-push event supplied previous head `00427cafd9a85ab993aaf195e3060aff5fee3603` as its comparison base after that commit had become unreachable (`fatal: bad object`). The verifier correctly failed closed. The subsequent fast-forward head `134ff7892cda635785b44a0cccec6d2f74f74ffb` passed the immutability step in push CI #387 and PR CI #388; no historical migration was edited, deleted or renamed.
- The stale V1–V6 inventory assertion also failed on `134ff7892cda635785b44a0cccec6d2f74f74ffb` in push CI #387 and PR CI #388. Corrective commit `342f2418df0eb79dcfe174e972236927c9e91c00` adds the V7 expectation without weakening artifact ownership checks.


### Engineering E-22 — Exact-head validation completion
- Corrective PR head `342f2418df0eb79dcfe174e972236927c9e91c00` passed push CI run #389 (`45172891729`) and PR CI run #390 (`45172905503`) on the same exact SHA. Both workflow jobs completed successfully, including migration immutability, module-boundary checks, migration artifact isolation, PostgreSQL 17.12 integration, and cleanup.
- The Python standard-library regression suite passed all 58 tests. Maven reported 5 common tests, 46 bootstrap tests (including PostgreSQL-backed RLS catalog coverage), and 2 migrator tests; all had zero failures, errors or skips and both builds reported `BUILD SUCCESS`.
- Flyway validated the migration set, applied V2–V7 after the V1 baseline, reached schema version V7, and a second migrator invocation reported the schema up to date. The RLS catalog invariant confirmed exactly one permissive ALL policy per tenant-owned table, with the exact tenant predicates and role array `{axiom_app}`.
- PR #57 was merged as `fb64523ad67b5c11bb1bb7e989c321e946079997` after exact-head push CI #391 (`45181942654`) and PR CI #392 (`45181953065`) passed on PR head `084bd25c9911aa6277ab06c4ab087607b8420602`. Main CI #393 (`45188479377`) passed on that exact merge SHA; the single build job completed all steps successfully, including PostgreSQL 17.12 migration execution/idempotency and Maven verification.


### Engineering E-23 — Keep the runtime database role isolated from role membership
- PostgreSQL policies targeted `TO axiom_app` can also apply to roles that are members of `axiom_app`. V7's exact policy role array therefore does not by itself prevent a later role grant from widening the effective RLS audience.
- Existing integration coverage rejects `axiom_app` being a member of another role. Added a recursive `pg_auth_members` catalog assertion that rejects direct or transitive roles granted membership in `axiom_app`.
- Together, the two checks keep the runtime login isolated in the PostgreSQL role-membership graph. `NOINHERIT` alone is not relied on to prevent role switching.
- Test-only security invariant. No production role membership, database grant, schema, migration, RLS predicate or API permission is changed. Any future role-membership design requires an explicit review of RLS applicability and `SET ROLE` behavior.


### Engineering E-24 — Keep the migration owner isolated from role membership
- The migration identity owns the application schema and can create or alter schema objects. The existing catalog invariant rejects `axiom_migrator` being a member of another role, but did not reject another role being granted membership in `axiom_migrator`.
- Added a recursive `pg_auth_members` catalog assertion that rejects direct or transitive roles granted membership in the migration identity. This complements the existing outgoing-membership check and closes the `SET ROLE axiom_migrator` path; `NOINHERIT` alone is not sufficient.
- Test-only security invariant. No production role membership, database grant, schema, migration, RLS predicate, credential or API permission is changed. The migration identity remains isolated to its dedicated one-shot process.


### Engineering E-25 — Prove direct and transitive PostgreSQL role-membership detection
- Refactored the recursive `pg_auth_members` traversal into one parameterized integration-test helper shared by the runtime and migration role isolation assertions.
- Added a positive catalog regression case against a test-only three-role graph: the query must discover both a direct member and a nested transitive member. This prevents the security assertions from passing solely because the CI database happens to contain no memberships.
- Provisioned the `NOLOGIN` fixture roles in local PostgreSQL initialization and Backend CI. They receive no Axiom database/schema grants and are unrelated to `axiom_app` and `axiom_migrator`.
- No production role memberships, database privileges, schema, migrations, RLS policies, credentials or API behavior changed.


### Engineering E-26 — Pin GitHub Actions service images to immutable OCI digests
- Backend CI previously selected PostgreSQL through the mutable postgres:17-alpine tag. A tag can move independently of the reviewed workflow revision, changing the database image used by the same commit.
- Pin the CI service to postgres:17.12-alpine@sha256:f9cf3e1f0066f0eb0c48707d864f0ac5941e9ff454a072077d97a4d278d07d73, the multi-platform OCI index published in Docker Library's official image metadata.
- Extend the standard-library workflow verifier to inspect block- and flow-style image: mappings and require a full SHA-256 digest. Add fixtures for pinned images, mutable tags, abbreviated digests, multiple flow mappings and escaped quoted keys.
- This is CI supply-chain hardening only. It does not change PostgreSQL major version, application runtime, database schema, migrations, grants, RLS, credentials or deployment infrastructure.

### Validation recovery — Engineering E-26
- Initial exact-head push CI #411 (run 45268354715) and PR CI #412 (run 45268394770) failed on SHA db7b91bdecafedb90f216ca67ed94550fe395cc8 in the Python regression step. Both runs reported 63 tests with two failures: the escaped-double-quoted uses and image key tests each received two violations instead of one.
- Root cause was verifier classification, not the PostgreSQL service image or runner. Both scanners treated every escaped double-quoted mapping key as their own protected key, so the uses scanner also rejected escaped image and the image scanner also rejected escaped uses.
- The correction decodes escaped double-quoted scalars and rejects them only when they resolve to the protected key being scanned (uses or image). Added coverage for a hexadecimal escape that resolves to uses and for an escaped unrelated name key, while retaining the Unicode-escape regression cases.
- The failed jobs successfully pulled the pinned PostgreSQL 17.12 image by the declared digest and reported the service healthy before the test failure.


### Engineering E-27 — Do not persist the checkout token into build and test steps
- The Backend CI workflow already limits `GITHUB_TOKEN` permissions to `contents: read`, but the default `actions/checkout` behavior persists its token in the repository's local Git configuration for subsequent steps.
- The backend verification, Maven packaging, migration process and integration tests execute repository-controlled code. They need the checked-out source, not a Git credential.
- Set `persist-credentials: false` on the pinned checkout action so later build/test processes cannot read the checkout token from `.git/config`. Full-history checkout remains enabled; the public repository's fallback main-branch fetch remains possible without persisted credentials.
- Extend the standard-library workflow verifier to require exactly one `persist-credentials: false` setting for every pinned `actions/checkout` step. Missing, true, duplicate or ambiguous settings fail closed; block and flow-style fixtures cover the rule.
- CI supply-chain hardening only. No application runtime, database schema, migrations, grants, RLS, credentials, OIDC behavior or deployment infrastructure changed.

### Validation recovery — Engineering E-27
- Initial branch push CI #417 (run 45294018755) failed on SHA `b4124f90e48a43ab108d5fd3314cccbe070c6edb` at workflow-pin verification. The checkout step correctly declared `persist-credentials: false`, but the verifier did not recognize its nested `with` block: the new indentation regexes contained over-escaped whitespace tokens. The positive fixture also placed `with` at the step indentation instead of inside the step.
- Corrective SHA `8de47fcf504a5d17560cf5e604bd422afc67c1fd` fixed the regexes and fixture indentation. Push CI #418 (run 45294086170) then failed at the same verifier with `NameError: name 'strip_yaml_comment' is not defined`.
- The #418 failure was caused by the correction removing four existing parsing helpers (`strip_yaml_comment`, `extract_reference`, `is_safe_local_reference` and `is_escaped_double_quoted_key`) while editing the new checkout helper. This was a source-code regression, not a runner or PostgreSQL service failure.
- Corrective SHA `359da709fd15e0928f58e710fb1e559332ba9744` restored those four helper definitions verbatim from the main-branch implementation. Exact-head push CI #419 (run 45299594908) passed on that SHA; all 31 job steps completed successfully.
- #419 logs report 69 Python regression tests passed; Maven common 5 tests, bootstrap 49 tests (including 21 application integration tests), and migrator 2 tests all had zero failures, errors or skips. Both Maven package and verification phases reported `BUILD SUCCESS`; PostgreSQL 17.12 integration, isolated artifact checks, dedicated Flyway execution/idempotency and runtime-credentials-only verification completed successfully.
- These failures are superseded by the green #419 run on the restored helper implementation. The recovery changes only the workflow verifier/test fixtures and checkout workflow policy; no application runtime, database schema, migrations, grants, RLS, credentials or deployment infrastructure changed.


### Engineering E-27 verifier review — reject duplicate flow-style checkout inputs
- Review after the green #420 run found that the checkout verifier used only the first inline flow-style `with` mapping. A second duplicate `with` key could therefore override or omit the required `persist-credentials: false` setting while the verifier accepted the first mapping.
- Require exactly one inline flow-style `with` mapping for a checkout step. Add regression fixtures where a second mapping sets `persist-credentials: true` and where it omits the setting entirely; both must fail closed.
- This closes an ambiguity in the workflow verifier only. The production workflow continues to use one block-style `with` mapping with `persist-credentials: false`; no runtime, database, migration, grant, RLS, credential or deployment configuration changes.


### Engineering E-27 — exact-head validation completion
- The focused verifier review found that the checkout-token check inspected only the first inline flow-style `with` mapping on the checkout line. A second duplicate mapping could override or omit `persist-credentials: false` while the first mapping appeared compliant.
- Updated `checkout_credentials_disabled` to enumerate inline flow-style `with` mappings and require exactly one. Added regression fixtures where a second mapping sets `persist-credentials: true` and where a second mapping omits the setting; both are rejected. The block-style production checkout mapping remains unchanged and contains exactly one literal `persist-credentials: false`.
- Final branch head `39c17c554eb2258122cdef082ec2b25ed9cfd81f` passed exact-head push CI #421 (run `45315377842`). All 31 job steps completed successfully, including checkout/token-policy verification, migration immutability, module-boundary verification, Python regression tests, isolated migration artifact checks, dedicated Flyway execution/idempotency and runtime-credentials-only Maven verification.
- #421 logs report 71 Python regression tests passed. Maven common ran 5 tests, bootstrap ran 49 tests (including 21 `AxiomApplicationIntegrationTest` tests), and migrator ran 2 tests; every Maven suite had zero failures, errors or skips and both Maven package/verification phases reported `BUILD SUCCESS`. PostgreSQL 17.12 integration succeeded; Flyway applied six migrations through V7 and the second migrator process completed successfully.
- The earlier #417/#418 failures are superseded by the restored verifier helpers and the green exact-head #419, #420 and #421 runs. The final E-27 diff remains limited to Backend CI checkout configuration, the standard-library verifier/tests, Backend README, this status ledger and ADR 0007. No application runtime, database schema, migration, grant, RLS policy, production credential or deployment infrastructure changed.


### Engineering E-27 verifier review — reject alternate YAML keys and merge indirection
- The documentation-only branch head 1cca146f2b565128b0815a056918b1c11f69886d passed exact-head push CI #422 (run 45325517028). All 31 job steps completed; the Python regression suite passed 71 tests, Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2. There were zero failures, errors or skips; Maven reported BUILD SUCCESS; PostgreSQL 17.12 integration, Flyway execution/idempotency and runtime-credentials-only verification passed.
- A second adversarial review found that the checkout verifier recognized only plain with and persist-credentials keys. A quoted or escaped duplicate key could override the required false value while the line-oriented scan counted only the plain key.
- YAML key decorators, aliases, explicit mapping-key syntax, merge keys and multiline flow collections were also unsupported forms that could hide an overriding input or continue a flow mapping beyond the line inspected by the verifier.
- Hardened checkout verification to require one canonical plain with mapping and one canonical plain persist-credentials: false entry. Quoted/escaped variants are decoded and rejected; decorated, aliased, explicit and merge keys fail closed; multiline and nested flow mappings are rejected rather than partially scanned.
- Added regression fixtures for quoted and escaped duplicate credential keys, tagged and aliased keys, duplicate quoted with mappings in block and flow style, explicit mapping-key syntax, multiline flow mappings and YAML merge keys. Corrected the earlier duplicate-flow fixtures to use actual newline escapes.
- This is a CI verifier and test-fixture hardening change. The production checkout workflow remains block-style with one literal persist-credentials: false; no application runtime, database schema, migrations, grants, RLS, credentials or deployment infrastructure changed.
- This follow-up was validated by exact-head push CI #424 (run `45336779667`) on corrective SHA `57b3db5087636e98b8a5c75f14fc6307d129f947`; no PR is open yet.


### Validation recovery — Engineering E-27 YAML diagnostic assertions
- Exact-head push CI #423 (run `45328785571`) failed on SHA `eb5f8b18405e9c13d5ddc06cb38ef1722b60b643` in the Python workflow-verifier regression suite. The suite ran 81 tests; three fixtures failed: tagged, aliased and explicit duplicate `persist-credentials` keys each expected exactly one diagnostic but received two.
- The job logs show both diagnostics were intentional and independent: the global YAML-key guard rejected the unsupported decorated/aliased/explicit mapping key, and the checkout-specific guard separately rejected the ambiguous credential mapping. The assertions incorrectly treated diagnostic count as part of the security contract. PostgreSQL 17.12 initialized successfully; this was a test-assertion defect, not a verifier acceptance or runner/service failure.
- Corrective commit `57b3db5087636e98b8a5c75f14fc6307d129f947` changes those three fixtures to assert both required diagnostic categories. It preserves both guards and the rejection behavior; no verifier or production workflow security condition was weakened.
- Exact-head push CI #424 (run `45336779667`) passed on that corrective SHA. All 31 job steps completed successfully. The Python standard-library suite passed 81 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2. There were zero failures, errors or skipped tests; Maven reported `BUILD SUCCESS`.
- PostgreSQL 17.12 integration passed. The isolated migrator artifact contained Flyway and versioned migrations while the API artifact excluded Flyway, migration SQL and migration credentials. Flyway applied six migrations through V7; the second migrator invocation validated the schema and reported no pending migrations. Runtime-credentials-only verification and cleanup completed successfully.
- This resolves the #423 assertion failure at the validated #424 head. The E-27 increment remains CI supply-chain hardening only; no application runtime, database schema, migrations, grants, RLS, production credentials or deployment infrastructure changed. The documentation update itself requires a fresh exact-head push validation before PR creation.

### Validation recovery — Engineering E-27 YAML merge-key override
- Exact-head push CI #426 (run `45351788870`) failed on SHA `3983067286c184bf73ae4401bc48ecee2b8301dc` in the Python workflow-verifier regression suite. The 82-test suite reported five failures. The new merge-key scanner did not recognize the block sequence-item form `- <<:`, so the inherited-checkout override fixture produced no violation. Two other failures were assertion/diagnostic compatibility defects: one fixture expected one diagnostic although the global YAML guard and checkout-specific guard correctly emitted two, and three existing fixtures depended on the previous unsupported-key diagnostic wording.
- The PostgreSQL 17.12 service initialized and became healthy. The failure was in verifier detection and regression assertions, not a runner or database-service outage.
- Corrective commit `b328acfbbef1fcfb795f3a3a3328bb95a87dc84c` on the same branch recognizes merge keys with an optional block sequence-item prefix, preserves the established unsupported-key diagnostic wording while separately identifying merge keys, and updates the affected fixture to assert both independent rejection categories. The inherited-checkout regression fixture now verifies that an anchored checkout step merged into a second step cannot override `persist-credentials: false`.
- Exact-head push CI #427 (run `45352007173`) passed on corrective SHA `b328acfbbef1fcfb795f3a3a3328bb95a87dc84c`. All 31 job steps completed successfully.
- #427 logs report 82 Python regression tests passed. Maven common passed 5 tests, bootstrap passed 49 (including 21 `AxiomApplicationIntegrationTest` tests), and migrator passed 2; all suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`. PostgreSQL 17.12 integration passed. The API artifact excluded Flyway, migration SQL and migration credentials; the standalone migrator retained Flyway and versioned migrations. Flyway validated eight migrations, applied six through V7, and the second migrator invocation reported the schema up to date. Runtime-credentials-only verification and cleanup completed successfully.
- This resolves the #426 merge-key detection and regression-assertion failures at the validated #427 head. E-27 remains limited to CI workflow credential persistence, the standard-library verifier/tests and documentation; no application runtime, database schema, migrations, grants, RLS, production credentials or deployment infrastructure changed.

### Engineering E-27 — documentation validation after merge-key recovery
- The documentation commit `87ce0d22a694bb02f8911691061e457f1d1f79e5` passed exact-head push CI #428 (run `45355605004`, job `138312522651`). All 31 job steps completed successfully, including immutable action/service verification, migration immutability, module boundaries, Python regression tests, isolated migration artifact checks, dedicated Flyway execution/idempotency and runtime-credentials-only Maven verification.
- #428 logs report 82 Python regression tests passed. Maven common passed 5 tests, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2; all suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`. PostgreSQL 17.12 integration passed. The API artifact excluded Flyway libraries, migration SQL and migration credentials; the standalone migrator retained Flyway and versioned migrations. Flyway validated the migration history, applied six migrations through V7, and the second migrator invocation reported the schema up to date.
- The earlier #426 merge-key scanner/fixture failure is resolved by corrective SHA `b328acfbbef1fcfb795f3a3a3328bb95a87dc84c` and exact-head push CI #427 (run `45352007173`). The #427 evidence and failure diagnosis are recorded above. This #428 run validates the subsequent documentation-only commit.
- E-27 remains CI supply-chain hardening: checkout credentials are not persisted, workflow references/service images remain immutable, and ambiguous YAML key/merge constructs fail closed. No application runtime, database schema, migrations, grants, RLS, production credentials or deployment infrastructure changed.


### Validation recovery — Engineering E-27 block-step indentation and YAML fixture line breaks
- Exact-head push CI #430 (run `45381599539`) failed on SHA `5d776d0ebc09125d242c9db958c14428e7e0ae17` in the Python workflow-verifier suite. The 88-test run had two failures: `test_accepts_block_scalar_text_that_looks_like_a_credential_key` and `test_accepts_full_commit_sha_with_release_comment`. Both valid block-style step fixtures were rejected because the verifier derived the `uses` mapping-key indentation from the line start, without accounting for the YAML sequence-item prefix. The failing step was Python regression validation; PostgreSQL setup was not implicated.
- Corrective commit `0bf997e27206d14566bbd882504eb350d4f854ae` adjusted block-step mapping indentation to account for the sequence item. Exact-head push CI #431 (run `45382257691`) then exposed one remaining fixture defect: `test_rejects_with_lookalike_inside_nested_env_flow_scalar` failed because three new fixtures contained seven double-escaped newline sequences and therefore wrote literal backslash-n text instead of actual YAML line breaks. Two other fixtures consequently did not exercise the intended structures. This was a test-fixture defect, not a runner or PostgreSQL failure.
- Corrective commit `3a64eae5c8cff963e68d7f3b2f488ceca6c6b892` replaces all seven double-escaped newline sequences in the affected regression fixtures with actual newline escapes. The change is limited to `backend/tests/test_verify_github_actions_pins.py`; verifier security assertions and workflow behavior are unchanged.
- Exact-head push CI #432 (run `45388911353`, job `138427089511`) passed on SHA `3a64eae5c8cff963e68d7f3b2f488ceca6c6b892`. All 31 job steps completed successfully. The Python standard-library suite passed 91 tests. Maven common passed 5 tests, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2; all Maven suites had zero failures, errors or skips and reported `BUILD SUCCESS`.
- #432 used PostgreSQL 17.12 and completed the isolated API/migrator artifact checks, dedicated Flyway execution, second-run idempotency verification, and runtime-credentials-only Maven verification. This resolves the #430 and #431 failures at the validated #432 head. No application runtime, database schema, migration, grant, RLS policy, production credential or deployment infrastructure changed.

### Engineering E-27 — exact-head documentation validation
- Documentation commit `62da06678b8174a0856180d3adb5f0dac4537f32` passed exact-head push CI #433 (run `45400708216`, job `138468232136`). All 31 job steps completed successfully, including checkout credential verification, immutable action/service references, migration immutability, module boundaries, Python regression tests, isolated artifact checks, dedicated Flyway execution/idempotency and runtime-credentials-only verification.
- #433 logs report 91 Python regression tests passed. Maven common passed 5 tests, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2; all suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`. PostgreSQL 17.12 integration passed. Flyway validated eight migrations, applied six through V7, and the second migrator invocation reported the schema up to date. Runtime-credentials-only verification and cleanup completed successfully.
- The exact-head comparison against main `262d870f6968bcceb349b6d2c4ea6c228996cce5` contains 17 commits and six changed files: Backend CI workflow, backend README, workflow verifier, verifier regression tests, this status ledger and ADR 0007. The workflow retains `contents: read` and full-history checkout while setting `persist-credentials: false`.
- Final review read the repository README, backend README, this status ledger and ADRs 0001–0007. The reviewed change is CI supply-chain hardening only; no application runtime, database schema, migrations, grants, RLS policies, production credentials or deployment infrastructure changed.


### Engineering E-27 — merged and post-merge main validation
- Pull request [#62](https://github.com/shivugitec-source/project-axiom/pull/62), `security: prevent checkout token persistence in Backend CI`, was merged on 2026-11-24 at 15:36:04 UTC using squash merge. The reviewed PR head was `6904131e22cc9c8c6f924d767b88f28efbf0012b`, based on main `262d870f6968bcceb349b6d2c4ea6c228996cce5`; the merge operation used expected-head protection for that exact PR head.
- Exact-head push CI #434 (run `45408396508`) and pull-request CI #435 (run `45415774601`) both passed on the same PR head `6904131e22cc9c8c6f924d767b88f28efbf0012b`. Both jobs completed all 31 steps. The Python workflow regression suite passed 91 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2. All suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`.
- The exact-head logs confirmed Java 21, PostgreSQL 17.12 integration, `persist-credentials: false` on checkout, API/migrator artifact isolation, dedicated Flyway execution and second-run idempotency, and runtime-credentials-only verification.
- GitHub confirmed PR #62 closed with `merged=true` and squash merge commit `d845ce0722693d727338319b5430b0a644610c11`.
- The squash merge commit is the authoritative main-branch revision for E-27; the pre-merge feature head is retained as PR validation evidence, not as the main deployment/source revision.
- Post-merge main CI #436 (run `45427409735`, job `138563055471`) completed successfully on that exact merge SHA. All 31 job steps succeeded. Logs report 91 Python tests; Maven common 5, bootstrap 49 and migrator 2, all with zero failures, errors or skips; Maven `BUILD SUCCESS`; PostgreSQL 17.12; isolated API/migrator artifacts; Flyway migration execution and idempotency; and runtime-credentials-only verification.
- After CI #436 completed, the main ref was fetched again and remained exactly `d845ce0722693d727338319b5430b0a644610c11`. The repository default branch is `main`, and there are no open pull requests.
- E-27 is complete. Its scope remains GitHub Actions checkout credential isolation, the workflow verifier/regression suite and documentation only. No application runtime, database schema, migrations, grants, RLS policies, production credentials or deployment infrastructure changed.


### Engineering E-28 — enforce read-only GitHub Actions token permissions
- The initial E-28 implementation commit `54c10cd19755ac870ab112ade2d746430a8da573` added a fail-closed workflow permission invariant requiring exactly one canonical top-level `permissions: contents: read` block and rejecting broader scopes, missing/duplicate declarations, flow/escaped forms and job-level overrides. Exact-head push CI #442 (run `45476107454`, job `138736663326`) passed on that SHA with all 31 workflow steps successful. The Python standard-library suite passed 101 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2. All suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`; PostgreSQL 17.12, API/migrator artifact isolation, Flyway execution/idempotency and runtime-credentials-only verification passed.
- A focused security review after #442 found a concrete gap in the initial verifier: job-level permission detection was limited to four-space block keys and flow mappings at indentation no deeper than two spaces. Valid YAML with a job mapping indented more deeply (for example, `jobs` at column 0, `build` at four spaces and `permissions` at eight spaces), or a deeper flow-style job mapping, could evade the guard. This was a verifier code/security-invariant defect discovered during review, not a CI or PostgreSQL failure; no failed CI run was associated with this finding.
- Corrective commit `fdad1473c403c37381d8e3fe7cd52d82bbc166ed` on the same branch expands job-level scanning to arbitrary indentation within the `jobs` block, inspects nested job flow mappings, rejects anchor/alias/tag indirection on job definitions and preserves literal/folded script bodies as scalar content rather than interpreting them as YAML. Three regression tests cover nonstandard block indentation, nonstandard flow indentation and aliased job mappings; the shell-script lookalike fixture was strengthened. Backend README and ADR 0008 document the invariant and its fail-closed scope.
- Exact-head push CI #443 (run `45480737623`, job `138752856084`) passed on corrective SHA `fdad1473c403c37381d8e3fe7cd52d82bbc166ed`. All 31 workflow steps completed successfully. The Python standard-library suite passed 104 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2. All suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`. Logs confirm Java 21, PostgreSQL 17.12, checkout `persist-credentials: false`, isolated API/migrator artifacts, Flyway execution and second-run idempotency, and runtime-credentials-only verification.
- E-28 remains CI supply-chain hardening only. It does not change application runtime, database schema, migrations, grants, RLS policies, production credentials or deployment infrastructure. The documentation update below requires its own exact-head push validation before PR creation.

### Engineering E-28 verifier review — reject multiline flow mappings in jobs
- After the initial E-28 permission verifier passed CI #443, adversarial review found that the line-oriented scanner did not retain flow-collection state across lines. Valid YAML can express the top-level `jobs` mapping or a job mapping as a multiline flow collection; a continuation line could then contain a job-level `permissions: write-all` override without being inspected as part of the original mapping.
- Corrective verifier commit `fa5a19e81d6143b94e20e49916f92c091d40e083` rejects unbalanced/multiline flow mappings in the top-level `jobs` value and multiline flow collections encountered inside a block-style jobs mapping. Regression commit `f45e0728e0a6a54e72749d9fe55fe4a656817d2b` added fixtures for both the top-level and nested forms. This is a verifier code/security-invariant correction found during review; no failed CI run triggered the finding.
- Exact-head push CI #445 (run `45501520883`, job `138825773501`) passed on verifier SHA `fa5a19e81d6143b94e20e49916f92c091d40e083`. All 31 workflow steps completed successfully. The Python suite passed 104 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2, with zero failures, errors or skips and `BUILD SUCCESS`. PostgreSQL 17.12 integration, isolated artifacts, Flyway execution/idempotency and runtime-credentials-only verification passed.
- Exact-head push CI #446 (run `45501554647`, job `138825888230`) failed at Python regression step 7 on test-fixture commit `f45e0728e0a6a54e72749d9fe55fe4a656817d2b`. The 106-test suite had exactly two assertion failures: `test_rejects_multiline_flow_mapping_inside_jobs_block` and `test_rejects_multiline_top_level_jobs_flow_mapping`. Both fixtures contained double-escaped newline sequences, so they generated literal backslash-n text rather than actual multiline YAML; the intended parser rejection was not exercised. PostgreSQL initialized successfully; the failure was fixture/assertion construction, not a runner or database-service failure.
- Corrective commit `f5330a2897efb50020f86d2d2876e316890abbf8` replaces the seven double-escaped newline sequences in those fixtures with actual newline escapes. Both rejection assertions remain intact; no verifier guard or security assertion was weakened.
- Exact-head push CI #447 (run `45511749861`, job `138860937282`) passed on corrective SHA `f5330a2897efb50020f86d2d2876e316890abbf8`. All 31 workflow steps completed successfully. The Python suite passed 106 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2, all with zero failures, errors or skips and `BUILD SUCCESS`. Logs confirm Java 21, PostgreSQL 17.12, checkout `persist-credentials: false`, isolated API/migrator artifacts, Flyway execution/idempotency and runtime-credentials-only verification.
- The E-28 change remains limited to the GitHub Actions verifier, its regression fixtures and documentation. No application runtime, database schema, migrations, grants, RLS policies, production credentials or deployment infrastructure changed.


### Engineering E-28 — merge and post-merge validation closeout
- E-28 pull request #64 (https://github.com/shivugitec-source/project-axiom/pull/64), titled `security: enforce read-only GitHub Actions token permissions`, was squash-merged on 2026-11-25. The exact PR head `f579fbf405b7cd27b046165dc84ea99903c6fb3b` was based on main `2e08a9254e7f9989a567c8f226cb931e8fefae30`; GitHub confirmed the merge and created main commit `9c7ace2f60ff19a44ea3e919094f29065e46796b`. The PR changed five files limited to the GitHub Actions verifier, regression tests and documentation; no application runtime, database schema, migrations, grants, RLS policies, production credentials or deployment infrastructure changed.
- Exact-head push CI #448 (run `45523652527`) and PR CI #449 (run `45525237006`) both passed on the same exact PR head `f579fbf405b7cd27b046165dc84ea99903c6fb3b`. Each completed all 31 workflow steps. The Python suite passed 106 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2. All suites had zero failures, errors or skips and Maven reported `BUILD SUCCESS`. Logs confirm Java 21, PostgreSQL 17.12, checkout `persist-credentials: false`, API/migrator artifact isolation, Flyway execution/idempotency and runtime-credentials-only verification.
- Post-merge main CI #450 (run `45535404474`, job `138940659823`) passed on the exact merge SHA `9c7ace2f60ff19a44ea3e919094f29065e46796b`. All 31 job steps succeeded. Logs confirm 106 Python tests; Maven common 5, bootstrap 49 (including 21 application integration tests), migrator 2; zero failures, errors or skips; and `BUILD SUCCESS`. PostgreSQL 17.12 integration, isolated API/migrator artifacts, Flyway migration execution and second-run idempotency, and runtime-credentials-only verification all passed. The main ref was fetched after completion and matched the exact merge SHA.
- Historical E-28 CI #446 (run `45501554647`) failed on test-fixture commit `f45e0728e0a6a54e72749d9fe55fe4a656817d2b` because two multiline-flow regression fixtures used double-escaped newline sequences and therefore generated literal backslash-n text instead of actual multiline YAML. PostgreSQL initialized successfully; the defect was fixture/assertion construction, not a runner or database-service failure. Corrective commit `f5330a2897efb50020f86d2d2876e316890abbf8` replaced the seven erroneous sequences while preserving both rejection assertions. Exact-head push CI #447 (run `45511749861`) passed all 31 steps on that corrective SHA with 106 Python tests and Maven 5/49/2, zero failures/errors/skips, and the full PostgreSQL/artifact/Flyway/runtime checks. Subsequent documentation head `f579fbf405b7cd27b046165dc84ea99903c6fb3b` passed #448 and #449 before merge.


### Engineering E-28 — PR #65 merge and post-merge main validation
- Documentation closeout PR [#65](https://github.com/shivugitec-source/project-axiom/pull/65) was squash-merged on 2026-11-25. Its exact head was `f0439410f90f742c9ffd3cabdc594609c36d358a`, based on main `9c7ace2f60ff19a44ea3e919094f29065e46796b`. GitHub accepted the merge with expected-head protection and created main commit `c7dc2dd3d957f0b2d4b9e38f9e5a6839ca1b0234`. The PR changed only `docs/PROJECT_STATUS.md` (seven added lines); no runtime, database, workflow, security policy or deployment behavior changed.
- Exact-head push CI #452 (run `45535910132`) and PR CI #453 (run `45542827873`) both passed on the same PR head `f0439410f90f742c9ffd3cabdc594609c36d358a`. Both jobs completed all 31 workflow steps; the Python suite passed 106 tests; Maven common passed 5, bootstrap passed 49 (including 21 application integration tests), and migrator passed 2, with zero failures, errors or skips and `BUILD SUCCESS`.
- Post-merge main CI #454 (run `45551971714`, job `138995005200`) passed on the exact merge SHA `c7dc2dd3d957f0b2d4b9e38f9e5a6839ca1b0234`. All 31 workflow steps succeeded. Logs confirm `GITHUB_TOKEN` Contents: read, checkout `persist-credentials: false`, 106 Python tests, Maven common 5/bootstrap 49/migrator 2 with zero failures, errors or skips, and `BUILD SUCCESS`. PostgreSQL 17.12 integration passed; the API artifact excluded Flyway/migration resources/credentials, the standalone migrator retained Flyway and versioned migrations, Flyway applied six migrations through V7 and a second invocation reported the schema up to date. Runtime-credentials-only verification completed successfully.
- The main ref was fetched after #454 completed and matched the exact merge SHA. No current Actions run is pending or failing; the previously documented verifier/fixture failures are historical and have corrective commits with subsequent green CI evidence.

### Sugar Industry — exact-precision weighment foundation
- Pull request [#69](https://github.com/shivugitec-source/project-axiom/pull/69) was merged on 2026-11-27. Exact PR head: `85f4eb7c60648712e68eb9a30515cf68fc2a8483`; base main: `c4fe85a926cc212995e86bc855313d5440232d49`; merge commit: `765a6f875bee0e0a2b12bbdbf44661e9eae5ce9a`.
- The delivered scope is an immutable `Weighment` value object using `BigDecimal` kilograms. It calculates net weight exactly and rejects null/negative readings and tare greater than gross; zero net is allowed. Five focused tests cover decimal precision and these boundaries.
- Exact-head push CI #472 (run `46013421006`) and PR CI #473 (run `46013438170`) both passed on the same PR head `85f4eb7c60648712e68eb9a30515cf68fc2a8483`. Each completed all 31 workflow steps. Maven reported BUILD SUCCESS: common 5 tests, business 5, bootstrap 51 and migrator 2, with zero failures, errors or skips.
- Post-merge main CI #474 (run `46015209543`) passed on exact merge SHA `765a6f875bee0e0a2b12bbdbf44661e9eae5ce9a`; all 31 workflow steps succeeded and the same Maven suites completed with zero failures, errors or skips.
- Historical exact-head push runs #470 (`0f7907ed1c33cae7601ad14b46577508bb1de081`) and #471 (`3c74c8283dbd04638d1c37d612c434029125329c`) failed while compiling `WeighmentTest` because the `axiom-business` module did not yet declare JUnit test dependencies. The correction added `spring-boot-starter-test` with test scope; the test assertions were retained. The corrected exact head passed #472 and #473.
- This increment does not add an HTTP API, persistence, migration, procurement workflow, price, payment, recovery, quality, regulated weighbridge behavior or settlement semantics. Those remain outside the implemented scope pending explicit business requirements.



### Control Center — read-only engineering dashboard
- Pull request [#70](https://github.com/shivugitec-source/project-axiom/pull/70), `feat(control-center): add live Axiom engineering dashboard`, was merged on 2026-11-27. Exact PR head: `f933df5f581e825c13dccd414306375a3c062bda`; base main: `765a6f875bee0e0a2b12bbdbf44661e9eae5ce9a`; merge commit: `dcc666743074b2c6cbd14c3e149da1a2dcccf853`.
- The dashboard is a static, read-only site source under `control-center/`. It reads public repository metadata, recent commits, open PRs and GitHub Actions runs from the public GitHub API. It includes architecture, evidence-linked feature status and a roadmap; it contains no GitHub token or production credential. This merge does not deploy the site or create production infrastructure.
- Exact-head push CI #486 (run `46027033650`) and PR CI #487 (run `46027042378`) both passed on the same final PR head `f933df5f581e825c13dccd414306375a3c062bda`. Both logs report 113 Python regression tests passed and Maven `BUILD SUCCESS`; the Control Center read-only/no-credentials and escaped-GitHub-data tests passed.
- Post-merge main CI #488 (run `46034474480`) passed on the exact merge SHA `dcc666743074b2c6cbd14c3e149da1a2dcccf853`. All reported job steps succeeded. The Python suite passed 113 tests; Maven common passed 5, business passed 5, bootstrap passed 51 and migrator passed 2, all with zero failures, errors or skips and `BUILD SUCCESS`. PostgreSQL 17.12 integration passed; Flyway validated eight migrations and reported the schema up to date; API/migrator packaged-artifact separation and runtime-credentials-only verification completed successfully.
- Historical dashboard CI #482/#483 failed on SHA `86be1fcbbdf37d939faab9f3d9ca2cfa07615352`, and #484/#485 failed on SHA `fb40b358c08d94afefab3babf2c42227a5d9c2cd`. Both failures were test-assertion defects in `backend/tests/test_control_center_assets.py`: the tests expected a literal API URL rather than the fixed-constant template and expected `esc(run.head_sha)` rather than the escaped shortened SHA. Corrective commit `f933df5f581e825c13dccd414306375a3c062bda` aligned the assertions with the actual fixed repository URL composition and shortened-SHA rendering without weakening the read-only, credential-absence or escaping checks. Exact-head runs #486 and #487 then passed.
- No ADR was added: the dashboard does not change backend architecture, authorization, database roles, schema, migrations, RLS, production credentials or deployment behavior.


### Sugar Industry — cane delivery weighment domain record (merged)
- PR [#72](https://github.com/shivugitec-source/project-axiom/pull/72) merged as `009151bcc90b2a94819501bb9d06aafe8c383d2c`; exact-head push CI #498 and PR CI #499 passed.
- Added immutable `CaneDeliveryWeighment` domain record associating tenant, mill organization, supplier party, weighbridge, vehicle registration, exact `Weighment` and capture timestamp.
- Added focused tests for complete records, required identity/context, vehicle registration and preservation of the weighment/time values.
- This was a domain-only increment: no database schema, migration, API, scale integration, acceptance decision, quality policy, payable quantity or settlement behavior was included. Persistence and local-profile API work was delivered separately in PR #75.


### Control Center dashboard refresh and browser validation
- PR [#73](https://github.com/shivugitec-source/project-axiom/pull/73) was merged to main as `7a7672f8cb6e0bd6ec55299bc3e9404d1af6d195`. Backend CI #503 passed all 31 job steps on the exact PR head.
- The PR updated feature status for the supplier-linked cane delivery record and the roadmap. The Render static site is live at https://axiom-control-center.onrender.com.
- Post-merge source review found that the auto-refresh statement had been appended with literal escaped newline sequences. Backend CI did not parse browser JavaScript, so its green result did not detect this client-side defect.
- Corrective PR [#74](https://github.com/shivugitec-source/project-axiom/pull/74) merged as `504d5617b872c50e3d86f472106421c58d7deeba`. Exact-head push CI #509 and PR CI #510 passed, including `node --check control-center/app.js`; post-merge main CI #511 passed. The source is corrected in main.
- Render did not emit an automatic deployment event for the subsequent main pushes, despite the service reporting `autoDeploy=yes`. After PR #77, a manual deployment was triggered and Render confirmed it live: deployment `dep-dc6du4h5efls738htc70`, source commit `6d06eb246d2413d34b751f1c2d9cf635ce33d05f`, URL https://axiom-control-center.onrender.com. The deployed source includes the valid JavaScript auto-refresh fix and updated sugar-delivery feature/roadmap status.


### Sugar Industry — tenant-scoped weighbridge and cane delivery persistence/API (merged)
- PR [#75](https://github.com/shivugitec-source/project-axiom/pull/75) merged as `958433d0af74e35b1592aa435464d3d4ed2f317e`; exact PR head `4b61fb43f7a214dc467a3fba2bb575a471950df6`. Exact-head push CI #530 and PR CI #531 passed; post-merge main CI #532 passed.
- Adds Flyway V8 with tenant-owned `weighbridge` and `cane_delivery_weighment` tables, composite same-tenant/same-mill foreign keys, exact unconstrained PostgreSQL NUMERIC weight columns, nonnegative/tare boundary checks and runtime-role-only RLS policies.
- Adds explicit `axiom_app` DML grants and tenant permission catalogue entries for weighbridge and cane-delivery read/manage operations.
- Adds JDBC services that establish transaction-local tenant context and validate active mill, supplier party with SUPPLIER role, and active weighbridge assigned to the selected mill before recording a weighment.
- Adds local-profile-only REST endpoints for weighbridge master data and cane delivery registration/listing. Production API exposure remains deferred; existing organization and party controllers are also local-profile-only.
- Adds PostgreSQL integration coverage for exact decimal persistence, tenant isolation, RLS and cross-tenant/reference rejection; extends the schema/RLS inventory assertions.
- Explicitly excludes scale hardware/calibration, delivery ticket lifecycle, acceptance, quality/recovery, pricing, payable quantity, procurement settlement and farmer payment.
- The persisted delivery API is delivered for the local profile only. OIDC permission behavior was validated separately in PR #76. Production profile exposure remains deferred.


### Sugar delivery API — OIDC permission integration coverage (merged)
- PR [#76](https://github.com/shivugitec-source/project-axiom/pull/76) merged as `8eb5b400db84b9260ce3753a072831b1dbe83c39`; exact PR head `355dccf86a1b034037352852964ae79e44178fdf`. PR CI #533 passed all 33 job steps.
- Extends the existing non-bypass OIDC HTTP integration suite to cover `weighbridge:read/manage` and `cane-delivery:read/manage` permissions.
- Verifies authorized read access, authorized weighbridge and cane-delivery writes, read-vs-manage denial, missing membership denial and missing tenant-context denial.
- This validates the permission boundary while controllers remain local-profile-only. Production profile exposure and external identity-provider onboarding remain explicitly deferred.
- Read/manage permissions, membership and tenant-context denial paths now have PostgreSQL-backed OIDC HTTP coverage. Controllers remain local-profile-only; production profile exposure and identity-provider onboarding are not delivered.

### Sugar Industry — append-only persisted delivery weighments
- Added an additive Flyway migration that removes UPDATE and DELETE privileges from axiom_app on axiom.cane_delivery_weighment; runtime SELECT and INSERT remain available.
- Added PostgreSQL integration coverage for the exact runtime privilege boundary and for rejected direct UPDATE/DELETE attempts, confirming the original captured record remains unchanged.
- This enforces the existing immutable weighment-record scope. No correction, reversal, acceptance, ticket-identity, pricing, quality, recovery, settlement or payment policy is introduced.


### Control Center — unavailable branch-protection API regression (merged)
- PR [#114](https://github.com/shivugitec-source/project-axiom/pull/114) merged on 2026-12-02 as `667e681344685723c14aabd84529488fdf991430`. Exact tested PR head: `c5de3f6232a93839927dfcee870fb956a0d771e1`.
- Added a regression assertion proving a failed GitHub `branches/main` API request is rendered as `Unavailable`, never as the affirmative `Not protected` state. No production UI code, repository settings, credentials or infrastructure changed.
- Historical exact-head runs #756 (push, run `46896399842`) and #757 (PR, run `46896408604`) both passed on the corrective SHA. The preceding test commit `a2cb4ae28ed5693bb4c780828cba9a0d3fa8ce1d` had failed both gates because its regular expression required whitespace after `if`, while the valid production JavaScript used `if(mainBranch.status...`. Corrective commit `c5de3f6232a93839927dfcee870fb956a0d771e1` replaced that brittle regex with assertions for the fulfilled response, unavailable fallback and displayed error; no production behavior or assertion was weakened.
- Post-merge main Backend CI #758 (run `46914229237`, job `143577632853`) passed on the exact merge SHA `667e681344685723c14aabd84529488fdf991430`. All 33 reported steps succeeded, including Java 21, PostgreSQL 17.12, immutable Flyway verification, modular-monolith boundaries, isolated migrator artifact execution, idempotency and runtime-credentials-only backend verification.



### Control Center — PR #115 merge and post-merge Backend CI
- Documentation closeout PR [#115](https://github.com/shivugitec-source/project-axiom/pull/115) was merged on 2026-12-02 as `9e127c71c134338e7589d62f5389f57b3e4a8778`. Its exact tested head was `8cc2fc5b793c84951f9ae1bacfde8edd611bb4c5`; the PR recorded PR #114's corrective and merge validation evidence in this status file.
- Exact-head push Backend CI run `46917814797` and PR Backend CI run `46917841404` both passed on `8cc2fc5b793c84951f9ae1bacfde8edd611bb4c5`.
- Post-merge main Backend CI run `46928237523` passed on the exact merge SHA `9e127c71c134338e7589d62f5389f57b3e4a8778`. The single build job completed all 33 reported steps successfully, including immutable migration verification, modular-monolith dependency checks, Java 21 setup, PostgreSQL role-membership fixture, isolated migrator artifact verification, Flyway execution/idempotency and runtime-credentials-only backend verification.


### Control Center — repository ruleset inventory, runtime tests and public API polling budget (2026-12-03)
- PR [#117](https://github.com/shivugitec-source/project-axiom/pull/117) added a read-only repository-ruleset inventory, distinct from classic main-branch protection. API-derived ruleset fields are HTML-escaped, and the UI explicitly does not claim that repository-wide inventory proves applicability to main. Exact PR head `a1a97aa38c24ec454d7fb06f752d6f98ad442336`; push CI run `46955931758` and PR CI run `46955946799` passed. Merge SHA: `18957e77bc368608f3e68735fe7e9f84ab96c72b`; post-merge main runs `46972819831` and `46973080094` passed.
- PR [#118](https://github.com/shivugitec-source/project-axiom/pull/118) hardened the ruleset renderer against null/non-object entries, non-string name/target/enforcement fields and non-array rule collections. Malformed payloads render as `Unavailable`, not as a partial or misleading inventory. Exact PR head `f37cdaa9ecf781ebccbbb3774eee49f3575163b0`; push CI `46973093726` and PR CI `46973129409` passed. Merge SHA: `e3cee957b4c1f227f8e5178231f5e5423d58e92f`; post-merge main runs `46973386255` and `46973568563` passed.
- PR [#119](https://github.com/shivugitec-source/project-axiom/pull/119) added five executable Node.js runtime tests for ruleset escaping, malformed entries/fields, rejected and non-array API responses, and the distinction between an empty successful inventory and an unavailable response. Backend CI now runs `node --test control-center/tests/*.test.cjs` in addition to `node --check`. Exact PR head `a2d785f9a45c32b36da6856ced9c7db9a1b96500`; push CI `46973610343` and PR CI `46973649127` passed with 146 Python tests, five Node tests and Maven BUILD SUCCESS. Merge SHA: `87be572bef5099256606d7fbab37c8d1109dc0bb`; post-merge main runs `46973895778` and `46974060181` passed.
- PR [#120](https://github.com/shivugitec-source/project-axiom/pull/120) reduced automatic public GitHub REST polling from seven requests every five minutes (84/hour per browser IP) to seven every fifteen minutes (28/hour), leaving headroom under GitHub's documented 60/hour unauthenticated primary limit. It adds a regression test that derives the interval and endpoint count from source. Exact PR head `85cc20e5015d82ee085697f3cef7ff6f0c0a3d5d`; push CI `46974146623` and PR CI `46974180840` passed with 147 Python tests, five Node tests and Maven BUILD SUCCESS. Merge SHA: `01dd853d1d0b68a378f75c5feaef6dd6fcbf47a2`; post-merge main CI `46974445340` passed all reported steps, 147 Python tests, five Node tests and Maven BUILD SUCCESS.
- Historical test-only failures were corrected without weakening assertions: PR #117's initial regex expected whitespace that valid JavaScript did not contain; PR #120's three intermediate commits used over-escaped Python regexes for the timer and request-count assertions. The final exact heads above passed both push and PR CI.
- These Control Center increments changed no backend authorization, tenant/RLS policy, database schema, Flyway migration, repository settings, credentials, deployment or infrastructure. Sugar lifecycle scope remains unchanged: ticket identity, duplicate policy, corrections, acceptance, quality, recovery and settlement still require validated mill operating rules.
