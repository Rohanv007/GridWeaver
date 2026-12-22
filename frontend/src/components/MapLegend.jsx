const zones = ['Zone-North', 'Zone-Central', 'Zone-South'];

export default function MapLegend({
  nodeType,
  onNodeTypeChange,
  zone,
  onZoneChange,
  heatmapMode,
  onHeatmapModeChange,
}) {
  const allNodesSelected = nodeType === 'ALL' && zone === 'ALL';

  return (
    <aside className="map-legend-card" aria-label="Map legend and filters">
      <div className="map-legend-card__heading">
        <div>
          <strong>Map guide</strong>
          <span>Filter the network at a glance</span>
        </div>
        <span className="map-legend-card__live-dot" aria-hidden="true" />
      </div>

      <div className="map-legend-card__states" aria-label="Node status legend">
        <span><i className="legend-dot legend-dot--charging" />Charging <small>Green · Absorbing surplus solar</small></span>
        <span><i className="legend-dot legend-dot--discharging" />Discharging <small>Amber · Stabilizing grid load</small></span>
        <span><i className="legend-dot legend-dot--idle" />Idle <small>Slate · Standby</small></span>
        <span><i className="legend-dot legend-dot--fault" />Fault <small>Red · Needs attention</small></span>
      </div>
      <p className="map-legend-card__shape-note">Each dot is one node; dashed circles outline the three service zones.</p>

      <div className="map-legend-card__group">
        <span className="map-legend-card__label">Show nodes</span>
        <div className="filter-chips" role="group" aria-label="Filter by node type">
          <button type="button" className={allNodesSelected ? 'is-selected' : ''} aria-pressed={allNodesSelected} onClick={() => onNodeTypeChange('ALL', true)}>
            All Nodes
          </button>
          <button type="button" className={nodeType === 'SOLAR_PANEL' ? 'is-selected' : ''} aria-pressed={nodeType === 'SOLAR_PANEL'} onClick={() => onNodeTypeChange('SOLAR_PANEL')}>
            Solar Panels
          </button>
          <button type="button" className={nodeType === 'HOME_BATTERY' ? 'is-selected' : ''} aria-pressed={nodeType === 'HOME_BATTERY'} onClick={() => onNodeTypeChange('HOME_BATTERY')}>
            Home Batteries
          </button>
        </div>
      </div>

      <div className="map-legend-card__group">
        <span className="map-legend-card__label">Zone</span>
        <div className="filter-chips filter-chips--zones" role="group" aria-label="Filter by zone">
          {zones.map((zoneId) => (
            <button
              type="button"
              className={zone === zoneId ? 'is-selected' : ''}
              aria-pressed={zone === zoneId}
              key={zoneId}
              onClick={() => onZoneChange(zone === zoneId ? 'ALL' : zoneId)}
            >
              {zoneId}
            </button>
          ))}
        </div>
      </div>

      <div className="map-legend-card__group">
        <span className="map-legend-card__label">Energy heatmap</span>
        <div className="filter-chips" role="group" aria-label="Energy heatmap">
          <button type="button" className={heatmapMode === 'OFF' ? 'is-selected' : ''} aria-pressed={heatmapMode === 'OFF'} onClick={() => onHeatmapModeChange('OFF')}>
            Off
          </button>
          <button type="button" className={heatmapMode === 'GENERATION' ? 'is-selected' : ''} aria-pressed={heatmapMode === 'GENERATION'} onClick={() => onHeatmapModeChange('GENERATION')}>
            Generation
          </button>
          <button type="button" className={heatmapMode === 'CONSUMPTION' ? 'is-selected' : ''} aria-pressed={heatmapMode === 'CONSUMPTION'} onClick={() => onHeatmapModeChange('CONSUMPTION')}>
            Consumption
          </button>
        </div>
      </div>
    </aside>
  );
}
