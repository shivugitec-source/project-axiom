package io.projectaxiom.sugar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CaneDeliveryPageTest {
    private CaneDeliveryWeighment record() {
        return new CaneDeliveryWeighment(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "KA-23-AB-1234",
                new Weighment(new BigDecimal("18540.75"), new BigDecimal("6520.25")),
                Instant.parse("2026-12-09T01:00:00Z"));
    }

    @Test
    void pageTakesAnImmutableSnapshotOfItsItems() {
        CaneDeliveryWeighment item = record();
        List<CaneDeliveryWeighment> source = new ArrayList<>(List.of(item));

        CaneDeliveryPage page = new CaneDeliveryPage(source, 1, 0, 50);
        source.clear();

        assertEquals(List.of(item), page.items());
        assertThrows(UnsupportedOperationException.class, () -> page.items().clear());
    }

    @Test
    void permitsAnEmptyPageBeyondTheLastResultWithoutChangingTotal() {
        CaneDeliveryPage page = new CaneDeliveryPage(List.of(), 3, 1, 3);

        assertTrue(page.items().isEmpty());
        assertEquals(3, page.totalElements());
        assertEquals(1, page.page());
        assertEquals(3, page.size());
    }

    @Test
    void rejectsNegativeTotalsAndInvalidPageMetadata() {
        List<CaneDeliveryWeighment> oneItem = List.of(record());

        assertThrows(IllegalArgumentException.class,
                () -> new CaneDeliveryPage(oneItem, -1, 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new CaneDeliveryPage(oneItem, 1, -1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new CaneDeliveryPage(oneItem, 1, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new CaneDeliveryPage(oneItem, 1, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> new CaneDeliveryPage(List.of(record(), record()), 2, 0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new CaneDeliveryPage(oneItem, 0, 0, 1));
    }

    @Test
    void rejectsNullItemCollectionsAndNullEntries() {
        assertThrows(NullPointerException.class,
                () -> new CaneDeliveryPage(null, 0, 0, 1));
        assertThrows(NullPointerException.class,
                () -> new CaneDeliveryPage(java.util.Arrays.asList((CaneDeliveryWeighment) null), 1, 0, 1));
    }
}
