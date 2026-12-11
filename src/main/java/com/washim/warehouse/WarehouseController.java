package com.washim.warehouse;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

import static com.washim.warehouse.WarehouseModels.*;

@RestController
@RequestMapping("/api")
public class WarehouseController {
    private final WarehouseService service;

    public WarehouseController(WarehouseService service) {
        this.service = service;
    }

    @GetMapping("/products")
    public List<Product> products() { return service.products(); }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public Product addProduct(@Valid @RequestBody Product product) { return service.addProduct(product); }

    @GetMapping("/locations")
    public List<Location> locations() { return service.locations(); }

    @PostMapping("/locations")
    @ResponseStatus(HttpStatus.CREATED)
    public Location addLocation(@Valid @RequestBody Location location) { return service.addLocation(location); }

    @GetMapping("/inventory")
    public List<Inventory> inventory() { return service.inventory(); }

    @PostMapping("/inventory/receive")
    public Inventory receive(@Valid @RequestBody StockRequest request) { return service.receive(request); }

    @GetMapping("/pick-tasks")
    public List<PickTask> tasks() { return service.tasks(); }

    @GetMapping("/pick-tasks/{id}")
    public PickTask task(@PathVariable long id) { return service.task(id); }

    @PostMapping("/pick-tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public PickTask createTask(@Valid @RequestBody StockRequest request) { return service.createTask(request); }

    @PostMapping("/pick-tasks/{id}/complete")
    public PickTask complete(@PathVariable long id) { return service.complete(id); }

    @PostMapping("/pick-tasks/{id}/cancel")
    public PickTask cancel(@PathVariable long id) { return service.cancel(id); }
}
