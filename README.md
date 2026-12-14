# GridWeaver

GridWeaver (Virtual Thread IoT Microgrid State Engine) is a Java 21 backend foundation for collecting microgrid device telemetry and coordinating grid state.

## Architecture

- **Java 21 Virtual Threads**: Spring Boot uses virtual threads for web request handling. The TCP ingestion service schedules each connected IoT node on a virtual thread.
- **Spring State Machine**: Provides the foundation for modeling node and microgrid state transitions.
- **Apache Kafka**: Provides an event-streaming path for telemetry and grid events.
- **React and Leaflet GIS**: Planned visualization client for mapping nodes and grid activity.
- **Telemetry ingestion**: Devices connect to the TCP listener on port `9091` and send one JSON telemetry record per line (UTF-8, newline-delimited JSON). A connection can send multiple records.

The TCP listener accepts connections concurrently, tracks active connections, and rejects malformed or oversized telemetry lines without terminating other connections.

## Local setup

### Requirements

- JDK 21 or newer
- Apache Maven 3.9+

### Run the backend

```shell
mvn spring-boot:run
```

The HTTP application listens on `http://localhost:8080`; the telemetry TCP listener listens on port `9091`. Override the listener address, port, or maximum line length with the corresponding `gridweaver.ingestion.*` properties in `application.yml` or Spring Boot command-line arguments.

Example telemetry line:

```json
{"nodeId":"solar-001","nodeType":"SOLAR_PANEL","zoneId":"zone-1","latitude":37.7749,"longitude":-122.4194,"outputKw":4.2,"batterySoC":0.0,"gridLoadPercent":63.5,"timestamp":"2026-01-15T12:00:00Z"}
```

Simulation defaults are available under `gridweaver.simulation` in `src/main/resources/application.yml`.
