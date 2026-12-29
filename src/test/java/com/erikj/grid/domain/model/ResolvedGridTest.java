package com.erikj.grid.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResolvedGridTest {

    private static final Instant NOW = Instant.parse("2027-01-07T10:00:00Z");
    private static final Product PRODUCT = new Product("P001", "Camisa", "Camisa blanca",
            List.of(), new BigDecimal("35.95"), "EUR");

    @Test
    void shouldAllowAvailableAndUnknownStockButNotOutOfStock() {
        assertTrue(StockAvailability.IN_STOCK.isEligible());
        assertTrue(StockAvailability.UNKNOWN.isEligible());
        assertFalse(StockAvailability.OUT_OF_STOCK.isEligible());

        ResolvedItem available = new ResolvedItem(0, 0, StockAvailability.IN_STOCK, PRODUCT);
        ResolvedItem unknown = new ResolvedItem(1, 0, StockAvailability.UNKNOWN, PRODUCT);

        assertEquals(StockAvailability.IN_STOCK, available.availability());
        assertEquals(StockAvailability.UNKNOWN, unknown.availability());
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedItem(0, 0, StockAvailability.OUT_OF_STOCK, PRODUCT));
    }

    @Test
    void shouldRejectNegativeIndices() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedItem(-1, 0, StockAvailability.IN_STOCK, PRODUCT));
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedItem(0, -1, StockAvailability.IN_STOCK, PRODUCT));
    }

    @Test
    void shouldAllowCompletelyUnresolvedGrid() {
        ResolvedGrid result = new ResolvedGrid("grid-1", "Novedades", 3, NOW, 2, List.of());

        assertTrue(result.items().isEmpty());
        assertEquals(2, result.unresolvedSlots());
    }

    @Test
    void shouldPreserveResolvedItemsAndPreventExternalMutation() {
        ResolvedItem item = new ResolvedItem(1, 2, StockAvailability.UNKNOWN, PRODUCT);
        List<ResolvedItem> items = new ArrayList<>(List.of(item));
        ResolvedGrid result = new ResolvedGrid("grid-1", "Novedades", 3, NOW, 1, items);

        items.clear();

        assertEquals(List.of(item), result.items());
        assertEquals(1, result.unresolvedSlots());
        assertEquals(1, result.items().getFirst().slotIndex());
        assertEquals(2, result.items().getFirst().candidateIndex());
        assertThrows(UnsupportedOperationException.class, () -> result.items().clear());
    }

    @Test
    void shouldRejectNegativeUnresolvedCount() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResolvedGrid("grid-1", "Novedades", 3, NOW, -1, List.of()));
    }
}
