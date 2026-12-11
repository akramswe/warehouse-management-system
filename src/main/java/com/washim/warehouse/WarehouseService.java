package com.washim.warehouse;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

import static com.washim.warehouse.WarehouseModels.*;

@Service
public class WarehouseService {
    private final WarehouseRepository repository;

    public WarehouseService(WarehouseRepository repository) {
        this.repository = repository;
    }

    public List<Product> products() { return repository.products(); }
    public List<Location> locations() { return repository.locations(); }
    public List<Inventory> inventory() { return repository.inventory(); }
    public List<PickTask> tasks() { return repository.tasks(); }

    public Product addProduct(Product product) {
        repository.addProduct(product);
        return product;
    }

    public Location addLocation(Location location) {
        repository.addLocation(location);
        return location;
    }

    public PickTask task(long id) {
        return repository.task(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Pick task not found"));
    }

    @Transactional
    public Inventory receive(StockRequest request) {
        repository.receive(request);
        return repository.stockAt(request.sku(), request.locationCode());
    }

    @Transactional
    public PickTask createTask(StockRequest request) {
        // Spring commits the reservation and task together or rolls them both back.
        return task(repository.reserve(request));
    }

    @Transactional
    public PickTask complete(long id) {
        repository.complete(id);
        return task(id);
    }

    @Transactional
    public PickTask cancel(long id) {
        repository.cancel(id);
        return task(id);
    }
}
