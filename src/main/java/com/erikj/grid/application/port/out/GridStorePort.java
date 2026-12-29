package com.erikj.grid.application.port.out;

import com.erikj.grid.application.model.SaveGridResult;
import com.erikj.grid.domain.model.Grid;

import java.util.Optional;

public interface GridStorePort {

    Optional<Grid> findById(String gridId);

    /**
     * Creates or fully replaces a definition and reports whether it was created.
     * The adapter must keep the outcome consistent with the persisted operation.
     */
    SaveGridResult save(Grid grid);
}
