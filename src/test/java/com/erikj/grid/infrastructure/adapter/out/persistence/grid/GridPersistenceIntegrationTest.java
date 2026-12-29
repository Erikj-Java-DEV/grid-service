package com.erikj.grid.infrastructure.adapter.out.persistence.grid;

import com.erikj.grid.application.model.SaveGridResult;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.PublicationWindow;
import com.erikj.grid.domain.model.Slot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class GridPersistenceIntegrationTest {

    private static final Instant UPDATED_AT = Instant.parse("2027-01-01T10:00:00.123456789Z");

    private final GridStorePort gridStore;
    private final JdbcTemplate jdbc;

    @Autowired
    GridPersistenceIntegrationTest(GridStorePort gridStore, JdbcTemplate jdbc) {
        this.gridStore = gridStore;
        this.jdbc = jdbc;
    }

    @Test
    void shouldReturnEmptyWhenGridDoesNotExist() {
        assertThat(gridStore.findById("missing-grid")).isEmpty();
    }

    @Test
    void shouldCreateAndLoadCompleteDefinitionWithOriginalCandidateOrder() {
        Grid grid = new Grid("ordered-grid", "Mujer · Novedades", 3,
                List.of(new Slot(List.of("P004", "P002", "P001")),
                        new Slot(List.of("P001", "P003"))),
                new PublicationWindow(OffsetDateTime.parse("2027-01-07T00:00:00.123456789+01:00"),
                        OffsetDateTime.parse("2027-02-01T00:00:00+02:00")), UPDATED_AT);

        SaveGridResult result = gridStore.save(grid);

        assertThat(result.created()).isTrue();
        assertThat(result.grid()).isEqualTo(grid);
        assertThat(gridStore.findById(grid.id())).contains(grid);
    }

    @Test
    void shouldReplaceEntireDefinitionAndRemoveObsoleteCandidates() {
        String id = "replace-grid";
        Grid original = new Grid(id, "Original", 4,
                List.of(new Slot(List.of("P001", "P002", "P003")), new Slot(List.of("P005"))),
                new PublicationWindow(OffsetDateTime.parse("2027-01-01T00:00:00Z"), null), UPDATED_AT);
        gridStore.save(original);

        Grid replacement = new Grid(id, "Replacement", 1,
                List.of(new Slot(List.of("P004"))), null, UPDATED_AT.plusSeconds(5));
        SaveGridResult result = gridStore.save(replacement);

        assertThat(result.created()).isFalse();
        assertThat(result.grid()).isEqualTo(replacement);
        assertThat(gridStore.findById(id)).contains(replacement);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM grid_candidates WHERE grid_id = ?",
                Long.class, id)).isEqualTo(1L);
    }

    @Test
    void shouldKeepSameDefinitionWhenRepeatedlySavingIdenticalInput() {
        Grid original = grid("repeat-grid", "Repeated");
        assertThat(gridStore.save(original).created()).isTrue();
        assertThat(gridStore.save(original).created()).isFalse();
        assertThat(gridStore.findById(original.id())).contains(original);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM grid_candidates WHERE grid_id = ?",
                Long.class, original.id())).isEqualTo(1L);
    }

    @Test
    void shouldPreserveAbsentAndExplicitlyOpenPublicationWindows() {
        Grid absent = grid("absent-window", "Absent");
        Grid open = new Grid("open-window", "Open", 2, absent.slots(),
                new PublicationWindow(null, null), UPDATED_AT);
        Grid until = new Grid("until-window", "Until", 2, absent.slots(),
                new PublicationWindow(null, OffsetDateTime.parse("2027-02-01T00:00:00+01:00")),
                UPDATED_AT);
        Grid from = new Grid("from-window", "From", 2, absent.slots(),
                new PublicationWindow(OffsetDateTime.parse("2027-01-01T00:00:00-03:00"), null),
                UPDATED_AT);

        for (Grid definition : List.of(absent, open, until, from)) {
            gridStore.save(definition);
            assertThat(gridStore.findById(definition.id())).contains(definition);
        }
    }

    @Test
    void shouldPersistMaximumNumberOfSlotsAndCandidatesInOrder() {
        List<Slot> slots = IntStream.range(0, 60)
                .mapToObj(index -> new Slot(List.of("P005", "P004", "P003", "P002", "P001")))
                .toList();
        Grid maximum = new Grid("maximum-grid", "Maximum", 4, slots, null, UPDATED_AT);

        gridStore.save(maximum);

        assertThat(gridStore.findById(maximum.id())).contains(maximum);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM grid_candidates WHERE grid_id = ?",
                Long.class, maximum.id())).isEqualTo(300L);
    }

    @Test
    void shouldReportOnlyOneCreationForConcurrentSavesOfSameGrid() throws Exception {
        Grid first = grid("concurrent-grid", "First");
        Grid second = grid("concurrent-grid", "Second");
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<SaveGridResult> firstFuture = executor.submit(() -> {
                start.await();
                return gridStore.save(first);
            });
            Future<SaveGridResult> secondFuture = executor.submit(() -> {
                start.await();
                return gridStore.save(second);
            });
            start.countDown();

            SaveGridResult firstResult = firstFuture.get(10, TimeUnit.SECONDS);
            SaveGridResult secondResult = secondFuture.get(10, TimeUnit.SECONDS);

            assertThat(List.of(firstResult.created(), secondResult.created()))
                    .containsExactlyInAnyOrder(true, false);
            Grid replacement = firstResult.created() ? secondResult.grid() : firstResult.grid();
            assertThat(gridStore.findById(first.id())).contains(replacement);
        }
    }

    private static Grid grid(String id, String name) {
        return new Grid(id, name, 2, List.of(new Slot(List.of("P001"))), null, UPDATED_AT);
    }
}
