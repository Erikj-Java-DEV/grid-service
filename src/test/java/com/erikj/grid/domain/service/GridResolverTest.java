package com.erikj.grid.domain.service;

import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.Product;
import com.erikj.grid.domain.model.ResolvedGrid;
import com.erikj.grid.domain.model.ResolvedItem;
import com.erikj.grid.domain.model.Slot;
import com.erikj.grid.domain.model.StockAvailability;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GridResolverTest {

    private static final Instant NOW = Instant.parse("2027-01-07T10:00:00Z");
    private static final Product P001 = product("P001");
    private static final Product P002 = product("P002");
    private static final Product P003 = product("P003");
    private static final Product P004 = product("P004");
    private final GridResolver resolver = new GridResolver();

    @Test
    void shouldPreservePriorityEvenWhenAnotherAssignmentWouldFillMoreSlots() {
        Grid grid = grid(new Slot(List.of("P001", "P002")), new Slot(List.of("P001")));

        ResolvedGrid result = resolver.resolve(grid, Map.of("P001", P001, "P002", P002),
                Map.of("P001", StockAvailability.IN_STOCK, "P002", StockAvailability.IN_STOCK), NOW);

        assertEquals(new ResolvedGrid(grid.id(), grid.name(), grid.columns(), NOW, 1,
                List.of(new ResolvedItem(0, 0, StockAvailability.IN_STOCK, P001))), result);
    }

    @Test
    void shouldUseFallbackCandidateAndKeepOriginalSlotAndCandidateIndices() {
        Grid grid = grid(new Slot(List.of("P003", "P004")), new Slot(List.of("P003")),
                new Slot(List.of("P001")));

        ResolvedGrid result = resolver.resolve(grid,
                Map.of("P001", P001, "P003", P003, "P004", P004),
                Map.of("P004", StockAvailability.IN_STOCK, "P001", StockAvailability.IN_STOCK,
                        "P003", StockAvailability.OUT_OF_STOCK), NOW);

        assertEquals(List.of(new ResolvedItem(0, 1, StockAvailability.IN_STOCK, P004),
                new ResolvedItem(2, 0, StockAvailability.IN_STOCK, P001)), result.items());
        assertEquals(1, result.unresolvedSlots());
    }

    @Test
    void shouldSkipPreviouslySelectedProductAndTryNextCandidate() {
        Grid grid = grid(new Slot(List.of("P001")), new Slot(List.of("P001", "P002")));

        ResolvedGrid result = resolver.resolve(grid, Map.of("P001", P001, "P002", P002),
                Map.of("P001", StockAvailability.IN_STOCK, "P002", StockAvailability.IN_STOCK), NOW);

        assertEquals(List.of(new ResolvedItem(0, 0, StockAvailability.IN_STOCK, P001),
                new ResolvedItem(1, 1, StockAvailability.IN_STOCK, P002)), result.items());
        assertEquals(0, result.unresolvedSlots());
    }

    @Test
    void shouldAllowUnknownStockWithoutIgnoringCatalogExistenceOrUniqueness() {
        Grid grid = grid(new Slot(List.of("P999", "P003")), new Slot(List.of("P003", "P004")),
                new Slot(List.of("P999")));

        ResolvedGrid result = resolver.resolve(grid, Map.of("P003", P003, "P004", P004),
                Map.of("P999", StockAvailability.UNKNOWN, "P003", StockAvailability.UNKNOWN,
                        "P004", StockAvailability.UNKNOWN), NOW);

        assertEquals(List.of(new ResolvedItem(0, 1, StockAvailability.UNKNOWN, P003),
                new ResolvedItem(1, 1, StockAvailability.UNKNOWN, P004)), result.items());
        assertEquals(1, result.unresolvedSlots());
    }

    @Test
    void shouldReturnEmptyItemsWhenNoCandidateIsEligible() {
        Grid grid = grid(new Slot(List.of("P003")), new Slot(List.of("P999")));

        ResolvedGrid result = resolver.resolve(grid, Map.of("P003", P003),
                Map.of("P003", StockAvailability.OUT_OF_STOCK, "P999", StockAvailability.IN_STOCK), NOW);

        assertTrue(result.items().isEmpty());
        assertEquals(2, result.unresolvedSlots());
    }

    @Test
    void shouldNotAssumeAvailabilityForAnIdMissingFromTheStockResult() {
        Grid grid = grid(new Slot(List.of("P001", "P002")));

        ResolvedGrid result = resolver.resolve(grid, Map.of("P001", P001, "P002", P002),
                Map.of("P002", StockAvailability.IN_STOCK), NOW);

        assertEquals(List.of(new ResolvedItem(0, 1, StockAvailability.IN_STOCK, P002)), result.items());
    }

    @Test
    void shouldKeepUniquenessAtMaximumSlotCount() {
        List<Slot> slots = IntStream.range(0, 60)
                .mapToObj(index -> new Slot(List.of("P001", "P002")))
                .toList();
        Grid grid = new Grid("grid-1", "Novedades", 4, slots, null, NOW);

        ResolvedGrid result = resolver.resolve(grid, Map.of("P001", P001, "P002", P002),
                Map.of("P001", StockAvailability.IN_STOCK, "P002", StockAvailability.IN_STOCK), NOW);

        assertEquals(List.of(new ResolvedItem(0, 0, StockAvailability.IN_STOCK, P001),
                new ResolvedItem(1, 1, StockAvailability.IN_STOCK, P002)), result.items());
        assertEquals(58, result.unresolvedSlots());
    }

    @Test
    void shouldResolveMaximumDistinctCandidatesWithLastCandidateEligible() {
        List<Slot> slots = IntStream.range(0, 60)
                .mapToObj(slot -> new Slot(IntStream.range(0, 5)
                        .mapToObj(candidate -> "product-" + (slot * 5 + candidate))
                        .toList()))
                .toList();
        Grid grid = new Grid("grid-max", "Maximum definition", 4, slots, null, NOW);
        Map<String, Product> products = new HashMap<>();
        Map<String, StockAvailability> availability = new HashMap<>();
        for (int slot = 0; slot < slots.size(); slot++) {
            for (int candidate = 0; candidate < 5; candidate++) {
                String id = slots.get(slot).candidateProductIds().get(candidate);
                products.put(id, product(id));
                availability.put(id, candidate == 4
                        ? StockAvailability.IN_STOCK : StockAvailability.OUT_OF_STOCK);
            }
        }

        ResolvedGrid result = resolver.resolve(grid, products, availability, NOW);

        assertEquals(300, grid.distinctCandidateProductIds().size());
        assertEquals(0, result.unresolvedSlots());
        assertEquals(60, result.items().size());
        List<ResolvedItem> expected = IntStream.range(0, 60)
                .mapToObj(slot -> new ResolvedItem(slot, 4, StockAvailability.IN_STOCK,
                        products.get("product-" + (slot * 5 + 4))))
                .toList();
        assertEquals(expected, result.items());
    }

    private static Grid grid(Slot... slots) {
        return new Grid("grid-1", "Novedades", 3, List.of(slots), null, NOW);
    }

    private static Product product(String id) {
        return new Product(id, "Product " + id, "Description", List.of("https://example.com/image"),
                new BigDecimal("29.95"), "EUR");
    }
}
