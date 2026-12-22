import { memo } from 'react';
import { Circle, CircleMarker, MapContainer, TileLayer } from 'react-leaflet';

const zoneStyles = {
  'Zone-North': { color: '#4cc9f0', center: [37.791, -122.436], radius: 1500 },
  'Zone-Central': { color: '#a78bfa', center: [37.770, -122.419], radius: 1400 },
  'Zone-South': { color: '#f59e0b', center: [37.749, -122.419], radius: 1600 },
};

const markerStyles = {
  IDLE: { color: '#d3dae0', fillColor: '#8795a1' },
  CHARGING: { color: '#c4f6df', fillColor: '#59d9a1' },
  DISCHARGING: { color: '#ffe1b2', fillColor: '#f5ad4e' },
  FAULT: { color: '#ffd1d5', fillColor: '#f45b69' },
};

function NodeMarker({ node, onSelect, stormActive }) {
  const markerStyle = markerStyles[node.status] ?? markerStyles.IDLE;
  return (
    <CircleMarker
      center={[node.latitude, node.longitude]}
      radius={8}
      pathOptions={{
        ...markerStyle,
        fillOpacity: 0.95,
        weight: 2,
        className: `node-marker${node.status === 'DISCHARGING' && stormActive ? ' node-marker--storm' : ''}`,
      }}
      eventHandlers={{ click: () => onSelect(node) }}
    >
    </CircleMarker>
  );
}

function areNodeMarkerPropsEqual(previous, next) {
  const previousNode = previous.node;
  const nextNode = next.node;
  return previousNode.nodeId === nextNode.nodeId
    && previousNode.latitude === nextNode.latitude
    && previousNode.longitude === nextNode.longitude
    && previousNode.nodeType === nextNode.nodeType
    && previousNode.zoneId === nextNode.zoneId
    && previousNode.status === nextNode.status
    && previousNode.outputKw === nextNode.outputKw
    && previousNode.batterySoC === nextNode.batterySoC
    && previousNode.gridLoadPercent === nextNode.gridLoadPercent
    && previous.onSelect === next.onSelect
    && previous.stormActive === next.stormActive;
}

const MemoizedNodeMarker = memo(NodeMarker, areNodeMarkerPropsEqual);

function HeatmapCircles({ nodes, mode }) {
  if (mode === 'OFF') return null;
  const isGeneration = mode === 'GENERATION';

  return nodes.map((node) => {
    const intensity = isGeneration
      ? Math.min(Number(node.outputKw || 0) / 10, 1)
      : Math.min(Number(node.gridLoadPercent || 0) / 100, 1);
    const radius = 120 + intensity * 220;
    const color = isGeneration ? '#34d399' : '#f59e0b';

    return [1, 0.68, 0.36].map((scale, index) => (
      <Circle
        key={`heatmap-${mode}-${node.nodeId}-${scale}`}
        center={[node.latitude, node.longitude]}
        radius={radius * scale}
        pathOptions={{
          color,
          fillColor: color,
          fillOpacity: [0.025, 0.045, 0.075][index] * intensity,
          opacity: 0,
          weight: 0,
          interactive: false,
        }}
      />
    ));
  });
}

export default function GridMap({ nodes, onSelectNode, heatmapMode, stormActive }) {
  return (
    <MapContainer
      className="grid-map"
      center={[37.7705, -122.4194]}
      zoom={13}
      minZoom={11}
      maxZoom={18}
      scrollWheelZoom
    >
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> &copy; <a href="https://carto.com/attributions">CARTO</a>'
        url="https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png"
      />
      {Object.entries(zoneStyles).map(([zoneId, zone]) => (
        <Circle
          key={zoneId}
          center={zone.center}
          radius={zone.radius}
          pathOptions={{
            color: zone.color,
            fillColor: zone.color,
            fillOpacity: 0.045,
            weight: 1,
            dashArray: '5 7',
          }}
        />
      ))}
      <HeatmapCircles nodes={nodes} mode={heatmapMode} />
      {nodes.map((node) => (
        <MemoizedNodeMarker key={node.nodeId} node={node} onSelect={onSelectNode} stormActive={stormActive} />
      ))}
    </MapContainer>
  );
}
