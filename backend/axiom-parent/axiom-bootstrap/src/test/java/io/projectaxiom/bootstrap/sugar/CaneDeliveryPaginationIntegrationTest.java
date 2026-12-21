package io.projectaxiom.bootstrap.sugar;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.projectaxiom.organization.Organization;
import io.projectaxiom.organization.OrganizationService;
import io.projectaxiom.organization.Tenant;
import io.projectaxiom.party.Party;
import io.projectaxiom.party.PartyRole;
import io.projectaxiom.party.PartyService;
import io.projectaxiom.party.PartyType;
import io.projectaxiom.sugar.CaneDeliveryPage;
import io.projectaxiom.sugar.CaneDeliveryWeighment;
import io.projectaxiom.sugar.CaneDeliveryWeighmentService;
import io.projectaxiom.sugar.Weighbridge;
import io.projectaxiom.sugar.WeighbridgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("local")
class CaneDeliveryPaginationIntegrationTest {
    @Autowired private OrganizationService organizationService;
    @Autowired private PartyService partyService;
    @Autowired private WeighbridgeService weighbridgeService;
    @Autowired private CaneDeliveryWeighmentService deliveryService;

    @Test
    void pagesAreBoundedStableAndRemainTenantAndMillScoped() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_PAGE_" + suffix, "Pagination Tenant");
        Tenant otherTenant = organizationService.createTenant("CANE_PAGE_OTHER_" + suffix, "Other Pagination Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_PAGE_" + suffix, "Pagination Mill", "LEGAL_ENTITY");
        Organization sameTenantOtherMill = organizationService.createOrganization(
                tenant.id(), null, "MILL_PAGE_SAME_TENANT_" + suffix, "Same Tenant Other Mill", "LEGAL_ENTITY");
        Organization otherMill = organizationService.createOrganization(
                otherTenant.id(), null, "MILL_PAGE_OTHER_" + suffix, "Other Pagination Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Pagination Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_PAGE_" + suffix, "Pagination Weighbridge");
        Weighbridge sameTenantOtherMillWeighbridge = weighbridgeService.create(
                tenant.id(), sameTenantOtherMill.id(), "WB_PAGE_SAME_TENANT_" + suffix,
                "Same Tenant Other Mill Weighbridge");

