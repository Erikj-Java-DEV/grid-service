package com.erikj.grid.application.service;

import com.erikj.grid.application.exception.GridNotFoundException;
import com.erikj.grid.application.exception.GridNotPublishedException;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.application.port.out.StockPort;
import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.Product;
import com.erikj.grid.domain.model.PublicationWindow;
import com.erikj.grid.domain.model.ResolvedGrid;
import com.erikj.grid.domain.model.ResolvedItem;
import com.erikj.grid.domain.model.Slot;
import com.erikj.grid.domain.model.StockAvailability;
import com.erikj.grid.domain.service.GridResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResolveGridServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-07T10:00:00Z");
    private static final String GRID_ID = "grid-1";
    private static final Product P001 = product("P001");
    private static final Product P002 = product("P002");
    private static final List<String> IDS = List.of("P002", "P001");
    private static final List<Slot> SLOTS = List.of(new Slot(IDS), new Slot(List.of("P002")));

    @Mock
    private GridStorePort gridStore;

    @Mock
    private ProductCatalogPort catalog;

    @Mock
    private StockPort stock;

    private ResolveGridService service;

    @BeforeEach
    void setUp() {
        service = new ResolveGridService(gridStore, catalog, stock, new GridResolver(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldReturnNotFoundWithoutQueryingCatalogOrStock() {
        when(gridStore.findById(GRID_ID)).thenReturn(Optional.empty());

        GridNotFoundException exception = assertThrows(GridNotFoundException.class,
                () -> service.resolveGrid(GRID_ID, null));

        assertEquals("Grid not found", exception.getMessage());
        verify(gridStore).findById(GRID_ID);
        verifyNoInteractions(catalog, stock);
    }

    @Test
    void shouldRejectUnpublishedGridBeforeQueryingCatalogOrStock() {
        PublicationWindow futureWindow = new PublicationWindow(
                OffsetDateTime.parse("2027-01-08T00:00:00Z"), null);
        when(gridStore.findById(GRID_ID)).thenReturn(Optional.of(grid(futureWindow)));

        GridNotPublishedException exception = assertThrows(GridNotPublishedException.class,
                () -> service.resolveGrid(GRID_ID, null));

        assertEquals("Grid not published at the requested time", exception.getMessage());
        verify(gridStore).findById(GRID_ID);
        verifyNoInteractions(catalog, stock);
    }

    @Test
    void shouldUseCurrentTimeByDefaultAndQueryDistinctCandidatesOnce() {
        Grid grid = grid(new PublicationWindow(OffsetDateTime.parse("2027-01-07T10:00:00Z"), null));
        stubAvailableGrid(grid, Map.of("P002", StockAvailability.IN_STOCK,
                "P001", StockAvailability.IN_STOCK));

        ResolvedGrid result = service.resolveGrid(GRID_ID, null);

        assertEquals(new ResolvedGrid(GRID_ID, grid.name(), grid.columns(), NOW, 1,
                List.of(new ResolvedItem(0, 0, StockAvailability.IN_STOCK, P002))), result);
        verifyReadOperations();
    }

    @Test
    void shouldUsePreviewTimeOnlyForPublicationAndReturnActualResolutionTime() {
        PublicationWindow window = new PublicationWindow(OffsetDateTime.parse("2027-02-01T00:00:00Z"),
                OffsetDateTime.parse("2027-03-01T00:00:00Z"));
        Grid grid = grid(window);
        stubAvailableGrid(grid, Map.of("P001", StockAvailability.IN_STOCK,
                "P002", StockAvailability.OUT_OF_STOCK));

        ResolvedGrid result = service.resolveGrid(GRID_ID, Instant.parse("2027-02-01T00:00:00Z"));

        assertEquals(new ResolvedGrid(GRID_ID, grid.name(), grid.columns(), NOW, 1,
                List.of(new ResolvedItem(0, 1, StockAvailability.IN_STOCK, P001))), result);
        verifyReadOperations();
    }

    @Test
    void shouldRejectPreviewAtExclusiveEndBeforeQueryingStock() {
        PublicationWindow window = new PublicationWindow(null,
                OffsetDateTime.parse("2027-02-01T00:00:00Z"));
        when(gridStore.findById(GRID_ID)).thenReturn(Optional.of(grid(window)));

        assertThrows(GridNotPublishedException.class,
                () -> service.resolveGrid(GRID_ID, Instant.parse("2027-02-01T00:00:00Z")));

        verify(gridStore).findById(GRID_ID);
        verifyNoInteractions(catalog, stock);
    }

    @Test
    void shouldPropagateUnknownAvailabilityFromStockAdapter() {
        Grid grid = grid(null);
        stubAvailableGrid(grid, Map.of("P001", StockAvailability.UNKNOWN,
                "P002", StockAvailability.UNKNOWN));

        ResolvedGrid result = service.resolveGrid(GRID_ID, null);

        assertEquals(List.of(new ResolvedItem(0, 0, StockAvailability.UNKNOWN, P002)), result.items());
        assertEquals(1, result.unresolvedSlots());
        verifyReadOperations();
    }

    private void stubAvailableGrid(Grid grid, Map<String, StockAvailability> availability) {
        when(gridStore.findById(GRID_ID)).thenReturn(Optional.of(grid));
        when(catalog.findByIds(IDS)).thenReturn(Map.of("P001", P001, "P002", P002));
        when(stock.queryStock(IDS)).thenReturn(availability);
    }

    private void verifyReadOperations() {
        verify(gridStore).findById(GRID_ID);
        verify(catalog).findByIds(IDS);
        verify(stock).queryStock(IDS);
        verifyNoMoreInteractions(gridStore, catalog, stock);
    }

    private static Grid grid(PublicationWindow window) {
        return new Grid(GRID_ID, "Novedades", 3, SLOTS, window, NOW);
    }

    private static Product product(String id) {
        return new Product(id, "Product " + id, "Description", List.of("https://example.com/image"),
                new BigDecimal("29.95"), "EUR");
    }
}
