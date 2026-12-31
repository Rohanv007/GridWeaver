# GridWeaver

GridWeaver is a virtual-thread IoT microgrid state engine and live GIS dashboard. It ingests device telemetry, models battery state transitions, and provides regional balancing and concurrency-demo APIs.

## Architecture

- **Java 21 and Spring Boot** run the HTTP API and handle concurrent telemetry connections using virtual threads.
- **10,000-client IoT simulator** drives persistent virtual-thread telemetry clients; a storm control changes solar output and reported grid load.
- **Spring State Machine** coordinates battery and microgrid state transitions, which are available to the audit log and live stream.
- **Regional zone-balancing engine** calculates transfers from low-load zones (below 55%) with surplus power to overloaded zones (above 75%) with unmet demand.
- **Apache Kafka in KRaft mode** is an optional telemetry buffering path. It is disabled by default; the included Docker Compose service runs a single-node KRaft broker.
- **React, Leaflet, and Vite** provide the interactive Canvas GIS dashboard with zone/node filters, heatmap, live node details, and WebSocket telemetry.
- **Filterable audit log** supports state, zone, and node-ID filters, node focus, and CSV export.
- **50,000-task concurrency benchmark** compares virtual threads with a platform-thread pool.

Telemetry devices may connect to the TCP listener on port `9091` and send UTF-8 newline-delimited JSON records. The listener accepts multiple records per connection and isolates malformed or oversized lines. The HTTP API is served on port `8080`; the dashboard receives live updates at `ws://localhost:8080/ws/grid`.

## Quick Start

### Requirements

- JDK 21 or newer
- Apache Maven 3.9+
- Node.js and npm
- Docker Compose (optional, for Kafka)

### One-command demo (Windows)

From the repository root, run:

```powershell
.\run-gridweaver.ps1
```

The script opens separate PowerShell windows for the backend and frontend, installs frontend npm dependencies, and starts Vite. The dashboard starts in demo mode until the backend is ready. Kafka is optional and is not started by this script.

### Run the backend

```powershell
mvn spring-boot:run
```

For a 10,000-node simulation, the heap-tuned launch command is:

```powershell
mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Xms256m -Xmx1024m -XX:+UseG1GC"
```

The larger heap helps absorb the virtual-thread `StackChunk` and per-node Spring State Machine overhead. Note that this checkout currently targets Java 25 in `pom.xml`; use JDK 25 for this command unless the project target is changed to Java 21.

### Run the frontend

```powershell
cd frontend
npm install
npm run dev
```

Vite serves the dashboard locally and proxies `/api` requests to the backend on port `8080`. The WebSocket client reconnects automatically. Set `VITE_GRID_WS_URL` to override the WebSocket URL.

### Optional Kafka (KRaft)

Start the local broker, then run the backend with Kafka telemetry enabled:

```powershell
docker compose up -d
mvn spring-boot:run "-Dspring-boot.run.arguments=--gridweaver.kafka.enabled=true"
```

Kafka is exposed on `localhost:9092`; telemetry is published to the `grid-telemetry` topic with `zoneId` as its key. Stop the broker with `docker compose down`.

## API

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/simulator/start?nodes=10000` | Start the simulator with 1–10,000 virtual-thread clients (defaults to 10,000). |
| `POST` | `/api/simulator/storm` | Trigger a simulated storm event. |
| `GET` | `/api/metrics` | Read connection, ingestion-rate, grid-load, JVM, simulator, registry, and battery-state metrics. |
| `GET` | `/api/transitions` | Query state transitions; optional `zone`, `state`, `q`, and `limit` filters. |
| `GET` | `/api/transitions/export?format=csv` | Download the filtered audit log as CSV (or JSON with `format=json`). |
| `POST` | `/api/zones/transfers` | Calculate regional transfers from a JSON array of zone metrics (`zoneId`, `gridLoadPercent`, `availableSurplusKw`, `unmetDemandKw`); returns transfer events. |
| `POST` | `/api/benchmark/run?tasks=50000` | Run virtual-thread and platform-thread-pool concurrency tests (maximum 50,000 tasks). |

`GET /api/nodes` returns the current telemetry snapshots, or sample city nodes while the registry is empty. The WebSocket endpoint `ws://localhost:8080/ws/grid` streams node snapshots, aggregate metrics, and recent state transitions.

Example telemetry line accepted by the TCP listener:

```json
{"nodeId":"solar-001","nodeType":"SOLAR_PANEL","zoneId":"zone-1","latitude":37.7749,"longitude":-122.4194,"outputKw":4.2,"batterySoC":0.0,"gridLoadPercent":63.5,"timestamp":"2026-01-15T12:00:00Z"}
```

Simulation defaults are in `src/main/resources/application.yml`.
