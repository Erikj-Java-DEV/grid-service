package com.erikj.grid.application.exception;

import java.io.Serial;

public final class GridNotPublishedException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public GridNotPublishedException() {
        super("Grid not published at the requested time");
    }
}
