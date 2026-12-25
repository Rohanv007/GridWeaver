package com.gridweaver.balancing;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class RegionalBalancingServiceTest {

    private final RegionalBalancingService service = new RegionalBalancingService();

    @Test
    void transfersSurplusFromLowLoadZoneToOverloadedZoneAndEmitsEvent() {
        List<ZoneTransferEvent> transfers = service.balance(List.of(
                new RegionalBalancingService.ZoneMetrics("zone-low", 54.9, 12.0, 0.0),
                new RegionalBalancingService.ZoneMetrics("zone-high", 75.1, 0.0, 8.0)));

        assertEquals(1, transfers.size());
        ZoneTransferEvent event = transfers.get(0);
        assertEquals("zone-low", event.sourceZoneId());
        assertEquals("zone-high", event.targetZoneId());
        assertEquals(8.0, event.transferredPowerKw());
        assertNotNull(event.occurredAt());
    }

    @Test
    void doesNotTransferWhenLoadDoesNotCrossStrictThresholds() {
        List<ZoneTransferEvent> transfers = service.balance(List.of(
                new RegionalBalancingService.ZoneMetrics("zone-low", 55.0, 12.0, 0.0),
                new RegionalBalancingService.ZoneMetrics("zone-high", 75.0, 0.0, 8.0)));

        assertEquals(0, transfers.size());
    }
}
