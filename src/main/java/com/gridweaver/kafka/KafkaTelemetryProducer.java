package com.gridweaver.kafka;

import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.store.GridNodeRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaTelemetryProducer {

    private static final Logger log = LoggerFactory.getLogger(KafkaTelemetryProducer.class);

    private final KafkaTemplate<String, GridNodeTelemetry> kafkaTemplate;
    private final GridNodeRegistry nodeRegistry;
    private final MicrogridOrchestratorService orchestrator;
    private final KafkaPipelineMetrics pipelineMetrics;
    private final String topic;
    private final boolean enabled;

    public KafkaTelemetryProducer(
            KafkaTemplate<String, GridNodeTelemetry> kafkaTemplate,
            GridNodeRegistry nodeRegistry,
            MicrogridOrchestratorService orchestrator,
            KafkaPipelineMetrics pipelineMetrics,
            @Value("${gridweaver.kafka.topic:grid-telemetry}") String topic,
            @Value("${gridweaver.kafka.enabled:false}") boolean enabled) {
        this.kafkaTemplate = kafkaTemplate;
        this.nodeRegistry = nodeRegistry;
        this.orchestrator = orchestrator;
        this.pipelineMetrics = pipelineMetrics;
        this.topic = topic;
        this.enabled = enabled;
    }

    public void publish(GridNodeTelemetry telemetry) {
        GridNodeRegistry.validateTelemetry(telemetry);
        if (!enabled) {
            nodeRegistry.record(telemetry);
            orchestrator.processTelemetry(telemetry);
            pipelineMetrics.recordPublished();
            pipelineMetrics.recordConsumed();
            return;
        }

        kafkaTemplate.send(topic, telemetry.zoneId(), telemetry)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to publish telemetry for node {} in zone {}",
                                telemetry.nodeId(), telemetry.zoneId(), exception);
                    } else {
                        pipelineMetrics.recordPublished();
                    }
                });
    }
}
