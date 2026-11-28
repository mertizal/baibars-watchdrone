export type User = { id: string; email: string; displayName: string; role: 'ADMIN' | 'OPERATOR' };
export type LoginResult = { accessToken: string; tokenType: string; expiresAt: string; user: User };
export type Fleet = { id: string; name: string; createdAt: string };
export type Drone = {
  id: string; fleetId?: string; name: string; status: string; connectivity: 'ONLINE' | 'OFFLINE';
  lat: number | null; lng: number | null; altitudeM: number | null; speedMs: number | null;
  headingDeg: number | null; batteryPct: number | null; lastTelemetryAt: string | null;
  lastSeenAt: string | null; version: number;
};
export type TelemetryRecord = {
  id: number; ts: string; receivedAt: string; lat: number; lng: number; altitudeM: number;
  speedMs: number; headingDeg: number; batteryPct: number; status: string;
};
export type DroneEvent = {
  id: number; type: 'STATUS_CHANGED' | 'CONNECTIVITY_CHANGED'; fromValue: string | null;
  toValue: string | null; occurredAt: string;
};
