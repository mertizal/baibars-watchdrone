import { useEffect, useState } from 'react';
import { API_URL } from '../network/api';
import type { Drone } from '../types';

export function useFleetRealtime(token: string | null, fleetId: string | null, onDrone: (drone: Drone) => void, onSnapshot: () => Promise<Drone[]>) {
  const [connected, setConnected] = useState(false);
  useEffect(() => {
    if (!token || !fleetId) return;
    let stopped = false;
    let socket: WebSocket | null = null;
    let reconnectTimer: ReturnType<typeof setTimeout> | undefined;
    let attempt = 0;
    const connect = () => {
      if (stopped) return;
      socket = new WebSocket(`${API_URL.replace(/^http/, 'ws')}/ws/drones`);
      let authenticated = false;
      let snapshotPending = false;
      let buffer: Drone[] = [];
      socket.onopen = () => socket?.send(JSON.stringify({ type: 'AUTH', token }));
      socket.onmessage = (event) => {
        let message: { type?: string; drone?: Drone };
        try { message = JSON.parse(String(event.data)); } catch { return; }
        if (message.type === 'AUTH_OK' && !authenticated) {
          authenticated = true; setConnected(true); attempt = 0; snapshotPending = true;
          void onSnapshot().then((snapshot) => {
            if (stopped) return;
            // Snapshot is the baseline. Buffered socket messages win only when their version is newer.
            const newest = new Map(snapshot.map((drone) => [drone.id, drone]));
            for (const drone of buffer) if ((newest.get(drone.id)?.version ?? -1) < drone.version) newest.set(drone.id, drone);
            newest.forEach(onDrone);
            buffer = []; snapshotPending = false;
          }).catch(() => { snapshotPending = false; });
          return;
        }
        if (message.type === 'DRONE_STATE' && message.drone?.fleetId === fleetId) {
          if (snapshotPending) buffer.push(message.drone); else onDrone(message.drone);
        }
      };
      socket.onclose = () => { setConnected(false); if (!stopped) { reconnectTimer = setTimeout(connect, Math.min(1000 * (2 ** attempt++), 15000)); } };
      socket.onerror = () => socket?.close();
    };
    connect();
    return () => { stopped = true; if (reconnectTimer) clearTimeout(reconnectTimer); socket?.close(); };
  }, [token, fleetId, onDrone, onSnapshot]);
  return { connected };
}
