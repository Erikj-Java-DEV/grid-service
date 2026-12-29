package com.erikj.grid.domain.model;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

public record Grid(
        String id,
        String name,
        int columns,
        List<Slot> slots,
        PublicationWindow publication,
        Instant updatedAt
) {

    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9-]{3,40}$");

    public Grid {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(slots, "slots must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");

        if (!ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid gridId");
        }

        int nameLength = name.codePointCount(0, name.length());
        if (nameLength < 1 || nameLength > 80) {
            throw new IllegalArgumentException("name must contain between 1 and 80 characters");
        }

        if (columns < 1 || columns > 4) {
            throw new IllegalArgumentException("columns must be between 1 and 4");
        }

        if (slots.isEmpty() || slots.size() > 60) {
            throw new IllegalArgumentException("slots must contain between 1 and 60 elements");
        }

        slots = List.copyOf(slots);
    }

    public boolean isPublishedAt(Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        return publication == null || publication.includes(at);
    }

    public List<String> distinctCandidateProductIds() {
        Set<String> productIds = new LinkedHashSet<>();
        for (Slot slot : slots) {
            productIds.addAll(slot.candidateProductIds());
        }
        return List.copyOf(productIds);
    }
}
