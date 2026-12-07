package io.projectaxiom.bootstrap.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.projectaxiom.organization.Organization;
import io.projectaxiom.party.Party;
import io.projectaxiom.party.PartyRole;
import io.projectaxiom.party.PartyService;
import io.projectaxiom.party.PartyType;
import io.projectaxiom.sugar.WeighbridgeService;

import io.projectaxiom.common.TenantContext;
import io.projectaxiom.identity.IdentityService;
import io.projectaxiom.identity.IdentityUser;
import io.projectaxiom.organization.OrganizationService;
import io.projectaxiom.organization.Tenant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "AXIOM_OIDC_ISSUER_URI=https://identity.example.test/issuer",
        "AXIOM_OIDC_AUDIENCE=axiom-api"
})
@Import(OidcTenantAuthorizationHttpIntegrationTest.TestSecurityConfiguration.class)
class OidcTenantAuthorizationHttpIntegrationTest {
    private static final String ISSUER = "https://identity.example.test/issuer";
    private static final String AUDIENCE = "axiom-api";
    private static final String SUBJECT = "http-authorization-test-subject";
    private static final String TOKEN = "project-axiom-http-test-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PartyService partyService;

    @Autowired
    private WeighbridgeService weighbridgeService;

    @Autowired
    private TenantPermissionAuthorization permissionAuthorization;

