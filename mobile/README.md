# DroneWatch Mobile

Expo / React Native istemcisinin ilk dikey dilimi: kullanıcı girişi, erişilebilir fleet seçimi, harita snapshot'ı ve WebSocket ile canlı drone güncellemeleri.

## Başlatma

```sh
npm install
npm start
```

Android emülatöründe API varsayılan olarak `http://10.0.2.2:8091`, iOS simülatöründe `http://localhost:8091` kullanır. Gerçek iPhone ve Docker Metro için Mac'in LAN IPv4 adresini kök `.env` içindeki `EXPO_PUBLIC_API_URL` ve `EXPO_PACKAGER_PROXY_URL` değişkenlerine yaz. Örnek: `http://192.168.1.10:8091` ve `http://192.168.1.10:8092`. Host portları 8091 (API) ve 8092 (Metro), container içindeki servis portları 8080 ve 8081 olarak kalır. Harita sağlayıcısının platforma özgü API anahtarını Expo native yapılandırmasına eklemek gerekebilir.

## Kodun akışı

- `app/_layout.tsx`: Router ve AuthProvider kökünü kurar.
- `app/index.tsx`: SecureStore oturumunu yükler, login veya fleet ekranına yönlendirir.
- `app/login.tsx`: login API'sini çağırır; JWT'yi SecureStore'a yazar.
- `app/fleet.tsx`: erişilebilir fleet listesini ve REST drone snapshot'ını yükler; haritayı, drone listesini, seçili drone kartını ve canlı bağlantı durumunu gösterir. Dar ekranda fleet seçimi üst şeride, harita ana alana geçer; geniş ekranda liste yan panel olur.
- `src/auth/AuthProvider.tsx`: kullanıcı oturumunun uygulama genelindeki sahibi; token'ı `expo-secure-store` ile saklar ve logout'ta temizler.
- `src/network/api.ts`: backend adresini ve JSON/Bearer HTTP çağrısını merkezileştirir.
- `src/realtime/useFleetRealtime.ts`: WebSocket açar, ilk `AUTH` mesajında JWT yollar, reconnect uygular; AUTH_OK sonrası REST snapshot'ı çekerken gelen event'leri tamponlar ve daha yüksek `version` değerlerini uygular.
- `src/types.ts` / `src/ui/theme.ts`: API sözleşmesi ve ortak renk paleti.

## Backend eşleşmesi

- Login: `POST /api/v1/auth/login` → `{ accessToken, user, expiresAt }`
- Fleet listesi: `GET /api/v1/fleets` (Bearer JWT)
- İlk ve reconnect snapshot'ı: `GET /api/v1/fleets/{fleetId}/drones` (Bearer JWT)
- Live: `/ws/drones`; ilk mesaj `{ "type": "AUTH", "token": "<JWT>" }`; sonraki `DRONE_STATE` mesajı `drone` snapshot'ını taşır.

Mobil kullanıcının JWT'si `SecureStore` içinde tutulur. Drone device key mobil uygulamaya gönderilmez; yalnız simulator/device -> backend ingest hattında kullanılır. Live mesajları `version` ile birleştirilir; aynı veya daha eski sürüm mevcut snapshot'ı ezemez.

## Bilinen ilk dilim sınırı

Bu ilk dilim kullanıcı/şifre login'i, fleet seçimi, harita marker'ı ve temel drone detay kartını içerir. Filtreler, geçmiş ekranı, detay sayfası, token yenileme endpoint'i ve görsel cihazda gerçek harita anahtarıyla QA sonraki mobil adımlardır. Backend şu an refresh token endpoint'i sunmuyor; JWT bitince kullanıcı yeniden login olmalıdır.
