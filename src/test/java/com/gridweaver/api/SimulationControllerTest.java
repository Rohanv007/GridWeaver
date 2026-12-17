package com.gridweaver.api;

import com.gridweaver.ingestion.VirtualThreadTelemetryServer;
import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.simulator.IoTLoadSimulator;
import com.gridweaver.statemachine.BatteryState;
import com.gridweaver.statemachine.GridEvent;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.statemachine.StateTransitionEvent;
import com.gridweaver.store.GridNodeRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    @Test
    void exposesRecentTransitionsAndBatteryStateCounts() {
        MicrogridOrchestratorService orchestrator = mock(MicrogridOrchestratorService.class);
        StateTransitionEvent transition = new StateTransitionEvent(
                "battery-1", BatteryState.IDLE, BatteryState.DISCHARGING,
                GridEvent.GRID_OVERLOAD, Instant.now());
        Map<BatteryState, Long> counts = Map.of(BatteryState.DISCHARGING, 1L);
        when(orchestrator.getRecentTransitions(10)).thenReturn(List.of(transition));
        when(orchestrator.getBatteryStateCounts()).thenReturn(counts);
        SimulationController controller = controller(new GridNodeRegistry(), orchestrator);

        assertEquals(List.of(transition), controller.transitions(10));
        assertEquals(counts, controller.metrics().batteryStateCounts());
    }

    private SimulationController controller(GridNodeRegistry registry) {
        return controller(registry, mock(MicrogridOrchestratorService.class));
    }

    private SimulationController controller(
            GridNodeRegistry registry,
            MicrogridOrchestratorService orchestrator) {
        return new SimulationController(
                mock(IoTLoadSimulator.class),
                mock(VirtualThreadTelemetryServer.class),
                registry,
                orchestrator);
    }
}
