package com.erikj.grid.domain.model;

public enum StockAvailability {
    IN_STOCK,
    OUT_OF_STOCK,
    UNKNOWN;

    public boolean isEligible() {
        return this != OUT_OF_STOCK;
    }
}
