package com.erikj.grid.domain.model;

import com.erikj.grid.domain.exception.InvalidPublicationWindowException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Objects;

public record PublicationWindow(OffsetDateTime from, OffsetDateTime to) {

    public PublicationWindow {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidPublicationWindowException();
        }
    }

    public boolean includes(Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        return (from == null || !at.isBefore(from.toInstant()))
                && (to == null || at.isBefore(to.toInstant()));
    }
}
