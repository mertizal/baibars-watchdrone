# DroneWatch Backend

Spring Boot MVC backend, Java 21, PostgreSQL.

## MVC and feature packages

Each feature has `controller` (HTTP boundary), `service` (business rules/transactions), `repository` (persistence), and `model` (JPA domain types). `common` holds cross-cutting configuration and shared types. Features: `user`, `fleet`, `drone`, `history`, `ingest`, `realtime`.

## Models

- `User` ↔ `Fleet`: many-to-many via `user_fleets`.
- `Fleet` → `Drone`: one-to-many; each drone belongs to one fleet.
- `Drone` → `TelemetryRecord` and `DroneEvent`: one-to-many conceptually, stored by `droneId` UUID in history tables as specified in the design.
- `BaseEntity` supplies UUID and `createdAt` for `User`, `Fleet`, and `Drone`.

The backend provides JWT login, fleet snapshots, drone detail and history reads, device-key telemetry ingest, automatic offline detection, and a fleet-scoped live WebSocket feed.

## Local secrets

Copy the root `.env.example` to `.env` and replace placeholders. Generate the JWT signing key locally with `openssl rand -base64 32`. The application refuses a missing, invalid, or shorter-than-32-byte key. Never commit `.env` or a real key.

In the local profile, startup creates the `IST-01` fleet, demo accounts, and ten drones named `IST-01-DR-01` through `IST-01-DR-10`. Each drone uses `DEVICE_KEY_IST_01` through `DEVICE_KEY_IST_10` from the ignored root `.env`; the database stores only each key's SHA-256 hash. The seed is repeatable: existing drones with matching keys are kept, while a changed key fails startup instead of silently invalidating simulator credentials. If rotating a demo drone key, update its matching `.env` value to the one-time response before restarting the backend.

## Adding a drone

A drone must be provisioned in the backend before it can send telemetry. Ingest authenticates `X-Device-Key` by looking up its stored hash; it does not accept a drone ID from the payload. Local demo drones are provisioned by the local seed. Admin provisioning endpoints return a generated device key in the creation response only; save it to simulator secret configuration because it cannot be retrieved later. The database stores only its SHA-256 hash, and bulk creation rolls back the complete batch if a name conflicts.

Fleet creation does not assign operators. A newly created fleet is initially available to ADMIN accounts; adding operator membership remains part of user/fleet assignment management.

Telemetry ingest uses an in-memory per-drone token bucket: 20 requests can arrive in a burst, then tokens refill at 10 requests per second. Excess requests receive HTTP 429. This limit applies to authenticated device keys and is local to each API process; multi-instance deployments need a shared rate-limit store or gateway policy.

## Local containers and API docs

`make backend-up` builds and starts three containers: `dronewatch-backend-api`, `dronewatch-simulator`, and `dronewatch-postgres`. Swagger UI and the OpenAPI JSON endpoint are provided by Springdoc inside the API container. Only the Actuator health/readiness endpoint is exposed for container health checks; application metrics are not exposed. In the local profile, visit `http://localhost:8080/swagger-ui.html` or `http://localhost:8080/v3/api-docs`. Docs are disabled outside the local profile by default. `make backend-down` stops containers while retaining both database and simulator-state volumes.

## Authentication

`POST /api/v1/auth/login` accepts email/password and returns a 15-minute HS256 bearer token. JWT issuer and audience are validated. All other API endpoints require authentication by default. Role claims are mapped to `ROLE_ADMIN` / `ROLE_OPERATOR`; resource/fleet authorization still belongs in the service layer.

## Read and ingest API

- `GET /api/v1/me`: current account and accessible fleets.
- `GET /api/v1/operators`: list operators (ADMIN only).
- `POST /api/v1/operators`: create an operator with an initial password and optional fleet assignments (ADMIN only).
- `PUT /api/v1/operators/{operatorId}/fleets`: replace an operator's fleet assignments; an empty `fleetIds` list removes all assignments (ADMIN only).
- `GET /api/v1/fleets/{fleetId}/drones`: authorized fleet snapshot.
- `POST /api/v1/fleets`: create a fleet (ADMIN only).
- `POST /api/v1/fleets/{fleetId}/drones`: provision one drone (ADMIN only).
- `POST /api/v1/fleets/{fleetId}/drones/bulk`: atomically provision 1–100 drones (ADMIN only).
- `POST /api/v1/drones/{droneId}/device-key/rotate`: invalidate the old device key and return a replacement once (ADMIN only).
- `GET /api/v1/drones/{droneId}`: drone current state; inaccessible drones return 404.
- `GET /api/v1/drones/{droneId}/telemetry?before={ISO-8601}&limit=100`: newest-first telemetry history.
- `GET /api/v1/drones/{droneId}/events?beforeId={id}&limit=100`: event history in event ID order.
- `POST /api/v1/ingest/telemetry`: device-authenticated telemetry using `X-Device-Key`.

## Live WebSocket

Connect to `ws://localhost:8080/ws/drones`. Send `{"type":"AUTH","token":"<JWT>"}` as the first text message within five seconds. A valid token gets `AUTH_OK`; subsequent messages have type `DRONE_STATE` and include the current drone snapshot with its `version`. Only fleets currently assigned to the user are sent; ADMIN can read all fleets. A `HEARTBEAT` message is sent every 15 seconds. The connection closes when the token expires, authorization becomes invalid, or a client exceeds the five-second / 64 KB send queue. The mobile client should reconnect and fetch a fresh REST snapshot.

## Offline detection

The scheduled watcher scans every `OFFLINE_SCAN_INTERVAL_MS` (default 5000 ms). An ONLINE drone with no server-received telemetry for `OFFLINE_THRESHOLD_SECONDS` (default 30) is marked OFFLINE in a transaction, without changing its operational flight status. The connectivity event and current snapshot are broadcast after commit. A subsequent valid ingest brings it ONLINE.

## Following request and drone logs

Every HTTP request gets an `X-Correlation-ID` (generated by the API if omitted) and the response echoes it. The console pattern prints correlation, drone, fleet, and WebSocket session IDs. For a known drone, follow the service through ingest, database commit, and socket delivery with:

```sh
docker compose --env-file .env -f backend/compose.yml logs -f dronewatch-backend-api | grep 'drone=<DRONE_UUID>'
```

The simulator can send its own safe identifier in `X-Correlation-ID` to tie its send attempt to backend HTTP logs. Telemetry coordinates, full request bodies, passwords, JWTs, and raw device keys are deliberately omitted from logs.
