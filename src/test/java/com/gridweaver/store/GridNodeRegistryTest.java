package com.gridweaver.store;

import com.gridweaver.model.GridNodeTelemetry;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GridNodeRegistryTest {

    @Test
    void retainsLatestTelemetryAndCalculatesAverageGridLoad() {
        GridNodeRegistry registry = new GridNodeRegistry();
        registry.record(telemetry("solar-1", 40.0));
        registry.record(telemetry("solar-1", 80.0));
        registry.record(telemetry("battery-1", 60.0));

        assertEquals(2, registry.getRegisteredNodeCount());
        assertEquals(70.0, registry.getAverageGridLoadPercent());
        assertEquals(80.0, registry.getLatestTelemetry().get("solar-1").gridLoadPercent());
    }

    private GridNodeTelemetry telemetry(String nodeId, double gridLoadPercent) {
        return new GridNodeTelemetry(
                nodeId,
                GridNodeTelemetry.NodeType.SOLAR_PANEL,
                "zone-1",
                37.0,
                -122.0,
                5.0,
                0.0,
                gridLoadPercent,
                Instant.now());
    }
}
