package com.erikj.grid.application.port.out;

import com.erikj.grid.domain.model.StockAvailability;

import java.util.List;
import java.util.Map;

public interface StockPort {

    /**
     * Queries current availability in one request. The adapter returns UNKNOWN
     * for every requested id on the specified stock service failures.
     */
    Map<String, StockAvailability> queryStock(List<String> productIds);
}
