package com.erikj.grid.domain.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SlotTest {

    @Test
    void shouldPreserveCandidatePriorityAndPreventExternalMutation() {
        List<String> candidates = new ArrayList<>(List.of("P003", "P001", "P005", "P002", "P004"));
        Slot slot = new Slot(candidates);

        candidates.clear();

        assertEquals(List.of("P003", "P001", "P005", "P002", "P004"), slot.candidateProductIds());
        assertThrows(UnsupportedOperationException.class, () -> slot.candidateProductIds().clear());
    }

    @Test
    void shouldRejectDuplicateCandidatesWithinSameSlot() {
        assertThrows(IllegalArgumentException.class, () -> new Slot(List.of("P001", "P001")));
    }

    @Test
    void shouldRejectCandidateCountsOutsideAllowedRange() {
        assertThrows(IllegalArgumentException.class, () -> new Slot(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new Slot(List.of("P001", "P002", "P003", "P004", "P005", "P006")));
    }
}
