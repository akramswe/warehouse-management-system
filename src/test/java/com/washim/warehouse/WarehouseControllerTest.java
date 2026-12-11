package com.washim.warehouse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.sql.SQLException;
import java.time.LocalDateTime;

import static com.washim.warehouse.WarehouseModels.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WarehouseControllerTest {
    private WarehouseService service;
    private MockMvc mvc;
    private final String request = """
            {"sku":"BOX-100","locationCode":"A-01","quantity":5}
            """;

    @BeforeEach
    void setup() {
        service = mock(WarehouseService.class);
        mvc = MockMvcBuilders.standaloneSetup(new WarehouseController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void createsPickTask() throws Exception {
        when(service.createTask(new StockRequest("BOX-100", "A-01", 5)))
                .thenReturn(new PickTask(1, "BOX-100", "A-01", 5, "OPEN", LocalDateTime.now()));
        mvc.perform(post("/api/pick-tasks").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void rejectsNegativeQuantity() throws Exception {
        mvc.perform(post("/api/pick-tasks").contentType(MediaType.APPLICATION_JSON)
                        .content(request.replace("\"quantity\":5", "\"quantity\":-5")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMissingSku() throws Exception {
        mvc.perform(post("/api/inventory/receive").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locationCode\":\"A-01\",\"quantity\":5}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void mapsInsufficientStockToConflict() throws Exception {
        when(service.createTask(any())).thenThrow(new DataIntegrityViolationException("Stock unavailable",
                new SQLException("Not enough stock", "72000", 20001)));
        mvc.perform(post("/api/pick-tasks").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Not enough available stock at this location"));
    }

    @Test
    void mapsMissingTaskToNotFound() throws Exception {
        when(service.complete(999L)).thenThrow(new DataIntegrityViolationException("Task missing",
                new SQLException("Missing task", "72000", 20002)));
        mvc.perform(post("/api/pick-tasks/999/complete")).andExpect(status().isNotFound());
    }
}
