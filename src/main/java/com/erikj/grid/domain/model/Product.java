package com.erikj.grid.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record Product(
        String id,
        String name,
        String description,
        List<String> media,
        BigDecimal price,
        String currency
) {

    public Product {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(description, "description must not be null");
        Objects.requireNonNull(media, "media must not be null");
        Objects.requireNonNull(price, "price must not be null");
        Objects.requireNonNull(currency, "currency must not be null");

        if (price.signum() < 0) {
            throw new IllegalArgumentException("price must not be negative");
        }

        media = List.copyOf(media);
    }
}
