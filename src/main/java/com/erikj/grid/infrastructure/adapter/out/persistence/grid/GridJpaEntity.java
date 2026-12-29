package com.erikj.grid.infrastructure.adapter.out.persistence.grid;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.TimeZoneStorageType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "grid_definitions")
public class GridJpaEntity {

    @Id
    @Column(name = "grid_id", length = 40)
    private String id;

    @Version
    @Column(name = "revision", nullable = false)
    private Long revision;

    @Column(name = "grid_name", nullable = false)
    private String name;

    @Column(name = "column_count", nullable = false)
    private int columns;

    @Column(name = "publication_present", nullable = false)
    private boolean publicationPresent;

    @TimeZoneStorage(TimeZoneStorageType.NATIVE)
    @Column(name = "publication_from")
    private OffsetDateTime publicationFrom;

    @TimeZoneStorage(TimeZoneStorageType.NATIVE)
    @Column(name = "publication_to")
    private OffsetDateTime publicationTo;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "grid_candidates", joinColumns = @JoinColumn(name = "grid_id"))
    @OrderColumn(name = "candidate_order", nullable = false)
    private List<GridCandidateJpaValue> candidates = new ArrayList<>();

    protected GridJpaEntity() {
        // Required by JPA
    }

    GridJpaEntity(String id) {
        this.id = id;
    }

    void replaceDefinition(
            String name,
            int columns,
            boolean publicationPresent,
            OffsetDateTime publicationFrom,
            OffsetDateTime publicationTo,
            Instant updatedAt,
            List<GridCandidateJpaValue> candidates
    ) {
        this.name = name;
        this.columns = columns;
        this.publicationPresent = publicationPresent;
        this.publicationFrom = publicationFrom;
        this.publicationTo = publicationTo;
        this.updatedAt = updatedAt;
        this.candidates.clear();
        this.candidates.addAll(candidates);
    }

    String id() {
        return id;
    }

    String name() {
        return name;
    }

    int columns() {
        return columns;
    }

    boolean publicationPresent() {
        return publicationPresent;
    }

    OffsetDateTime publicationFrom() {
        return publicationFrom;
    }

    OffsetDateTime publicationTo() {
        return publicationTo;
    }

    Instant updatedAt() {
        return updatedAt;
    }

    List<GridCandidateJpaValue> candidates() {
        return candidates;
    }
}
