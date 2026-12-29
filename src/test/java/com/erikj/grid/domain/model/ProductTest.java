package com.erikj.grid.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductTest {

    @Test
    void shouldPreserveMediaOrderAndPreventExternalMutation() {
        String primary = "https://example.com/placeholder/first.jpg";
        String secondary = "https://example.com/placeholder/second.jpg";
        List<String> media = new ArrayList<>(List.of(primary, secondary));
        Product product = new Product("P001", "Camisa", "Camisa blanca", media,
                new BigDecimal("35.95"), "EUR");

        media.clear();

        assertEquals(List.of(primary, secondary), product.media());
        assertEquals(new BigDecimal("35.95"), product.price());
        assertThrows(UnsupportedOperationException.class, () -> product.media().clear());
    }

    @Test
    void shouldRejectNegativePrice() {
        assertThrows(IllegalArgumentException.class, () -> new Product(
                "P001", "Camisa", "Camisa blanca", List.of(), new BigDecimal("-0.01"), "EUR"));
    }

    @Test
    void shouldAcceptZeroPrice() {
        Product product = new Product("P001", "Camisa", "Camisa blanca", List.of(),
                BigDecimal.ZERO, "EUR");

        assertEquals(BigDecimal.ZERO, product.price());
    }
}
