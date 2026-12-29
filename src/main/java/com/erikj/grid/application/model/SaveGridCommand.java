package com.erikj.grid.application.model;

import com.erikj.grid.domain.model.PublicationWindow;
import com.erikj.grid.domain.model.Slot;

import java.util.List;

public record SaveGridCommand(
        String id,
        String name,
        int columns,
        List<Slot> slots,
        PublicationWindow publication
) {

    public SaveGridCommand {
        slots = List.copyOf(slots);
    }
}
