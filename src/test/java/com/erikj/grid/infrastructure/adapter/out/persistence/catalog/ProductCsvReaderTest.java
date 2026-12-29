package com.erikj.grid.infrastructure.adapter.out.persistence.catalog;

import com.erikj.grid.domain.model.Product;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductCsvReaderTest {

    @Test
    void shouldPreserveQuotedFieldsUtf8AndMediaOrder() throws IOException {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio,moneda
                P001,Camisa,"Algodón, cuello clásico",https://example.com/a.jpg|https://example.com/b.mp4,35.95,EUR
                """;

        Product product = readProducts(csv).getFirst();

        assertThat(product.id()).isEqualTo("P001");
        assertThat(product.name()).isEqualTo("Camisa");
        assertThat(product.description()).isEqualTo("Algodón, cuello clásico");
        assertThat(product.media()).containsExactly("https://example.com/a.jpg", "https://example.com/b.mp4");
        assertThat(product.price()).isEqualByComparingTo("35.95");
        assertThat(product.currency()).isEqualTo("EUR");
    }

    @Test
    void shouldDefaultToEurWhenCurrencyColumnIsMissing() throws IOException {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio
                P001,Camisa,Algodón,https://example.com/a.jpg,35.95
                """;

        assertThat(readProducts(csv).getFirst().currency()).isEqualTo("EUR");
    }

    @Test
    void shouldDefaultToEurWhenCurrencyIsEmpty() throws IOException {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio,moneda
                P001,Camisa,Algodón,https://example.com/a.jpg,35.95,
                """;

        assertThat(readProducts(csv).getFirst().currency()).isEqualTo("EUR");
    }

    @Test
    void shouldPreserveProvidedCurrency() throws IOException {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio,moneda
                P001,Camisa,Algodón,https://example.com/a.jpg,35.95,USD
                """;

        assertThat(readProducts(csv).getFirst().currency()).isEqualTo("USD");
    }

    @Test
    void shouldRejectMissingRequiredHeader() {
        String csv = "id,nombre,precio\nP001,Camisa,35.95\n";

        assertThatThrownBy(() -> readProducts(csv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Missing required product CSV headers");
    }

    @Test
    void shouldRejectMissingRequiredValue() {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio
                P001,,Algodón,https://example.com/a.jpg,35.95
                """;

        assertThatThrownBy(() -> readProducts(csv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Missing required field: nombre");
    }

    @Test
    void shouldRejectInvalidPrice() {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio
                P001,Camisa,Algodón,https://example.com/a.jpg,invalid
                """;

        assertThatThrownBy(() -> readProducts(csv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid product CSV record");
    }

    @Test
    void shouldRejectNegativePrice() {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio
                P001,Camisa,Algodón,https://example.com/a.jpg,-1.00
                """;

        assertThatThrownBy(() -> readProducts(csv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("price must not be negative");
    }

    @Test
    void shouldRejectRelativeMediaUri() {
        String csv = """
                id,nombre,descripcion,contenido_multimedia,precio
                P001,Camisa,Algodón,relative.jpg,35.95
                """;

        assertThatThrownBy(() -> readProducts(csv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid media URI");
    }

    private List<Product> readProducts(String csv) throws IOException {
        List<Product> products = new ArrayList<>();
        long count = ProductCsvReader.read(new StringReader(csv), products::add);
        assertThat(count).isEqualTo(products.size());
        return products;
    }
}
