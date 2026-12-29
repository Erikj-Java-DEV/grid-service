package com.erikj.grid.infrastructure.adapter.in.rest.dto;

import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.PublicationWindow;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SavedGridResponse(
        String id,
        String name,
        int columns,
        List<SlotResponse> slots,
        PublicationResponse publication,
        Instant updatedAt
) {

    public static SavedGridResponse from(Grid grid) {
        PublicationWindow window = grid.publication();
        PublicationResponse publication = window == null ? null : new PublicationResponse(window.from(), window.to());
        List<SlotResponse> slots = grid.slots().stream()
                .map(slot -> new SlotResponse(slot.candidateProductIds()))
                .toList();
        return new SavedGridResponse(grid.id(), grid.name(), grid.columns(), slots, publication, grid.updatedAt());
    }

    public record SlotResponse(List<String> candidateProductIds) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PublicationResponse(OffsetDateTime from, OffsetDateTime to) {
    }
}
