function nodeTypeLabel(node) {
  return node.nodeType === 'SOLAR_PANEL' ? 'Solar panel' : 'Home battery';
}

function nodeSummary(node, stormActive) {
  if (node.status === 'FAULT') {
    return `Needs attention: output is unusually low in ${node.zoneId}.`;
  }
  if (node.status === 'DISCHARGING') {
    return stormActive
      ? `Discharging to offset storm drop in ${node.zoneId}.`
      : `Discharging to support grid demand in ${node.zoneId}.`;
  }
  if (node.status === 'CHARGING') {
    return `Charging to store surplus energy in ${node.zoneId}.`;
  }
  return node.nodeType === 'SOLAR_PANEL'
    ? `Standing by while solar output is stable in ${node.zoneId}.`
    : `On standby and ready to support ${node.zoneId}.`;
}

export default function NodeDetailCard({ node, stormActive, onClose }) {
  if (!node) return null;

  const charge = Math.max(0, Math.min(100, Number(node.batterySoC) || 0));
  const statusClass = String(node.status || 'IDLE').toLowerCase();

  return (
    <aside className="node-inspector" aria-label={`Details for ${node.nodeId}`}>
      <header className="node-inspector__header">
        <div className="node-inspector__type-icon" aria-hidden="true">
          {node.nodeType === 'SOLAR_PANEL' ? '☼' : '⌂'}
        </div>
        <div className="node-inspector__title">
          <span>{nodeTypeLabel(node)}</span>
          <h2>{node.nodeId}</h2>
        </div>
        <button type="button" className="node-inspector__close" aria-label="Close node details" onClick={onClose}>
          ×
        </button>
      </header>

      <div className="node-inspector__meta">
        <span>{node.zoneId}</span>
        <span className={`state-badge state-badge--${statusClass}`}>{node.status}</span>
      </div>

      <div className="node-inspector__charge">
        <div className="node-inspector__metric-heading">
          <span>Battery charge · SoC</span>
          <strong>{charge.toFixed(0)}%</strong>
        </div>
        <div className="charge-bar" role="progressbar" aria-label="Battery charge" aria-valuemin="0" aria-valuemax="100" aria-valuenow={charge}>
          <span style={{ width: `${charge}%` }} />
        </div>
      </div>

      <div className="node-inspector__output">
        <span>Current output</span>
        <strong>{Number(node.outputKw || 0).toFixed(1)} <small>kW</small></strong>
      </div>

      <p className="node-inspector__summary">{nodeSummary(node, stormActive)}</p>
    </aside>
  );
}
