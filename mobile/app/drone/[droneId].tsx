import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, RefreshControl, ScrollView, StatusBar, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { router, useLocalSearchParams } from 'expo-router';
import { useAuth } from '../../src/auth/AuthProvider';
import { api } from '../../src/network/api';
import { DroneEvent, TelemetryRecord } from '../../src/types';
import { colors } from '../../src/ui/theme';

const PAGE_SIZE = 50;

export default function DroneHistoryScreen() {
  const { droneId: rawDroneId, name: rawName } = useLocalSearchParams<{ droneId: string; name?: string }>();
  const droneId = Array.isArray(rawDroneId) ? rawDroneId[0] : rawDroneId;
  const name = Array.isArray(rawName) ? rawName[0] : rawName;
  const { token } = useAuth();
  const [telemetry, setTelemetry] = useState<TelemetryRecord[]>([]);
  const [events, setEvents] = useState<DroneEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [error, setError] = useState('');

  const loadHistory = useCallback(async () => {
    if (!token || !droneId) return;
    const [records, historyEvents] = await Promise.all([
      api<TelemetryRecord[]>(`/api/v1/drones/${droneId}/telemetry?limit=${PAGE_SIZE}`, {}, token),
      api<DroneEvent[]>(`/api/v1/drones/${droneId}/events?limit=${PAGE_SIZE}`, {}, token),
    ]);
    setTelemetry(records);
    setEvents(historyEvents);
    setError('');
  }, [token, droneId]);

  useEffect(() => {
    if (!token) { router.replace('/login'); return; }
    let active = true;
    setLoading(true);
    loadHistory().catch(e => { if (active) setError(e instanceof Error ? e.message : 'Drone geçmişi alınamadı.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [token, loadHistory]);

  async function refresh() {
    setRefreshing(true);
    try { await loadHistory(); }
    catch (e) { setError(e instanceof Error ? e.message : 'Drone geçmişi yenilenemedi.'); }
    finally { setRefreshing(false); }
  }

  async function loadOlder() {
    if (!token || !droneId || !telemetry.length) return;
    setLoadingOlder(true);
    try {
      const oldest = telemetry[telemetry.length - 1];
      const older = await api<TelemetryRecord[]>(`/api/v1/drones/${droneId}/telemetry?before=${encodeURIComponent(oldest.ts)}&limit=${PAGE_SIZE}`, {}, token);
      setTelemetry(current => [...current, ...older]);
    } catch (e) { setError(e instanceof Error ? e.message : 'Daha eski kayıtlar alınamadı.'); }
    finally { setLoadingOlder(false); }
  }

  const latest = telemetry[0];
  const chartRecords = [...telemetry.slice(0, 24)].reverse();

  return (
    <SafeAreaView style={s.safe} edges={['top', 'bottom']}>
      <StatusBar barStyle="light-content" />
      <View style={s.header}>
        <Pressable hitSlop={10} onPress={() => router.canGoBack() ? router.back() : router.replace('/fleet')} style={s.backButton}>
          <Text style={s.backGlyph}>‹</Text><Text style={s.backText}>FİLOYA DÖN</Text>
        </Pressable>
        <View style={s.headerTitle}><Text style={s.eyebrow}>DRONE GEÇMİŞİ</Text><Text numberOfLines={1} style={s.title}>{name || 'Drone'}</Text></View>
        <View style={s.headerSpacer}/>
      </View>

      <ScrollView style={s.scroll} contentContainerStyle={s.content} refreshControl={<RefreshControl refreshing={refreshing} onRefresh={refresh} tintColor={colors.mint} colors={[colors.mint]} />}>
        {latest ? (
          <View style={s.summaryCard}>
            <View style={s.summaryTop}><View><Text style={s.eyebrow}>SON TELEMETRİ</Text><Text style={s.summaryDate}>{formatDate(latest.ts)}</Text></View><View style={[s.connectivity, { borderColor: latest.status === 'IN_FLIGHT' ? '#286146' : colors.line }]}><View style={[s.statusDot, { backgroundColor: colors.mint }]}/><Text style={s.connectivityText}>{latest.status.replace('_', ' ')}</Text></View></View>
            <View style={s.statsRow}><Metric label="PİL" value={`${Math.round(latest.batteryPct)}%`}/><Metric label="İRTİFA" value={`${Math.round(latest.altitudeM)} m`}/><Metric label="HIZ" value={`${latest.speedMs.toFixed(1)} m/s`}/></View>
            <Text style={s.location}>⌖  {latest.lat.toFixed(5)}°, {latest.lng.toFixed(5)}°</Text>
          </View>
        ) : null}

        <View style={s.sectionHeader}><View><Text style={s.sectionTitle}>Telemetri</Text><Text style={s.sectionCaption}>Son ölçümler, en yeniden eskiye</Text></View><Text style={s.count}>{telemetry.length}</Text></View>
        {!!chartRecords.length && <View style={s.chartCard}><View style={s.chartHeader}><Text style={s.chartTitle}>PİL GEÇMİŞİ</Text><Text style={s.chartLegend}>SON {chartRecords.length} ÖLÇÜM</Text></View><View style={s.chart}>{chartRecords.map(record => <View key={record.id} style={s.chartColumn}><View style={[s.chartBar, { height: `${Math.max(8, Math.min(100, record.batteryPct))}%` }]}/></View>)}</View><View style={s.chartLabels}><Text style={s.chartLegend}>ESKİ</Text><Text style={s.chartLegend}>YENİ</Text></View></View>}

        {loading && !telemetry.length ? <View style={s.center}><ActivityIndicator color={colors.mint}/><Text style={s.emptyText}>Geçmiş yükleniyor…</Text></View> : null}
        {!loading && !telemetry.length && !error ? <Text style={s.emptyText}>Bu drone için henüz telemetri kaydı yok.</Text> : null}
        {telemetry.map(record => <View key={record.id} style={s.recordCard}>
          <View style={s.recordTop}><Text style={s.recordTime}>{formatDate(record.ts)}</Text><Text style={s.recordStatus}>{record.status.replace('_', ' ')}</Text></View>
          <View style={s.recordMetrics}><Text style={s.recordMetric}>PİL <Text style={s.recordValue}>{Math.round(record.batteryPct)}%</Text></Text><Text style={s.recordMetric}>İRTİFA <Text style={s.recordValue}>{Math.round(record.altitudeM)} m</Text></Text><Text style={s.recordMetric}>HIZ <Text style={s.recordValue}>{record.speedMs.toFixed(1)} m/s</Text></Text></View>
          <Text style={s.recordLocation}>⌖  {record.lat.toFixed(5)}°, {record.lng.toFixed(5)}°  ·  yön {Math.round(record.headingDeg)}°</Text>
        </View>)}
        {telemetry.length >= PAGE_SIZE && <Pressable style={s.loadMore} onPress={loadOlder} disabled={loadingOlder}>{loadingOlder ? <ActivityIndicator color={colors.mint}/> : <Text style={s.loadMoreText}>DAHA ESKİ KAYITLARI YÜKLE</Text>}</Pressable>}

        <View style={[s.sectionHeader, s.eventsHeader]}><View><Text style={s.sectionTitle}>Durum olayları</Text><Text style={s.sectionCaption}>Bağlantı ve uçuş durumu değişiklikleri</Text></View><Text style={s.count}>{events.length}</Text></View>
        {events.length ? [...events].reverse().map((event, index) => <View key={event.id} style={s.eventRow}><View style={s.eventRail}><View style={[s.eventDot, event.type === 'CONNECTIVITY_CHANGED' && { backgroundColor: colors.orange }]}/>{index < events.length - 1 && <View style={s.eventLine}/>}</View><View style={s.eventContent}><Text style={s.eventTitle}>{eventLabel(event)}</Text><Text style={s.eventDate}>{formatDate(event.occurredAt)}</Text></View></View>) : <Text style={s.emptyText}>Henüz durum olayı kaydedilmemiş.</Text>}
        {!!error && <Text style={s.error}>{error}</Text>}
      </ScrollView>
    </SafeAreaView>
  );
}

function Metric({ label, value }: { label: string; value: string }) { return <View style={s.metric}><Text style={s.metricLabel}>{label}</Text><Text style={s.metricValue}>{value}</Text></View>; }
function formatDate(value: string) { return new Date(value).toLocaleString('tr-TR', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit', second: '2-digit' }); }
function eventLabel(event: DroneEvent) {
  const kind = event.type === 'CONNECTIVITY_CHANGED' ? 'Bağlantı' : 'Uçuş durumu';
  const translate = (value: string | null) => value?.replace('ONLINE', 'Çevrimiçi').replace('OFFLINE', 'Çevrimdışı').replace('IN_FLIGHT', 'Uçuşta').replace('GROUNDED', 'Yerde').replace('RETURNING', 'Dönüşte').replace('TAKING_OFF', 'Kalkıyor').replace('LANDING', 'İniyor') ?? '—';
  return `${kind}: ${translate(event.fromValue)} → ${translate(event.toValue)}`;
}

const s = StyleSheet.create({
  safe: { flex: 1, backgroundColor: colors.ink }, header: { minHeight: 70, paddingHorizontal: 16, borderBottomWidth: 1, borderColor: colors.line, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  backButton: { minWidth: 94, minHeight: 44, flexDirection: 'row', alignItems: 'center', gap: 5 }, backGlyph: { color: colors.mint, fontSize: 32, lineHeight: 34 }, backText: { color: colors.muted, fontSize: 9, fontWeight: '900', letterSpacing: .7 }, headerTitle: { flex: 1, alignItems: 'center' }, headerSpacer: { width: 94 }, eyebrow: { color: colors.mint, fontSize: 9, fontWeight: '900', letterSpacing: 1.5 }, title: { color: colors.text, fontSize: 17, fontWeight: '800', marginTop: 3 },
  scroll: { flex: 1 }, content: { padding: 16, paddingBottom: 32 }, summaryCard: { padding: 17, borderRadius: 16, borderWidth: 1, borderColor: colors.line, backgroundColor: colors.panel, marginBottom: 24 }, summaryTop: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }, summaryDate: { color: colors.text, fontSize: 13, fontWeight: '700', marginTop: 7 }, connectivity: { flexDirection: 'row', alignItems: 'center', gap: 7, paddingHorizontal: 10, paddingVertical: 8, borderWidth: 1, borderRadius: 20, backgroundColor: '#102820' }, statusDot: { width: 7, height: 7, borderRadius: 4 }, connectivityText: { color: colors.text, fontSize: 9, fontWeight: '800' }, statsRow: { flexDirection: 'row', justifyContent: 'space-between', borderTopWidth: 1, borderColor: colors.line, marginTop: 18, paddingTop: 15 }, metric: { gap: 5 }, metricLabel: { color: colors.muted, fontSize: 8, fontWeight: '800', letterSpacing: 1 }, metricValue: { color: colors.text, fontSize: 16, fontWeight: '800' }, location: { color: colors.muted, fontSize: 11, marginTop: 15 },
  sectionHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 11 }, sectionTitle: { color: colors.text, fontSize: 18, fontWeight: '800' }, sectionCaption: { color: colors.muted, fontSize: 10, marginTop: 4 }, count: { color: colors.mint, fontSize: 11, fontWeight: '800' }, chartCard: { backgroundColor: colors.panel, borderRadius: 14, borderWidth: 1, borderColor: colors.line, padding: 14, marginBottom: 12 }, chartHeader: { flexDirection: 'row', justifyContent: 'space-between' }, chartTitle: { color: colors.muted, fontSize: 8, fontWeight: '900', letterSpacing: 1.2 }, chartLegend: { color: colors.muted, fontSize: 8, fontWeight: '700' }, chart: { height: 78, flexDirection: 'row', alignItems: 'flex-end', gap: 3, paddingTop: 12 }, chartColumn: { flex: 1, height: '100%', justifyContent: 'flex-end' }, chartBar: { width: '100%', minHeight: 4, borderTopLeftRadius: 3, borderTopRightRadius: 3, backgroundColor: colors.mint }, chartLabels: { flexDirection: 'row', justifyContent: 'space-between', marginTop: 6 },
  recordCard: { backgroundColor: colors.panel, borderRadius: 12, borderWidth: 1, borderColor: colors.line, padding: 13, marginBottom: 8 }, recordTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }, recordTime: { color: colors.text, fontSize: 11, fontWeight: '700' }, recordStatus: { color: colors.mint, fontSize: 8, fontWeight: '900', letterSpacing: .7 }, recordMetrics: { flexDirection: 'row', justifyContent: 'space-between', marginTop: 12 }, recordMetric: { color: colors.muted, fontSize: 8, fontWeight: '800', letterSpacing: .7 }, recordValue: { color: colors.text, fontSize: 10, letterSpacing: 0 }, recordLocation: { color: colors.muted, fontSize: 9, marginTop: 11 }, loadMore: { minHeight: 46, borderRadius: 11, borderWidth: 1, borderColor: '#285243', alignItems: 'center', justifyContent: 'center', marginVertical: 9 }, loadMoreText: { color: colors.mint, fontSize: 9, fontWeight: '900', letterSpacing: .9 },
  eventsHeader: { marginTop: 26 }, eventRow: { flexDirection: 'row', minHeight: 58 }, eventRail: { width: 18, alignItems: 'center' }, eventDot: { width: 8, height: 8, borderRadius: 4, backgroundColor: colors.mint, marginTop: 4 }, eventLine: { flex: 1, width: 1, backgroundColor: colors.line, marginVertical: 4 }, eventContent: { flex: 1, paddingBottom: 14, paddingLeft: 8 }, eventTitle: { color: colors.text, fontSize: 11, fontWeight: '700' }, eventDate: { color: colors.muted, fontSize: 9, marginTop: 5 }, emptyText: { color: colors.muted, fontSize: 11, paddingVertical: 18 }, center: { alignItems: 'center', gap: 10, padding: 30 }, error: { color: colors.red, fontSize: 11, marginTop: 12 },
});
