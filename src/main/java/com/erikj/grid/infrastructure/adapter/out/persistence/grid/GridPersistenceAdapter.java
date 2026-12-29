package com.erikj.grid.infrastructure.adapter.out.persistence.grid;

import com.erikj.grid.application.model.SaveGridResult;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.domain.model.Grid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

@Repository
public class GridPersistenceAdapter implements GridStorePort {

    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private final SpringDataGridRepository repository;
    private final TransactionTemplate writeTransaction;

    public GridPersistenceAdapter(
            SpringDataGridRepository repository,
            PlatformTransactionManager transactionManager
    ) {
        this.repository = repository;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.writeTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Grid> findById(String gridId) {
        return repository.findDefinitionById(gridId).map(GridPersistenceMapper::toDomain);
    }

    @Override
    public SaveGridResult save(Grid grid) {
        try {
            return saveInTransaction(grid);
        } catch (DataIntegrityViolationException exception) {
            // A simultaneous creation may win the primary-key race. Retry only after rollback.
            if (!isUniqueViolation(exception)) {
                throw exception;
            }
            return saveInTransaction(grid);
        }
    }

    private SaveGridResult saveInTransaction(Grid grid) {
        return Objects.requireNonNull(writeTransaction.execute(status -> {
            Optional<GridJpaEntity> existing = repository.findByIdForUpdate(grid.id());
            boolean created = existing.isEmpty();
            GridJpaEntity entity = existing.orElseGet(() -> new GridJpaEntity(grid.id()));
            GridPersistenceMapper.applyDefinition(grid, entity);
            GridJpaEntity saved = repository.saveAndFlush(entity);
            return new SaveGridResult(GridPersistenceMapper.toDomain(saved), created);
        }));
    }

    private static boolean isUniqueViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception.getMostSpecificCause();
        return cause instanceof SQLException sqlException
                && UNIQUE_VIOLATION_SQL_STATE.equals(sqlException.getSQLState());
    }
}
