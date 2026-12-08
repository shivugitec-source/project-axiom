package io.projectaxiom.bootstrap.sugar;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import io.projectaxiom.organization.Organization;
import io.projectaxiom.organization.OrganizationService;
import io.projectaxiom.organization.Tenant;
import io.projectaxiom.party.Party;
import io.projectaxiom.party.PartyRole;
import io.projectaxiom.party.PartyService;
import io.projectaxiom.party.PartyType;
import io.projectaxiom.sugar.CaneDeliveryWeighment;
import io.projectaxiom.sugar.CaneDeliveryWeighmentService;
import io.projectaxiom.sugar.Weighbridge;
import io.projectaxiom.sugar.WeighbridgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("local")
class CaneDeliveryPersistenceIntegrationTest {
    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private PartyService partyService;

    @Autowired
    private WeighbridgeService weighbridgeService;

    @Autowired
    private CaneDeliveryWeighmentService deliveryService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void deliveryIsPersistedWithExactWeightsAndTenantConsistentReferences() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenantA = organizationService.createTenant("CANE_A_" + suffix, "Cane Tenant A");
        Tenant tenantB = organizationService.createTenant("CANE_B_" + suffix, "Cane Tenant B");
        Organization millA = organizationService.createOrganization(
                tenantA.id(), null, "MILL_" + suffix, "Mill A", "LEGAL_ENTITY");
        Organization millB = organizationService.createOrganization(
                tenantB.id(), null, "MILL_" + suffix, "Mill B", "LEGAL_ENTITY");
        Party supplierA = partyService.createParty(
                tenantA.id(), PartyType.ORGANIZATION, "Supplier A", Set.of(PartyRole.SUPPLIER));
        Party customerA = partyService.createParty(
                tenantA.id(), PartyType.ORGANIZATION, "Customer A", Set.of(PartyRole.CUSTOMER));
        Party supplierB = partyService.createParty(
                tenantB.id(), PartyType.ORGANIZATION, "Supplier B", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridgeA = weighbridgeService.create(
                tenantA.id(), millA.id(), "WB_" + suffix, "Mill A weighbridge");

        Instant weighedAt = Instant.parse("2026-11-30T01:00:00Z");
        CaneDeliveryWeighment delivery = deliveryService.register(
                tenantA.id(), millA.id(), supplierA.id(), weighbridgeA.id(), "KA-23-AB-1234",
                new BigDecimal("12500.125"), new BigDecimal("3500.125"), weighedAt);

        assertThat(delivery.weighment().netKilograms()).isEqualByComparingTo("9000.000");
        assertThat(delivery.weighedAt()).isEqualTo(weighedAt);
        assertThat(delivery.vehicleRegistration()).isEqualTo("KA-23-AB-1234");
        assertThat(deliveryService.listForMill(tenantA.id(), millA.id()))
                .extracting(CaneDeliveryWeighment::id).containsExactly(delivery.id());
        assertThat(deliveryService.listForMill(tenantB.id(), millB.id())).isEmpty();

        assertThatThrownBy(() -> deliveryService.register(
                tenantA.id(), millA.id(), customerA.id(), weighbridgeA.id(), "KA-23-AB-1234",
                new BigDecimal("1000"), new BigDecimal("100"), weighedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supplier party");
        assertThatThrownBy(() -> deliveryService.register(
                tenantA.id(), millA.id(), supplierB.id(), weighbridgeA.id(), "KA-23-AB-1234",
                new BigDecimal("1000"), new BigDecimal("100"), weighedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supplier party");
        assertThatThrownBy(() -> deliveryService.register(
                tenantB.id(), millB.id(), supplierB.id(), weighbridgeA.id(), "KA-23-AB-1234",
                new BigDecimal("1000"), new BigDecimal("100"), weighedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weighbridge");
    }

    @Test
    void rejectsDuplicateWeighbridgeCodeAtDatabaseConflictBoundary() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_DUP_WB_" + suffix, "Duplicate Weighbridge Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_DUP_WB_" + suffix, "Duplicate Weighbridge Mill", "LEGAL_ENTITY");

        Weighbridge created = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_DUP_" + suffix, "Original weighbridge");
        assertThat(created.code()).isEqualTo("WB_DUP_" + suffix);

        assertThatThrownBy(() -> weighbridgeService.create(
                tenant.id(), mill.id(), "WB_DUP_" + suffix, "Duplicate weighbridge"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Weighbridge code already exists in this tenant");

        assertThat(weighbridgeService.list(tenant.id(), mill.id()))
                .extracting(Weighbridge::id).containsExactly(created.id());
    }

    @Test
    void rejectsWeighbridgeAssignedToDifferentMillWithinSameTenant() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_MILL_" + suffix, "Cane Mill Tenant");
        Organization registeredMill = organizationService.createOrganization(
                tenant.id(), null, "MILL_A_" + suffix, "Registered Mill", "LEGAL_ENTITY");
        Organization requestedMill = organizationService.createOrganization(
                tenant.id(), null, "MILL_B_" + suffix, "Different Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Mill Assignment Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), registeredMill.id(), "WB_MILL_" + suffix, "Registered Mill Weighbridge");

        assertThatThrownBy(() -> deliveryService.register(
                tenant.id(), requestedMill.id(), supplier.id(), weighbridge.id(), "KA-23-AB-1234",
                new BigDecimal("1000"), new BigDecimal("100"), Instant.parse("2026-11-30T01:00:00Z")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weighbridge");

        assertThat(deliveryService.listForMill(tenant.id(), registeredMill.id())).isEmpty();
        assertThat(deliveryService.listForMill(tenant.id(), requestedMill.id())).isEmpty();
    }

    @Test
    void tenantOwnedSugarTablesForceRowLevelSecurity() {
        for (String table : Set.of("weighbridge", "cane_delivery_weighment")) {
            Boolean forcedRls = jdbc.queryForObject("""
                    SELECT relrowsecurity AND relforcerowsecurity
                    FROM pg_class
                    WHERE oid = to_regclass(?)
                    """, Boolean.class, "axiom." + table);
            assertThat(forcedRls).as(table + " must enable and force RLS").isTrue();
            String policyRole = jdbc.queryForObject("""
                    SELECT roles::text
                    FROM pg_policies
                    WHERE schemaname = 'axiom' AND tablename = ?
                    """, String.class, table);
            assertThat(policyRole).contains("axiom_app");
        }
    }

    @Test
    void persistedDeliveryWeighmentsAreAppendOnlyForRuntimeRole() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_APPEND_" + suffix, "Append-only Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_" + suffix, "Append-only Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Append-only Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_APPEND_" + suffix, "Append-only Weighbridge");
        CaneDeliveryWeighment delivery = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-AB-1234",
                new BigDecimal("1200.125"), new BigDecimal("300.025"),
                Instant.parse("2026-11-30T01:00:00Z"));

        Boolean appendOnlyPrivileges = jdbc.queryForObject("""
                SELECT has_table_privilege(current_user, 'axiom.cane_delivery_weighment', 'SELECT')
                    AND has_table_privilege(current_user, 'axiom.cane_delivery_weighment', 'INSERT')
                    AND NOT has_table_privilege(current_user, 'axiom.cane_delivery_weighment', 'UPDATE')
                    AND NOT has_table_privilege(current_user, 'axiom.cane_delivery_weighment', 'DELETE')
                """, Boolean.class);
        assertThat(appendOnlyPrivileges)
                .as("runtime role may read and insert immutable delivery records, but cannot update or delete them")
                .isTrue();

        assertThatThrownBy(() -> jdbc.update("""
                UPDATE axiom.cane_delivery_weighment
                SET vehicle_registration = ?
                WHERE tenant_id = ? AND id = ?
                """, "KA-23-CD-5678", tenant.id(), delivery.id()))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("""
                DELETE FROM axiom.cane_delivery_weighment
                WHERE tenant_id = ? AND id = ?
                """, tenant.id(), delivery.id()))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);

        assertThat(deliveryService.listForMill(tenant.id(), mill.id()))
                .extracting(CaneDeliveryWeighment::id).containsExactly(delivery.id());
    }

    @Test
    void caneDeliveryRowLevelSecurityFiltersReadsAndRejectsCrossTenantWrites() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenantA = organizationService.createTenant("CANE_RLS_A_" + suffix, "RLS Tenant A");
        Tenant tenantB = organizationService.createTenant("CANE_RLS_B_" + suffix, "RLS Tenant B");
        Organization millA = organizationService.createOrganization(
                tenantA.id(), null, "MILL_RLS_A_" + suffix, "RLS Mill A", "LEGAL_ENTITY");
        Organization millB = organizationService.createOrganization(
                tenantB.id(), null, "MILL_RLS_B_" + suffix, "RLS Mill B", "LEGAL_ENTITY");
        Party supplierA = partyService.createParty(
                tenantA.id(), PartyType.ORGANIZATION, "RLS Supplier A", Set.of(PartyRole.SUPPLIER));
        Party supplierB = partyService.createParty(
                tenantB.id(), PartyType.ORGANIZATION, "RLS Supplier B", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridgeA = weighbridgeService.create(
                tenantA.id(), millA.id(), "WB_RLS_A_" + suffix, "RLS Weighbridge A");
        Weighbridge weighbridgeB = weighbridgeService.create(
                tenantB.id(), millB.id(), "WB_RLS_B_" + suffix, "RLS Weighbridge B");
        Instant weighedAt = Instant.parse("2026-11-30T01:00:00Z");

        CaneDeliveryWeighment deliveryA = deliveryService.register(
                tenantA.id(), millA.id(), supplierA.id(), weighbridgeA.id(), "KA-23-RL-0001",
                new BigDecimal("1000"), new BigDecimal("200"), weighedAt);
        CaneDeliveryWeighment deliveryB = deliveryService.register(
                tenantB.id(), millB.id(), supplierB.id(), weighbridgeB.id(), "KA-23-RL-0002",
                new BigDecimal("1200"), new BigDecimal("300"), weighedAt);

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        List<UUID> tenantAVisible = transaction.execute(status -> {
            assertThat(jdbc.queryForObject("SELECT current_user", String.class)).isEqualTo("axiom_app");
            jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                    String.class, tenantA.id().toString());
            return jdbc.query("SELECT id FROM axiom.cane_delivery_weighment WHERE id IN (?, ?)",
                    (rs, row) -> rs.getObject("id", UUID.class), deliveryA.id(), deliveryB.id());
        });
        assertThat(tenantAVisible).containsExactly(deliveryA.id());

        List<UUID> tenantBVisible = transaction.execute(status -> {
            jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                    String.class, tenantB.id().toString());
            return jdbc.query("SELECT id FROM axiom.cane_delivery_weighment WHERE id IN (?, ?)",
                    (rs, row) -> rs.getObject("id", UUID.class), deliveryA.id(), deliveryB.id());
        });
        assertThat(tenantBVisible).containsExactly(deliveryB.id());

        List<UUID> visibleWithoutTenant = transaction.execute(status -> {
            jdbc.queryForObject("SELECT set_config('axiom.tenant_id', '', true)", String.class);
            return jdbc.query("SELECT id FROM axiom.cane_delivery_weighment WHERE id IN (?, ?)",
                    (rs, row) -> rs.getObject("id", UUID.class), deliveryA.id(), deliveryB.id());
        });
        assertThat(visibleWithoutTenant).isEmpty();

        assertThatThrownBy(() -> transaction.execute(status -> {
            jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                    String.class, tenantA.id().toString());
            return jdbc.update("""
                    INSERT INTO axiom.cane_delivery_weighment (
                        id, tenant_id, mill_organization_id, supplier_party_id,
                        weighbridge_id, vehicle_registration, gross_kilograms,
                        tare_kilograms, weighed_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), tenantB.id(), millB.id(), supplierB.id(), weighbridgeB.id(),
                    "KA-23-RL-0003", new BigDecimal("900"), new BigDecimal("100"),
                    java.sql.Timestamp.from(weighedAt));
        })).isInstanceOf(org.springframework.dao.DataAccessException.class);

        List<UUID> tenantBVisibleAfterRejectedInsert = transaction.execute(status -> {
            jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                    String.class, tenantB.id().toString());
            return jdbc.query("SELECT id FROM axiom.cane_delivery_weighment WHERE id IN (?, ?)",
                    (rs, row) -> rs.getObject("id", UUID.class), deliveryA.id(), deliveryB.id());
        });
        assertThat(tenantBVisibleAfterRejectedInsert).containsExactly(deliveryB.id());
    }

    @Test
    void serviceLengthLimitsUsePostgresCharacterSemanticsForSupplementaryUnicode() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_UNICODE_" + suffix, "Unicode Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_UNICODE_" + suffix, "Unicode Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Unicode Supplier", Set.of(PartyRole.SUPPLIER));

        String supplementaryLetter = new String(Character.toChars(0x10400));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), supplementaryLetter.repeat(64), supplementaryLetter.repeat(160));
        assertThat(weighbridge.code().codePointCount(0, weighbridge.code().length())).isEqualTo(64);
        assertThat(weighbridge.name().codePointCount(0, weighbridge.name().length())).isEqualTo(160);

        assertThatThrownBy(() -> weighbridgeService.create(
                tenant.id(), mill.id(), supplementaryLetter.repeat(65), "Valid name"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("code");
        assertThatThrownBy(() -> weighbridgeService.create(
                tenant.id(), mill.id(), "WB_NAME_" + suffix, supplementaryLetter.repeat(161)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("name");

        String registration = supplementaryLetter.repeat(32);
        CaneDeliveryWeighment delivery = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), registration,
                new BigDecimal("100"), new BigDecimal("10"), Instant.parse("2026-12-01T01:00:00Z"));
        assertThat(delivery.vehicleRegistration().codePointCount(0, delivery.vehicleRegistration().length()))
                .isEqualTo(32);

        CaneDeliveryWeighment unicodePadded = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(),
                "\u2003KA-23-UN-0001\u2003", new BigDecimal("100"), new BigDecimal("10"),
                Instant.parse("2026-12-01T01:00:01Z"));
        assertThat(unicodePadded.vehicleRegistration()).isEqualTo("KA-23-UN-0001");

        assertThatThrownBy(() -> deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), supplementaryLetter.repeat(33),
                new BigDecimal("100"), new BigDecimal("10"), Instant.parse("2026-12-01T01:00:00Z")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Vehicle registration");
    }


    @Test
    void concurrentDuplicateWeighbridgeCreationAllowsOnlyOneInsert() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_RACE_WB_" + suffix, "Concurrent Weighbridge Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_RACE_WB_" + suffix, "Concurrent Weighbridge Mill", "LEGAL_ENTITY");
        String code = "WB_RACE_" + suffix;
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start concurrent weighbridge creation");
                }
                try {
                    weighbridgeService.create(tenant.id(), mill.id(), code, "Concurrent weighbridge one");
                    return true;
                } catch (IllegalArgumentException duplicate) {
                    if (!duplicate.getMessage().contains("Weighbridge code already exists in this tenant")) {
                        throw duplicate;
                    }
                    return false;
                }
            });
            Future<Boolean> second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start concurrent weighbridge creation");
                }
                try {
                    weighbridgeService.create(tenant.id(), mill.id(), code, "Concurrent weighbridge two");
                    return true;
                } catch (IllegalArgumentException duplicate) {
                    if (!duplicate.getMessage().contains("Weighbridge code already exists in this tenant")) {
                        throw duplicate;
                    }
                    return false;
                }
            });

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(weighbridgeService.list(tenant.id(), mill.id())).hasSize(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }


    @Test
    void listsMillDeliveriesNewestFirst() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_ORDER_" + suffix, "Delivery Ordering Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_ORDER_" + suffix, "Delivery Ordering Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Delivery Ordering Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_ORDER_" + suffix, "Delivery Ordering Weighbridge");

        Instant earlier = Instant.parse("2026-11-30T01:00:00Z");
        Instant later = Instant.parse("2026-11-30T02:00:00Z");
        CaneDeliveryWeighment olderDelivery = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-OD-0001",
                new BigDecimal("1000"), new BigDecimal("200"), earlier);
        CaneDeliveryWeighment newerDelivery = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-OD-0002",
                new BigDecimal("1200"), new BigDecimal("300"), later);

        assertThat(deliveryService.listForMill(tenant.id(), mill.id()))
                .extracting(CaneDeliveryWeighment::id)
                .containsExactly(newerDelivery.id(), olderDelivery.id());
    }


    @Test
    void listsDeliveriesWithEqualWeighingTimesInStableIdOrder() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_TIE_" + suffix, "Delivery Tie Ordering Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_TIE_" + suffix, "Delivery Tie Ordering Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Delivery Tie Ordering Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_TIE_" + suffix, "Delivery Tie Ordering Weighbridge");

        Instant sameTime = Instant.parse("2026-11-30T03:00:00Z");
        CaneDeliveryWeighment first = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-TI-0001",
                new BigDecimal("1000"), new BigDecimal("200"), sameTime);
        CaneDeliveryWeighment second = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-TI-0002",
                new BigDecimal("1100"), new BigDecimal("250"), sameTime);

        List<UUID> expected = java.util.stream.Stream.of(first.id(), second.id())
                .sorted(java.util.Comparator.comparing(UUID::toString))
                .toList();
        assertThat(deliveryService.listForMill(tenant.id(), mill.id()))
                .extracting(CaneDeliveryWeighment::id)
                .containsExactlyElementsOf(expected);
    }



    @Test
    void persistsAndListsAZeroNetWeighmentWithoutChangingCapturedGrossOrTare() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_ZERO_" + suffix, "Zero Net Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_ZERO_" + suffix, "Zero Net Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Zero Net Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_ZERO_" + suffix, "Zero Net Weighbridge");

        BigDecimal capturedWeight = new BigDecimal("1250.375");
        CaneDeliveryWeighment delivery = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-ZR-0001",
                capturedWeight, capturedWeight, Instant.parse("2026-12-01T04:00:00Z"));

        assertThat(delivery.weighment().grossKilograms()).isEqualByComparingTo(capturedWeight);
        assertThat(delivery.weighment().tareKilograms()).isEqualByComparingTo(capturedWeight);
        assertThat(delivery.weighment().netKilograms()).isEqualByComparingTo(BigDecimal.ZERO);

        CaneDeliveryWeighment persisted = deliveryService.listForMill(tenant.id(), mill.id()).getFirst();
        assertThat(persisted.id()).isEqualTo(delivery.id());
        assertThat(persisted.weighment().grossKilograms()).isEqualByComparingTo(capturedWeight);
        assertThat(persisted.weighment().tareKilograms()).isEqualByComparingTo(capturedWeight);
        assertThat(persisted.weighment().netKilograms()).isEqualByComparingTo(BigDecimal.ZERO);
    }

}
