package com.gridweaver.model;

import java.time.Instant;

public record GridNodeTelemetry(
        String nodeId,
        NodeType nodeType,
        String zoneId,
        double latitude,
        double longitude,
        double outputKw,
        double batterySoC,
        double gridLoadPercent,
        Instant timestamp) {

    public enum NodeType {
        SOLAR_PANEL,
        HOME_BATTERY
    }
}
