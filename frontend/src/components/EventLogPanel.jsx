import { useEffect, useMemo, useState } from 'react';

const STATE_FILTERS = ['ALL', 'CHARGING', 'DISCHARGING', 'IDLE', 'FAULT'];
const ZONE_FILTERS = ['Zone-North', 'Zone-Central', 'Zone-South'];

function formatRelativeTimestamp(value) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return 'Unknown time';

  const seconds = Math.round((date.getTime() - Date.now()) / 1000);
  const absoluteSeconds = Math.abs(seconds);
  const [amount, unit] = absoluteSeconds < 60
    ? [seconds, 'second']
    : absoluteSeconds < 3600
      ? [Math.round(seconds / 60), 'minute']
      : absoluteSeconds < 86400
        ? [Math.round(seconds / 3600), 'hour']
        : [Math.round(seconds / 86400), 'day'];
  return new Intl.RelativeTimeFormat(undefined, { numeric: 'auto' }).format(amount, unit);
}

function filteredByActiveFilters(transitions, nodesById, state, zone, query) {
  const normalizedQuery = query.trim().toLowerCase();
  return transitions.filter((transition) => (
    (state === 'ALL' || transition.toState === state)
    && (zone === 'ALL' || nodesById.get(transition.nodeId)?.zoneId === zone)
    && (!normalizedQuery || transition.nodeId.toLowerCase().includes(normalizedQuery))
  ));
}

function exportCsv(transitions, nodesById) {
  const escapeCell = (value) => {
    const text = String(value ?? '');
    return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
  };
  const rows = [
    ['nodeId', 'zone', 'fromState', 'toState', 'event', 'occurredAt'],
    ...transitions.map((transition) => [
      transition.nodeId,
      nodesById.get(transition.nodeId)?.zoneId ?? '',
      transition.fromState,
      transition.toState,
      transition.event,
      transition.occurredAt,
    ]),
  ];
  return rows.map((row) => row.map(escapeCell).join(',')).join('\r\n');
}

