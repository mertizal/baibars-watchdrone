import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, Platform, Pressable, ScrollView, StatusBar, StyleSheet, Text, View, useWindowDimensions } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import MapView, { Marker, PROVIDER_GOOGLE } from 'react-native-maps';
import { router } from 'expo-router';
import { useAuth } from '../src/auth/AuthProvider';
import { api } from '../src/network/api';
import { useFleetRealtime } from '../src/realtime/useFleetRealtime';
import { Drone, Fleet } from '../src/types';
import { colors } from '../src/ui/theme';

const toroslarRegion = { latitude: 36.8142, longitude: 34.5871, latitudeDelta: 0.055, longitudeDelta: 0.055 };

export default function FleetScreen() {
  const { token, user, logout } = useAuth();
  const { width } = useWindowDimensions();
  const mapRef = useRef<MapView>(null);
  const [fleets, setFleets] = useState<Fleet[]>([]);
  const [fleetStats, setFleetStats] = useState<Record<string, { total: number; online: number }>>({});
  const [fleetId, setFleetId] = useState<string | null>(null);
  const [drones, setDrones] = useState<Drone[]>([]);
  const [selected, setSelected] = useState<Drone | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [menu, setMenu] = useState(false);
  const wide = width >= 760;

  useEffect(() => {
    if (!token) return;
    api<Fleet[]>('/api/v1/fleets', {}, token)
      .then(items => {
        setFleets(items);
        setFleetId(items[0]?.id ?? null);
        Promise.all(items.map(async fleet => {
          const snapshot = await api<Drone[]>(`/api/v1/fleets/${fleet.id}/drones`, {}, token);
          return [fleet.id, { total: snapshot.length, online: snapshot.filter(drone => drone.connectivity === 'ONLINE').length }] as const;
        })).then(entries => setFleetStats(Object.fromEntries(entries))).catch(() => undefined);
      })
      .catch(e => setError(e.message))
      .finally(() => setLoading(false));
  }, [token]);

  const applyDrone = useCallback((incoming: Drone) => setDrones(current => {
    const index = current.findIndex(drone => drone.id === incoming.id);
    if (index < 0) return [...current, incoming];
    if (current[index].version >= incoming.version) return current;
    const next = [...current];
    next[index] = incoming;
    return next;
  }), []);

  const refreshSnapshot = useCallback(async () => {
    if (!token || !fleetId) return [];
    return api<Drone[]>(`/api/v1/fleets/${fleetId}/drones`, {}, token);
  }, [token, fleetId]);

  useEffect(() => {
    if (!token || !fleetId) return;
    let active = true;
    setLoading(true);
    setError('');
    setDrones([]);
    refreshSnapshot()
      .then(snapshot => {
        if (active) setDrones(current => {
          const merged = new Map(snapshot.map(drone => [drone.id, drone]));
          for (const drone of current) if ((merged.get(drone.id)?.version ?? -1) < drone.version) merged.set(drone.id, drone);
          return [...merged.values()];
        });
      })
      .catch(e => { if (active) setError(e.message); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [token, fleetId, refreshSnapshot]);

  const { connected } = useFleetRealtime(token, fleetId, applyDrone, refreshSnapshot);
  const visible = useMemo(() => drones.filter(drone => Number.isFinite(drone.lat) && Number.isFinite(drone.lng)), [drones]);
  const online = drones.filter(drone => drone.connectivity === 'ONLINE').length;
  const region = visible.length
    ? { ...toroslarRegion, latitude: visible.reduce((sum, drone) => sum + (drone.lat ?? toroslarRegion.latitude), 0) / visible.length, longitude: visible.reduce((sum, drone) => sum + (drone.lng ?? toroslarRegion.longitude), 0) / visible.length }
    : toroslarRegion;

  useEffect(() => {
    mapRef.current?.animateToRegion(region, 450);
  }, [fleetId]);

  async function signOut() {
    await logout();
    router.replace('/login');
  }

  if (loading && fleets.length === 0) {
    return <SafeAreaView style={s.loading} edges={['top']}><ActivityIndicator color={colors.mint}/><Text style={s.caption}>Filo yükleniyor</Text></SafeAreaView>;
  }

  const droneRows = drones.map(drone => (
    <Pressable key={drone.id} onPress={() => router.push({ pathname: '/drone/[droneId]', params: { droneId: drone.id, name: drone.name } })} style={[s.droneRow, selected?.id === drone.id && s.droneSelected]}>
      <View style={[s.statusDot, { backgroundColor: drone.connectivity === 'ONLINE' ? colors.mint : colors.red }]}/>
      <View style={{ flex: 1 }}><Text style={s.droneName}>{drone.name}</Text><Text style={s.droneMeta}>{drone.status.replace('_', ' ')} · {drone.batteryPct ?? '—'}% pil</Text></View>
      <Text style={s.droneArrow}>›</Text>
    </Pressable>
  ));

  const fleetButtons = fleets.map(fleet => (
    <Pressable key={fleet.id} onPress={() => { setFleetId(fleet.id); setSelected(null); }} style={[s.fleetItem, fleetId === fleet.id && s.fleetActive]}>
      <View style={[s.fleetDot, fleetId === fleet.id && { backgroundColor: colors.mint }]}/>
      <View style={{ flex: 1 }}><Text style={s.fleetName}>{fleet.name}</Text><Text style={s.fleetMeta}>{fleetStats[fleet.id]?.total ?? (fleetId === fleet.id ? drones.length : '—')} ARAÇ · {fleetStats[fleet.id]?.online ?? (fleetId === fleet.id ? online : '—')} ÇEVRİMİÇİ</Text></View>
      <Text style={s.fleetArrow}>›</Text>
    </Pressable>
  ));

  const mapPanel = (
    <View style={[s.mapWrap, !wide && s.mobileMapWrap]}>
      <MapView ref={mapRef} key={fleetId ?? 'no-fleet'} style={StyleSheet.absoluteFill} initialRegion={region} provider={Platform.OS === 'android' ? PROVIDER_GOOGLE : undefined}>
        {visible.map(drone => <Marker key={drone.id} coordinate={{ latitude: drone.lat!, longitude: drone.lng! }} onPress={() => setSelected(drone)} anchor={{ x: .5, y: .5 }}>
          <View style={[s.marker, drone.connectivity === 'OFFLINE' && s.markerOffline, selected?.id === drone.id && s.markerSelected]}><Text style={s.markerGlyph}>✦</Text></View>
        </Marker>)}
      </MapView>
      <View pointerEvents="none" style={s.mapTop}><View><Text style={s.mapEyebrow}>CANLI HARİTA</Text><Text style={s.mapTitle}>{fleets.find(fleet => fleet.id === fleetId)?.name ?? 'Filo seçin'}</Text></View><View style={s.mapStatus}><View style={[s.liveDot, { backgroundColor: connected ? colors.mint : colors.orange }]}/><Text style={s.mapStatusText}>{connected ? 'LIVE' : 'CONNECTING'}</Text></View></View>
      <View pointerEvents="none" style={s.mapLegend}><View style={s.legendItem}><View style={s.statusDot}/><Text style={s.legendText}>Çevrimiçi</Text></View><View style={s.legendItem}><View style={[s.statusDot, { backgroundColor: colors.red }]}/><Text style={s.legendText}>Çevrimdışı</Text></View></View>
      {selected && <View style={[s.detailCard, !wide && s.detailCardMobile]}><View style={s.detailTop}><View><Text style={s.detailEyebrow}>DRONE DETAYI</Text><Text style={s.detailName}>{selected.name}</Text></View><Pressable hitSlop={8} onPress={() => setSelected(null)}><Text style={s.close}>×</Text></Pressable></View><View style={s.detailStats}><Stat label="DURUM" value={selected.status.replace('_', ' ')}/><Stat label="PİL" value={`${Math.round(selected.batteryPct ?? 0)}%`}/><Stat label="HIZ" value={`${(selected.speedMs ?? 0).toFixed(1)} m/s`}/></View><Text style={s.detailFoot}>Son güncelleme · {selected.lastTelemetryAt ? new Date(selected.lastTelemetryAt).toLocaleTimeString() : 'Henüz veri yok'} · v{selected.version}</Text><Pressable style={s.historyButton} onPress={() => router.push({ pathname: '/drone/[droneId]', params: { droneId: selected.id, name: selected.name } })}><Text style={s.historyButtonText}>GEÇMİŞİ GÖRÜNTÜLE →</Text></Pressable></View>}
      {loading && <View style={s.refresh}><ActivityIndicator size="small" color={colors.mint}/><Text style={s.caption}>Snapshot eşitleniyor</Text></View>}
    </View>
  );

  return (
    <SafeAreaView style={s.safe} edges={['top', 'bottom']}>
      <View style={s.page}><StatusBar barStyle="light-content"/>
        <View style={s.topbar}>
          <View style={s.brand}><View style={s.brandMark}><Text style={s.brandGlyph}>✦</Text></View><View><Text style={s.brandTitle}>DRONEWATCH</Text><Text style={s.brandSub}>FLEET INTELLIGENCE</Text></View></View>
          <Pressable hitSlop={8} style={s.userButton} onPress={() => setMenu(!menu)}><View style={s.avatar}><Text style={s.avatarText}>{(user?.displayName || user?.email || 'U').slice(0, 1).toUpperCase()}</Text></View><View><Text numberOfLines={1} style={s.userName}>{user?.displayName || user?.email}</Text><Text style={s.roleLabel}>{user?.role === 'ADMIN' ? 'ADMIN' : 'OPERATOR'}</Text></View><Text style={s.chevron}>⌄</Text></Pressable>
        </View>
        {menu && <View style={s.menu}><Pressable hitSlop={8} onPress={signOut}><Text style={s.menuText}>Çıkış yap</Text></Pressable></View>}

        {wide ? (
          <View style={s.body}>
            <View style={s.sidebar}><View style={s.sideHead}><Text style={s.eyebrow}>OPERASYONLAR</Text><Text style={s.heading}>Filo görünümü</Text><Text style={s.caption}>Canlı telemetri ve saha durumu</Text></View>
              <View style={s.fleetHeader}><Text style={s.sectionLabel}>FİLOLAR</Text><Text style={s.count}>{fleets.length.toString().padStart(2, '0')}</Text></View>
              <ScrollView showsVerticalScrollIndicator={false}>{fleetButtons}{!fleets.length && <Text style={s.caption}>Erişilebilir filo bulunamadı.</Text>}</ScrollView>
              <View style={s.divider}/><View style={s.droneHeader}><Text style={s.sectionLabel}>DRONELAR</Text><Text style={s.count}>{drones.length.toString().padStart(2, '0')}</Text></View><ScrollView style={{ flex: 1 }} showsVerticalScrollIndicator={false}>{droneRows}</ScrollView>
              <View style={s.sideFoot}><View style={[s.liveDot, { backgroundColor: connected ? colors.mint : colors.orange }]}/><Text style={s.liveText}>{connected ? 'CANLI BAĞLANTI' : 'YENİDEN BAĞLANIYOR'}</Text></View>
            </View>
            {mapPanel}
          </View>
        ) : (
          <ScrollView style={s.mobileScroll} contentContainerStyle={s.mobileContent} showsVerticalScrollIndicator keyboardShouldPersistTaps="handled">
            <View style={s.mobileIntro}><Text style={s.eyebrow}>OPERASYONLAR</Text><Text style={s.mobileHeading}>Filo görünümü</Text><Text style={s.caption}>Canlı telemetri ve saha durumu</Text></View>
            <View style={s.fleetHeader}><Text style={s.sectionLabel}>FİLOLAR</Text><Text style={s.count}>{fleets.length.toString().padStart(2, '0')}</Text></View>
            <ScrollView horizontal nestedScrollEnabled showsHorizontalScrollIndicator={false} contentContainerStyle={s.fleetRow}>{fleetButtons}{!fleets.length && <Text style={s.caption}>Erişilebilir filo bulunamadı.</Text>}</ScrollView>
            <View style={s.mobileMapHeader}><Text style={s.sectionLabel}>DRONE HARİTASI</Text><Text style={s.liveText}>{connected ? 'CANLI' : 'BAĞLANIYOR'}</Text></View>
            {mapPanel}
            {!!error && <Text style={s.error}>{error}</Text>}
            <View style={s.mobileDroneHeader}><Text style={s.sectionLabel}>DRONELAR</Text><Text style={s.count}>{drones.length.toString().padStart(2, '0')} · {online} ÇEVRİMİÇİ</Text></View>
            {droneRows}
            <View style={s.sideFoot}><View style={[s.liveDot, { backgroundColor: connected ? colors.mint : colors.orange }]}/><Text style={s.liveText}>{connected ? 'CANLI BAĞLANTI' : 'YENİDEN BAĞLANIYOR'}</Text></View>
          </ScrollView>
        )}
      </View>
    </SafeAreaView>
  );
}

function Stat({ label, value }: { label: string; value: string }) { return <View style={s.stat}><Text style={s.statLabel}>{label}</Text><Text style={s.statValue}>{value}</Text></View>; }

const s = StyleSheet.create({
  safe: { flex: 1, backgroundColor: colors.ink }, page: { flex: 1, backgroundColor: colors.ink }, loading: { flex: 1, backgroundColor: colors.ink, alignItems: 'center', justifyContent: 'center', gap: 14 },
  topbar: { height: 64, borderBottomWidth: 1, borderColor: colors.line, paddingHorizontal: 18, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', position: 'relative', zIndex: 30, elevation: 30, backgroundColor: colors.ink },
  brand: { flexDirection: 'row', alignItems: 'center', gap: 10 }, brandMark: { width: 34, height: 34, borderRadius: 11, backgroundColor: colors.mint, alignItems: 'center', justifyContent: 'center' }, brandGlyph: { color: colors.ink, fontSize: 19 }, brandTitle: { color: colors.text, fontSize: 12, fontWeight: '900', letterSpacing: 2 }, brandSub: { color: colors.muted, fontSize: 8, letterSpacing: 1.6, marginTop: 3 },
  userButton: { flexDirection: 'row', alignItems: 'center', gap: 8, minHeight: 44, maxWidth: '48%', zIndex: 31 }, avatar: { width: 32, height: 32, borderRadius: 16, backgroundColor: colors.panelRaised, alignItems: 'center', justifyContent: 'center' }, avatarText: { color: colors.mint, fontWeight: '800' }, userName: { color: colors.text, fontSize: 12, maxWidth: 150 }, roleLabel: { color: colors.mint, fontSize: 8, fontWeight: '900', letterSpacing: 1, marginTop: 3 }, chevron: { color: colors.muted, fontSize: 18 },
  menu: { position: 'absolute', right: 16, top: 70, zIndex: 50, elevation: 50, backgroundColor: colors.panelRaised, padding: 16, borderRadius: 10, minWidth: 120 }, menuText: { color: colors.text, fontSize: 14 },
  body: { flex: 1, flexDirection: 'row' }, sidebar: { width: 292, backgroundColor: colors.ink, padding: 20, borderRightWidth: 1, borderColor: colors.line, zIndex: 2 }, sideHead: { marginBottom: 26 }, eyebrow: { color: colors.mint, fontSize: 9, fontWeight: '800', letterSpacing: 1.7 }, heading: { color: colors.text, fontSize: 23, fontWeight: '700', marginTop: 7 }, caption: { color: colors.muted, fontSize: 11, marginTop: 6 },
  fleetHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 2 }, sectionLabel: { color: colors.muted, fontSize: 9, fontWeight: '800', letterSpacing: 1.4 }, count: { color: colors.muted, fontSize: 10, fontWeight: '700' }, fleetItem: { minHeight: 66, width: 220, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, borderRadius: 12, marginTop: 9, borderWidth: 1, borderColor: 'transparent' }, fleetActive: { backgroundColor: '#102820', borderColor: '#265443' }, fleetDot: { width: 8, height: 8, borderRadius: 4, backgroundColor: '#49616A' }, fleetName: { color: colors.text, fontSize: 13, fontWeight: '700' }, fleetMeta: { color: colors.muted, fontSize: 9, marginTop: 5, letterSpacing: .5 }, fleetArrow: { color: colors.mint, fontSize: 21 }, fleetRow: { gap: 6, alignItems: 'center', paddingRight: 16, paddingBottom: 16 }, divider: { height: 1, backgroundColor: colors.line, marginVertical: 16 }, droneHeader: { flexDirection: 'row', justifyContent: 'space-between', marginBottom: 8 }, droneRow: { flexDirection: 'row', alignItems: 'center', gap: 10, padding: 12, minHeight: 54, borderRadius: 10 }, droneSelected: { backgroundColor: colors.panel }, statusDot: { width: 7, height: 7, borderRadius: 4, backgroundColor: colors.mint }, droneName: { color: colors.text, fontSize: 12, fontWeight: '700' }, droneMeta: { color: colors.muted, fontSize: 10, marginTop: 4 }, droneArrow: { color: colors.muted, fontSize: 18 }, sideFoot: { marginTop: 14, flexDirection: 'row', alignItems: 'center', gap: 8, borderTopWidth: 1, borderColor: colors.line, paddingTop: 15 }, liveDot: { width: 7, height: 7, borderRadius: 4, backgroundColor: colors.mint }, liveText: { color: colors.muted, fontSize: 9, fontWeight: '800', letterSpacing: 1.1 },
  mobileScroll: { flex: 1 }, mobileContent: { paddingHorizontal: 16, paddingBottom: 28 }, mobileIntro: { paddingTop: 18, paddingBottom: 14 }, mobileHeading: { color: colors.text, fontSize: 22, fontWeight: '700', marginTop: 6 }, mobileMapHeader: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingVertical: 10 }, mobileMapWrap: { height: 390, flex: undefined, borderRadius: 16, overflow: 'hidden' }, mobileDroneHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 20, paddingBottom: 6 }, error: { color: colors.red, fontSize: 12, marginTop: 8 },
  mapWrap: { flex: 1, backgroundColor: colors.map, position: 'relative', zIndex: 0, elevation: 0, overflow: 'hidden' }, mapTop: { position: 'absolute', top: 18, left: 18, right: 18, flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start' }, mapEyebrow: { color: '#5B716F', fontSize: 9, fontWeight: '900', letterSpacing: 1.5 }, mapTitle: { color: '#182B2C', fontSize: 20, fontWeight: '800', marginTop: 3 }, mapStatus: { flexDirection: 'row', alignItems: 'center', gap: 7, backgroundColor: '#10212B', paddingHorizontal: 12, paddingVertical: 9, borderRadius: 20 }, mapStatusText: { color: colors.text, fontSize: 9, fontWeight: '900', letterSpacing: 1 }, mapLegend: { position: 'absolute', top: 86, right: 18, backgroundColor: '#FFFFFFE8', padding: 11, borderRadius: 12, gap: 8 }, legendItem: { flexDirection: 'row', alignItems: 'center', gap: 7 }, legendText: { color: '#354B4D', fontSize: 10 }, marker: { width: 34, height: 34, borderRadius: 17, backgroundColor: colors.mint, borderWidth: 3, borderColor: '#FFFFFF', alignItems: 'center', justifyContent: 'center', elevation: 5 }, markerOffline: { backgroundColor: colors.red }, markerSelected: { transform: [{ scale: 1.2 }], borderColor: colors.ink }, markerGlyph: { color: colors.ink, fontSize: 15 },
  detailCard: { position: 'absolute', bottom: 20, left: 20, width: 300, backgroundColor: colors.panel, borderRadius: 17, borderWidth: 1, borderColor: colors.line, padding: 17 }, detailCardMobile: { left: 14, right: 14, bottom: 14, width: undefined }, detailTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start' }, detailEyebrow: { color: colors.mint, fontSize: 8, fontWeight: '900', letterSpacing: 1.4 }, detailName: { color: colors.text, fontSize: 19, fontWeight: '800', marginTop: 4 }, close: { color: colors.muted, fontSize: 24 }, detailStats: { flexDirection: 'row', marginTop: 17, justifyContent: 'space-between' }, stat: { gap: 6 }, statLabel: { color: colors.muted, fontSize: 8, fontWeight: '800', letterSpacing: 1 }, statValue: { color: colors.text, fontSize: 12, fontWeight: '700' }, detailFoot: { color: colors.muted, fontSize: 9, marginTop: 16 }, historyButton: { alignSelf: 'flex-start', marginTop: 14, backgroundColor: '#14392D', paddingHorizontal: 12, paddingVertical: 10, borderRadius: 9 }, historyButtonText: { color: colors.mint, fontSize: 10, fontWeight: '900', letterSpacing: .7 }, refresh: { position: 'absolute', bottom: 20, right: 20, backgroundColor: colors.ink, borderRadius: 18, paddingHorizontal: 12, paddingVertical: 9, flexDirection: 'row', gap: 7, alignItems: 'center' },
});
