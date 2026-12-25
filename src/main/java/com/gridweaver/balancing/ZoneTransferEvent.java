package com.gridweaver.balancing;

import java.time.Instant;

public record ZoneTransferEvent(
        String sourceZoneId,
        String targetZoneId,
        double transferredPowerKw,
        Instant occurredAt) {
}
