import { useMemo, useState } from 'react';
import BenchmarkModal from './components/BenchmarkModal.jsx';
import EventLogPanel from './components/EventLogPanel.jsx';
import GridMap from './components/GridMap.jsx';
import { MOCK_CITY_GRID } from './data/mockCityGrid.js';
import { useGridWebSocket } from './hooks/useGridWebSocket.js';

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
  const { nodes: liveNodes, metrics, connectionStatus, transitions } = useGridWebSocket();
  const nodes = liveNodes.length > 0 ? liveNodes.map(normalizeNode) : MOCK_CITY_GRID;
  const [controlMessage, setControlMessage] = useState('');
  const [isControlling, setIsControlling] = useState(false);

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
  const registeredNodeCount = metrics?.registeredNodes ?? nodes.length;
  const generation = metrics?.totalSolarGenerationKw ?? summary.generation;
  const gridLoad = metrics?.averageGridLoadPercent ?? summary.gridLoad;

  async function sendControl(path, label) {
    setIsControlling(true);
    setControlMessage('');
    try {
      const response = await fetch(path, { method: 'POST' });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || `Request failed with HTTP ${response.status}`);
      setControlMessage(body.message || `${label} command accepted.`);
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
            <span className={`live-indicator__dot live-indicator__dot--${connectionStatus.toLowerCase()}`} />
            {connectionStatus === 'CONNECTED' ? 'LIVE TELEMETRY' : connectionStatus}
          </div>
          <time className="clock" dateTime={new Date().toISOString()}>
            {new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}
          </time>
        </div>
      </header>

      <section className="dashboard-bar" aria-label="Grid telemetry summary">
        <Metric label="TOTAL NODES" value={registeredNodeCount.toLocaleString()} suffix="nodes" />
        <Metric label="ACTIVE SOLAR GENERATION" value={Number(generation).toFixed(1)} suffix="kW" accent />
        <Metric label="GRID LOAD" value={Number(gridLoad).toFixed(0)} suffix="%" />
        <div className="simulator-controls">
          <span className="metric__label">SIMULATOR CONTROLS</span>
          <div className="simulator-controls__buttons">
            <button type="button" onClick={() => sendControl('/api/simulator/start?nodes=10000', 'Simulator')} disabled={isControlling}>
              <span className="button-icon">▶</span> START SIMULATOR
            </button>
            <button className="button--storm" type="button" onClick={() => sendControl('/api/simulator/storm', 'Storm')} disabled={isControlling}>
              <span className="button-icon">⚡</span> TRIGGER STORM
            </button>
            <BenchmarkModal />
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
            <span><i className="legend-dot legend-dot--idle" /> Idle</span>
            <span><i className="legend-dot legend-dot--charging" /> Charging</span>
            <span><i className="legend-dot legend-dot--discharging" /> Discharging</span>
            <span><i className="legend-dot legend-dot--fault" /> Fault</span>
          </div>
          <EventLogPanel transitions={transitions} nodes={nodes} />
        </div>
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
          <span className="refresh-label">
            {transitions.length ? `${transitions.length} RECENT TRANSITIONS · ` : ''}LIVE STREAM · 1 SEC
          </span>
        </footer>
      </section>
    </main>
  );
}
