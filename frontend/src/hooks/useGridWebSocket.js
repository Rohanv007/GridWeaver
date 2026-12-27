import { useEffect, useState } from 'react';

const RECONNECT_DELAY_MS = 500;
const MAX_RECONNECT_DELAY_MS = 10_000;

function gridWebSocketUrl() {
  const configuredUrl = import.meta.env.VITE_GRID_WS_URL;
  if (configuredUrl) return configuredUrl;
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${protocol}//${window.location.hostname}:8080/ws/grid`;
}

export function useGridWebSocket() {
  const [snapshot, setSnapshot] = useState({
    nodes: [],
    metrics: null,
    transitions: [],
    kafkaStatus: null,
  });
  const [connectionStatus, setConnectionStatus] = useState('RECONNECTING');

  useEffect(() => {
    let active = true;
    let socket;
    let reconnectTimeout;
    let reconnectDelay = RECONNECT_DELAY_MS;

    function connect() {
      if (!active) return;
      if (!navigator.onLine) {
        setConnectionStatus('OFFLINE');
        return;
      }
      setConnectionStatus('RECONNECTING');
      socket = new WebSocket(gridWebSocketUrl());

      socket.addEventListener('open', () => {
        if (!active) return;
        reconnectDelay = RECONNECT_DELAY_MS;
        setConnectionStatus('CONNECTED');
      });

      socket.addEventListener('message', (event) => {
        if (!active) return;
        try {
          const nextSnapshot = JSON.parse(event.data);
          if (!Array.isArray(nextSnapshot.nodes) || !Array.isArray(nextSnapshot.transitions)) {
            throw new Error('Grid WebSocket snapshot has an invalid shape');
          }
          setSnapshot({
            nodes: nextSnapshot.nodes,
            metrics: nextSnapshot.metrics ?? null,
            transitions: nextSnapshot.transitions,
            kafkaStatus: nextSnapshot.kafkaStatus ?? null,
          });
        } catch (error) {
          console.error('Unable to read grid WebSocket snapshot', error);
        }
      });

      socket.addEventListener('close', () => {
        if (!active) return;
        if (!navigator.onLine) {
          setConnectionStatus('OFFLINE');
          return;
        }
        setConnectionStatus('RECONNECTING');
        reconnectTimeout = window.setTimeout(connect, reconnectDelay);
        reconnectDelay = Math.min(reconnectDelay * 2, MAX_RECONNECT_DELAY_MS);
      });

      socket.addEventListener('error', () => {
        socket.close();
      });
    }

    function handleOffline() {
      setConnectionStatus('OFFLINE');
      window.clearTimeout(reconnectTimeout);
      socket?.close();
    }

    function handleOnline() {
      if (active && (!socket || socket.readyState === WebSocket.CLOSED)) {
        connect();
      }
    }

    window.addEventListener('offline', handleOffline);
    window.addEventListener('online', handleOnline);
    connect();
    return () => {
      active = false;
      window.removeEventListener('offline', handleOffline);
      window.removeEventListener('online', handleOnline);
      window.clearTimeout(reconnectTimeout);
      socket?.close();
    };
  }, []);

  return {
    ...snapshot,
    connectionStatus,
  };
}
