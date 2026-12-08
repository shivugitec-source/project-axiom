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
        code = normalizeRequiredText(code, "code", 64);
        name = normalizeRequiredText(name, "name", 160);
        if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
            throw new IllegalArgumentException("status must be ACTIVE or INACTIVE");
        }
    }

    static String normalizeRequiredText(String value, String field, int maxLength) {
        if (value == null) {
            throw new IllegalArgumentException(field + " must contain 1 to " + maxLength + " characters");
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
        int length = normalized.codePointCount(0, normalized.length());
        if (length == 0 || length > maxLength) {
            throw new IllegalArgumentException(field + " must contain 1 to " + maxLength + " characters");
        }
        return normalized;
    }

    private static boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }
}
