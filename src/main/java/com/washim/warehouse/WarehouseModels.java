package com.washim.warehouse;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class WarehouseModels {
    private WarehouseModels() {}

    public record Product(
            @NotBlank @Pattern(regexp = "[A-Z0-9-]{1,40}") String sku,
            @NotBlank @Size(max = 120) String name) {}

    public record Location(
            @NotBlank @Pattern(regexp = "[A-Z0-9-]{1,40}") String code,
            @NotBlank @Size(max = 120) String description) {}

    public record StockRequest(
            @NotBlank @Pattern(regexp = "[A-Z0-9-]{1,40}") String sku,
            @NotBlank @Pattern(regexp = "[A-Z0-9-]{1,40}") String locationCode,
            @Min(1) @Max(1000000) int quantity) {}

    public record Inventory(String sku, String productName, String locationCode,
                            int onHand, int reserved, int available) {}

    public record PickTask(long id, String sku, String locationCode, int quantity,
                           String status, LocalDateTime createdAt) {}
}
