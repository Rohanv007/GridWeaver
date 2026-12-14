package com.gridweaver.api;

import com.gridweaver.ingestion.VirtualThreadTelemetryServer;
import com.gridweaver.simulator.IoTLoadSimulator;
import com.gridweaver.store.GridNodeRegistry;
import com.gridweaver.store.GridNodeRegistry.JvmMetrics;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class SimulationController {

    private final IoTLoadSimulator simulator;
    private final VirtualThreadTelemetryServer telemetryServer;
    private final GridNodeRegistry nodeRegistry;
    private long previousMessageCount;
    private long previousSampleNanos = System.nanoTime();

    public SimulationController(
            IoTLoadSimulator simulator,
            VirtualThreadTelemetryServer telemetryServer,
            GridNodeRegistry nodeRegistry) {
        this.simulator = simulator;
        this.telemetryServer = telemetryServer;
        this.nodeRegistry = nodeRegistry;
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
                nodeRegistry.getRegisteredNodeCount());
    }

    public record SimulationStatus(boolean started, int nodes, String message) {
    }

    public record StormStatus(boolean active, int activeSimulatorClients, String message) {
    }

    public record MetricsResponse(
            long activeVirtualConnections,
            double ingestedPingsPerSecond,
            double averageGridLoadPercent,
            double heapMemoryUsageMb,
            int activeJvmThreads,
            int activeSimulatorClients,
            int registeredNodes) {
    }
}
