package io.projectaxiom.bootstrap.sugar;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import io.projectaxiom.organization.Organization;
import io.projectaxiom.organization.OrganizationService;
import io.projectaxiom.organization.Tenant;
import io.projectaxiom.party.Party;
import io.projectaxiom.party.PartyRole;
import io.projectaxiom.party.PartyService;
import io.projectaxiom.party.PartyType;
import io.projectaxiom.sugar.Weighbridge;
import io.projectaxiom.sugar.WeighbridgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.postgresql.util.PSQLException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("local")
class CaneDeliveryDatabaseConstraintIntegrationTest {
    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private PartyService partyService;

    @Autowired
    private WeighbridgeService weighbridgeService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void databaseRejectsInvalidCapturedWeightAndBlankRegistrationEvenWhenServiceIsBypassed() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_DB_CHECK_" + suffix, "Database Constraint Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_DB_CHECK_" + suffix, "Database Constraint Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Database Constraint Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_DB_CHECK_" + suffix, "Database Constraint Weighbridge");

        assertRejectedInsert(tenant.id(), mill.id(), supplier.id(), weighbridge.id(),
                "KA-23-DB-0001", new BigDecimal("-1"), BigDecimal.ZERO,
                "ck_cane_delivery_gross_nonnegative");
        assertRejectedInsert(tenant.id(), mill.id(), supplier.id(), weighbridge.id(),
                "KA-23-DB-0004", new BigDecimal("100"), new BigDecimal("-1"),
                "ck_cane_delivery_tare_nonnegative");
        assertRejectedInsert(tenant.id(), mill.id(), supplier.id(), weighbridge.id(),
                "KA-23-DB-0002", new BigDecimal("100"), new BigDecimal("101"),
                "ck_cane_delivery_tare_not_above_gross");
        assertRejectedInsert(tenant.id(), mill.id(), supplier.id(), weighbridge.id(),
                "   ", new BigDecimal("100"), new BigDecimal("10"),
                "ck_cane_delivery_vehicle_nonblank");
    }

    private void assertRejectedInsert(
            UUID tenantId,
            UUID millId,
            UUID supplierId,
            UUID weighbridgeId,
            String registration,
            BigDecimal gross,
            BigDecimal tare,
            String expectedConstraint) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> transaction.execute(status -> {
            jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                    String.class, tenantId.toString());
            return jdbc.update("""
                    INSERT INTO axiom.cane_delivery_weighment (
                        id, tenant_id, mill_organization_id, supplier_party_id,
                        weighbridge_id, vehicle_registration, gross_kilograms,
                        tare_kilograms, weighed_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), tenantId, millId, supplierId, weighbridgeId,
                    registration, gross, tare, Timestamp.from(Instant.parse("2026-12-02T00:00:00Z")));
        })).satisfies(failure -> {
            Throwable cause = failure;
            while (cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            assertThat(cause).isInstanceOf(PSQLException.class);
            PSQLException postgresFailure = (PSQLException) cause;
            assertThat(postgresFailure.getSQLState()).isEqualTo("23514");
            assertThat(postgresFailure.getServerErrorMessage()).isNotNull();
            assertThat(postgresFailure.getServerErrorMessage().getConstraint()).isEqualTo(expectedConstraint);
        });
    }
}
