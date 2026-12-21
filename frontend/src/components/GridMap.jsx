import { memo } from 'react';
import { Circle, CircleMarker, MapContainer, Popup, TileLayer } from 'react-leaflet';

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

function formatNodeType(nodeType) {
  return nodeType === 'SOLAR_PANEL' ? 'Solar panel' : 'Home battery';
}

function NodeMarker({ node }) {
  const markerStyle = markerStyles[node.status] ?? markerStyles.IDLE;
  return (
    <CircleMarker
      center={[node.latitude, node.longitude]}
      radius={8}
      pathOptions={{
        ...markerStyle,
        fillOpacity: 0.95,
        weight: 2,
      }}
    >
      <Popup>
        <div className="node-popup">
          <div className="node-popup__eyebrow">{node.zoneId}</div>
          <strong>{node.nodeId}</strong>
          <span>{formatNodeType(node.nodeType)}</span>
          <div className="node-popup__metrics">
            <span>Output <b>{Number(node.outputKw).toFixed(1)} kW</b></span>
            <span>Battery <b>{Number(node.batterySoC).toFixed(0)}%</b></span>
            <span>Grid load <b>{Number(node.gridLoadPercent).toFixed(0)}%</b></span>
            <span>Status <b>{node.status ?? 'UNKNOWN'}</b></span>
          </div>
        </div>
      </Popup>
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
    && previousNode.gridLoadPercent === nextNode.gridLoadPercent;
}

const MemoizedNodeMarker = memo(NodeMarker, areNodeMarkerPropsEqual);

export default function GridMap({ nodes }) {
  return (
    <MapContainer
      className="grid-map"
      center={[37.7705, -122.4194]}
      zoom={13}
      minZoom={11}
      maxZoom={18}
      scrollWheelZoom
      preferCanvas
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
      {nodes.map((node) => (
        <MemoizedNodeMarker key={node.nodeId} node={node} />
      ))}
    </MapContainer>
  );
}
