import L from 'leaflet';
import { Circle, MapContainer, Marker, Popup, TileLayer } from 'react-leaflet';

const zoneStyles = {
  'Zone-North': { color: '#4cc9f0', center: [37.791, -122.436], radius: 1500 },
  'Zone-Central': { color: '#a78bfa', center: [37.770, -122.419], radius: 1400 },
  'Zone-South': { color: '#f59e0b', center: [37.749, -122.419], radius: 1600 },
};

const markerStatusClasses = {
  IDLE: 'grid-marker--idle',
  CHARGING: 'grid-marker--charging',
  DISCHARGING: 'grid-marker--discharging',
  FAULT: 'grid-marker--fault',
};

function nodeIcon(node) {
  const isSolar = node.nodeType === 'SOLAR_PANEL';
  const statusClass = markerStatusClasses[node.status] ?? markerStatusClasses.IDLE;
  return L.divIcon({
    className: 'grid-marker-shell',
    html: `<span class="grid-marker ${statusClass}">${isSolar ? 'S' : 'B'}</span>`,
    iconSize: [30, 30],
    iconAnchor: [15, 15],
    popupAnchor: [0, -14],
  });
}

function formatNodeType(nodeType) {
  return nodeType === 'SOLAR_PANEL' ? 'Solar panel' : 'Home battery';
}

export default function GridMap({ nodes }) {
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
      {nodes.map((node) => (
        <Marker
          key={node.nodeId}
          position={[node.latitude, node.longitude]}
          icon={nodeIcon(node)}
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
        </Marker>
      ))}
    </MapContainer>
  );
}
