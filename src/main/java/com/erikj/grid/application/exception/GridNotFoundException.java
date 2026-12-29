package com.erikj.grid.application.exception;

import java.io.Serial;

public final class GridNotFoundException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public GridNotFoundException() {
        super("Grid not found");
    }
}
