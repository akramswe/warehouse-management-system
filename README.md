# Warehouse Management

A small warehouse application for tracking stock at storage locations and managing picking tasks. The focus is on Java, SQL and transaction handling rather than building a large logistics platform.

**Maintainer:** [Washim](https://akramswe.github.io/) · [GitHub](https://github.com/akramswe)

## What it does

- Register products and warehouse storage locations.
- Receive stock and view available and reserved quantities.
- Create a picking task for a product at a specific location.
- Complete a task to deduct stock, or cancel it to release the reservation.
- Prevent two requests from reserving more stock than is available.

The browser dashboard is served by Spring Boot. All operations are also available through REST endpoints.

## Technologies

Java 17, Spring Boot, Spring JDBC, Oracle Database Free, PL/SQL, Maven, JUnit 5, Mockito, Docker Compose, HTML/CSS and JavaScript.

## Run locally

You need Docker with Docker Compose. The first run downloads the database image and Maven dependencies, so it may take a few minutes. Allow at least 4 GB of memory for Docker.

```bash
docker compose up --build -d
docker compose logs -f app
```

Once Spring Boot reports that the application has started, open [http://localhost:8080](http://localhost:8080). The database is initialized with three sample products and two locations. The database and web application are exposed only on localhost.

To stop the containers while keeping the data:

```bash
docker compose down
```

To start again with a fresh database (**deletes all stored data**):

```bash
docker compose down -v
docker compose up --build -d
```

### Run from an IDE instead

Start the database alone:

```bash
docker compose up -d oracle
docker compose ps
```

Wait until the database is healthy. Open `pom.xml` in IntelliJ IDEA or another Java IDE and run `WarehouseApplication`. Alternatively, with Java 17 and Maven installed:

```bash
mvn spring-boot:run
```

The defaults in `application.properties` match the local Docker configuration. To connect with a SQL client:

| Setting | Value |
| --- | --- |
| Host | localhost |
| Port | 1521 |
| Service | FREEPDB1 |
| Username | warehouse |
| Password | LocalWarehouse123 |

These are local demo credentials, not real secrets. You can override them before the first database startup using `DB_PASSWORD` and `ORACLE_PASSWORD` in a local `.env` file. For an IDE run with a custom password, set `DB_PASSWORD` in the Java process environment too. Changing the environment variables alone does not reset passwords in an existing database volume.

## How the stock flow works

Suppose a shelf has 100 boxes. A worker needs to pick 10 of them.

| Operation | On hand | Reserved | Available |
| --- | ---: | ---: | ---: |
| Receive 100 boxes | 100 | 0 | 100 |
| Create a task for 10 boxes | 100 | 10 | 90 |
| Complete the task | 90 | 0 | 90 |

If the task is cancelled instead of completed, the 10 reserved boxes become available again. The physical stock remains at 100.

```mermaid
stateDiagram-v2
    [*] --> OPEN: Reserve stock
    OPEN --> PICKED: Deduct stock
    OPEN --> CANCELLED: Release reservation
    PICKED --> [*]
    CANCELLED --> [*]
```

## Code structure

```text
src/main/java/com/washim/warehouse/
  WarehouseApplication.java  # Application entry point
  WarehouseController.java   # HTTP endpoints
  WarehouseService.java      # Transaction boundaries
  WarehouseRepository.java   # SQL queries and PL/SQL calls
  WarehouseModels.java       # Request and response records
  ApiExceptionHandler.java   # API error responses
src/main/resources/
  application.properties
  static/                     # Browser dashboard
database/
  init/01-init.sh              # Database initialization
  sql/schema.sql              # Tables, package and seed data
src/test/                     # Java unit and controller tests
scripts/smoke_test.py         # End-to-end and concurrency checks
```

The flow is kept simple: browser or HTTP client → controller → service → repository → Oracle. The service controls transactions; the repository uses JDBC prepared statements and callable statements. Stock rules are implemented in a PL/SQL package so that all stock-changing operations use the same database logic.

### Database design

```mermaid
erDiagram
    PRODUCTS ||--o{ INVENTORY : stocked_as
    LOCATIONS ||--o{ INVENTORY : holds
    INVENTORY ||--o{ PICK_TASKS : supplies
```

`inventory` has a composite primary key (`sku`, `location_code`). This allows the same product to be stored at different locations. A check constraint ensures that reserved stock cannot exceed physical stock and neither quantity can be negative.

### PL/SQL procedures

| Procedure | Purpose |
| --- | --- |
| `receive_stock` | Insert a stock row or increase its quantity |
| `reserve_stock` | Reserve available units and create a pick task |
| `finish_pick` | Deduct physical and reserved stock |
| `cancel_pick` | Release the reservation |

The reservation uses a conditional update rather than checking stock in Java and updating it later:

```sql
UPDATE inventory SET reserved = reserved + p_qty
WHERE sku = p_sku AND location_code = p_location
  AND on_hand - reserved >= p_qty;
```

If no row is updated, the request fails with an insufficient-stock error. Oracle serializes competing updates to the same stock row. Completion and cancellation use `SELECT ... FOR UPDATE` on the task row to prevent the same task being processed twice. The PL/SQL package does not commit; Spring commits or rolls back the complete operation.

## REST API

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/products` | List products |
| POST | `/api/products` | Add a product |
| GET | `/api/locations` | List locations |
| POST | `/api/locations` | Add a location |
| GET | `/api/inventory` | View stock by location |
| POST | `/api/inventory/receive` | Receive units |
| GET | `/api/pick-tasks` | List picking tasks |
| GET | `/api/pick-tasks/{id}` | View a single task |
| POST | `/api/pick-tasks` | Reserve stock and create a task |
| POST | `/api/pick-tasks/{id}/complete` | Complete a task |
| POST | `/api/pick-tasks/{id}/cancel` | Cancel a task |

### Example requests

The seed data includes `BOX-100` at `A-01`. These examples work with a new database. Replace the task ID below with the ID returned by your request.

```bash
curl http://localhost:8080/api/inventory

curl -X POST http://localhost:8080/api/pick-tasks \
  -H 'Content-Type: application/json' \
  -d '{"sku":"BOX-100","locationCode":"A-01","quantity":10}'

curl -X POST http://localhost:8080/api/pick-tasks/1/complete
```

A successful task creation returns HTTP 201 and a task with status `OPEN`. Invalid requests return 400, missing tasks return 404, and insufficient stock or an already closed task returns 409. Errors contain a short `message` field.

## Tests

Run the Java tests without starting Oracle:

```bash
mvn test
```

These tests cover controller validation, error responses and the service's interaction with the repository. They use mocks and do not verify Oracle transaction behavior.

With the application and Oracle running, use Python 3 to run the separate integration checks:

```bash
python3 scripts/smoke_test.py
```

The script tests receiving, reservation, completion, cancellation, insufficient stock, duplicate products and concurrent requests. It creates new test products and locations on each run and leaves the records in the database for inspection. A GitHub Actions workflow runs the Maven build on pushes and pull requests. The separate `Oracle integration checks` workflow can be started manually from the Actions tab to run the application against Oracle.

## Scope and next steps

This is a local portfolio application, not a production warehouse system. Each task contains one product and one location; there are no multi-line customer orders, user accounts, authentication, barcode devices, shipment integrations or stock adjustment history. Further improvements could include pagination, multiple picking lines per order, audit records and role-based access.

## References

- [Spring Boot documentation](https://docs.spring.io/spring-boot/)
- [Oracle PL/SQL documentation](https://docs.oracle.com/en/database/oracle/oracle-database/23/lnpls/)
- [Oracle Database Free container setup](https://github.com/gvenzl/oci-oracle-free)
