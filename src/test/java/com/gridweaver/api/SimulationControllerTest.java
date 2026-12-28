package com.gridweaver.api;

import com.gridweaver.ingestion.VirtualThreadTelemetryServer;
import com.gridweaver.kafka.KafkaPipelineMetrics;
import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.simulator.IoTLoadSimulator;
import com.gridweaver.statemachine.BatteryState;
import com.gridweaver.statemachine.GridEvent;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.statemachine.StateTransitionEvent;
import com.gridweaver.store.GridNodeRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
        when(orchestrator.getTransitions(null, null, null, 10)).thenReturn(List.of(transition));
        when(orchestrator.getTransitions("Zone-North", "DISCHARGING", "battery-1", 25))
                .thenReturn(List.of(transition));
        when(orchestrator.getBatteryStateCounts()).thenReturn(counts);
        SimulationController controller = controller(new GridNodeRegistry(), orchestrator);

        assertEquals(List.of(transition), controller.transitions(null, null, null, 10));
        assertEquals(List.of(transition),
                controller.transitions("Zone-North", "DISCHARGING", "battery-1", 25));
        assertEquals(counts, controller.metrics().batteryStateCounts());
    }

    @Test
    void exposesKafkaPipelineStatusAndConsumerLag() {
        KafkaPipelineMetrics pipelineMetrics = new KafkaPipelineMetrics(false, "grid-telemetry");
        pipelineMetrics.recordPublished();
        pipelineMetrics.recordPublished();
        pipelineMetrics.recordConsumed();
        SimulationController controller = new SimulationController(
                mock(IoTLoadSimulator.class),
                mock(VirtualThreadTelemetryServer.class),
                new GridNodeRegistry(),
                mock(MicrogridOrchestratorService.class),
                pipelineMetrics);

        KafkaPipelineMetrics.Snapshot status = controller.kafkaStatus();

        assertEquals(KafkaPipelineMetrics.BrokerMode.DIRECT_IN_MEMORY, status.brokerMode());
        assertEquals("grid-telemetry", status.topic());
        assertEquals(2, status.messagesPublished());
        assertEquals(1, status.messagesConsumed());
        assertEquals(1, status.consumerLag());
        assertTrue(status.lastPublishTimestamp() != null);
    }

    @Test
    void exportsFilteredTransitionsAsDownloadableCsv() {
        MicrogridOrchestratorService orchestrator = mock(MicrogridOrchestratorService.class);
        StateTransitionEvent transition = new StateTransitionEvent(
                "battery-1", BatteryState.IDLE, BatteryState.DISCHARGING,
                GridEvent.GRID_OVERLOAD, Instant.parse("2026-01-01T00:00:00Z"));
        when(orchestrator.getTransitions("Zone-North", null, "battery", 10000))
                .thenReturn(List.of(transition));
        SimulationController controller = controller(new GridNodeRegistry(), orchestrator);

        var response = controller.exportTransitions("csv", "Zone-North", null, "battery", 10000);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("attachment; filename=\"gridweaver-audit-log.csv\"",
                response.getHeaders().getFirst("Content-Disposition"));
        assertEquals("nodeId,zone,fromState,toState,event,occurredAt\r\n"
                        + "battery-1,,IDLE,DISCHARGING,GRID_OVERLOAD,2026-01-01T00:00:00Z\r\n",
                response.getBody());
    }

    @Test
    void resetStopsSimulationAndNormalizesGridTelemetry() {
        GridNodeRegistry registry = new GridNodeRegistry();
        registry.record(new GridNodeTelemetry(
                "battery-live-01",
                GridNodeTelemetry.NodeType.HOME_BATTERY,
                "Zone-Central",
                37.77,
                -122.42,
                1.0,
                50.0,
                70.0,
                Instant.now()));
        registry.record(new GridNodeTelemetry(
                "solar-live-01",
                GridNodeTelemetry.NodeType.SOLAR_PANEL,
                "Zone-Central",
                37.77,
                -122.42,
                0.2,
                0.0,
                90.0,
                Instant.now()));
        IoTLoadSimulator simulator = mock(IoTLoadSimulator.class);
        MicrogridOrchestratorService orchestrator = mock(MicrogridOrchestratorService.class);
        SimulationController controller = new SimulationController(
                simulator,
                mock(VirtualThreadTelemetryServer.class),
                registry,
                orchestrator,
                new KafkaPipelineMetrics(false, "grid-telemetry"));

        SimulationController.ResetStatus result = controller.resetGrid().getBody();

        assertTrue(result.reset());
        assertEquals(2, registry.getRegisteredNodeCount());
        assertEquals(40.0, registry.getAverageGridLoadPercent());
        assertEquals(4.0, registry.getLatestTelemetry().get("solar-live-01").outputKw());
        assertTrue(registry.getLatestTelemetry().values().stream()
                .allMatch(telemetry -> telemetry.gridLoadPercent() < 45.0));
        verify(simulator).reset();
        verify(orchestrator).recoverGrid();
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
                orchestrator,
                new KafkaPipelineMetrics(false, "grid-telemetry"));
    }
}
