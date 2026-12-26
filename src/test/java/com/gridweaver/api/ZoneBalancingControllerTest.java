package com.gridweaver.api;

import com.gridweaver.balancing.RegionalBalancingService;
import com.gridweaver.balancing.RegionalBalancingService.ZoneMetrics;
import com.gridweaver.balancing.ZoneTransferEvent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ZoneBalancingControllerTest {

    @Test
    void calculatesTransfersFromSubmittedZoneMetrics() {
        ZoneBalancingController controller = new ZoneBalancingController(new RegionalBalancingService());

        List<ZoneTransferEvent> transfers = controller.calculateTransfers(List.of(
                new ZoneMetrics("zone-low", 54.9, 12.0, 0.0),
                new ZoneMetrics("zone-high", 75.1, 0.0, 8.0)));

        assertEquals(1, transfers.size());
        assertEquals("zone-low", transfers.get(0).sourceZoneId());
        assertEquals("zone-high", transfers.get(0).targetZoneId());
        assertEquals(8.0, transfers.get(0).transferredPowerKw());
    }
}
