package com.erikj.grid.application.model;

import com.erikj.grid.domain.model.Grid;

import java.util.Objects;

public record SaveGridResult(Grid grid, boolean created) {

    public SaveGridResult {
        Objects.requireNonNull(grid, "grid must not be null");
    }
}
