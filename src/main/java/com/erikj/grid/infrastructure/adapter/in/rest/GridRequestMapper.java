package com.erikj.grid.infrastructure.adapter.in.rest;

import com.erikj.grid.application.model.SaveGridCommand;
import com.erikj.grid.domain.model.PublicationWindow;
import com.erikj.grid.domain.model.Slot;
import com.erikj.grid.infrastructure.adapter.in.rest.error.InvalidRequestException;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Validates the JSON contract without Jackson scalar coercion. */
final class GridRequestMapper {

    private static final Pattern GRID_ID = Pattern.compile("^[a-z0-9-]{3,40}$");
    private static final Pattern DATE_TIME = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}[Tt][0-9]{2}:[0-9]{2}:[0-9]{2}"
                    + "(?:\\.[0-9]{1,9})?(?:[Zz]|[+-][0-9]{2}:[0-9]{2})");

    private GridRequestMapper() {
    }

    static void validateGridId(String gridId) {
        if (!GRID_ID.matcher(gridId).matches()) {
            throw new InvalidRequestException("Invalid gridId");
        }
    }

    static Instant parseAt(String at) {
        return at == null ? null : parseDateTime(at, "at").toInstant();
    }

    static SaveGridCommand toCommand(String gridId, JsonNode body) {
        validateGridId(gridId);
        if (body == null || !body.isObject()) {
            throw new InvalidRequestException("Grid definition must be an object");
        }

        String name = requiredText(body.path("name"), "name");
        int nameLength = name.codePointCount(0, name.length());
        if (nameLength < 1 || nameLength > 80) {
            throw new InvalidRequestException("name must contain between 1 and 80 characters");
        }

        JsonNode columns = body.path("columns");
        if (!columns.isNumber()) {
            throw new InvalidRequestException("columns must be an integer between 1 and 4");
        }
        BigDecimal columnCount = columns.decimalValue();
        if (columnCount.compareTo(BigDecimal.ONE) < 0 || columnCount.compareTo(BigDecimal.valueOf(4)) > 0
                || columnCount.stripTrailingZeros().scale() > 0) {
            throw new InvalidRequestException("columns must be an integer between 1 and 4");
        }

        List<Slot> slots = readSlots(body.path("slots"));
        PublicationWindow publication = readPublication(body.get("publication"));
        return new SaveGridCommand(gridId, name, columns.intValue(), slots, publication);
    }

    private static List<Slot> readSlots(JsonNode slots) {
        requireArraySize(slots, 1, 60, "slots");
        List<Slot> result = new ArrayList<>(slots.size());
        for (JsonNode slot : slots) {
            if (!slot.isObject()) {
                throw new InvalidRequestException("Each slot must be an object");
            }
            JsonNode candidates = slot.path("candidateProductIds");
            requireArraySize(candidates, 1, 5, "candidateProductIds");
            List<String> ids = new ArrayList<>(candidates.size());
            Set<String> seen = new HashSet<>();
            for (JsonNode candidate : candidates) {
                String id = requiredText(candidate, "candidateProductIds item");
                if (!seen.add(id)) {
                    throw new InvalidRequestException("candidateProductIds must be unique within a slot");
                }
                ids.add(id);
            }
            result.add(new Slot(ids));
        }
        return result;
    }

    private static PublicationWindow readPublication(JsonNode publication) {
        if (publication == null) {
            return null;
        }
        if (!publication.isObject()) {
            throw new InvalidRequestException("publication must be an object");
        }
        OffsetDateTime from = readOptionalDate(publication, "from");
        OffsetDateTime to = readOptionalDate(publication, "to");
        return new PublicationWindow(from, to);
    }

    private static OffsetDateTime readOptionalDate(JsonNode publication, String field) {
        JsonNode value = publication.get(field);
        String path = "publication." + field;
        return value == null ? null : parseDateTime(requiredText(value, path), path);
    }

    private static OffsetDateTime parseDateTime(String value, String field) {
        String message = field + " must be an ISO 8601 date-time with a timezone";
        if (!DATE_TIME.matcher(value).matches()) {
            throw new InvalidRequestException(message);
        }
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw new InvalidRequestException(message);
        }
    }

    private static String requiredText(JsonNode value, String field) {
        if (!value.isTextual()) {
            throw new InvalidRequestException(field + " must be a string");
        }
        return value.textValue();
    }

    private static void requireArraySize(JsonNode value, int min, int max, String field) {
        if (!value.isArray() || value.size() < min || value.size() > max) {
            throw new InvalidRequestException(field + " must contain between " + min + " and " + max + " elements");
        }
    }
}
