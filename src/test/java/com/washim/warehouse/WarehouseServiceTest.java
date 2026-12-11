package com.washim.warehouse;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.Optional;

import static com.washim.warehouse.WarehouseModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WarehouseServiceTest {
    private final WarehouseRepository repository = mock(WarehouseRepository.class);
    private final WarehouseService service = new WarehouseService(repository);

    @Test
    void returnsTaskCreatedByOracle() {
        var request = new StockRequest("BOX-100", "A-01", 5);
        var task = new PickTask(42, "BOX-100", "A-01", 5, "OPEN", LocalDateTime.now());
        when(repository.reserve(request)).thenReturn(42L);
        when(repository.task(42L)).thenReturn(Optional.of(task));
        assertEquals(task, service.createTask(request));
        var order = inOrder(repository);
        order.verify(repository).reserve(request);
        order.verify(repository).task(42L);
    }

    @Test
    void returnsUpdatedStockAfterReceiving() {
        var request = new StockRequest("BOX-100", "A-01", 10);
        var stock = new Inventory("BOX-100", "Box", "A-01", 20, 5, 15);
        when(repository.stockAt("BOX-100", "A-01")).thenReturn(stock);
        assertEquals(stock, service.receive(request));
        verify(repository).receive(request);
    }
}
