package com.gridweaver.api;

import com.gridweaver.ingestion.VirtualThreadTelemetryServer;
import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.simulator.IoTLoadSimulator;
import com.gridweaver.store.GridNodeRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class SimulationControllerTest {

    @Test
    void returnsSampleNodesWhenRegistryIsEmpty() {
        SimulationController controller = controller(new GridNodeRegistry());

        List<GridNodeTelemetry> nodes = controller.nodes();

        assertEquals(6, nodes.size());
        assertEquals("Zone-North", nodes.get(0).zoneId());
    }

    @Test
    void returnsRegisteredNodesWhenAvailable() {
        GridNodeRegistry registry = new GridNodeRegistry();
        GridNodeTelemetry telemetry = new GridNodeTelemetry(
                "solar-live-01",
                GridNodeTelemetry.NodeType.SOLAR_PANEL,
                "Zone-Central",
                37.77,
                -122.42,
                5.0,
                0.0,
                61.0,
                Instant.now());
        registry.record(telemetry);

        List<GridNodeTelemetry> nodes = controller(registry).nodes();

        assertEquals(List.of(telemetry), nodes);
    }

    private SimulationController controller(GridNodeRegistry registry) {
        return new SimulationController(
                mock(IoTLoadSimulator.class),
                mock(VirtualThreadTelemetryServer.class),
                registry);
    }
}
