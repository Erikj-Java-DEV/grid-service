package com.erikj.grid.domain.model;

import java.util.Objects;

public record ResolvedItem(
        int slotIndex,
        int candidateIndex,
        StockAvailability availability,
        Product product
) {

    public ResolvedItem {
        Objects.requireNonNull(availability, "availability must not be null");
        Objects.requireNonNull(product, "product must not be null");

        if (slotIndex < 0 || candidateIndex < 0) {
            throw new IllegalArgumentException("Slot and candidate indices must not be negative");
        }

        if (!availability.isEligible()) {
            throw new IllegalArgumentException("An out-of-stock product cannot be resolved");
        }
    }
}
