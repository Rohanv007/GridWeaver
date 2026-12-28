package com.gridweaver.statemachine;

import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.store.GridNodeRegistry;
import com.gridweaver.websocket.GridTelemetryWebSocketHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.statemachine.StateMachine;
import org.springframework.statemachine.config.StateMachineFactory;
import org.springframework.statemachine.listener.StateMachineListenerAdapter;
import org.springframework.statemachine.transition.Transition;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

@Service
public class MicrogridOrchestratorService {

    private final GridNodeRegistry nodeRegistry;
    private final StateMachineFactory<BatteryState, GridEvent> stateMachineFactory;
    private final GridTelemetryWebSocketHandler webSocketHandler;
    private final Map<String, StateMachine<BatteryState, GridEvent>> stateMachines =
            new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<StateTransitionEvent> transitionEvents =
            new ConcurrentLinkedDeque<>();
    private final Object gridConditionLock = new Object();
    private GridCondition gridCondition = GridCondition.NORMALIZED;

    @Autowired
    public MicrogridOrchestratorService(
            GridNodeRegistry nodeRegistry,
            StateMachineFactory<BatteryState, GridEvent> stateMachineFactory,
            GridTelemetryWebSocketHandler webSocketHandler) {
        this.nodeRegistry = nodeRegistry;
        this.stateMachineFactory = stateMachineFactory;
        this.webSocketHandler = webSocketHandler;
    }

    public MicrogridOrchestratorService(
            GridNodeRegistry nodeRegistry,
            StateMachineFactory<BatteryState, GridEvent> stateMachineFactory) {
        this(nodeRegistry, stateMachineFactory, null);
    }

    public void processTelemetry(GridNodeTelemetry telemetry) {
        GridEvent event;
        boolean conditionChanged;
        synchronized (gridConditionLock) {
            GridCondition condition = conditionFor(nodeRegistry.getAverageGridLoadPercent());
            conditionChanged = condition != gridCondition;
            gridCondition = condition;
            event = condition.event;
            if (conditionChanged) {
                nodeRegistry.getLatestTelemetry().values().stream()
                        .filter(this::isHomeBattery)
                        .forEach(battery -> sendEvent(battery, event));
            }
        }
        if (!conditionChanged && isHomeBattery(telemetry)) {
            sendEvent(telemetry, event);
        }
        if (conditionChanged && event == GridEvent.GRID_OVERLOAD && webSocketHandler != null) {
            webSocketHandler.broadcastSnapshot();
        }
    }

