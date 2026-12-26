package com.gridweaver.api;

import com.gridweaver.balancing.RegionalBalancingService;
import com.gridweaver.balancing.RegionalBalancingService.ZoneMetrics;
import com.gridweaver.balancing.ZoneTransferEvent;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/zones")
@CrossOrigin(origins = "*")
public class ZoneBalancingController {

    private final RegionalBalancingService balancingService;

    public ZoneBalancingController(RegionalBalancingService balancingService) {
        this.balancingService = balancingService;
    }

    @PostMapping("/transfers")
    public List<ZoneTransferEvent> calculateTransfers(@RequestBody List<ZoneMetrics> zones) {
        return balancingService.balance(zones);
    }
}
