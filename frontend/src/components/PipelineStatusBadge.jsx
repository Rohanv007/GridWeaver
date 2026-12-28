function formatCount(value) {
  return Number.isFinite(Number(value)) ? Number(value).toLocaleString() : '—';
}

export default function PipelineStatusBadge({ kafkaStatus }) {
  const mode = kafkaStatus?.brokerMode;
  const modeLabel = mode === 'KAFKA_ENABLED'
    ? 'Kafka Buffered'
    : mode === 'DIRECT_IN_MEMORY' ? 'Direct Memory' : 'Pipeline Connecting';
  const tone = mode === 'KAFKA_ENABLED'
    ? 'kafka'
    : mode === 'DIRECT_IN_MEMORY' ? 'direct' : 'pending';

  return (
    <div
      className={`pipeline-status pipeline-status--${tone}`}
      aria-label={`Pipeline ${modeLabel}; ${formatCount(kafkaStatus?.messagesPublished)} published, ${formatCount(kafkaStatus?.messagesConsumed)} consumed, ${formatCount(kafkaStatus?.consumerLag)} consumer lag`}
      title={kafkaStatus?.topic ? `Kafka topic: ${kafkaStatus.topic}` : 'Waiting for pipeline telemetry'}
    >
      <span className="pipeline-status__mode">
        <i aria-hidden="true" />
        {modeLabel}
      </span>
      <span className="pipeline-status__counts">
        <span><b>{formatCount(kafkaStatus?.messagesPublished)}</b> pub</span>
        <span><b>{formatCount(kafkaStatus?.messagesConsumed)}</b> con</span>
        <span><b>{formatCount(kafkaStatus?.consumerLag)}</b> lag</span>
      </span>
    </div>
  );
}
