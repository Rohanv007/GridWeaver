package com.gridweaver.store;

import com.gridweaver.model.GridNodeTelemetry;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.DoubleAdder;

@Component
public class GridNodeRegistry {

    private final ConcurrentHashMap<String, GridNodeTelemetry> nodes = new ConcurrentHashMap<>();
    private final DoubleAdder gridLoadPercentTotal = new DoubleAdder();

    public synchronized void record(GridNodeTelemetry telemetry) {
        validateTelemetry(telemetry);
        nodes.compute(telemetry.nodeId(), (nodeId, previous) -> {
            double previousLoad = previous == null ? 0.0 : previous.gridLoadPercent();
            gridLoadPercentTotal.add(telemetry.gridLoadPercent() - previousLoad);
            return telemetry;
        });
    }

    public static void validateTelemetry(GridNodeTelemetry telemetry) {
        if (telemetry == null || telemetry.nodeId() == null || telemetry.nodeId().isBlank()
                || telemetry.nodeType() == null) {
            throw new IllegalArgumentException("Telemetry must include a node ID and node type");
        }
    }

    public synchronized int getRegisteredNodeCount() {
        return nodes.size();
    }

    public Map<String, GridNodeTelemetry> getLatestTelemetry() {
        return Map.copyOf(nodes);
    }

    public synchronized double getAverageGridLoadPercent() {
        int nodeCount = nodes.size();
        return nodeCount == 0 ? 0.0 : gridLoadPercentTotal.sum() / nodeCount;
    }

    public synchronized void clear() {
        nodes.clear();
        gridLoadPercentTotal.reset();
    }

    public JvmMetrics getJvmMetrics() {
        Runtime runtime = Runtime.getRuntime();
        return new JvmMetrics(Thread.activeCount(), runtime.totalMemory() - runtime.freeMemory());
    }

    public record JvmMetrics(int activeThreadCount, long usedHeapBytes) {
    }
}
