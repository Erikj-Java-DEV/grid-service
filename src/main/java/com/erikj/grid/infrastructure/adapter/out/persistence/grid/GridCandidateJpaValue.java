package com.erikj.grid.infrastructure.adapter.out.persistence.grid;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class GridCandidateJpaValue {

    @Column(name = "slot_index", nullable = false)
    private int slotIndex;

    @Column(name = "product_id", nullable = false)
    private String productId;

    protected GridCandidateJpaValue() {
        // Required by JPA
    }

    GridCandidateJpaValue(int slotIndex, String productId) {
        this.slotIndex = slotIndex;
        this.productId = productId;
    }

    int slotIndex() {
        return slotIndex;
    }

    String productId() {
        return productId;
    }
}
