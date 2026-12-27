package com.gridweaver.kafka;

import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.store.GridNodeRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class KafkaTelemetryConsumerTest {

    @Test
    void recordsSuccessfullyConsumedTelemetry() {
        GridNodeRegistry registry = mock(GridNodeRegistry.class);
        MicrogridOrchestratorService orchestrator = mock(MicrogridOrchestratorService.class);
        KafkaPipelineMetrics metrics = new KafkaPipelineMetrics(true, "grid-telemetry");
        GridNodeTelemetry telemetry = new GridNodeTelemetry(
                "battery-1",
                GridNodeTelemetry.NodeType.HOME_BATTERY,
                "zone-7",
                37.0,
                -122.0,
                1.0,
                50.0,
                60.0,
                Instant.now());
        KafkaTelemetryConsumer consumer = new KafkaTelemetryConsumer(registry, orchestrator, metrics);
        metrics.recordPublished();

        consumer.consume(telemetry);

        verify(registry).record(telemetry);
        verify(orchestrator).processTelemetry(telemetry);
        assertEquals(1, metrics.snapshot().messagesConsumed());
        assertEquals(0, metrics.snapshot().consumerLag());
    }
}
