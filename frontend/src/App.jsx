import { useCallback, useEffect, useMemo, useState } from 'react';
import GridMap from './components/GridMap.jsx';
import { MOCK_CITY_GRID } from './data/mockCityGrid.js';

function statusFromTelemetry(node) {
  if (node.status) return node.status;
  if (node.nodeType === 'SOLAR_PANEL') return Number(node.outputKw) < 0.5 ? 'FAULT' : 'IDLE';
  if (Number(node.batterySoC) < 30) return 'DISCHARGING';
  return 'CHARGING';
}

function normalizeNode(node) {
  return { ...node, status: statusFromTelemetry(node) };
}

function Metric({ label, value, suffix, accent }) {
  return (
    <div className={`metric${accent ? ' metric--accent' : ''}`}>
      <span className="metric__label">{label}</span>
      <div className="metric__value">{value}<small>{suffix}</small></div>
    </div>
  );
}

export default function App() {
  const [nodes, setNodes] = useState(MOCK_CITY_GRID);
  const [source, setSource] = useState('demo');
  const [apiError, setApiError] = useState('');
  const [controlMessage, setControlMessage] = useState('');
  const [isControlling, setIsControlling] = useState(false);

  const refreshNodes = useCallback(async (isMounted) => {
    try {
      const response = await fetch('/api/nodes');
      if (!response.ok) throw new Error(`Node API returned HTTP ${response.status}`);
      const data = await response.json();
      if (!Array.isArray(data)) throw new Error('Node API response was not a list');
      if (!isMounted()) return;
      if (data.length === 0) {
        setNodes(MOCK_CITY_GRID);
        setSource('demo');
        setApiError('No live nodes yet; showing the city demo grid.');
        return;
      }
      setNodes(data.map(normalizeNode));
      setSource('live');
      setApiError('');
    } catch (error) {
      if (!isMounted()) return;
      setNodes(MOCK_CITY_GRID);
      setSource('demo');
      setApiError(`${error.message}; showing the city demo grid.`);
    }
  }, []);

  useEffect(() => {
    let active = true;
    const isMounted = () => active;
    refreshNodes(isMounted);
    const intervalId = window.setInterval(() => refreshNodes(isMounted), 3000);
    return () => {
      active = false;
      window.clearInterval(intervalId);
    };
  }, [refreshNodes]);

  const summary = useMemo(() => {
    const solarNodes = nodes.filter((node) => node.nodeType === 'SOLAR_PANEL');
    const totalGeneration = solarNodes.reduce((total, node) => total + Number(node.outputKw || 0), 0);
    const averageLoad = nodes.length
      ? nodes.reduce((total, node) => total + Number(node.gridLoadPercent || 0), 0) / nodes.length
      : 0;
    return {
      generation: totalGeneration.toFixed(1),
      gridLoad: averageLoad.toFixed(0),
    };
  }, [nodes]);

  async function sendControl(path, label) {
    setIsControlling(true);
    setControlMessage('');
    try {
      const response = await fetch(path, { method: 'POST' });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || `Request failed with HTTP ${response.status}`);
      setControlMessage(body.message || `${label} command accepted.`);
      await refreshNodes(() => true);
    } catch (error) {
      setControlMessage(error.message);
    } finally {
      setIsControlling(false);
    }
  }

  return (
    <main className="command-center">
      <header className="topbar">
        <div className="brand">
          <div className="brand__mark" aria-hidden="true"><span /><span /><span /></div>
          <div>
            <div className="brand__name">GRIDWEAVER</div>
            <div className="brand__subtitle">VIRTUAL THREAD MICROGRID ENGINE</div>
          </div>
        </div>
        <div className="topbar__right">
          <div className="live-indicator">
            <span className={`live-indicator__dot live-indicator__dot--${source}`} />
            {source === 'live' ? 'LIVE TELEMETRY' : 'DEMO DATA'}
          </div>
          <time className="clock" dateTime={new Date().toISOString()}>
            {new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}
          </time>
        </div>
      </header>

      <section className="dashboard-bar" aria-label="Grid telemetry summary">
        <Metric label="TOTAL NODES" value={nodes.length.toLocaleString()} suffix="nodes" />
        <Metric label="ACTIVE SOLAR GENERATION" value={summary.generation} suffix="kW" accent />
        <Metric label="GRID LOAD" value={summary.gridLoad} suffix="%" />
        <div className="simulator-controls">
          <span className="metric__label">SIMULATOR CONTROLS</span>
          <div className="simulator-controls__buttons">
            <button type="button" onClick={() => sendControl('/api/simulator/start?nodes=10000', 'Simulator')} disabled={isControlling}>
              <span className="button-icon">▶</span> START SIMULATOR
            </button>
            <button className="button--storm" type="button" onClick={() => sendControl('/api/simulator/storm', 'Storm')} disabled={isControlling}>
              <span className="button-icon">⚡</span> TRIGGER STORM
            </button>
          </div>
          {controlMessage && <span className="control-message" role="status">{controlMessage}</span>}
        </div>
      </section>

      <section className="map-section" aria-label="City microgrid map">
        <div className="map-heading">
          <div>
            <span className="map-heading__eyebrow">DISTRIBUTION NETWORK / SAN FRANCISCO</span>
            <h1>City Microgrid</h1>
          </div>
          <div className="map-legend">
            <span><i className="legend-dot legend-dot--solar" /> Solar panel</span>
            <span><i className="legend-dot legend-dot--battery" /> Home battery</span>
          </div>
        </div>
        {apiError && <div className="api-notice" role="status">{apiError}</div>}
        <div className="map-frame">
          <GridMap nodes={nodes} />
          <div className="map-coordinates">37.7705° N&nbsp; / &nbsp;122.4194° W</div>
          <div className="map-scale">CITY GRID&nbsp; • &nbsp;3 ZONES</div>
        </div>
        <footer className="map-footer">
          <span>ZONE COVERAGE</span>
          <div className="zone-pills">
            <span><i className="zone-dot zone-dot--north" /> Zone-North</span>
            <span><i className="zone-dot zone-dot--central" /> Zone-Central</span>
            <span><i className="zone-dot zone-dot--south" /> Zone-South</span>
          </div>
          <span className="refresh-label">AUTO-REFRESH · 3 SEC</span>
        </footer>
      </section>
    </main>
  );
}
