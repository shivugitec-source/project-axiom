package io.projectaxiom.sugar;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.projectaxiom.common.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CaneDeliveryWeighmentService {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbc;

    public CaneDeliveryWeighmentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public CaneDeliveryWeighment register(
            UUID tenantId,
            UUID millOrganizationId,
            UUID supplierPartyId,
            UUID weighbridgeId,
            String vehicleRegistration,
            BigDecimal grossKilograms,
            BigDecimal tareKilograms,
            Instant weighedAt) {
        establishTenant(tenantId);
        String vehicle = requiredVehicleRegistration(vehicleRegistration);
        Weighment weighment = new Weighment(grossKilograms, tareKilograms);
        if (weighedAt == null) {
            throw new IllegalArgumentException("weighedAt is required");
        }
        if (!exists("""
                SELECT EXISTS (
                    SELECT 1 FROM axiom.organization
                    WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, tenantId, millOrganizationId)) {
            throw new IllegalArgumentException("An active mill organization in this tenant is required");
        }
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM axiom.party p
                    JOIN axiom.party_role pr
                      ON pr.tenant_id = p.tenant_id AND pr.party_id = p.id
                    WHERE p.tenant_id = ? AND p.id = ?
                      AND p.status = 'ACTIVE' AND pr.role_code = 'SUPPLIER'
                )
                """, Boolean.class, tenantId, supplierPartyId))) {
            throw new IllegalArgumentException("An active supplier party in this tenant is required");
        }
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM axiom.weighbridge
                    WHERE tenant_id = ? AND organization_id = ?
                      AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, tenantId, millOrganizationId, weighbridgeId))) {
            throw new IllegalArgumentException("An active weighbridge belonging to this mill is required");
        }

        return jdbc.queryForObject("""
                INSERT INTO axiom.cane_delivery_weighment (
                    id, tenant_id, mill_organization_id, supplier_party_id,
                    weighbridge_id, vehicle_registration, gross_kilograms,
                    tare_kilograms, weighed_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id, tenant_id, mill_organization_id, supplier_party_id,
                          weighbridge_id, vehicle_registration, gross_kilograms,
                          tare_kilograms, weighed_at
                """, this::map, UUID.randomUUID(), tenantId, millOrganizationId,
                supplierPartyId, weighbridgeId, vehicle, weighment.grossKilograms(),
                weighment.tareKilograms(), OffsetDateTime.ofInstant(weighedAt, ZoneOffset.UTC));
    }

    @Transactional(readOnly = true)
    public List<CaneDeliveryWeighment> listForMill(UUID tenantId, UUID millOrganizationId) {
        establishTenant(tenantId);
        requireMill(tenantId, millOrganizationId);
        return jdbc.query("""
                SELECT id, tenant_id, mill_organization_id, supplier_party_id,
                       weighbridge_id, vehicle_registration, gross_kilograms,
                       tare_kilograms, weighed_at
                FROM axiom.cane_delivery_weighment
                WHERE tenant_id = ? AND mill_organization_id = ?
                ORDER BY weighed_at DESC, id
                """, this::map, tenantId, millOrganizationId);
    }

    /**
     * Returns a bounded page without changing the existing unpaged local-profile API.
     * Ordering is identical to listForMill: newest capture first, UUID as a stable tie-breaker.
     */
    @Transactional(readOnly = true)
    public CaneDeliveryPage listForMillPage(UUID tenantId, UUID millOrganizationId, int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index cannot be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        establishTenant(tenantId);
        requireMill(tenantId, millOrganizationId);
        long total = jdbc.queryForObject("""
                SELECT count(*)
                FROM axiom.cane_delivery_weighment
                WHERE tenant_id = ? AND mill_organization_id = ?
                """, Long.class, tenantId, millOrganizationId);
        long offset = Math.multiplyExact((long) page, (long) size);
        List<CaneDeliveryWeighment> items = jdbc.query("""
                SELECT id, tenant_id, mill_organization_id, supplier_party_id,
                       weighbridge_id, vehicle_registration, gross_kilograms,
                       tare_kilograms, weighed_at
                FROM axiom.cane_delivery_weighment
                WHERE tenant_id = ? AND mill_organization_id = ?
                ORDER BY weighed_at DESC, id
                LIMIT ? OFFSET ?
                """, this::map, tenantId, millOrganizationId, size, offset);
        return new CaneDeliveryPage(items, total, page, size);
    }

    private void requireMill(UUID tenantId, UUID millOrganizationId) {
        if (!exists("""
                SELECT EXISTS (
                    SELECT 1 FROM axiom.organization
                    WHERE tenant_id = ? AND id = ?
                )
                """, tenantId, millOrganizationId)) {
            throw new IllegalArgumentException("Mill organization does not exist in this tenant");
        }
    }

    private String requiredVehicleRegistration(String value) {
        String normalized = value == null ? null : value.strip();
        if (normalized == null || normalized.isBlank()
                || normalized.codePointCount(0, normalized.length()) > 32) {
            throw new IllegalArgumentException("Vehicle registration must contain 1 to 32 characters");
        }
        return normalized;
    }

    private boolean exists(String sql, UUID tenantId, UUID entityId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, tenantId, entityId));
    }

    private void establishTenant(UUID tenantId) {
        UUID effectiveTenantId = TenantContext.requireMatchingTenant(tenantId);
        jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                String.class, effectiveTenantId.toString());
    }

    private CaneDeliveryWeighment map(ResultSet rs, int row) throws SQLException {
        return new CaneDeliveryWeighment(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getObject("mill_organization_id", UUID.class),
                rs.getObject("supplier_party_id", UUID.class),
                rs.getObject("weighbridge_id", UUID.class),
                rs.getString("vehicle_registration"),
                new Weighment(rs.getBigDecimal("gross_kilograms"), rs.getBigDecimal("tare_kilograms")),
                rs.getTimestamp("weighed_at").toInstant());
    }
}
