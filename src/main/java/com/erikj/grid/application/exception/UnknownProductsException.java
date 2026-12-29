package com.erikj.grid.application.exception;

import java.io.Serial;
import java.util.List;

public final class UnknownProductsException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public UnknownProductsException(List<String> productIds) {
        super("Unknown product ids: " + String.join(", ", productIds));
    }
}
