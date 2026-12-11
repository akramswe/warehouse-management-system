WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
WHENEVER OSERROR EXIT FAILURE ROLLBACK
SET DEFINE OFF

CREATE TABLE products (
    sku VARCHAR2(40 CHAR) PRIMARY KEY,
    name VARCHAR2(120 CHAR) NOT NULL
);

CREATE TABLE locations (
    code VARCHAR2(40 CHAR) PRIMARY KEY,
    description VARCHAR2(120 CHAR) NOT NULL
);

CREATE TABLE inventory (
    sku VARCHAR2(40 CHAR) REFERENCES products(sku),
    location_code VARCHAR2(40 CHAR) REFERENCES locations(code),
    on_hand NUMBER(10,0) DEFAULT 0 NOT NULL,
    reserved NUMBER(10,0) DEFAULT 0 NOT NULL,
    CONSTRAINT inventory_pk PRIMARY KEY (sku, location_code),
    CONSTRAINT stock_quantity_ck CHECK (on_hand BETWEEN 0 AND 1000000000
        AND reserved BETWEEN 0 AND on_hand)
);

CREATE TABLE pick_tasks (
    id NUMBER(18,0) GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku VARCHAR2(40 CHAR) NOT NULL,
    location_code VARCHAR2(40 CHAR) NOT NULL,
    quantity NUMBER(10,0) NOT NULL CHECK (quantity BETWEEN 1 AND 1000000),
    status VARCHAR2(12 CHAR) DEFAULT 'OPEN' NOT NULL
        CHECK (status IN ('OPEN', 'PICKED', 'CANCELLED')),
    created_at TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT task_inventory_fk FOREIGN KEY (sku, location_code)
        REFERENCES inventory(sku, location_code)
);
CREATE INDEX task_inventory_idx ON pick_tasks(sku, location_code);

CREATE OR REPLACE PACKAGE warehouse_stock AS
    PROCEDURE receive_stock(p_sku IN VARCHAR2, p_location IN VARCHAR2, p_qty IN NUMBER);
    PROCEDURE reserve_stock(p_sku IN VARCHAR2, p_location IN VARCHAR2,
                            p_qty IN NUMBER, p_task_id OUT NUMBER);
    PROCEDURE finish_pick(p_task_id IN NUMBER);
    PROCEDURE cancel_pick(p_task_id IN NUMBER);
END warehouse_stock;
/

CREATE OR REPLACE PACKAGE BODY warehouse_stock AS
    PROCEDURE check_quantity(p_qty IN NUMBER) IS
    BEGIN
        IF p_qty IS NULL OR p_qty < 1 OR p_qty > 1000000 OR p_qty != TRUNC(p_qty) THEN
            RAISE_APPLICATION_ERROR(-20004, 'Quantity must be a positive whole number up to 1000000');
        END IF;
    END;

    PROCEDURE receive_stock(p_sku IN VARCHAR2, p_location IN VARCHAR2, p_qty IN NUMBER) IS
    BEGIN
        check_quantity(p_qty);
        -- Try updating first. A new product/location pair needs its own stock row.
        UPDATE inventory SET on_hand = on_hand + p_qty
         WHERE sku = p_sku AND location_code = p_location;
        IF SQL%ROWCOUNT = 0 THEN
            BEGIN
                INSERT INTO inventory(sku, location_code, on_hand)
                VALUES (p_sku, p_location, p_qty);
            EXCEPTION
                WHEN DUP_VAL_ON_INDEX THEN
                    -- Another transaction received stock at the same location first.
                    UPDATE inventory SET on_hand = on_hand + p_qty
                     WHERE sku = p_sku AND location_code = p_location;
            END;
        END IF;
    END;

    PROCEDURE reserve_stock(p_sku IN VARCHAR2, p_location IN VARCHAR2,
                            p_qty IN NUMBER, p_task_id OUT NUMBER) IS
    BEGIN
        check_quantity(p_qty);
        -- The condition is part of the UPDATE, not a separate stock check.
        -- Competing requests cannot both reserve the last available units.
        UPDATE inventory SET reserved = reserved + p_qty
         WHERE sku = p_sku AND location_code = p_location
           AND on_hand - reserved >= p_qty;
        IF SQL%ROWCOUNT = 0 THEN
            RAISE_APPLICATION_ERROR(-20001, 'Not enough available stock at this location');
        END IF;

        INSERT INTO pick_tasks(sku, location_code, quantity)
        VALUES (p_sku, p_location, p_qty) RETURNING id INTO p_task_id;
    END;

    PROCEDURE close_task(p_task_id IN NUMBER, p_status IN VARCHAR2) IS
        v_task pick_tasks%ROWTYPE;
        v_locked_id pick_tasks.id%TYPE;
    BEGIN
        -- Lock the task so that a second request cannot complete or cancel it again.
        SELECT id INTO v_locked_id FROM pick_tasks WHERE id = p_task_id FOR UPDATE;
        SELECT * INTO v_task FROM pick_tasks WHERE id = v_locked_id;
        IF v_task.status != 'OPEN' THEN
            RAISE_APPLICATION_ERROR(-20003, 'Only an open pick task can be changed');
        END IF;

        IF p_status = 'PICKED' THEN
            UPDATE inventory SET on_hand = on_hand - v_task.quantity,
                reserved = reserved - v_task.quantity
             WHERE sku = v_task.sku AND location_code = v_task.location_code;
        ELSE
            UPDATE inventory SET reserved = reserved - v_task.quantity
             WHERE sku = v_task.sku AND location_code = v_task.location_code;
        END IF;
        UPDATE pick_tasks SET status = p_status WHERE id = p_task_id;
    EXCEPTION
        WHEN NO_DATA_FOUND THEN
            RAISE_APPLICATION_ERROR(-20002, 'Pick task not found');
    END;

    PROCEDURE finish_pick(p_task_id IN NUMBER) IS
    BEGIN
        close_task(p_task_id, 'PICKED');
    END;

    PROCEDURE cancel_pick(p_task_id IN NUMBER) IS
    BEGIN
        close_task(p_task_id, 'CANCELLED');
    END;
END warehouse_stock;
/
SHOW ERRORS PACKAGE warehouse_stock
SHOW ERRORS PACKAGE BODY warehouse_stock

-- SQL*Plus can report compilation errors without returning a failing exit code.
DECLARE
    v_errors NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_errors FROM user_errors WHERE name = 'WAREHOUSE_STOCK' AND attribute = 'ERROR';
    IF v_errors > 0 THEN
        RAISE_APPLICATION_ERROR(-20010, 'Warehouse package did not compile');
    END IF;
END;
/

INSERT INTO products VALUES ('BOX-100', 'Small cardboard box');
INSERT INTO products VALUES ('TAPE-200', 'Packing tape');
INSERT INTO products VALUES ('LABEL-300', 'Shipping label roll');
INSERT INTO locations VALUES ('A-01', 'Aisle A, shelf 01');
INSERT INTO locations VALUES ('B-02', 'Aisle B, shelf 02');
BEGIN
    warehouse_stock.receive_stock('BOX-100', 'A-01', 100);
    warehouse_stock.receive_stock('TAPE-200', 'B-02', 40);
    warehouse_stock.receive_stock('LABEL-300', 'A-01', 25);
END;
/
COMMIT;
EXIT SUCCESS