function download(blob, filename) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export default function EventLogPanel({ transitions, nodes, isDemo, onFocusNode }) {
  const [isOpen, setIsOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [stateFilter, setStateFilter] = useState('ALL');
  const [zoneFilter, setZoneFilter] = useState('ALL');
  const [queriedTransitions, setQueriedTransitions] = useState([]);
  const [isLoading, setIsLoading] = useState(false);
  const [isExporting, setIsExporting] = useState(false);
  const [requestError, setRequestError] = useState('');
  const [exportMessage, setExportMessage] = useState('');
  const nodesById = useMemo(
    () => new Map(nodes.map((node) => [node.nodeId, node])),
    [nodes],
  );

  useEffect(() => {
    if (!isOpen || isDemo) return undefined;

    const controller = new AbortController();
    let timeout;
    const loadTransitions = async () => {
      const params = new URLSearchParams({ limit: '1000' });
      if (stateFilter !== 'ALL') params.set('state', stateFilter);
      if (zoneFilter !== 'ALL') params.set('zone', zoneFilter);
      if (search.trim()) params.set('q', search.trim());
      try {
        const response = await fetch(`/api/transitions?${params}`, {
          cache: 'no-store',
          signal: controller.signal,
        });
        if (!response.ok) throw new Error(`Audit query failed with HTTP ${response.status}`);
        const result = await response.json();
        if (!Array.isArray(result)) throw new Error('Audit query returned an invalid response');
        setQueriedTransitions(result);
        setRequestError('');
      } catch (error) {
        if (error.name !== 'AbortError') {
          setQueriedTransitions([]);
          setRequestError(error.message);
        }
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
          timeout = window.setTimeout(loadTransitions, 2000);
        }
      }
    };

    setIsLoading(true);
    timeout = window.setTimeout(loadTransitions, 250);
    return () => {
      controller.abort();
      window.clearTimeout(timeout);
    };
  }, [isOpen, isDemo, stateFilter, zoneFilter, search]);

  const sourceTransitions = isDemo ? transitions : queriedTransitions;
  const visibleTransitions = useMemo(
    () => filteredByActiveFilters(sourceTransitions, nodesById, stateFilter, zoneFilter, search),
    [sourceTransitions, nodesById, stateFilter, zoneFilter, search],
  );

  async function handleExport() {
    setIsExporting(true);
    setExportMessage('');
    try {
      if (isDemo) {
        const csv = exportCsv(visibleTransitions, nodesById);
        download(new Blob([csv], { type: 'text/csv;charset=utf-8' }), 'gridweaver-audit-log.csv');
      } else {
        const params = new URLSearchParams({ format: 'csv', limit: '10000' });
        if (stateFilter !== 'ALL') params.set('state', stateFilter);
        if (zoneFilter !== 'ALL') params.set('zone', zoneFilter);
        if (search.trim()) params.set('q', search.trim());
        const response = await fetch(`/api/transitions/export?${params}`);
        if (!response.ok) throw new Error(`Audit export failed with HTTP ${response.status}`);
        download(await response.blob(), 'gridweaver-audit-log.csv');
      }
      setExportMessage('Audit log exported.');
    } catch (error) {
      setExportMessage(error.message);
    } finally {
      setIsExporting(false);
    }
  }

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
            <span className="event-log__eyebrow">LIVE STREAM · AUDIT</span>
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

        <div className="event-log__filters">
          <label className="event-log__search">
            <span className="event-log__sr-only">Search by nodeId</span>
            <input
              type="search"
              placeholder="Search by nodeId..."
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
          </label>
          <div className="event-log__state-filters" aria-label="Filter by target state">
            {STATE_FILTERS.map((state) => (
              <button
                className={stateFilter === state ? 'is-active' : ''}
                key={state}
                type="button"
                aria-pressed={stateFilter === state}
                onClick={() => setStateFilter(state)}
              >
                {state}
              </button>
            ))}
          </div>
          <div className="event-log__filter-actions">
            <label>
              <span className="event-log__sr-only">Filter by zone</span>
              <select value={zoneFilter} onChange={(event) => setZoneFilter(event.target.value)}>
                <option value="ALL">All Zones</option>
                {ZONE_FILTERS.map((zone) => <option key={zone} value={zone}>{zone}</option>)}
              </select>
            </label>
            <button
              className="event-log__export"
              type="button"
              disabled={isExporting}
              onClick={handleExport}
            >
              {isExporting ? 'Exporting…' : 'Export CSV'}
            </button>
          </div>
          <div className="event-log__count-row">
            <span>{visibleTransitions.length} {visibleTransitions.length === 1 ? 'transition' : 'transitions'}</span>
            {isLoading && <span>Refreshing…</span>}
          </div>
          {(requestError || exportMessage) && (
            <p className={requestError ? 'event-log__error' : 'event-log__status'} role="status">
              {requestError || exportMessage}
            </p>
          )}
        </div>

        {visibleTransitions.length ? (
          <ol className="event-log__list">
            {visibleTransitions.map((transition, index) => {
              const occurredAt = new Date(transition.occurredAt);
              return (
                <li
                  className="event-log__item"
                  key={`${transition.nodeId}-${transition.occurredAt}-${index}`}
                >
                  <time dateTime={transition.occurredAt} title={occurredAt.toLocaleString()}>
                    {formatRelativeTimestamp(transition.occurredAt)}
                  </time>
                  <div className="event-log__transition">
                    <button
                      className="event-log__focus"
                      type="button"
                      onClick={() => onFocusNode(transition.nodeId)}
                      title={`Inspect ${transition.nodeId} on the map`}
                    >
                      {transition.nodeId}
                    </button>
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
                    <span>{nodesById.get(transition.nodeId)?.zoneId ?? 'Zone unavailable'}</span>
                  </div>
                </li>
              );
            })}
          </ol>
        ) : (
          <p className="event-log__empty">
            {requestError
              ? 'The audit log could not be loaded. Check the backend connection and try again.'
              : isLoading
                ? 'Loading matching transitions…'
                : 'No events match the active filters. Try another state, zone, or node ID.'}
          </p>
        )}
      </aside>
    </>
  );
}
