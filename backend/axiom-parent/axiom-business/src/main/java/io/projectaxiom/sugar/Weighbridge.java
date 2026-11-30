package io.projectaxiom.sugar;

import java.time.Instant;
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
}
