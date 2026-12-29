package com.erikj.grid.infrastructure.adapter.out.persistence.catalog;

import com.erikj.grid.domain.model.Product;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component
public class ProductCatalogImporter implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProductCatalogImporter.class);
    private static final int BATCH_SIZE = 500;
    private static final String INSERT_PRODUCT = """
            INSERT INTO products (product_id, product_name, description, media_urls, price, currency)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbc;
    private final Resource catalogResource;

    public ProductCatalogImporter(
            JdbcTemplate jdbc,
            @Value("${grid.catalog.location:classpath:data/productos.csv}") Resource catalogResource
    ) {
        this.jdbc = jdbc;
        this.catalogResource = catalogResource;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Refresh the catalog as one transaction, without modifying grid definitions.
        jdbc.update("DELETE FROM products");
        List<Product> batch = new ArrayList<>(BATCH_SIZE);

        try (Reader reader = new InputStreamReader(catalogResource.getInputStream(), StandardCharsets.UTF_8)) {
            long imported = ProductCsvReader.read(reader, product -> {
                batch.add(product);
                if (batch.size() == BATCH_SIZE) {
                    insertBatch(batch);
                    batch.clear();
                }
            });

            if (imported == 0) {
                throw new IllegalStateException("Product catalog is empty");
            }
            if (!batch.isEmpty()) {
                insertBatch(batch);
            }

            LOGGER.info("Imported {} products into the catalog", imported);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read product catalog: " + catalogResource, exception);
        }
    }

    private void insertBatch(List<Product> products) {
        jdbc.batchUpdate(INSERT_PRODUCT, products, BATCH_SIZE, (statement, product) -> {
            statement.setString(1, product.id());
            statement.setString(2, product.name());
            statement.setString(3, product.description());
            statement.setString(4, String.join("|", product.media()));
            statement.setBigDecimal(5, product.price());
            statement.setString(6, product.currency());
        });
    }
}
