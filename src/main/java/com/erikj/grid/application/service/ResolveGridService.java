package com.erikj.grid.application.service;

import com.erikj.grid.application.exception.GridNotFoundException;
import com.erikj.grid.application.exception.GridNotPublishedException;
import com.erikj.grid.application.port.in.ResolveGridUseCase;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.application.port.out.StockPort;
import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.Product;
import com.erikj.grid.domain.model.ResolvedGrid;
import com.erikj.grid.domain.model.StockAvailability;
import com.erikj.grid.domain.service.GridResolver;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ResolveGridService implements ResolveGridUseCase {

    private final GridStorePort gridStore;
    private final ProductCatalogPort catalog;
    private final StockPort stock;
    private final GridResolver resolver;
    private final Clock clock;

    public ResolveGridService(
            GridStorePort gridStore,
            ProductCatalogPort catalog,
            StockPort stock,
            GridResolver resolver,
            Clock clock
    ) {
        this.gridStore = gridStore;
        this.catalog = catalog;
        this.stock = stock;
        this.resolver = resolver;
        this.clock = clock;
    }

    @Override
    public ResolvedGrid resolveGrid(String gridId, Instant at) {
        Instant publicationAt = at == null ? clock.instant() : at;
        Grid grid = gridStore.findById(gridId).orElseThrow(GridNotFoundException::new);

        if (!grid.isPublishedAt(publicationAt)) {
            throw new GridNotPublishedException();
        }

        List<String> productIds = grid.distinctCandidateProductIds();
        Map<String, Product> products = catalog.findByIds(productIds);
        Map<String, StockAvailability> availability = stock.queryStock(productIds);

        return resolver.resolve(grid, products, availability, clock.instant());
    }
}
