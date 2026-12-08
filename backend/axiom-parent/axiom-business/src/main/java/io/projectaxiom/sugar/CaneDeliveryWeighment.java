package io.projectaxiom.sugar;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable record associating a captured cane weighment with its tenant,
 * mill organization, supplier, weighbridge and vehicle.
 *
 * <p>This is a domain record only. It does not assert scale calibration,
 * delivery acceptance, quality, payable quantity or settlement eligibility.
 */
public record CaneDeliveryWeighment(
        UUID id,
        UUID tenantId,
        UUID millOrganizationId,
        UUID supplierPartyId,
        UUID weighbridgeId,
        String vehicleRegistration,
        Weighment weighment,
        Instant weighedAt) {

    public CaneDeliveryWeighment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(millOrganizationId, "millOrganizationId");
        Objects.requireNonNull(supplierPartyId, "supplierPartyId");
        Objects.requireNonNull(weighbridgeId, "weighbridgeId");
        Objects.requireNonNull(weighment, "weighment");
        Objects.requireNonNull(weighedAt, "weighedAt");
        String normalizedRegistration = vehicleRegistration == null ? null : vehicleRegistration.strip();
        if (normalizedRegistration == null || normalizedRegistration.isBlank()) {
            throw new IllegalArgumentException("Vehicle registration is required");
        }
        vehicleRegistration = normalizedRegistration;
        if (vehicleRegistration.codePointCount(0, vehicleRegistration.length()) > 32) {
            throw new IllegalArgumentException("Vehicle registration must contain 1 to 32 characters");
        }
    }
}
