# Box Service

A REST API for managing dispatch boxes: create a box, load it with items, and check its items, battery level and availability.

Java 17, Spring Boot 4.2, Spring Data JPA, H2 (in-memory).

## Build, run, test

You need a **JDK 17 or newer**. Maven does not need to be installed; the included Maven Wrapper downloads it. The first build needs internet access.

| Task  | macOS / Linux            | Windows                    |
|-------|--------------------------|----------------------------|
| Build | `./mvnw clean package`   | `.\mvnw.cmd clean package` |
| Run   | `./mvnw spring-boot:run` | `.\mvnw.cmd spring-boot:run` |
| Test  | `./mvnw test`            | `.\mvnw.cmd test`          |

After building, you can also run the jar:

```
java -jar target/box-service-0.0.1-SNAPSHOT.jar
```

The service starts on `http://localhost:8080`. Set the `PORT` environment variable to use another port.

### Web page

Open `http://localhost:8080` to use the service in a browser: list and filter boxes, create a box, load items, check battery and load, and move a box through its states. It is a small extra on top of the REST API (plain HTML, CSS and JavaScript in [static/](src/main/resources/static/), no build step). All rules are enforced by the API, not by the page.

### Docker (optional)

```
docker build -t box-service .
docker run --rm -p 8080:8080 box-service
```

To deploy on [Render](https://render.com), create a Web Service from this repository with Docker as the language. Data is in memory, so it resets on every restart, and the API has no authentication.

## API

All request and response bodies are JSON.

| Method | Path                          | Purpose                          |
|--------|-------------------------------|----------------------------------|
| POST   | `/api/boxes`                  | Create a box                     |
| POST   | `/api/boxes/{txref}/items`    | Load a box with items            |
| GET    | `/api/boxes/{txref}/items`    | Check the items loaded in a box  |
| GET    | `/api/boxes?available=true`   | List boxes available for loading |
| GET    | `/api/boxes/{txref}/battery`  | Check a box's battery level      |
| GET    | `/api/boxes`                  | List all boxes                   |
| GET    | `/api/boxes/{txref}`          | Get one box                      |
| PATCH  | `/api/boxes/{txref}/state`    | Move a box to its next state     |

### Examples

These use bash quoting. On Windows, run them in Git Bash.

Create a box:

```bash
curl -i -X POST http://localhost:8080/api/boxes \
  -H "Content-Type: application/json" \
  -d '{"txref": "BOX-100", "weightLimit": 500, "batteryCapacity": 75}'
```

```json
{"txref":"BOX-100","weightLimit":500,"batteryCapacity":75,"state":"IDLE","loadedWeight":0,"remainingCapacity":500}
```

Load it:

```bash
curl -X POST http://localhost:8080/api/boxes/BOX-100/items \
  -H "Content-Type: application/json" \
  -d '{"items": [{"name": "bandage-roll", "weight": 200, "code": "MED_003"}]}'
```

```json
{"txref":"BOX-100","weightLimit":500,"batteryCapacity":75,"state":"LOADING","loadedWeight":200,"remainingCapacity":300}
```

Check items, battery and availability:

```bash
curl http://localhost:8080/api/boxes/BOX-100/items
curl http://localhost:8080/api/boxes/BOX-100/battery
curl "http://localhost:8080/api/boxes?available=true"
```

Finish loading a partly filled box:

```bash
curl -X PATCH http://localhost:8080/api/boxes/BOX-100/state \
  -H "Content-Type: application/json" \
  -d '{"state": "LOADED"}'
```

### Errors

Errors are returned as [problem details](https://www.rfc-editor.org/rfc/rfc9457) JSON:

```json
{"detail":"Box BOX-003 battery is 15%; at least 25% is needed for loading","status":422,"title":"Unprocessable Content"}
```

| Status | When |
|--------|------|
| 400 | Malformed JSON, unknown field, or a value that fails validation |
| 404 | No box with that `txref` |
| 409 | `txref` already taken, or the box's current state does not allow the action |
| 422 | Over the weight limit, or battery too low for loading |

## Preloaded data

The database is recreated on every start from [schema.sql](src/main/resources/schema.sql) and [data.sql](src/main/resources/data.sql).

| txref   | Limit | Battery | State      | Loaded | Available for loading |
|---------|-------|---------|------------|--------|-----------------------|
| BOX-001 | 500g  | 100%    | IDLE       | 0g     | yes |
| BOX-002 | 300g  | 80%     | IDLE       | 0g     | yes |
| BOX-003 | 500g  | 15%     | IDLE       | 0g     | no, low battery |
| BOX-004 | 400g  | 60%     | LOADING    | 150g   | yes |
| BOX-005 | 200g  | 90%     | LOADED     | 200g   | no, full |
| BOX-006 | 500g  | 45%     | DELIVERING | 120g   | no, out on delivery |

To see the current boxes while the service is running, open `http://localhost:8080/api/boxes`.

## Assumptions

**Boxes**
- `txref` is chosen by the client, is unique, and is 1 to 20 letters, numbers, `-` or `_`, so it is safe to use in a URL.
- Weights are whole grams. A weight limit is 1 to 500; battery capacity is 0 to 100.
- A new box is always `IDLE` and empty. Clients cannot choose its initial state.
- Battery level is reported by the box itself. That communication is out of scope, so the API sets it only at creation.

**Items**
- An item entry is one physical object on board. Items are not a shared catalogue, so the same `code` may appear more than once.
- `name` and `code` are at most 100 characters, and `weight` is at least 1g.

**Loading**
- A load request is all or nothing: if the items do not all fit, none are added.
- A box can be loaded in several requests. It stays `LOADING` until it is exactly full (then `LOADED` automatically) or the client marks it `LOADED`.
- "Available for loading" means `IDLE` or `LOADING`, with at least 25% battery.

**State lifecycle**

```
IDLE -> LOADING -> LOADED -> DELIVERING -> DELIVERED -> RETURNING -> IDLE
```

- `LOADING` and `LOADED` can also go back to `IDLE`, which cancels the load and removes the items.
- Items are removed from the box when it becomes `DELIVERED`.
- A box cannot be marked `LOADED` while empty.
- The state endpoint is not in the task description. It stands in for the events that would move a box through its lifecycle.

**Not included:** authentication, pagination and persistent storage.

## Design notes

- **Rules live in the domain.** [Box.java](src/main/java/com/example/boxservice/domain/Box.java) enforces weight, battery and state rules, so every caller goes through them. The database also has a check constraint against `LOADING` below 25% battery.
- **Concurrent loads are safe.** Loading locks the box row, so simultaneous requests cannot together exceed the weight limit. A test covers this.
- **Layers:** `web` (controller, DTOs, error handling), `service` (transactions), `domain` (entities and rules), `repository` (data access).

## Tests

- [BoxTest](src/test/java/com/example/boxservice/domain/BoxTest.java): unit tests for the box rules.
- [BoxApiTest](src/test/java/com/example/boxservice/BoxApiTest.java): API tests against the real database, covering each endpoint, validation, errors and concurrent loading.
