package com.erikj.grid.application.exception;

public final class StockServiceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public StockServiceException(String message) {
        super(message);
    }

    public StockServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
