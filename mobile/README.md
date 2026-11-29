# DroneWatch Mobile

Expo / React Native istemcisi. Kullanıcı JWT ile giriş yapar, erişebildiği filoyu seçer, drone'ları haritada ve listede izler; drone detayında telemetri ve event geçmişini açar. Uygulama Expo SDK 58 kullanır.

## Çalıştırma

### Docker ile

Proje kökünden:

```sh
make backend-up
make mobile-logs
```

Metro host'ta `8092` portundan yayınlanır. iPhone veya Android cihazda Expo Go ile loglarda gösterilen QR kodu okutun. Fiziksel cihaz için `.env` içindeki `EXPO_PUBLIC_API_URL` ve `EXPO_PACKAGER_PROXY_URL` Mac'in LAN IP'sini kullanmalıdır. Telefon ile Mac aynı Wi-Fi'da olmalı.

### Mac'te doğrudan

```sh
cd mobile
npm ci
npm start
```

Gerçek cihazdan API için `.env` yerine Expo'nun okuduğu shell ortam değişkenlerine `EXPO_PUBLIC_API_URL` ve `EXPO_PACKAGER_PROXY_URL` verin veya Docker geliştirme akışını kullanın. Android emülatörü API host'u olarak `http://10.0.2.2:8091`, iOS simülatörü `http://localhost:8091` kullanır.

## Ekran ve veri akışı

- `app/login.tsx`: login endpoint'ini çağırıp JWT oturumu başlatır.
- `app/fleet.tsx`: erişilebilir filoları, harita snapshot'ını ve canlı drone durumlarını gösterir.
- `app/drone/[droneId].tsx`: seçilen drone'un ayrıntılarını, telemetri ve event geçmişini gösterir.
- `src/auth/AuthProvider.tsx`: oturum/token durumunu yönetir; token SecureStore'da tutulur.
- `src/network/api.ts`: REST adresi, Bearer token ve HTTP hatalarını merkezileştirir.
- `src/realtime/useFleetRealtime.ts`: WebSocket kimlik doğrulaması, reconnect ve REST snapshot ile event'leri `version` üzerinden birleştirmeyi yönetir.

Backend sözleşmesi `POST /api/v1/auth/login`, `GET /api/v1/fleets`, `GET /api/v1/fleets/{fleetId}/drones`, drone detail/history endpoint'leri ve `/ws/drones` WebSocket'idir. Mobil uygulama drone `X-Device-Key` değerlerini almaz.

## Kontroller

```sh
npm run typecheck
npm test -- --runInBand
```

TypeScript kontrolü için `typecheck` script'i vardır. Şu an mobil klasörde Jest test dosyası bulunmadığından otomatik davranış testleri henüz eklenmemiştir; test kapsamı için kökteki [TESTING.md](../TESTING.md)'ye bakın.
