package com.erikj.grid.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GridTest {

    private static final Instant NOW = Instant.parse("2027-01-07T10:00:00Z");
    private static final Slot SLOT = new Slot(List.of("P001"));

    @Test
    void shouldPreserveFirstAppearanceOfDistinctCandidatesAcrossSlots() {
        Grid grid = new Grid("mujer-novedades", "Novedades", 3, List.of(
                new Slot(List.of("P002", "P001")),
                new Slot(List.of("P001", "P003", "P002")),
                new Slot(List.of("P004"))
        ), null, NOW);

        assertEquals(List.of("P002", "P001", "P003", "P004"), grid.distinctCandidateProductIds());
    }

    @Test
    void shouldDefensivelyCopySlots() {
        List<Slot> slots = new ArrayList<>(List.of(SLOT));
        Grid grid = new Grid("grid-1", "Novedades", 1, slots, null, NOW);

        slots.clear();

        assertEquals(List.of(SLOT), grid.slots());
        assertThrows(UnsupportedOperationException.class, () -> grid.slots().clear());
    }

    @Test
    void shouldAlwaysBePublishedWithoutPublicationWindow() {
        Grid grid = new Grid("grid-1", "Novedades", 1, List.of(SLOT), null, NOW);

        assertTrue(grid.isPublishedAt(NOW));
    }

    @Test
    void shouldApplyPublicationWindowToRequestedInstant() {
        PublicationWindow publication = new PublicationWindow(
                OffsetDateTime.parse("2027-01-07T12:00:00+01:00"), null);
        Grid grid = new Grid("grid-1", "Novedades", 1, List.of(SLOT), publication, NOW);

        assertFalse(grid.isPublishedAt(NOW));
        assertTrue(grid.isPublishedAt(Instant.parse("2027-01-07T11:00:00Z")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "Invalid", "grid_1", "grid 1"})
    void shouldRejectInvalidGridIds(String id) {
        assertThrows(IllegalArgumentException.class,
                () -> new Grid(id, "Novedades", 1, List.of(SLOT), null, NOW));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 5})
    void shouldRejectColumnsOutsideAllowedRange(int columns) {
        assertThrows(IllegalArgumentException.class,
                () -> new Grid("grid-1", "Novedades", columns, List.of(SLOT), null, NOW));
    }

    @Test
    void shouldRejectNamesOutsideAllowedLength() {
        assertThrows(IllegalArgumentException.class,
                () -> new Grid("grid-1", "", 1, List.of(SLOT), null, NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new Grid("grid-1", "a".repeat(81), 1, List.of(SLOT), null, NOW));
    }

    @Test
    void shouldRejectSlotCountsOutsideAllowedRange() {
        assertThrows(IllegalArgumentException.class,
                () -> new Grid("grid-1", "Novedades", 1, List.of(), null, NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new Grid("grid-1", "Novedades", 1, Collections.nCopies(61, SLOT), null, NOW));
    }

    @Test
    void shouldAcceptMaximumAllowedDefinition() {
        Grid grid = new Grid("a".repeat(40), "a".repeat(80), 4,
                Collections.nCopies(60, SLOT), null, NOW);

        assertEquals(60, grid.slots().size());
        assertEquals(4, grid.columns());
        assertEquals(40, grid.id().length());
        assertEquals(80, grid.name().length());
    }
}
