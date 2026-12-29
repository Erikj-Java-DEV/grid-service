package com.erikj.grid.application.service;

import com.erikj.grid.application.exception.UnknownProductsException;
import com.erikj.grid.application.model.SaveGridCommand;
import com.erikj.grid.application.model.SaveGridResult;
import com.erikj.grid.application.port.in.SaveGridUseCase;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.domain.model.Grid;

import java.time.Clock;
import java.util.List;
import java.util.Set;

public final class SaveGridService implements SaveGridUseCase {

    private final GridStorePort gridStore;
    private final ProductCatalogPort catalog;
    private final Clock clock;

    public SaveGridService(GridStorePort gridStore, ProductCatalogPort catalog, Clock clock) {
        this.gridStore = gridStore;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Override
    public SaveGridResult saveGrid(SaveGridCommand command) {
        Grid grid = new Grid(command.id(), command.name(), command.columns(), command.slots(),
                command.publication(), clock.instant());

        List<String> productIds = grid.distinctCandidateProductIds();
        Set<String> existingIds = catalog.findExistingIds(productIds);
        List<String> unknownIds = productIds.stream()
                .filter(id -> !existingIds.contains(id))
                .toList();

        if (!unknownIds.isEmpty()) {
            throw new UnknownProductsException(unknownIds);
        }

        return gridStore.save(grid);
    }
}
