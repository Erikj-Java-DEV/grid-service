package com.erikj.grid.application.port.in;

import com.erikj.grid.domain.model.ResolvedGrid;

import java.time.Instant;

public interface ResolveGridUseCase {

    /**
     * Resolves the grid using current stock. A null at uses the current instant
     * to evaluate publication only.
     */
    ResolvedGrid resolveGrid(String gridId, Instant at);
}
