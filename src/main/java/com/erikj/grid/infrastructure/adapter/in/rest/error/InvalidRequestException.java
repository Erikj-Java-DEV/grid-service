package com.erikj.grid.infrastructure.adapter.in.rest.error;

import java.io.Serial;

public final class InvalidRequestException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidRequestException(String message) {
        super(message);
    }
}
