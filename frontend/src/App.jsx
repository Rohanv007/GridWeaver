import { useCallback, useMemo, useState } from 'react';
import BenchmarkModal from './components/BenchmarkModal.jsx';
import EventLogPanel from './components/EventLogPanel.jsx';
import GridMap from './components/GridMap.jsx';
import MapLegend from './components/MapLegend.jsx';
import NodeDetailCard from './components/NodeDetailCard.jsx';
import PipelineStatusBadge from './components/PipelineStatusBadge.jsx';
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

function Metric({ icon, label, value, suffix, tone, progress }) {
  return (
    <div className={`kpi-card${tone ? ` kpi-card--${tone}` : ''}`}>
      <div className="kpi-card__top">
        <span className="kpi-card__icon" aria-hidden="true">{icon}</span>
        <span className="metric__label">{label}</span>
      </div>
      <div className="kpi-card__value">{value}<small>{suffix}</small></div>
      {progress !== undefined && (
        <div className="kpi-card__progress" role="progressbar" aria-label="Grid load" aria-valuemin="0" aria-valuemax="100" aria-valuenow={progress}>
          <span style={{ width: `${Math.min(100, Math.max(0, progress))}%` }} />
        </div>
      )}
    </div>
  );
}

export default function App() {
  const {
    nodes: liveNodes,
    metrics,
    connectionStatus,
    transitions,
    kafkaStatus,
  } = useGridWebSocket();
  const isDemo = liveNodes.length === 0;
  const [demoGridReset, setDemoGridReset] = useState(false);
  const nodes = useMemo(() => {
    if (!isDemo) return liveNodes.map(normalizeNode);
    if (!demoGridReset) return MOCK_CITY_GRID;
    return MOCK_CITY_GRID.map((node) => ({
      ...node,
      outputKw: node.nodeType === 'SOLAR_PANEL' ? Math.max(4, Number(node.outputKw)) : node.outputKw,
      gridLoadPercent: 40,
      status: 'IDLE',
    }));
  }, [demoGridReset, isDemo, liveNodes]);
  const [controlMessage, setControlMessage] = useState('');
  const [isControlling, setIsControlling] = useState(false);
  const [nodeTypeFilter, setNodeTypeFilter] = useState('ALL');
  const [zoneFilter, setZoneFilter] = useState('ALL');
  const [heatmapMode, setHeatmapMode] = useState('OFF');
  const [selectedNodeId, setSelectedNodeId] = useState(null);
  const selectNode = useCallback((node) => setSelectedNodeId(node.nodeId), []);
  const focusNode = useCallback((nodeId) => {
    const node = nodes.find((item) => item.nodeId === nodeId);
    if (!node) return;
    setNodeTypeFilter('ALL');
    setZoneFilter(node.zoneId ?? 'ALL');
    setSelectedNodeId(nodeId);
  }, [nodes]);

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
  const filteredNodes = useMemo(
    () => nodes.filter((node) => (
      (nodeTypeFilter === 'ALL' || node.nodeType === nodeTypeFilter)
      && (zoneFilter === 'ALL' || node.zoneId === zoneFilter)
    )),
    [nodes, nodeTypeFilter, zoneFilter],
  );
  const selectedNode = nodes.find((node) => node.nodeId === selectedNodeId) ?? null;
  const registeredNodeCount = isDemo ? nodes.length : metrics?.registeredNodes ?? nodes.length;
  const generation = isDemo ? summary.generation : metrics?.totalSolarGenerationKw ?? summary.generation;
  const gridLoad = Number(isDemo ? summary.gridLoad : metrics?.averageGridLoadPercent ?? summary.gridLoad);
  const gridStatus = gridLoad > 80
    ? 'STORM RESPONSE ACTIVE'
    : gridLoad >= 65 ? 'ELEVATED LOAD' : 'HEALTHY';
  const heapMemory = !isDemo && Number.isFinite(Number(metrics?.heapMemoryUsageMb))
    ? Number(metrics.heapMemoryUsageMb).toFixed(0)
    : '—';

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

  async function resetGrid() {
    setIsControlling(true);
    setControlMessage('');
    try {
      const response = await fetch('/api/simulator/reset', { method: 'POST' });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || `Request failed with HTTP ${response.status}`);
      if (isDemo) setDemoGridReset(true);
      setControlMessage(body.message || 'Grid reset command accepted.');
    } catch (error) {
      if (isDemo) {
        setDemoGridReset(true);
        setControlMessage('Demo grid reset locally; load normalized below 45%. Start the backend for live control.');
      } else {
        setControlMessage(error.message);
      }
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
          <PipelineStatusBadge kafkaStatus={metrics?.kafkaStatus || kafkaStatus} />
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
        <div className="kpi-grid">
          <Metric icon="⌂" label="ACTIVE CONNECTIONS" value={registeredNodeCount.toLocaleString()} suffix="nodes" tone="blue" />
          <Metric icon="☼" label="SOLAR OUTPUT" value={Number(generation).toFixed(1)} suffix="kW" tone="green" />
          <Metric icon="↗" label="GRID LOAD" value={gridLoad.toFixed(0)} suffix="%" tone={gridLoad > 80 ? 'red' : gridLoad >= 65 ? 'amber' : 'green'} progress={gridLoad} />
          <Metric icon="▤" label="JVM RAM" value={heapMemory} suffix={heapMemory === '—' ? '' : 'MB'} tone="purple" />
        </div>
        <div className="simulator-controls">
          <div className="simulator-controls__heading">
            <span className="metric__label">GRID CONTROLS</span>
            <span className={`grid-status-pill grid-status-pill--${gridStatus.toLowerCase().replaceAll(' ', '-')}`}>
              <i aria-hidden="true" />{gridStatus}
            </span>
          </div>
          <div className="simulator-controls__buttons">
            <button className="button--start" type="button" onClick={() => sendControl('/api/simulator/start?nodes=10000', 'Simulator')} disabled={isControlling}>
              <span className="button-icon">▶</span> Start 10k Simulation
            </button>
            <button className="button--storm" type="button" onClick={() => sendControl('/api/simulator/storm', 'Storm')} disabled={isControlling}>
              <span className="button-icon">⚡</span> Simulate Storm Drop
            </button>
            <button className="button--reset" type="button" onClick={resetGrid} disabled={isControlling}>
              <span className="button-icon">↺</span> Reset Grid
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
          <div className="map-heading__summary">
            {isDemo && (
              <span className="demo-indicator">
                <i aria-hidden="true" />DEMO DATA — Start backend for live stream
              </span>
            )}
            <span className="map-node-count">{filteredNodes.length.toLocaleString()} nodes shown</span>
          </div>
          <EventLogPanel
            transitions={transitions}
            nodes={nodes}
            isDemo={isDemo}
            onFocusNode={focusNode}
          />
        </div>
        <div className="map-frame">
          <GridMap
            nodes={filteredNodes}
            onSelectNode={selectNode}
            heatmapMode={heatmapMode}
            stormActive={gridLoad > 80}
          />
          <MapLegend
            nodeType={nodeTypeFilter}
            onNodeTypeChange={(value, clearZone = false) => {
              setNodeTypeFilter(value);
              if (clearZone) setZoneFilter('ALL');
            }}
            zone={zoneFilter}
            onZoneChange={setZoneFilter}
            heatmapMode={heatmapMode}
            onHeatmapModeChange={setHeatmapMode}
          />
          <NodeDetailCard
            node={selectedNode}
            stormActive={gridLoad > 80}
            onClose={() => setSelectedNodeId(null)}
          />
          {filteredNodes.length === 0 && (
            <div className="map-empty-state">No nodes match these filters. Choose a different filter to continue.</div>
          )}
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
