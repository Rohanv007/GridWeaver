import { useMemo, useState } from 'react';

function formatTimestamp(value) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? 'Unknown time'
    : date.toLocaleString([], { dateStyle: 'medium', timeStyle: 'medium' });
}

export default function EventLogPanel({ transitions, nodes }) {
  const [isOpen, setIsOpen] = useState(false);
  const zonesByNodeId = useMemo(
    () => new Map(nodes.map((node) => [node.nodeId, node.zoneId])),
    [nodes],
  );

  return (
    <>
      <button
        className="event-log-toggle"
        type="button"
        aria-expanded={isOpen}
        aria-controls="event-log-panel"
        onClick={() => setIsOpen((open) => !open)}
      >
        {isOpen ? 'CLOSE EVENT LOG' : 'STATE TRANSITION LOG'}
        <span className="event-log-toggle__count">{transitions.length}</span>
      </button>
      <aside
        className={`event-log${isOpen ? ' event-log--open' : ''}`}
        id="event-log-panel"
        aria-label="State Transition Event Log"
        aria-hidden={!isOpen}
      >
        <div className="event-log__header">
          <div>
            <span className="event-log__eyebrow">LIVE STREAM</span>
            <h2>State Transition Event Log</h2>
          </div>
          <button
            className="event-log__close"
            type="button"
            aria-label="Close event log"
            onClick={() => setIsOpen(false)}
          >
            ×
          </button>
        </div>
        {transitions.length ? (
          <ol className="event-log__list">
            {transitions.map((transition, index) => (
              <li
                className="event-log__item"
                key={`${transition.nodeId}-${transition.occurredAt}-${index}`}
              >
                <time dateTime={transition.occurredAt}>
                  {formatTimestamp(transition.occurredAt)}
                </time>
                <div className="event-log__transition">
                  <strong>{transition.nodeId}</strong>
                  <span className="state-transition">
                    <span className={`state-badge state-badge--${String(transition.fromState).toLowerCase()}`}>
                      {transition.fromState}
                    </span>
                    <span aria-label="transitions to">→</span>
                    <span className={`state-badge state-badge--${String(transition.toState).toLowerCase()}`}>
                      {transition.toState}
                    </span>
                  </span>
                </div>
                <div className="event-log__details">
                  <span className="event-trigger">{transition.event}</span>
                  <span>{zonesByNodeId.get(transition.nodeId) ?? 'Zone unavailable'}</span>
                </div>
              </li>
            ))}
          </ol>
        ) : (
          <p className="event-log__empty">Waiting for state transitions from the live feed.</p>
        )}
      </aside>
    </>
  );
}
