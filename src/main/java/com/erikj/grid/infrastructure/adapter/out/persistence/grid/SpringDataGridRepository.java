package com.erikj.grid.infrastructure.adapter.out.persistence.grid;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SpringDataGridRepository extends JpaRepository<GridJpaEntity, String> {

    @Query("select distinct g from GridJpaEntity g left join fetch g.candidates where g.id = :id")
    Optional<GridJpaEntity> findDefinitionById(@Param("id") String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GridJpaEntity g where g.id = :id")
    Optional<GridJpaEntity> findByIdForUpdate(@Param("id") String id);
}
