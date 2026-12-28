package com.gridweaver.api;

import com.gridweaver.ingestion.VirtualThreadTelemetryServer;
import com.gridweaver.kafka.KafkaPipelineMetrics;
import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.simulator.IoTLoadSimulator;
import com.gridweaver.statemachine.BatteryState;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.statemachine.StateTransitionEvent;
import com.gridweaver.store.GridNodeRegistry;
import com.gridweaver.store.GridNodeRegistry.JvmMetrics;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class SimulationController {

    private final IoTLoadSimulator simulator;
    private final VirtualThreadTelemetryServer telemetryServer;
    private final GridNodeRegistry nodeRegistry;
    private final MicrogridOrchestratorService orchestrator;
    private final KafkaPipelineMetrics pipelineMetrics;
    private long previousMessageCount;
    private long previousSampleNanos = System.nanoTime();

    public SimulationController(
            IoTLoadSimulator simulator,
            VirtualThreadTelemetryServer telemetryServer,
            GridNodeRegistry nodeRegistry,
            MicrogridOrchestratorService orchestrator,
            KafkaPipelineMetrics pipelineMetrics) {
        this.simulator = simulator;
        this.telemetryServer = telemetryServer;
        this.nodeRegistry = nodeRegistry;
        this.orchestrator = orchestrator;
        this.pipelineMetrics = pipelineMetrics;
    }

    @PostMapping("/simulator/start")
    public ResponseEntity<SimulationStatus> startSimulation(
            @RequestParam(defaultValue = "10000") int nodes) {
        if (!simulator.start(nodes)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new SimulationStatus(false, nodes, "Simulation is already running"));
        }
        return ResponseEntity.accepted()
                .body(new SimulationStatus(true, nodes, "Simulation started"));
    }

    @PostMapping("/simulator/storm")
    public ResponseEntity<StormStatus> triggerStorm() {
        simulator.triggerStorm();
        return ResponseEntity.ok(new StormStatus(true, simulator.getActiveClients(), "Storm event active"));
    }

    @PostMapping("/simulator/reset")
    public ResponseEntity<ResetStatus> resetGrid() {
        simulator.reset();
        List<GridNodeTelemetry> currentNodes = new ArrayList<>(nodeRegistry.getLatestTelemetry().values());
        for (GridNodeTelemetry telemetry : currentNodes) {
            double outputKw = telemetry.nodeType() == GridNodeTelemetry.NodeType.SOLAR_PANEL
                    ? Math.max(4.0, telemetry.outputKw())
                    : telemetry.outputKw();
            nodeRegistry.record(new GridNodeTelemetry(
                    telemetry.nodeId(),
                    telemetry.nodeType(),
                    telemetry.zoneId(),
                    telemetry.latitude(),
                    telemetry.longitude(),
                    outputKw,
                    telemetry.batterySoC(),
                    40.0,
                    Instant.now()));
        }
        orchestrator.recoverGrid();
        return ResponseEntity.ok(new ResetStatus(
                true, "Grid load normalized to 40%. Start a simulation to resume live telemetry."));
    }

    @GetMapping("/nodes")
    public List<GridNodeTelemetry> nodes() {
        List<GridNodeTelemetry> currentNodes = nodeRegistry.getLatestTelemetry().values().stream()
                .sorted(Comparator.comparing(GridNodeTelemetry::nodeId))
                .toList();
        return currentNodes.isEmpty() ? sampleNodes() : currentNodes;
    }

    @GetMapping("/transitions")
    public List<StateTransitionEvent> transitions(
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) String state,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(defaultValue = "100") int limit) {
        return orchestrator.getTransitions(zone, state, query, limit);
    }

    @GetMapping("/kafka/status")
    public KafkaPipelineMetrics.Snapshot kafkaStatus() {
        return pipelineMetrics.snapshot();
    }

    @GetMapping("/transitions/export")
    public ResponseEntity<?> exportTransitions(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) String state,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(defaultValue = "10000") int limit) {
        String normalizedFormat = format.trim().toLowerCase(Locale.ROOT);
        if (!normalizedFormat.equals("csv") && !normalizedFormat.equals("json")) {
            return ResponseEntity.badRequest().body("format must be csv or json");
        }

        List<StateTransitionEvent> transitions = orchestrator.getTransitions(zone, state, query, limit);
        String filename = "gridweaver-audit-log." + normalizedFormat;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        if (normalizedFormat.equals("json")) {
            headers.setContentType(MediaType.APPLICATION_JSON);
            return new ResponseEntity<>(transitions, headers, HttpStatus.OK);
        }
        headers.setContentType(MediaType.parseMediaType("text/csv"));
        return new ResponseEntity<>(transitionsCsv(transitions), headers, HttpStatus.OK);
    }

    private String transitionsCsv(List<StateTransitionEvent> transitions) {
        StringBuilder csv = new StringBuilder("nodeId,zone,fromState,toState,event,occurredAt\r\n");
        Map<String, GridNodeTelemetry> latestTelemetry = nodeRegistry.getLatestTelemetry();
        for (StateTransitionEvent transition : transitions) {
            GridNodeTelemetry telemetry = latestTelemetry.get(transition.nodeId());
            csv.append(csvCell(transition.nodeId())).append(',')
                    .append(csvCell(telemetry == null ? "" : telemetry.zoneId())).append(',')
                    .append(csvCell(transition.fromState().name())).append(',')
                    .append(csvCell(transition.toState().name())).append(',')
                    .append(csvCell(transition.event().name())).append(',')
                    .append(csvCell(transition.occurredAt().toString())).append("\r\n");
        }
        return csv.toString();
    }

    private String csvCell(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\r") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private List<GridNodeTelemetry> sampleNodes() {
        Instant now = Instant.now();
        return List.of(
                new GridNodeTelemetry("solar-north-01", GridNodeTelemetry.NodeType.SOLAR_PANEL,
                        "Zone-North", 37.8008, -122.4354, 6.8, 0.0, 48.0, now),
                new GridNodeTelemetry("battery-north-01", GridNodeTelemetry.NodeType.HOME_BATTERY,
                        "Zone-North", 37.7983, -122.4268, 1.4, 82.0, 51.0, now),
                new GridNodeTelemetry("solar-central-01", GridNodeTelemetry.NodeType.SOLAR_PANEL,
                        "Zone-Central", 37.7756, -122.4085, 6.2, 0.0, 59.0, now),
                new GridNodeTelemetry("battery-central-01", GridNodeTelemetry.NodeType.HOME_BATTERY,
                        "Zone-Central", 37.7732, -122.4167, 1.1, 76.0, 62.0, now),
                new GridNodeTelemetry("solar-south-01", GridNodeTelemetry.NodeType.SOLAR_PANEL,
                        "Zone-South", 37.7492, -122.4192, 8.4, 0.0, 51.0, now),
                new GridNodeTelemetry("battery-south-01", GridNodeTelemetry.NodeType.HOME_BATTERY,
                        "Zone-South", 37.7466, -122.4066, 1.3, 64.0, 56.0, now));
    }

    @GetMapping("/metrics")
    public synchronized MetricsResponse metrics() {
        long now = System.nanoTime();
        long currentCount = telemetryServer.getTotalIngestedMessages();
        long lastNanos = previousSampleNanos;
        double elapsedSeconds = (now - lastNanos) / 1_000_000_000.0;
        double pingsPerSecond = elapsedSeconds > 0
                ? Math.max(0, currentCount - previousMessageCount) / elapsedSeconds
                : 0.0;
        previousMessageCount = currentCount;
        previousSampleNanos = now;

        JvmMetrics jvmMetrics = nodeRegistry.getJvmMetrics();
        return new MetricsResponse(
                telemetryServer.getActiveConnections(),
                pingsPerSecond,
                nodeRegistry.getAverageGridLoadPercent(),
                jvmMetrics.usedHeapBytes() / (1024.0 * 1024.0),
                jvmMetrics.activeThreadCount(),
                simulator.getActiveClients(),
                nodeRegistry.getRegisteredNodeCount(),
                orchestrator.getBatteryStateCounts());
    }

    public record SimulationStatus(boolean started, int nodes, String message) {
    }

    public record StormStatus(boolean active, int activeSimulatorClients, String message) {
    }

    public record ResetStatus(boolean reset, String message) {
    }

    public record MetricsResponse(
            long activeVirtualConnections,
            double ingestedPingsPerSecond,
            double averageGridLoadPercent,
            double heapMemoryUsageMb,
            int activeJvmThreads,
            int activeSimulatorClients,
            int registeredNodes,
            Map<BatteryState, Long> batteryStateCounts) {
    }
}
