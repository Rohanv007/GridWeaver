package com.gridweaver.kafka;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.LongAdder;

@Component
public class KafkaPipelineMetrics {

    private final LongAdder messagesPublished = new LongAdder();
    private final LongAdder messagesConsumed = new LongAdder();
    private final BrokerMode brokerMode;
    private final String topic;
    private volatile Instant lastPublishTimestamp;

    public KafkaPipelineMetrics(
            @Value("${gridweaver.kafka.enabled:false}") boolean kafkaEnabled,
            @Value("${gridweaver.kafka.topic:grid-telemetry}") String topic) {
        this.brokerMode = kafkaEnabled ? BrokerMode.KAFKA_ENABLED : BrokerMode.DIRECT_IN_MEMORY;
        this.topic = topic;
    }

    public void recordPublished() {
        messagesPublished.increment();
        lastPublishTimestamp = Instant.now();
    }

    public void recordConsumed() {
        messagesConsumed.increment();
    }

    public Snapshot snapshot() {
        long published = messagesPublished.sum();
        long consumed = messagesConsumed.sum();
        return new Snapshot(
                brokerMode,
                topic,
                published,
                consumed,
                published - consumed,
                lastPublishTimestamp);
    }

    public enum BrokerMode {
        KAFKA_ENABLED,
        DIRECT_IN_MEMORY
    }

    public record Snapshot(
            BrokerMode brokerMode,
            String topic,
            long messagesPublished,
            long messagesConsumed,
            long consumerLag,
            Instant lastPublishTimestamp) {
    }
}
