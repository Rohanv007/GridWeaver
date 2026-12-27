function formatCount(value) {
  return Number.isFinite(Number(value)) ? Number(value).toLocaleString() : '—';
}

export default function PipelineStatusBadge({ status }) {
  const mode = status?.brokerMode;
  const modeLabel = mode === 'KAFKA_ENABLED'
    ? 'Kafka Buffered'
    : mode === 'DIRECT_IN_MEMORY' ? 'Direct Memory' : 'Pipeline Connecting';
  const tone = mode === 'KAFKA_ENABLED'
    ? 'kafka'
    : mode === 'DIRECT_IN_MEMORY' ? 'direct' : 'pending';

  return (
    <div
      className={`pipeline-status pipeline-status--${tone}`}
      aria-label={`Pipeline ${modeLabel}; ${formatCount(status?.messagesPublished)} published, ${formatCount(status?.messagesConsumed)} consumed, ${formatCount(status?.consumerLag)} consumer lag`}
      title={status?.topic ? `Kafka topic: ${status.topic}` : 'Waiting for pipeline telemetry'}
    >
      <span className="pipeline-status__mode">
        <i aria-hidden="true" />
        {modeLabel}
      </span>
      <span className="pipeline-status__counts">
        <span><b>{formatCount(status?.messagesPublished)}</b> pub</span>
        <span><b>{formatCount(status?.messagesConsumed)}</b> con</span>
        <span><b>{formatCount(status?.consumerLag)}</b> lag</span>
      </span>
    </div>
  );
}
