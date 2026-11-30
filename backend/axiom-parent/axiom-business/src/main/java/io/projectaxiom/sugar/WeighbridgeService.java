package io.projectaxiom.sugar;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import io.projectaxiom.common.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeighbridgeService {
    private final JdbcTemplate jdbc;

    public WeighbridgeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Weighbridge create(UUID tenantId, UUID organizationId, String code, String name) {
        establishTenant(tenantId);
        String normalizedCode = requiredText(code, "code", 64);
        String normalizedName = requiredText(name, "name", 160);
        if (!exists("""
                SELECT EXISTS (
                    SELECT 1 FROM axiom.organization
                    WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, tenantId, organizationId)) {
            throw new IllegalArgumentException("An active organization in this tenant is required");
        }
        if (exists("""
                SELECT EXISTS (
                    SELECT 1 FROM axiom.weighbridge
                    WHERE tenant_id = ? AND code = ?
                )
                """, tenantId, normalizedCode)) {
            throw new IllegalArgumentException("Weighbridge code already exists in this tenant");
        }
        return jdbc.queryForObject("""
                INSERT INTO axiom.weighbridge
                    (id, tenant_id, organization_id, code, name)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id, tenant_id, organization_id, code, name, status, created_at
                """, this::map, UUID.randomUUID(), tenantId, organizationId, normalizedCode, normalizedName);
    }

    @Transactional(readOnly = true)
    public List<Weighbridge> list(UUID tenantId, UUID organizationId) {
        establishTenant(tenantId);
        if (!exists("""
                SELECT EXISTS (
                    SELECT 1 FROM axiom.organization
                    WHERE tenant_id = ? AND id = ?
                )
                """, tenantId, organizationId)) {
            throw new IllegalArgumentException("Organization does not exist in this tenant");
        }
        return jdbc.query("""
                SELECT id, tenant_id, organization_id, code, name, status, created_at
                FROM axiom.weighbridge
                WHERE tenant_id = ? AND organization_id = ?
                ORDER BY code, id
                """, this::map, tenantId, organizationId);
    }

    private boolean exists(String sql, UUID tenantId, UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, tenantId, id));
    }

    private boolean exists(String sql, UUID tenantId, String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, tenantId, code));
    }

    private String requiredText(String value, String field, int maxLength) {
        String normalized = value == null ? null : value.trim();
        if (normalized == null || normalized.isBlank()
                || normalized.codePointCount(0, normalized.length()) > maxLength) {
            throw new IllegalArgumentException(field + " must contain 1 to " + maxLength + " characters");
        }
        return normalized;
    }

    private void establishTenant(UUID tenantId) {
        UUID effectiveTenantId = TenantContext.requireMatchingTenant(tenantId);
        jdbc.queryForObject("SELECT set_config('axiom.tenant_id', ?, true)",
                String.class, effectiveTenantId.toString());
    }

    private Weighbridge map(ResultSet rs, int row) throws SQLException {
        return new Weighbridge(rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getObject("organization_id", UUID.class),
                rs.getString("code"), rs.getString("name"), rs.getString("status"),
                rs.getTimestamp("created_at").toInstant());
    }
}
