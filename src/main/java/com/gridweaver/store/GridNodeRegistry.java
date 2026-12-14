package com.gridweaver.store;

import com.gridweaver.model.GridNodeTelemetry;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GridNodeRegistry {

    private final ConcurrentHashMap<String, GridNodeTelemetry> nodes = new ConcurrentHashMap<>();

    public void record(GridNodeTelemetry telemetry) {
        if (telemetry == null || telemetry.nodeId() == null || telemetry.nodeId().isBlank()
                || telemetry.nodeType() == null) {
            throw new IllegalArgumentException("Telemetry must include a node ID and node type");
        }
        nodes.put(telemetry.nodeId(), telemetry);
    }

    public int getRegisteredNodeCount() {
        return nodes.size();
    }

    public Map<String, GridNodeTelemetry> getLatestTelemetry() {
        return Map.copyOf(nodes);
    }

    public double getAverageGridLoadPercent() {
        return nodes.values().stream()
                .mapToDouble(GridNodeTelemetry::gridLoadPercent)
                .average()
                .orElse(0.0);
    }

    public JvmMetrics getJvmMetrics() {
        Runtime runtime = Runtime.getRuntime();
        return new JvmMetrics(Thread.activeCount(), runtime.totalMemory() - runtime.freeMemory());
    }

    public record JvmMetrics(int activeThreadCount, long usedHeapBytes) {
    }
}
