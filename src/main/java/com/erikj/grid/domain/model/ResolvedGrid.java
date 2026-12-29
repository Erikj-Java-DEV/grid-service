package com.erikj.grid.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record ResolvedGrid(
        String id,
        String name,
        int columns,
        Instant resolvedAt,
        int unresolvedSlots,
        List<ResolvedItem> items
) {

    public ResolvedGrid {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(resolvedAt, "resolvedAt must not be null");
        Objects.requireNonNull(items, "items must not be null");

        if (unresolvedSlots < 0) {
            throw new IllegalArgumentException("unresolvedSlots must not be negative");
        }

        items = List.copyOf(items);
    }
}
