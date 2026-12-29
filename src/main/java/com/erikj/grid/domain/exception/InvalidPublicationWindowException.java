package com.erikj.grid.domain.exception;

import java.io.Serial;

public final class InvalidPublicationWindowException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidPublicationWindowException() {
        super("publication.from must be before publication.to");
    }
}
