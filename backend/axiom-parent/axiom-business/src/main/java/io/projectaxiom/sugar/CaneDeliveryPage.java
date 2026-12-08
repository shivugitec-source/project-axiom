package io.projectaxiom.sugar;

import java.util.List;

/**
 * Bounded, deterministic slice of immutable cane delivery capture records.
 *
 * @param items records in the requested slice
 * @param totalElements total matching records for the tenant and mill
 * @param page zero-based page index
 * @param size requested page size
 */
public record CaneDeliveryPage(
        List<CaneDeliveryWeighment> items,
        long totalElements,
        int page,
        int size) {
    public CaneDeliveryPage {
        items = List.copyOf(items);
        if (totalElements < 0 || page < 0 || size < 1 || size > 100
                || items.size() > size || items.size() > totalElements) {
            throw new IllegalArgumentException("Invalid cane delivery page metadata");
        }
    }
}
