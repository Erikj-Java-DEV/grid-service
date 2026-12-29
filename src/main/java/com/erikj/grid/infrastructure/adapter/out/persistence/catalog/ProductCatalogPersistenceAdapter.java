package com.erikj.grid.infrastructure.adapter.out.persistence.catalog;

import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.domain.model.Product;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class ProductCatalogPersistenceAdapter implements ProductCatalogPort {

    private static final String FIND_EXISTING_IDS = """
            SELECT product_id
            FROM products
            WHERE product_id IN (:ids)
            """;

    private static final String FIND_PRODUCTS = """
            SELECT product_id, product_name, description, media_urls, price, currency
            FROM products
            WHERE product_id IN (:ids)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public ProductCatalogPersistenceAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<String> findExistingIds(List<String> productIds) {
        if (productIds.isEmpty()) {
            return Set.of();
        }

        return Set.copyOf(jdbc.queryForList(
                FIND_EXISTING_IDS, Map.of("ids", productIds), String.class));
    }

    @Override
    public Map<String, Product> findByIds(List<String> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }

        return jdbc.query(FIND_PRODUCTS, Map.of("ids", productIds), (rs, rowNum) ->
                        new Product(
                                rs.getString("product_id"),
                                rs.getString("product_name"),
                                rs.getString("description"),
                                List.of(rs.getString("media_urls").split("\\|", -1)),
                                rs.getBigDecimal("price"),
                                rs.getString("currency")))
                .stream()
                .collect(Collectors.toUnmodifiableMap(Product::id, Function.identity()));
    }
}
