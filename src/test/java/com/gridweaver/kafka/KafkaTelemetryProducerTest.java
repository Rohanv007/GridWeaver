package com.gridweaver.kafka;

import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.store.GridNodeRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KafkaTelemetryProducerTest {

    @Test
    void routesDirectlyToInMemoryServicesWhenKafkaIsDisabled() {
        KafkaTemplate<String, GridNodeTelemetry> kafkaTemplate = mock(KafkaTemplate.class);
        GridNodeRegistry registry = mock(GridNodeRegistry.class);
        MicrogridOrchestratorService orchestrator = mock(MicrogridOrchestratorService.class);
        GridNodeTelemetry telemetry = telemetry();
        KafkaTelemetryProducer producer =
                new KafkaTelemetryProducer(kafkaTemplate, registry, orchestrator, "grid-telemetry", false);

        producer.publish(telemetry);

        verify(registry).record(telemetry);
        verify(orchestrator).processTelemetry(telemetry);
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void publishesToKafkaUsingZoneAsTheRecordKeyWhenEnabled() {
        KafkaTemplate<String, GridNodeTelemetry> kafkaTemplate = mock(KafkaTemplate.class);
        GridNodeRegistry registry = mock(GridNodeRegistry.class);
        MicrogridOrchestratorService orchestrator = mock(MicrogridOrchestratorService.class);
        GridNodeTelemetry telemetry = telemetry();
        when(kafkaTemplate.send(eq("grid-telemetry"), eq("zone-7"), eq(telemetry)))
                .thenReturn(CompletableFuture.<SendResult<String, GridNodeTelemetry>>completedFuture(null));
        KafkaTelemetryProducer producer =
                new KafkaTelemetryProducer(kafkaTemplate, registry, orchestrator, "grid-telemetry", true);

        producer.publish(telemetry);

        verify(kafkaTemplate).send("grid-telemetry", "zone-7", telemetry);
        verifyNoInteractions(registry, orchestrator);
    }

    private GridNodeTelemetry telemetry() {
        return new GridNodeTelemetry(
                "battery-1",
                GridNodeTelemetry.NodeType.HOME_BATTERY,
                "zone-7",
                37.0,
                -122.0,
                1.0,
                50.0,
                60.0,
                Instant.now());
    }
}
