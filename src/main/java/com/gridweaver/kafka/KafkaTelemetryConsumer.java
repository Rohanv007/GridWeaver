package com.gridweaver.kafka;

import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.store.GridNodeRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "gridweaver.kafka.enabled", havingValue = "true")
public class KafkaTelemetryConsumer {

    private final GridNodeRegistry nodeRegistry;
    private final MicrogridOrchestratorService orchestrator;
    private final KafkaPipelineMetrics pipelineMetrics;

    public KafkaTelemetryConsumer(
            GridNodeRegistry nodeRegistry,
            MicrogridOrchestratorService orchestrator,
            KafkaPipelineMetrics pipelineMetrics) {
        this.nodeRegistry = nodeRegistry;
        this.orchestrator = orchestrator;
        this.pipelineMetrics = pipelineMetrics;
    }

    @KafkaListener(topics = "${gridweaver.kafka.topic}", groupId = "gridweaver-state-engine")
    public void consume(GridNodeTelemetry telemetry) {
        nodeRegistry.record(telemetry);
        orchestrator.processTelemetry(telemetry);
        pipelineMetrics.recordConsumed();
    }
}
