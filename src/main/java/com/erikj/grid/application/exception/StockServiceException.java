package com.erikj.grid.application.exception;

import java.io.Serial;

public final class StockServiceException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public StockServiceException(String message) {
        super(message);
    }

    public StockServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
