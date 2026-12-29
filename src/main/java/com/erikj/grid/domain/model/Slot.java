package com.erikj.grid.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public record Slot(List<String> candidateProductIds) {

    public Slot {
        Objects.requireNonNull(candidateProductIds, "candidateProductIds must not be null");

        if (candidateProductIds.isEmpty() || candidateProductIds.size() > 5) {
            throw new IllegalArgumentException("candidateProductIds must contain between 1 and 5 elements");
        }

        candidateProductIds = List.copyOf(candidateProductIds);

        if (new HashSet<>(candidateProductIds).size() != candidateProductIds.size()) {
            throw new IllegalArgumentException("candidateProductIds must be unique within a slot");
        }
    }
}