    public List<StateTransitionEvent> getRecentTransitions(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("Transition limit must be positive");
        }
        List<StateTransitionEvent> recent = new ArrayList<>(Math.min(limit, transitionEvents.size()));
        for (StateTransitionEvent event : transitionEvents) {
            if (recent.size() == limit) {
                break;
            }
            recent.add(event);
        }
        return List.copyOf(recent);
    }

    public List<StateTransitionEvent> getTransitions(String zone, String state, String query, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("Transition limit must be positive");
        }
        String normalizedZone = normalizeFilter(zone);
        String normalizedState = normalizeFilter(state);
        String normalizedQuery = normalizeFilter(query);
        String nodeIdQuery = normalizedQuery == null ? null : normalizedQuery.toLowerCase(Locale.ROOT);
        Map<String, GridNodeTelemetry> latestTelemetry = normalizedZone == null
                ? Map.of()
                : nodeRegistry.getLatestTelemetry();
        List<StateTransitionEvent> matches = new ArrayList<>(Math.min(limit, transitionEvents.size()));
        for (StateTransitionEvent event : transitionEvents) {
            if (normalizedZone != null) {
                GridNodeTelemetry telemetry = latestTelemetry.get(event.nodeId());
                if (telemetry == null || !normalizedZone.equalsIgnoreCase(telemetry.zoneId())) {
                    continue;
                }
            }
            if (normalizedState != null && !normalizedState.equalsIgnoreCase(event.toState().name())) {
                continue;
            }
            if (nodeIdQuery != null && !event.nodeId().toLowerCase(Locale.ROOT).contains(nodeIdQuery)) {
                continue;
            }
            matches.add(event);
            if (matches.size() == limit) {
                break;
            }
        }
        return List.copyOf(matches);
    }

    private String normalizeFilter(String filter) {
        return filter == null || filter.isBlank() ? null : filter.trim();
    }

    public Map<BatteryState, Long> getBatteryStateCounts() {
        EnumMap<BatteryState, Long> counts = new EnumMap<>(BatteryState.class);
        for (BatteryState state : BatteryState.values()) {
            counts.put(state, 0L);
        }
        nodeRegistry.getLatestTelemetry().values().stream()
                .filter(this::isHomeBattery)
                .forEach(battery -> {
                    BatteryState state = stateOf(battery.nodeId());
                    counts.compute(state, (ignored, count) -> count + 1);
                });
        return Map.copyOf(counts);
    }

    public void reset() {
        synchronized (gridConditionLock) {
            stateMachines.values().forEach(StateMachine::stop);
            stateMachines.clear();
            transitionEvents.clear();
            gridCondition = GridCondition.NORMALIZED;
        }
    }

    public void recoverGrid() {
        synchronized (gridConditionLock) {
            nodeRegistry.getLatestTelemetry().values().stream()
                    .filter(this::isHomeBattery)
                    .forEach(battery -> {
                        StateMachine<BatteryState, GridEvent> machine = stateMachines.get(battery.nodeId());
                        if (machine == null) {
                            return;
                        }
                        GridEvent recoveryEvent = machine.getState().getId() == BatteryState.FAULT
                                ? GridEvent.FAULT_RECOVERED
                                : GridEvent.LOAD_NORMALIZED;
                        sendEvent(battery, recoveryEvent);
                    });
            gridCondition = conditionFor(nodeRegistry.getAverageGridLoadPercent());
        }
    }

    public BatteryState getBatteryState(String nodeId) {
        return stateOf(nodeId);
    }

    private void sendEvent(GridNodeTelemetry telemetry, GridEvent event) {
        StateMachine<BatteryState, GridEvent> machine = stateMachines.computeIfAbsent(
                telemetry.nodeId(), nodeId -> createMachine(nodeId));
        synchronized (machine) {
            machine.getExtendedState().getVariables()
                    .put(BatteryStateMachineConfig.BATTERY_SOC, telemetry.batterySoC());
            machine.sendEvent(event);
        }
    }

    private StateMachine<BatteryState, GridEvent> createMachine(String nodeId) {
        StateMachine<BatteryState, GridEvent> machine = stateMachineFactory.getStateMachine(nodeId);
        machine.addStateListener(new StateMachineListenerAdapter<>() {
            @Override
            public void transitionEnded(Transition<BatteryState, GridEvent> transition) {
                if (transition.getSource() != null
                        && transition.getTarget() != null
                        && transition.getTrigger() != null
                        && transition.getTrigger().getEvent() != null) {
                    transitionEvents.addFirst(new StateTransitionEvent(
                            nodeId,
                            transition.getSource().getId(),
                            transition.getTarget().getId(),
                            transition.getTrigger().getEvent(),
                            Instant.now()));
                }
            }
        });
        machine.start();
        return machine;
    }

    private BatteryState stateOf(String nodeId) {
        StateMachine<BatteryState, GridEvent> machine = stateMachines.get(nodeId);
        return machine == null ? BatteryState.IDLE : machine.getState().getId();
    }

    private boolean isHomeBattery(GridNodeTelemetry telemetry) {
        return telemetry.nodeType() == GridNodeTelemetry.NodeType.HOME_BATTERY;
    }

    private GridCondition conditionFor(double gridLoadPercent) {
        if (gridLoadPercent > 80.0) {
            return GridCondition.OVERLOAD;
        }
        if (gridLoadPercent < 45.0) {
            return GridCondition.SURPLUS;
        }
        return GridCondition.NORMALIZED;
    }

    private enum GridCondition {
        OVERLOAD(GridEvent.GRID_OVERLOAD),
        SURPLUS(GridEvent.SURPLUS_GENERATION),
        NORMALIZED(GridEvent.LOAD_NORMALIZED);

        private final GridEvent event;

        GridCondition(GridEvent event) {
            this.event = event;
        }
    }
}
