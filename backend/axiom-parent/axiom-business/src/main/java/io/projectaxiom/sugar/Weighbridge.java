package io.projectaxiom.sugar;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Tenant-owned scale master data; calibration and legal metrology remain separate concerns. */
public record Weighbridge(
        UUID id,
        UUID tenantId,
        UUID organizationId,
        String code,
        String name,
        String status,
        Instant createdAt) {

    public Weighbridge {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(organizationId, "organizationId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        code = requiredText(code, "code", 64);
        name = requiredText(name, "name", 160);
        if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
            throw new IllegalArgumentException("status must be ACTIVE or INACTIVE");
        }
    }

    private static String requiredText(String value, String field, int maxLength) {
        String normalized = value == null ? null : value.trim();
        if (normalized == null || normalized.isBlank()
                || normalized.codePointCount(0, normalized.length()) > maxLength) {
            throw new IllegalArgumentException(field + " must contain 1 to " + maxLength + " characters");
        }
        return normalized;
    }
}
