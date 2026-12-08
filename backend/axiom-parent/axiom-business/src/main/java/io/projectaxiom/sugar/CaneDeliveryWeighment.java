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
        vehicleRegistration = normalizeVehicleRegistration(vehicleRegistration);
    }

    static String normalizeVehicleRegistration(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Vehicle registration is required");
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        String normalized = value.substring(start, end);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Vehicle registration is required");
        }
        if (normalized.codePointCount(0, normalized.length()) > 32) {
            throw new IllegalArgumentException("Vehicle registration must contain 1 to 32 characters");
        }
        return normalized;
    }

    private static boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }
    }
}
