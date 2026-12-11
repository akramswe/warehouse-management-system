package com.washim.warehouse;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.stereotype.Repository;
import java.sql.CallableStatement;
import java.sql.Types;
import java.util.List;
import java.util.Optional;

import static com.washim.warehouse.WarehouseModels.*;

@Repository
public class WarehouseRepository {
    private final JdbcTemplate jdbc;

    public WarehouseRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Inventory> INVENTORY_MAPPER = (rs, row) -> new Inventory(
            rs.getString("sku"), rs.getString("name"), rs.getString("location_code"),
            rs.getInt("on_hand"), rs.getInt("reserved"), rs.getInt("available"));

    private static final RowMapper<PickTask> TASK_MAPPER = (rs, row) -> new PickTask(
            rs.getLong("id"), rs.getString("sku"), rs.getString("location_code"),
            rs.getInt("quantity"), rs.getString("status"), rs.getTimestamp("created_at").toLocalDateTime());

    private static final String INVENTORY_SQL = """
            SELECT i.sku, p.name, i.location_code, i.on_hand, i.reserved,
                   i.on_hand - i.reserved AS available
            FROM inventory i JOIN products p ON p.sku = i.sku
            """;

    public List<Product> products() {
        return jdbc.query("SELECT sku, name FROM products ORDER BY sku",
                (rs, row) -> new Product(rs.getString("sku"), rs.getString("name")));
    }

    public List<Location> locations() {
        return jdbc.query("SELECT code, description FROM locations ORDER BY code",
                (rs, row) -> new Location(rs.getString("code"), rs.getString("description")));
    }

    public void addProduct(Product product) {
        jdbc.update("INSERT INTO products(sku, name) VALUES (?, ?)", product.sku(), product.name());
    }

    public void addLocation(Location location) {
        jdbc.update("INSERT INTO locations(code, description) VALUES (?, ?)", location.code(), location.description());
    }

    public List<Inventory> inventory() {
        return jdbc.query(INVENTORY_SQL + " ORDER BY i.sku, i.location_code", INVENTORY_MAPPER);
    }

    public Inventory stockAt(String sku, String locationCode) {
        return jdbc.queryForObject(INVENTORY_SQL + " WHERE i.sku = ? AND i.location_code = ?",
                INVENTORY_MAPPER, sku, locationCode);
    }

    public List<PickTask> tasks() {
        return jdbc.query("SELECT * FROM pick_tasks ORDER BY id DESC", TASK_MAPPER);
    }

    public Optional<PickTask> task(long id) {
        return jdbc.query("SELECT * FROM pick_tasks WHERE id = ?", TASK_MAPPER, id).stream().findFirst();
    }

    public void receive(StockRequest request) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (CallableStatement call = connection.prepareCall("{call warehouse_stock.receive_stock(?, ?, ?)}")) {
                setStockParameters(call, request);
                call.execute();
                return null;
            }
        });
    }

    public long reserve(StockRequest request) {
        return jdbc.execute((ConnectionCallback<Long>) connection -> {
            try (CallableStatement call = connection.prepareCall("{call warehouse_stock.reserve_stock(?, ?, ?, ?)}")) {
                setStockParameters(call, request);
                call.registerOutParameter(4, Types.NUMERIC);
                call.execute();
                return call.getLong(4);
            }
        });
    }

    public void complete(long id) {
        changeTask("{call warehouse_stock.finish_pick(?)}", id);
    }

    public void cancel(long id) {
        changeTask("{call warehouse_stock.cancel_pick(?)}", id);
    }

    private void changeTask(String sql, long id) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (CallableStatement call = connection.prepareCall(sql)) {
                call.setLong(1, id);
                call.execute();
                return null;
            }
        });
    }

    private void setStockParameters(CallableStatement call, StockRequest request) throws java.sql.SQLException {
        call.setString(1, request.sku());
        call.setString(2, request.locationCode());
        call.setInt(3, request.quantity());
    }
}