        Instant base = Instant.parse("2026-12-06T01:00:00Z");
        CaneDeliveryWeighment first = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-PG-0001",
                new BigDecimal("1000"), new BigDecimal("200"), base);
        CaneDeliveryWeighment second = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-PG-0002",
                new BigDecimal("1100"), new BigDecimal("200"), base.plusSeconds(1));
        CaneDeliveryWeighment third = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-PG-0003",
                new BigDecimal("1200"), new BigDecimal("200"), base.plusSeconds(2));
        CaneDeliveryWeighment sameTenantOtherMillDelivery = deliveryService.register(
                tenant.id(), sameTenantOtherMill.id(), supplier.id(), sameTenantOtherMillWeighbridge.id(),
                "KA-23-PG-0004", new BigDecimal("1300"), new BigDecimal("200"), base.plusSeconds(3));

        CaneDeliveryPage page0 = deliveryService.listForMillPage(tenant.id(), mill.id(), 0, 2);
        CaneDeliveryPage page1 = deliveryService.listForMillPage(tenant.id(), mill.id(), 1, 2);
        CaneDeliveryPage page2 = deliveryService.listForMillPage(tenant.id(), mill.id(), 2, 2);
        CaneDeliveryPage maximumPage = deliveryService.listForMillPage(
                tenant.id(), mill.id(), Integer.MAX_VALUE, 100);

        assertThat(page0.items()).extracting(CaneDeliveryWeighment::id)
                .containsExactly(third.id(), second.id());
        assertThat(page1.items()).extracting(CaneDeliveryWeighment::id).containsExactly(first.id());
        assertThat(page2.items()).isEmpty();
        assertThat(maximumPage.items()).isEmpty();
        assertThat(maximumPage.totalElements()).isEqualTo(3);
        assertThat(maximumPage.page()).isEqualTo(Integer.MAX_VALUE);
        assertThat(page0.totalElements()).isEqualTo(3);
        assertThat(page1.totalElements()).isEqualTo(3);
        assertThat(page0.page()).isZero();
        assertThat(page0.size()).isEqualTo(2);
        assertThat(deliveryService.listForMillPage(tenant.id(), sameTenantOtherMill.id(), 0, 2).items())
                .extracting(CaneDeliveryWeighment::id).containsExactly(sameTenantOtherMillDelivery.id());
        assertThat(deliveryService.listForMillPage(otherTenant.id(), otherMill.id(), 0, 2).items()).isEmpty();
    }

    @Test
    void rejectsNegativePageAndUnboundedPageSizes() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_PAGE_VALID_" + suffix, "Pagination Validation Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_PAGE_VALID_" + suffix, "Pagination Validation Mill", "LEGAL_ENTITY");

        assertThatThrownBy(() -> deliveryService.listForMillPage(tenant.id(), mill.id(), -1, 10))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("negative");
        assertThatThrownBy(() -> deliveryService.listForMillPage(tenant.id(), mill.id(), 0, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("between 1 and 100");
        assertThatThrownBy(() -> deliveryService.listForMillPage(tenant.id(), mill.id(), 0, 101))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("between 1 and 100");
    }

    @Test
    void pageMetadataCannotBeMutatedAndRejectsInvalidValues() {
        assertThatThrownBy(() -> new CaneDeliveryPage(null, 0, 0, 10))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(java.util.List.of(), -1, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(java.util.List.of(), 0, -1, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(java.util.List.of(), 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(java.util.List.of(), 0, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(
                java.util.List.of(deliveryRecord()), 0, 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(
                java.util.List.of(deliveryRecord(), deliveryRecord()), 1, 0, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaneDeliveryPage(
                java.util.List.of(deliveryRecord(), deliveryRecord()), 2, 0, 1))
                .isInstanceOf(IllegalArgumentException.class);

        CaneDeliveryWeighment record = deliveryRecord();
        List<CaneDeliveryWeighment> source = new ArrayList<>(List.of(record));
        CaneDeliveryPage page = new CaneDeliveryPage(source, 1, 0, 1);
        source.clear();
        assertThat(page.items()).containsExactly(record);
        assertThatThrownBy(() -> page.items().add(deliveryRecord()))
                .isInstanceOf(UnsupportedOperationException.class);
    }


    @Test
    void pageCountAndRowsUseOneRepeatableReadSnapshot() throws Exception {
        var listMethod = CaneDeliveryWeighmentService.class.getMethod(
                "listForMillPage", UUID.class, UUID.class, int.class, int.class);
        Transactional transaction = listMethod.getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.isolation()).isEqualTo(Isolation.REPEATABLE_READ);
    }

    private CaneDeliveryWeighment deliveryRecord() {
        return new CaneDeliveryWeighment(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "KA-23-PG-TEST", new io.projectaxiom.sugar.Weighment(
                        new BigDecimal("1000"), new BigDecimal("200")),
                Instant.parse("2026-12-07T00:00:00Z"));
    }

    @Test
    void equalCaptureTimestampsUseStableUuidOrderAcrossPageBoundaries() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Tenant tenant = organizationService.createTenant("CANE_TIE_" + suffix, "Timestamp Tie Tenant");
        Organization mill = organizationService.createOrganization(
                tenant.id(), null, "MILL_TIE_" + suffix, "Timestamp Tie Mill", "LEGAL_ENTITY");
        Party supplier = partyService.createParty(
                tenant.id(), PartyType.ORGANIZATION, "Timestamp Tie Supplier", Set.of(PartyRole.SUPPLIER));
        Weighbridge weighbridge = weighbridgeService.create(
                tenant.id(), mill.id(), "WB_TIE_" + suffix, "Timestamp Tie Weighbridge");
        Instant capturedAt = Instant.parse("2026-12-07T00:00:00Z");

        CaneDeliveryWeighment first = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-TI-0001",
                new BigDecimal("1000"), new BigDecimal("200"), capturedAt);
        CaneDeliveryWeighment second = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-TI-0002",
                new BigDecimal("1100"), new BigDecimal("200"), capturedAt);
        CaneDeliveryWeighment third = deliveryService.register(
                tenant.id(), mill.id(), supplier.id(), weighbridge.id(), "KA-23-TI-0003",
                new BigDecimal("1200"), new BigDecimal("200"), capturedAt);

        List<String> expected = java.util.stream.Stream.of(first.id(), second.id(), third.id())
                .map(UUID::toString)
                .sorted()
                .toList();
        List<String> actual = java.util.stream.Stream.concat(
                deliveryService.listForMillPage(tenant.id(), mill.id(), 0, 2).items().stream(),
                deliveryService.listForMillPage(tenant.id(), mill.id(), 1, 2).items().stream())
                .map(item -> item.id().toString())
                .toList();

        assertThat(actual).containsExactlyElementsOf(expected);
    }

}
