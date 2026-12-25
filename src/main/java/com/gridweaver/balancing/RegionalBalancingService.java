package com.gridweaver.balancing;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class RegionalBalancingService {

    private static final double LOW_LOAD_THRESHOLD = 55.0;
    private static final double OVERLOAD_THRESHOLD = 75.0;

    public List<ZoneTransferEvent> balance(Collection<ZoneMetrics> zones) {
        Objects.requireNonNull(zones, "zones must not be null");
        List<RemainingPower> surplusZones = zones.stream()
                .filter(zone -> zone.gridLoadPercent() < LOW_LOAD_THRESHOLD)
                .filter(zone -> zone.availableSurplusKw() > 0.0)
                .sorted(Comparator.comparing(ZoneMetrics::zoneId))
                .map(RemainingPower::new)
                .toList();
        List<RemainingPower> overloadedZones = zones.stream()
                .filter(zone -> zone.gridLoadPercent() > OVERLOAD_THRESHOLD)
                .filter(zone -> zone.unmetDemandKw() > 0.0)
                .sorted(Comparator.comparing(ZoneMetrics::zoneId))
                .map(RemainingPower::new)
                .toList();

        List<ZoneTransferEvent> transfers = new ArrayList<>();
        for (RemainingPower source : surplusZones) {
            for (RemainingPower target : overloadedZones) {
                double transferKw = Math.min(source.remainingKw, target.remainingKw);
                if (transferKw > 0.0) {
                    transfers.add(new ZoneTransferEvent(
                            source.metrics.zoneId(),
                            target.metrics.zoneId(),
                            transferKw,
                            Instant.now()));
                    source.remainingKw -= transferKw;
                    target.remainingKw -= transferKw;
                }
            }
        }
        return List.copyOf(transfers);
    }

    public record ZoneMetrics(
            String zoneId,
            double gridLoadPercent,
            double availableSurplusKw,
            double unmetDemandKw) {
        public ZoneMetrics {
            if (zoneId == null || zoneId.isBlank()) {
                throw new IllegalArgumentException("Zone ID must not be blank");
            }
            if (!Double.isFinite(gridLoadPercent)
                    || gridLoadPercent < 0.0
                    || gridLoadPercent > 100.0
                    || !Double.isFinite(availableSurplusKw)
                    || availableSurplusKw < 0.0
                    || !Double.isFinite(unmetDemandKw)
                    || unmetDemandKw < 0.0) {
                throw new IllegalArgumentException("Zone load and power values must be finite and non-negative");
            }
        }
    }

    private static final class RemainingPower {
        private final ZoneMetrics metrics;
        private double remainingKw;

        private RemainingPower(ZoneMetrics metrics) {
            this.metrics = metrics;
            this.remainingKw = metrics.gridLoadPercent() < LOW_LOAD_THRESHOLD
                    ? metrics.availableSurplusKw()
                    : metrics.unmetDemandKw();
        }
    }
}
