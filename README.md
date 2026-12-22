# GridWeaver

GridWeaver (Virtual Thread IoT Microgrid State Engine) is a Java 21 backend foundation for collecting microgrid device telemetry and coordinating grid state.

## Architecture

- **Java 21 Virtual Threads**: Spring Boot uses virtual threads for web request handling. The TCP ingestion service schedules each connected IoT node on a virtual thread.
- **Spring State Machine**: Provides the foundation for modeling node and microgrid state transitions.
- **Apache Kafka**: Provides an event-streaming path for telemetry and grid events.
- **React and Leaflet GIS**: Live dashboard for mapping grid nodes and their state transitions over WebSocket.
- **Telemetry ingestion**: Devices connect to the TCP listener on port `9091` and send one JSON telemetry record per line (UTF-8, newline-delimited JSON). A connection can send multiple records.

The TCP listener accepts connections concurrently, tracks active connections, and rejects malformed or oversized telemetry lines without terminating other connections.

The in-memory node registry retains each node's latest telemetry and provides average grid load and JVM heap/thread metrics. The built-in simulator can generate up to 10,000 persistent virtual-thread clients; a storm event reduces solar output and raises reported grid load.

### Simulation and metrics API

- `POST /api/simulator/start?nodes=10000` starts the simulator (the node count must be between 1 and 10,000; an omitted count defaults to 10,000).
- `POST /api/simulator/storm` triggers the simulated storm.
- `GET /api/nodes` returns registered node telemetry, or sample city nodes when the registry is empty.
- `GET /api/metrics` reports active TCP connections, the observed ingested-ping rate, average latest grid load, heap usage in MB, JVM active threads, and simulator client/registry counts.
- `ws://localhost:8080/ws/grid` streams node samples, aggregate grid metrics, and the 50 most recent state transitions once per second; grid overload changes are pushed immediately.

## Local setup

### Requirements

- JDK 21 or newer
- Apache Maven 3.9+

### Run the backend

```shell
mvn spring-boot:run
```

The HTTP application listens on `http://localhost:8080`; the telemetry TCP listener listens on port `9091`. Override the listener address, port, or maximum line length with the corresponding `gridweaver.ingestion.*` properties in `application.yml` or Spring Boot command-line arguments.

Kafka telemetry processing is disabled by default, so the backend routes telemetry directly to the in-memory registry and state machine. To enable the buffered Kafka path, start the single-node KRaft broker and enable the application property:

```shell
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.arguments=--gridweaver.kafka.enabled=true
```

Kafka is exposed on `localhost:9092`; telemetry is published to the `grid-telemetry` topic with `zoneId` as its key, preserving ordering within each zone.

### Run the frontend

```shell
cd frontend
npm install
npm run dev
```

The Vite development server proxies `/api` requests to the backend on port `8080`. The dashboard connects directly to the WebSocket endpoint on port `8080`, reconnects automatically, and displays the bundled San Francisco demo grid until live node snapshots arrive. Set `VITE_GRID_WS_URL` to override the WebSocket URL.

Example telemetry line:

```json
{"nodeId":"solar-001","nodeType":"SOLAR_PANEL","zoneId":"zone-1","latitude":37.7749,"longitude":-122.4194,"outputKw":4.2,"batterySoC":0.0,"gridLoadPercent":63.5,"timestamp":"2026-01-15T12:00:00Z"}
```

Simulation defaults are available under `gridweaver.simulation` in `src/main/resources/application.yml`.