    @Test
    void httpRequestsRequireValidatedIdentityMembershipTenantContextAndPermission() throws Exception {
        assertThat(permissionAuthorization.isLocalDevelopmentBypass()).isFalse();
        Boolean membershipRls = jdbcTemplate.queryForObject(
                "SELECT relrowsecurity AND relforcerowsecurity FROM pg_class WHERE oid = 'axiom.tenant_membership'::regclass",
                Boolean.class);
        Boolean rolePermissionRls = jdbcTemplate.queryForObject(
                "SELECT relrowsecurity AND relforcerowsecurity FROM pg_class WHERE oid = 'axiom.role_permission'::regclass",
                Boolean.class);
        assertThat(membershipRls).isTrue();
        assertThat(rolePermissionRls).isTrue();

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Tenant readTenant = organizationService.createTenant("HTTP_READ_" + suffix, "HTTP Read Tenant");
        Tenant manageOnlyTenant = organizationService.createTenant("HTTP_MANAGE_" + suffix, "HTTP Manage Tenant");
        Tenant noMembershipTenant = organizationService.createTenant("HTTP_NONE_" + suffix, "HTTP No Membership Tenant");

        IdentityUser identity = identityService.registerIdentity(ISSUER, SUBJECT);
        identityService.createRole(readTenant.id(), "PARTY_READER", "Party Reader",
                "Can read parties", Set.of("party:read"));
        identityService.createMembership(readTenant.id(), identity.id(), Set.of("PARTY_READER"));
        identityService.createRole(manageOnlyTenant.id(), "PARTY_MANAGER", "Party Manager",
                "Can manage parties", Set.of("party:manage"));
        identityService.createMembership(manageOnlyTenant.id(), identity.id(), Set.of("PARTY_MANAGER"));

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/parties", readTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, readTenant.id().toString()))
                .andExpect(status().isOk());
        assertThat(TenantContext.currentTenantId()).isNull();

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/parties", manageOnlyTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageOnlyTenant.id().toString()))
                .andExpect(status().isForbidden());
        assertThat(TenantContext.currentTenantId()).isNull();

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/parties", noMembershipTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, noMembershipTenant.id().toString()))
                .andExpect(status().isForbidden());
        assertThat(TenantContext.currentTenantId()).isNull();

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/parties", readTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden());
        assertThat(TenantContext.currentTenantId()).isNull();

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/parties", readTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageOnlyTenant.id().toString()))
                .andExpect(status().isForbidden());
        assertThat(TenantContext.currentTenantId()).isNull();

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/parties", readTenant.id())
                        .header(TenantContextFilter.TENANT_HEADER, readTenant.id().toString()))
                .andExpect(status().isUnauthorized());
        assertThat(TenantContext.currentTenantId()).isNull();
    }

    @Test
    void sugarEndpointsEnforceTenantScopedReadAndManagePermissions() throws Exception {
        assertThat(permissionAuthorization.isLocalDevelopmentBypass()).isFalse();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Tenant readTenant = organizationService.createTenant("SUGAR_READ_" + suffix, "Sugar Read Tenant");
        Tenant manageTenant = organizationService.createTenant("SUGAR_MGMT_" + suffix, "Sugar Manage Tenant");
        Tenant noMembershipTenant = organizationService.createTenant("SUGAR_NONE_" + suffix, "Sugar No Membership Tenant");

        IdentityUser identity = identityService.registerIdentity(ISSUER, SUBJECT);
        identityService.createRole(readTenant.id(), "SUGAR_READER", "Sugar Reader",
                "Read sugar delivery records", Set.of("weighbridge:read", "cane-delivery:read"));
        identityService.createMembership(readTenant.id(), identity.id(), Set.of("SUGAR_READER"));
        identityService.createRole(manageTenant.id(), "SUGAR_MANAGER", "Sugar Manager",
                "Manage sugar delivery records", Set.of("weighbridge:manage", "cane-delivery:manage"));
        identityService.createMembership(manageTenant.id(), identity.id(), Set.of("SUGAR_MANAGER"));

        Organization readMill = organizationService.createOrganization(
                readTenant.id(), null, "MILL_READ_" + suffix, "Read Mill", "LEGAL_ENTITY");
        Organization manageMill = organizationService.createOrganization(
                manageTenant.id(), null, "MILL_MGMT_" + suffix, "Manage Mill", "LEGAL_ENTITY");
        Party manageSupplier = partyService.createParty(
                manageTenant.id(), PartyType.ORGANIZATION, "Manage Supplier", Set.of(PartyRole.SUPPLIER));
        var readWeighbridge = weighbridgeService.create(
                readTenant.id(), readMill.id(), "WB_READ_" + suffix, "Read Mill Weighbridge");
        var manageWeighbridge = weighbridgeService.create(
                manageTenant.id(), manageMill.id(), "WB_MGMT_" + suffix, "Manage Mill Weighbridge");

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/weighbridges", readTenant.id())
                        .param("organizationId", readMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, readTenant.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(readWeighbridge.id().toString()));
        mockMvc.perform(get("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", readTenant.id())
                        .param("millOrganizationId", readMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, readTenant.id().toString()))
                .andExpect(status().isOk());

        // The bounded history route must enforce the same tenant-scoped read permission.
        mockMvc.perform(get("/api/v1/tenants/{tenantId}/sugar/cane-deliveries/page", readTenant.id())
                        .param("millOrganizationId", readMill.id().toString())
                        .param("page", "0")
                        .param("size", "25")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, readTenant.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(25));

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/sugar/cane-deliveries/page", manageTenant.id())
                        .param("millOrganizationId", manageMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageTenant.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/sugar/cane-deliveries/page", noMembershipTenant.id())
                        .param("millOrganizationId", readMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, noMembershipTenant.id().toString()))
                .andExpect(status().isForbidden());
        assertThat(TenantContext.currentTenantId()).isNull();

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/weighbridges", manageTenant.id())
                        .param("organizationId", manageMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageTenant.id().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", manageTenant.id())
                        .param("millOrganizationId", manageMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageTenant.id().toString()))
                .andExpect(status().isForbidden());

        String weighbridgeRequest = """
                {"organizationId":"%s","code":"WB_API_%s","name":"API-created weighbridge"}
                """.formatted(readMill.id(), suffix);
        mockMvc.perform(post("/api/v1/tenants/{tenantId}/weighbridges", readTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, readTenant.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(weighbridgeRequest))
                .andExpect(status().isForbidden());

        String manageWeighbridgeRequest = """
                {"organizationId":"%s","code":"WB_API_%s","name":"API-created weighbridge"}
                """.formatted(manageMill.id(), suffix);
        mockMvc.perform(post("/api/v1/tenants/{tenantId}/weighbridges", manageTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageTenant.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(manageWeighbridgeRequest))
                .andExpect(status().isCreated());

        String deliveryRequest = """
                {
                  "millOrganizationId":"%s",
                  "supplierPartyId":"%s",
                  "weighbridgeId":"%s",
                  "vehicleRegistration":"KA-23-AB-1234",
                  "grossKilograms":12500.125,
                  "tareKilograms":3500.125,
                  "weighedAt":"2026-11-30T01:00:00Z"
                }
                """.formatted(manageMill.id(), manageSupplier.id(), manageWeighbridge.id());
        mockMvc.perform(post("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", manageTenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, manageTenant.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deliveryRequest))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/weighbridges", noMembershipTenant.id())
                        .param("organizationId", readMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, noMembershipTenant.id().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/{tenantId}/weighbridges", readTenant.id())
                        .param("organizationId", readMill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden());

        assertThat(TenantContext.currentTenantId()).isNull();
    }

    @Test
    void invalidCaneDeliveryMeasurementsAreRejectedAtHttpBoundary() throws Exception {
        assertThat(permissionAuthorization.isLocalDevelopmentBypass()).isFalse();
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Tenant tenant = organizationService.createTenant("SUGAR_INVALID_" + suffix, "Sugar Invalid Input Tenant");

        IdentityUser identity = identityService.registerIdentity(ISSUER, SUBJECT);
        String roleCode = "SUGAR_VALIDATOR_" + suffix;
        identityService.createRole(tenant.id(), roleCode, "Sugar Validator",
                "Validate cane delivery request boundaries", Set.of("cane-delivery:read", "cane-delivery:manage"));
        identityService.createMembership(tenant.id(), identity.id(), Set.of(roleCode));

        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_INVALID_" + suffix, "Validation Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Validation Supplier", Set.of(PartyRole.SUPPLIER));
        var weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_INVALID_" + suffix, "Validation Mill Weighbridge");

        String requestTemplate = """
                {
                  "millOrganizationId":"%s",
                  "supplierPartyId":"%s",
                  "weighbridgeId":"%s",
                  "vehicleRegistration":"KA-23-AB-1234",
                  "grossKilograms":%s,
                  "tareKilograms":%s%s
                }
                """;
        String timestampField = ",\n                  \"weighedAt\":\"2026-11-30T01:00:00Z\"";

        String negativeGross = requestTemplate.formatted(
                mill.id(), supplier.id(), weighbridge.id(), "-0.001", "0.0", timestampField);
        mockMvc.perform(post("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", tenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, tenant.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(negativeGross))
                .andExpect(status().isBadRequest());

        String tareExceedsGross = requestTemplate.formatted(
                mill.id(), supplier.id(), weighbridge.id(), "1000.0", "1000.001", timestampField);
        mockMvc.perform(post("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", tenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, tenant.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tareExceedsGross))
                .andExpect(status().isBadRequest());

        String missingTimestamp = requestTemplate.formatted(
                mill.id(), supplier.id(), weighbridge.id(), "1000.0", "500.0", "");
        mockMvc.perform(post("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", tenant.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, tenant.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingTimestamp))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/tenants/{tenantId}/sugar/cane-deliveries", tenant.id())
                        .param("millOrganizationId", mill.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(TenantContextFilter.TENANT_HEADER, tenant.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        assertThat(TenantContext.currentTenantId()).isNull();
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class TestSecurityConfiguration {
        @Bean("axiomJwtDecoder")
        public JwtDecoder testJwtDecoder() {
            return token -> {
                if (!TOKEN.equals(token)) {
                    throw new BadJwtException("Unexpected test bearer token");
                }
                Instant now = Instant.now();
                return Jwt.withTokenValue(token)
                        .header("alg", "RS256")
                        .issuer(ISSUER)
                        .subject(SUBJECT)
                        .audience(List.of(AUDIENCE))
                        .issuedAt(now.minusSeconds(1))
                        .expiresAt(now.plusSeconds(300))
                        .build();
            };
        }
    }
}
