package com.erikj.grid.application.service;

import com.erikj.grid.application.exception.UnknownProductsException;
import com.erikj.grid.application.model.SaveGridCommand;
import com.erikj.grid.application.model.SaveGridResult;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.domain.model.Grid;
import com.erikj.grid.domain.model.Slot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaveGridServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-07T10:00:00Z");
    private static final List<Slot> SLOTS = List.of(new Slot(List.of("P002", "P001")),
            new Slot(List.of("P001", "P003")));
    private static final List<String> IDS = List.of("P002", "P001", "P003");

    @Mock
    private GridStorePort gridStore;

    @Mock
    private ProductCatalogPort catalog;

    private SaveGridService service;

    @BeforeEach
    void setUp() {
        service = new SaveGridService(gridStore, catalog, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldValidateDistinctIdsInOneQueryAndReturnPersistenceOutcome(boolean created) {
        SaveGridCommand command = new SaveGridCommand("grid-1", "Novedades", 3, SLOTS, null);
        Grid expectedGrid = new Grid("grid-1", "Novedades", 3, SLOTS, null, NOW);
        SaveGridResult expected = new SaveGridResult(expectedGrid, created);
        when(catalog.findExistingIds(IDS)).thenReturn(Set.copyOf(IDS));
        when(gridStore.save(expectedGrid)).thenReturn(expected);

        SaveGridResult result = service.saveGrid(command);

        assertEquals(expected, result);
        verify(catalog).findExistingIds(IDS);
        verify(gridStore).save(expectedGrid);
        verifyNoMoreInteractions(catalog, gridStore);
    }

    @Test
    void shouldReportAllUnknownIdsInFirstAppearanceOrderWithoutSaving() {
        SaveGridCommand command = new SaveGridCommand("grid-1", "Novedades", 3, SLOTS, null);
        when(catalog.findExistingIds(IDS)).thenReturn(Set.of("P001"));

        UnknownProductsException exception = assertThrows(UnknownProductsException.class,
                () -> service.saveGrid(command));

        assertEquals("Unknown product ids: P002, P003", exception.getMessage());
        verify(catalog).findExistingIds(IDS);
        verifyNoMoreInteractions(catalog);
        verifyNoInteractions(gridStore);
    }

    @Test
    void shouldRejectInvalidDefinitionBeforeAccessingAdapters() {
        SaveGridCommand command = new SaveGridCommand("grid-1", "Novedades", 5, SLOTS, null);

        assertThrows(IllegalArgumentException.class, () -> service.saveGrid(command));

        verifyNoInteractions(catalog, gridStore);
    }
}
