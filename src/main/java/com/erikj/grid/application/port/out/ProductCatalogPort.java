package com.erikj.grid.application.port.out;

import com.erikj.grid.domain.model.Product;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface ProductCatalogPort {

    Set<String> findExistingIds(List<String> productIds);

    Map<String, Product> findByIds(List<String> productIds);
}
