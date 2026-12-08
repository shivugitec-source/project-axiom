package io.projectaxiom.sugar;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WeighbridgeTest {
    private Weighbridge validWeighbridge() {
        return new Weighbridge(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "WB-01",
                "Main weighbridge",
                "ACTIVE",
                Instant.parse("2026-11-30T10:00:00Z"));
    }

    @Test
    void acceptsAndNormalizesValidMasterData() {
        Weighbridge valid = validWeighbridge();
        Weighbridge normalized = new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                "  WB-01  ", "  Main weighbridge  ", "ACTIVE", valid.createdAt());

        assertEquals("WB-01", normalized.code());
        assertEquals("Main weighbridge", normalized.name());
        assertDoesNotThrow(() -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                valid.code(), valid.name(), "INACTIVE", valid.createdAt()));
    }

    @Test
    void rejectsMissingIdentityStatusAndCreationTime() {
        Weighbridge valid = validWeighbridge();
        assertThrows(NullPointerException.class, () -> new Weighbridge(
                null, valid.tenantId(), valid.organizationId(), valid.code(),
                valid.name(), valid.status(), valid.createdAt()));
        assertThrows(NullPointerException.class, () -> new Weighbridge(
                valid.id(), null, valid.organizationId(), valid.code(),
                valid.name(), valid.status(), valid.createdAt()));
        assertThrows(NullPointerException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), null, valid.code(),
                valid.name(), valid.status(), valid.createdAt()));
        assertThrows(NullPointerException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), valid.code(),
                valid.name(), null, valid.createdAt()));
        assertThrows(NullPointerException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), valid.code(),
                valid.name(), valid.status(), null));
    }

    @Test
    void rejectsBlankAndOversizedCodeOrName() {
        Weighbridge valid = validWeighbridge();
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), "  ",
                valid.name(), valid.status(), valid.createdAt()));
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), "W".repeat(65),
                valid.name(), valid.status(), valid.createdAt()));
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), valid.code(),
                "  ", valid.status(), valid.createdAt()));
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), valid.code(),
                "N".repeat(161), valid.status(), valid.createdAt()));
    }

    @Test
    void normalizesUnicodeSeparatorWhitespaceForCodeAndName() {
        Weighbridge valid = validWeighbridge();
        String nbsp = "\u00A0";
        String narrowNbsp = "\u202F";
        String emSpace = "\u2003";
        String ideographicSpace = "\u3000";
        Weighbridge normalized = new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                emSpace + "WB-01" + nbsp,
                ideographicSpace + "Main weighbridge" + narrowNbsp,
                valid.status(), valid.createdAt());

        assertEquals("WB-01", normalized.code());
        assertEquals("Main weighbridge", normalized.name());
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                emSpace + nbsp, valid.name(), valid.status(), valid.createdAt()));
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                valid.code(), ideographicSpace + narrowNbsp, valid.status(), valid.createdAt()));
    }

    @Test
    void rejectsStatusesOutsideTheDatabaseConstraint() {
        Weighbridge valid = validWeighbridge();
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(), valid.code(),
                valid.name(), "PENDING", valid.createdAt()));
    }

    @Test
    void countsSupplementaryUnicodeLettersAsSingleDatabaseCharacters() {
        Weighbridge valid = validWeighbridge();
        String supplementaryLetter = new String(Character.toChars(0x10400));
        String maximumCode = supplementaryLetter.repeat(64);
        String maximumName = supplementaryLetter.repeat(160);

        Weighbridge accepted = new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                maximumCode, maximumName, valid.status(), valid.createdAt());
        assertEquals(64, accepted.code().codePointCount(0, accepted.code().length()));
        assertEquals(160, accepted.name().codePointCount(0, accepted.name().length()));

        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                supplementaryLetter.repeat(65), valid.name(), valid.status(), valid.createdAt()));
        assertThrows(IllegalArgumentException.class, () -> new Weighbridge(
                valid.id(), valid.tenantId(), valid.organizationId(),
                valid.code(), supplementaryLetter.repeat(161), valid.status(), valid.createdAt()));
    }
}
