package com.erikj.grid.infrastructure.adapter.out.persistence.catalog;

import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.domain.model.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ProductCatalogPersistenceIntegrationTest {

    private final ProductCatalogPort catalog;
    private final JdbcTemplate jdbc;

    @Autowired
    ProductCatalogPersistenceIntegrationTest(ProductCatalogPort catalog, JdbcTemplate jdbc) {
        this.catalog = catalog;
        this.jdbc = jdbc;
    }

    @Test
    void shouldImportAllProvidedProductsAtStartup() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM products", Long.class)).isEqualTo(30L);
        assertThat(catalog.findExistingIds(List.of("P001", "P030")))
                .containsExactlyInAnyOrder("P001", "P030");
    }

    @Test
    void shouldReturnOnlyExistingRequestedIds() {
        assertThat(catalog.findExistingIds(List.of("P001", "P999", "P005", "P001")))
                .containsExactlyInAnyOrder("P001", "P005");
    }

    @Test
    void shouldLoadRequestedProductsWithCompleteData() {
        Map<String, Product> products = catalog.findByIds(List.of("P005", "P001", "P999"));

        assertThat(products).containsOnlyKeys("P005", "P001");
        Product product = products.get("P001");
        assertThat(product.name()).isEqualTo("Camisa popelín oversize");
        assertThat(product.description())
                .isEqualTo("Camisa de popelín de algodón con corte oversize y cuello clásico.");
        assertThat(product.media()).containsExactly(
                "https://example.com/placeholder/catalogo/P001/1.jpg",
                "https://example.com/placeholder/catalogo/P001/2.jpg");
        assertThat(product.price()).isEqualByComparingTo("35.95");
        assertThat(product.currency()).isEqualTo("EUR");
        assertThat(products.get("P005").media()).containsExactly(
                "https://example.com/placeholder/catalogo/P005/1.jpg",
                "https://example.com/placeholder/catalogo/P005/2.jpg",
                "https://example.com/placeholder/catalogo/P005/video.mp4");
    }

    @Test
    void shouldReturnEmptyResultsWhenNoProductsExist() {
        assertThat(catalog.findExistingIds(List.of("P999"))).isEmpty();
        assertThat(catalog.findByIds(List.of("P999"))).isEmpty();
    }

    @Test
    void shouldReturnEmptyResultsForEmptyInput() {
        assertThat(catalog.findExistingIds(List.of())).isEmpty();
        assertThat(catalog.findByIds(List.of())).isEmpty();
    }

    @Test
    @Transactional
    void shouldImportCatalogAcrossMultipleBatches() {
        StringBuilder csv = new StringBuilder(
                "id,nombre,descripcion,contenido_multimedia,precio\n");
        for (int i = 1; i <= 501; i++) {
            csv.append("B").append(i)
                    .append(",Producto,Descripción,https://example.com/image.jpg,10.00\n");
        }
        ByteArrayResource resource = new ByteArrayResource(csv.toString().getBytes(StandardCharsets.UTF_8));
        ProductCatalogImporter importer = new ProductCatalogImporter(jdbc, resource);

        importer.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM products", Long.class)).isEqualTo(501L);
        assertThat(catalog.findExistingIds(List.of("B1", "B500", "B501", "P001")))
                .containsExactlyInAnyOrder("B1", "B500", "B501");
        assertThat(catalog.findByIds(List.of("B501")).get("B501").currency()).isEqualTo("EUR");
    }
}
