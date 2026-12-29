package com.erikj.grid.infrastructure.adapter.out.persistence.grid;

import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.PublicationWindow;
import com.erikj.grid.domain.model.Slot;

import java.util.ArrayList;
import java.util.List;

final class GridPersistenceMapper {

    private GridPersistenceMapper() {
    }

    static void applyDefinition(Grid grid, GridJpaEntity entity) {
        List<GridCandidateJpaValue> candidates = new ArrayList<>();
        for (int slotIndex = 0; slotIndex < grid.slots().size(); slotIndex++) {
            for (String productId : grid.slots().get(slotIndex).candidateProductIds()) {
                candidates.add(new GridCandidateJpaValue(slotIndex, productId));
            }
        }

        PublicationWindow publication = grid.publication();
        entity.replaceDefinition(grid.name(), grid.columns(), publication != null,
                publication == null ? null : publication.from(),
                publication == null ? null : publication.to(),
                grid.updatedAt(), candidates);
    }

    static Grid toDomain(GridJpaEntity entity) {
        List<List<String>> candidatesBySlot = new ArrayList<>();
        for (GridCandidateJpaValue candidate : entity.candidates()) {
            if (candidate.slotIndex() == candidatesBySlot.size()) {
                candidatesBySlot.add(new ArrayList<>());
            }
            candidatesBySlot.get(candidate.slotIndex()).add(candidate.productId());
        }

        List<Slot> slots = candidatesBySlot.stream().map(Slot::new).toList();
        PublicationWindow publication = entity.publicationPresent()
                ? new PublicationWindow(entity.publicationFrom(), entity.publicationTo())
                : null;
        return new Grid(entity.id(), entity.name(), entity.columns(), slots,
                publication, entity.updatedAt());
    }
}
