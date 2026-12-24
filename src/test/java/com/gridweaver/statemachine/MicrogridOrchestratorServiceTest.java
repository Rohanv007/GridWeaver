package com.gridweaver.statemachine;

import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.store.GridNodeRegistry;
import com.gridweaver.websocket.GridTelemetryWebSocketHandler;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.statemachine.StateMachine;
import org.springframework.statemachine.config.StateMachineFactory;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MicrogridOrchestratorServiceTest {

    @Test
    void appliesGridThresholdsAndBatteryStateOfChargeGuards() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext(BatteryStateMachineConfig.class)) {
            GridNodeRegistry registry = new GridNodeRegistry();
            MicrogridOrchestratorService orchestrator = new MicrogridOrchestratorService(
                    registry, context.getBean(StateMachineFactory.class));
            registry.record(telemetry("battery-1", 15.0, 80.1));

            orchestrator.processTelemetry(registry.getLatestTelemetry().get("battery-1"));

            assertEquals(1L, orchestrator.getBatteryStateCounts().get(BatteryState.IDLE));
            assertEquals(0, orchestrator.getRecentTransitions(10).size());

            registry.record(telemetry("battery-1", 15.1, 80.1));
            orchestrator.processTelemetry(registry.getLatestTelemetry().get("battery-1"));

            assertEquals(1L, orchestrator.getBatteryStateCounts().get(BatteryState.DISCHARGING));
            assertEquals(GridEvent.GRID_OVERLOAD,
                    orchestrator.getRecentTransitions(10).get(0).event());
            assertEquals(1, orchestrator.getTransitions("zone-1", "DISCHARGING", "BATTERY-1", 10).size());
            assertEquals(0, orchestrator.getTransitions("Zone-South", null, null, 10).size());

            registry.record(telemetry("battery-1", 98.0, 44.9));
            orchestrator.processTelemetry(registry.getLatestTelemetry().get("battery-1"));
            assertEquals(1L, orchestrator.getBatteryStateCounts().get(BatteryState.DISCHARGING));

            registry.record(telemetry("battery-1", 97.9, 44.9));
            orchestrator.processTelemetry(registry.getLatestTelemetry().get("battery-1"));
            assertEquals(1L, orchestrator.getBatteryStateCounts().get(BatteryState.CHARGING));

            registry.record(telemetry("battery-1", 97.9, 45.0));
            orchestrator.processTelemetry(registry.getLatestTelemetry().get("battery-1"));
            assertEquals(1L, orchestrator.getBatteryStateCounts().get(BatteryState.IDLE));
        }
    }

    @Test
    void transitionsToFaultFromAnyActiveStateAndRecoversToIdle() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext(BatteryStateMachineConfig.class)) {
            StateMachine<BatteryState, GridEvent> machine =
                    context.getBean(StateMachineFactory.class).getStateMachine("battery-2");
            machine.start();
            machine.getExtendedState().getVariables()
                    .put(BatteryStateMachineConfig.BATTERY_SOC, 50.0);

            machine.sendEvent(GridEvent.SURPLUS_GENERATION);
            assertEquals(BatteryState.CHARGING, machine.getState().getId());
            machine.sendEvent(GridEvent.NODE_FAULT);
            assertEquals(BatteryState.FAULT, machine.getState().getId());
            machine.sendEvent(GridEvent.FAULT_RECOVERED);

            assertEquals(BatteryState.IDLE, machine.getState().getId());
        }
    }

    @Test
    void broadcastsImmediatelyWhenGridOverloadChangesBatteryState() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext(BatteryStateMachineConfig.class)) {
            GridNodeRegistry registry = new GridNodeRegistry();
            GridTelemetryWebSocketHandler webSocketHandler = mock(GridTelemetryWebSocketHandler.class);
            MicrogridOrchestratorService orchestrator = new MicrogridOrchestratorService(
                    registry, context.getBean(StateMachineFactory.class), webSocketHandler);
            GridNodeTelemetry battery = telemetry("battery-overload", 80.0, 80.1);
            registry.record(battery);

            orchestrator.processTelemetry(battery);

            assertEquals(BatteryState.DISCHARGING, orchestrator.getBatteryState(battery.nodeId()));
            verify(webSocketHandler).broadcastSnapshot();
        }
    }

    private GridNodeTelemetry telemetry(String nodeId, double batterySoC, double gridLoadPercent) {
        return new GridNodeTelemetry(
                nodeId,
                GridNodeTelemetry.NodeType.HOME_BATTERY,
                "zone-1",
                37.0,
                -122.0,
                1.0,
                batterySoC,
                gridLoadPercent,
                Instant.now());
    }
}
