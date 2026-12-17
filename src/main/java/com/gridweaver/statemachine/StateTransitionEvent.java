package com.gridweaver.statemachine;

import java.time.Instant;

public record StateTransitionEvent(
        String nodeId,
        BatteryState fromState,
        BatteryState toState,
        GridEvent event,
        Instant occurredAt) {
}
