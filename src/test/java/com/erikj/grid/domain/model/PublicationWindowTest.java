package com.erikj.grid.domain.model;

import com.erikj.grid.domain.exception.InvalidPublicationWindowException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicationWindowTest {

    private static final OffsetDateTime FROM = OffsetDateTime.parse("2027-01-07T00:00:00+01:00");
    private static final OffsetDateTime TO = OffsetDateTime.parse("2027-02-01T00:00:00+01:00");

    @Test
    void shouldIncludeStartAndExcludeEndAcrossTimeZones() {
        PublicationWindow window = new PublicationWindow(FROM, TO);

        assertFalse(window.includes(FROM.toInstant().minusNanos(1)));
        assertTrue(window.includes(Instant.parse("2027-01-06T23:00:00Z")));
        assertTrue(window.includes(TO.toInstant().minusNanos(1)));
        assertFalse(window.includes(Instant.parse("2027-01-31T23:00:00Z")));
    }

    @Test
    void shouldAllowOpenEndedWindow() {
        PublicationWindow window = new PublicationWindow(FROM, null);

        assertFalse(window.includes(FROM.toInstant().minusSeconds(1)));
        assertTrue(window.includes(FROM.toInstant()));
        assertTrue(window.includes(TO.toInstant()));
    }

    @Test
    void shouldAllowOpenStartedWindow() {
        PublicationWindow window = new PublicationWindow(null, TO);

        assertTrue(window.includes(FROM.toInstant()));
        assertFalse(window.includes(TO.toInstant()));
    }

    @Test
    void shouldAllowWindowWithoutEitherBound() {
        PublicationWindow window = new PublicationWindow(null, null);

        assertTrue(window.includes(FROM.toInstant()));
        assertTrue(window.includes(TO.toInstant()));
    }

    @Test
    void shouldRejectEqualOrReversedBoundsEvenWithDifferentOffsets() {
        OffsetDateTime sameInstant = OffsetDateTime.parse("2027-01-06T23:00:00Z");

        assertThrows(InvalidPublicationWindowException.class,
                () -> new PublicationWindow(FROM, sameInstant));
        assertThrows(InvalidPublicationWindowException.class,
                () -> new PublicationWindow(TO, FROM));
    }
}
