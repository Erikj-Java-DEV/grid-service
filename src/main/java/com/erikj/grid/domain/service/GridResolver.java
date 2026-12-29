package com.erikj.grid.domain.service;

import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.Product;
import com.erikj.grid.domain.model.ResolvedGrid;
import com.erikj.grid.domain.model.ResolvedItem;
import com.erikj.grid.domain.model.StockAvailability;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class GridResolver {

    public ResolvedGrid resolve(
            Grid grid,
            Map<String, Product> products,
            Map<String, StockAvailability> availabilityById,
            Instant resolvedAt
    ) {
        List<ResolvedItem> items = new ArrayList<>();
        Set<String> selectedIds = new HashSet<>();

        for (int slotIndex = 0; slotIndex < grid.slots().size(); slotIndex++) {
            List<String> candidates = grid.slots().get(slotIndex).candidateProductIds();
            selectCandidate(slotIndex, candidates, products, availabilityById, selectedIds)
                    .ifPresent(item -> {
                        selectedIds.add(item.product().id());
                        items.add(item);
                    });
        }

        return new ResolvedGrid(grid.id(), grid.name(), grid.columns(), resolvedAt,
                grid.slots().size() - items.size(), items);
    }

    private Optional<ResolvedItem> selectCandidate(
            int slotIndex,
            List<String> candidates,
            Map<String, Product> products,
            Map<String, StockAvailability> availabilityById,
            Set<String> selectedIds
    ) {
        for (int candidateIndex = 0; candidateIndex < candidates.size(); candidateIndex++) {
            String productId = candidates.get(candidateIndex);
            Product product = products.get(productId);
            StockAvailability availability = availabilityById.getOrDefault(
                    productId, StockAvailability.OUT_OF_STOCK);

            if (product != null && !selectedIds.contains(productId) && availability.isEligible()) {
                return Optional.of(new ResolvedItem(slotIndex, candidateIndex, availability, product));
            }
        }

        return Optional.empty();
    }
}
