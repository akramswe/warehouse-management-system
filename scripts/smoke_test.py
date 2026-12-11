"""Run against the local application with Oracle running. Uses isolated sample data."""
import json
import os
import uuid
from concurrent.futures import ThreadPoolExecutor
from urllib.request import Request, urlopen
from urllib.error import HTTPError

BASE = os.environ.get("WAREHOUSE_URL", "http://localhost:8080") + "/api"


def request(path, body=None, expected=200):
    data = None if body is None else json.dumps(body).encode()
    req = Request(BASE + path, data=data, headers={"Content-Type": "application/json"})
    try:
        with urlopen(req, timeout=30) as response:
            status, result = response.status, json.load(response)
    except HTTPError as error:
        status, result = error.code, json.load(error)
    assert status == expected, (path, expected, status, result)
    return result


def main():
    suffix = uuid.uuid4().hex[:8].upper()
    sku, location = "TEST-" + suffix, "L-" + suffix
    request("/products", {"sku": sku, "name": "Test product"}, 201)
    request("/locations", {"code": location, "description": "Test shelf"}, 201)

    def stock(quantity):
        return {"sku": sku, "locationCode": location, "quantity": quantity}

    def check(on_hand, reserved):
        row = next(item for item in request("/inventory")
                   if item["sku"] == sku and item["locationCode"] == location)
        assert (row["onHand"], row["reserved"], row["available"]) == (on_hand, reserved, on_hand - reserved), row

    request("/inventory/receive", stock(10))
    check(10, 0)
    task = request("/pick-tasks", stock(4), 201)
    check(10, 4)
    request("/pick-tasks", stock(7), 409)
    request(f"/pick-tasks/{task['id']}/complete", {})
    check(6, 0)
    request(f"/pick-tasks/{task['id']}/complete", {}, 409)
    task = request("/pick-tasks", stock(2), 201)
    request(f"/pick-tasks/{task['id']}/cancel", {})
    check(6, 0)
    print("Receive, reserve, complete, cancel and insufficient stock: passed")

    # Two requests each need four units, but only six units are available.
    def reserve():
        req = Request(BASE + "/pick-tasks", data=json.dumps(stock(4)).encode(),
                      headers={"Content-Type": "application/json"})
        try:
            with urlopen(req, timeout=30) as response:
                return response.status, json.load(response)
        except HTTPError as error:
            return error.code, json.load(error)

    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(lambda _: reserve(), range(2)))
    assert sorted(status for status, _ in results) == [201, 409], results
    check(6, 4)
    winner = next(task for status, task in results if status == 201)
    # Completing the same task simultaneously must only deduct once.
    def complete():
        req = Request(BASE + f"/pick-tasks/{winner['id']}/complete", data=b"{}",
                      headers={"Content-Type": "application/json"})
        try:
            with urlopen(req, timeout=30) as response:
                return response.status
        except HTTPError as error:
            return error.code
    with ThreadPoolExecutor(max_workers=2) as pool:
        statuses = list(pool.map(lambda _: complete(), range(2)))
    assert sorted(statuses) == [200, 409], statuses
    check(2, 0)
    print("Concurrent reservations and repeated completion: passed")
    request("/inventory/receive", stock(0), 400)
    request("/products", {"sku": sku, "name": "Duplicate"}, 409)
    print("Validation and duplicate product: passed")
    print("All smoke tests passed. Test records remain in the database.")


if __name__ == "__main__":
    main()
