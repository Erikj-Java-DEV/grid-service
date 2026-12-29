package com.erikj.grid.infrastructure.adapter.in.rest.dto;

import com.erikj.grid.domain.model.Product;
import com.erikj.grid.domain.model.ResolvedGrid;
import com.erikj.grid.domain.model.ResolvedItem;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ResolvedGridResponse(
        String id,
        String name,
        int columns,
        Instant resolvedAt,
        int unresolvedSlots,
        List<ItemResponse> items
) {

    public static ResolvedGridResponse from(ResolvedGrid grid) {
        return new ResolvedGridResponse(grid.id(), grid.name(), grid.columns(), grid.resolvedAt(),
                grid.unresolvedSlots(), grid.items().stream().map(ItemResponse::from).toList());
    }

    public record ItemResponse(int slotIndex, int candidateIndex, String availability, ProductResponse product) {

        private static ItemResponse from(ResolvedItem item) {
            return new ItemResponse(item.slotIndex(), item.candidateIndex(), item.availability().name(),
                    ProductResponse.from(item.product()));
        }
    }

    public record ProductResponse(
            String id, String name, String description, List<String> media, BigDecimal price, String currency
    ) {

        private static ProductResponse from(Product product) {
            return new ProductResponse(product.id(), product.name(), product.description(), product.media(),
                    product.price(), product.currency());
        }
    }
}
