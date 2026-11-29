# DroneWatch Backend ve Simulator Rehberi

> Bu rehber mevcut codebase'in nasıl çalıştığını, iki uygulamanın sorumluluklarını ve önemli teknik kararların gerekçelerini açıklar. Backend ile simulator kodunu birlikte okumak için hazırlanmıştır. Mobil istemci henüz bu rehberin kapsamı değildir; en sonda mobilin bağlanacağı noktalar özetlenir.

## 1. Sistemin kısa resmi

DroneWatch üç container ile çalışır: PostgreSQL kalıcı veriyi tutar, Spring Boot backend API iş kurallarını uygular, simulator ise backend'e gerçek drone gibi telemetry gönderir. Simulator backend veritabanına doğrudan bağlanmaz. İki uygulamanın ana sözleşmesi HTTP telemetry API'si ve cihaz başına verilen `X-Device-Key` kimliğidir.

```mermaid
flowchart LR
  CLI[Simulator yönetim komutları] -->|Admin JWT: kayıt / liste / anahtar döndürme| API[Backend API]
  CLI -->|Drone config + cihaz anahtarı| STATE[(Özel simulator state volume)]
  STATE --> SIM[Simulator çalışma servisi]
  SIM -->|POST /api/v1/ingest/telemetry<br/>X-Device-Key| API
  API -->|JPA / transaction| DB[(PostgreSQL)]
  API -->|commit sonrası DroneStateChangedEvent| WS[WebSocket oturumları]
  API -->|JSON response 200 / 202| SIM
  APP[Mobil istemci] -->|JWT ile WebSocket + REST snapshot| API
```

**Yetki ve veri sahipliği:** Backend; kullanıcı, fleet, drone kaydı, cihaz anahtarı hash'i, anlık drone snapshot'ı ve geçmiş telemetry/event kayıtları için tek otoritedir. Simulator yalnızca yerel çalıştırma durumunu ve cihaz anahtarını korur; backend'in iş veritabanını kopyalamaz.

## 2. Repository ve çalıştırma modeli

| Parça | Kodun yeri | Ana görevi |
|---|---|---|
| Backend | `backend/src/main/java/com/dronewatch/api` | Kimlik doğrulama, yetki, fleet/drone yönetimi, telemetry, geçmiş, WebSocket |
| Simulator | `simulator/src/main/java/com/dronewatch/simulator` | Drone konum/hareket değerlerini üretip backend'e göndermek, demo yönetim komutları |
| Compose | `backend/compose.yml` | API, simulator ve PostgreSQL container'larını aynı ağda çalıştırmak |
| Komutlar | Kök `Makefile` | Günlük işlemleri kısa komutlara çevirmek |
| Yapılandırma örneği | Kök `.env.example` | Yerel sırların hangi adlarla tanımlanacağını göstermek; gerçek `.env` ignore edilir |

Başlatma `make backend-up`, loglar `make backend-logs` ve `make simulator-logs` ile izlenir. Compose içindeki API yalnız `127.0.0.1:8080`'e, PostgreSQL yalnız `127.0.0.1:5432`'ye yayınlanır. Container'lar birbirine servis adlarıyla erişir; simulator URL'si `http://dronewatch-backend-api:8080`'dir. API sağlıklı olmadan simulator, PostgreSQL sağlıklı olmadan API başlamaz.

## 3. Backend'in domain sınırları

Backend paketleri teknik katmanlar ve iş alanları şeklinde düzenlenmiştir. Controller HTTP'yi, service iş akışını, repository veri erişimini, model kalıcı domain verisini, DTO ise dış API sözleşmesini taşır.

### Auth ve ortak altyapı

- `auth`: login endpoint'i, parola kontrolü ve JWT üretimi. JWT kullanıcı/operatör/admin erişimini taşır.
- `common/security`: cihaz anahtarı üretimi ve SHA-256 hash işlemi. Ham cihaz anahtarını veritabanında tutmamak, DB sızıntısında anahtarın doğrudan kullanılmasını önler.
- `common/config/SecurityConfig`: endpoint erişim politikaları, JWT resource server ve CORS. Telemetry endpoint'i Spring Security'de anonim çağrılabilir; kimliği kendi `X-Device-Key` doğrulamasıyla kurar. Admin ve mobil kullanıcı API'leri JWT ister.
- `common/logging/RequestCorrelationFilter`: her HTTP isteğine güvenli `X-Correlation-ID` verir veya gelen güvenli değeri kullanır. Böylece tek isteğin farklı class logları bir arada bulunur.
- `common/model/BaseEntity`: UUID ve ortak oluşturulma/güncellenme alanlarının ortak temeli.

**Neden iki kimlik yöntemi var?** İnsan kullanıcı login olup kısa ömürlü JWT taşır; drone sürekli kullanıcı gibi login olamaz ve sadece kendi telemetry yetkisine sahip cihaz anahtarı taşır. Tek bir geniş yetkili kullanıcı token'ını her drone'a vermek anahtar sızıntısının etkisini büyütürdü. Cihaz anahtarı sızarsa yalnız ilgili drone'un anahtarı döndürülebilir.

### Fleet ve drone

- `Fleet`: drone'ların operasyonel grubu.
- `Drone`: backend'deki gerçek kayıt. Fleet'e bağlıdır; cihaz anahtarının hash'ini, güncel konumu, pil/hız/irtifa/yönü, operasyonel `status`, bağlantı `connectivity`, son görülme/telemetry zamanlarını ve `version` değerini taşır.
- `DroneProvisioningService`: tekli/toplu drone oluşturma ve cihaz anahtarı döndürme. Toplu oluşturma tek transaction içindedir; bir drone kaydı başarısız olursa toplu işlem kısmi kalmaz.
- `FleetService`, `DroneService`: JWT sahibinin erişebildiği fleet ve snapshot bilgilerini döndürür; erişim kapsamını kontrol eder.
- `ConnectivityWatcher`: uzun süre telemetry görmeyen ONLINE droneları OFFLINE yapar. Bu iş operasyonel `status` değerini (ör. `IN_FLIGHT`) değiştirmez.

**`status` ile `connectivity` neden ayrı?** `IN_FLIGHT` drone bağlantısını kaybedebilir; `OFFLINE` ise drone'un uçuş durumunu bilmediğimizi anlatır. Tek alan olsaydı bağlantı kaybı operasyonel durumu siler veya yanlış bilgi üretirdi.

### Telemetry ve geçmiş

- `TelemetryIngestController`: `POST /api/v1/ingest/telemetry` HTTP giriş noktası. Header'dan `X-Device-Key`, gövdeden doğrulanmış telemetry DTO'su alır.
- `DeviceKeyAuthenticator`: anahtarı hash edip drone'u bulur; işlemde güncel anahtarın hâlâ geçerli olduğunu satır kilidinden sonra tekrar denetler.
- `TelemetryRateLimiter`: drone başına kısa burst'e izin veren, sürekli ingest hızını sınırlayan token bucket uygular.
- `TelemetryIngestService`: ingest işleminin transaction sınırı ve iş akışı. Duplicate kontrolü, geçmiş kaydı, güncel snapshot, connectivity/status event'leri ve WebSocket domain event'ini koordine eder.
- `TelemetryRecord`: her yeni `droneId + ts` ölçümünün geçmiş kaydıdır. `receivedAt` backend'in ölçümü aldığı zamanı, `ts` drone'un ölçüm zamanını ifade eder.
- `DroneEvent`: anlamlı durum/bağlantı değişikliklerinin geçmişidir; her pozisyon ölçümünü event'e çevirmek yerine değişiklikleri kaydeder.

**İki zaman neden gerekli?** Ağ gecikmesi veya yeniden deneme yüzünden eski ölçüm geç ulaşabilir. Ölçümü geçmişte saklayabiliriz (`ts`), fakat mevcut harita snapshot'ını daha eski konuma geri almamak için yalnız `ts` daha yeni ise snapshot ilerletilir. `receivedAt` ise bağlantı canlılığını belirlemek içindir.

### Realtime/WebSocket

- `DroneStateChangedEvent`: commit edilmesi beklenen yeni snapshot'ı ve çağrının correlation ID'sini taşır.
- `RealtimeWebSocketConfig`: WebSocket endpoint'ini ve handler'ı kaydeder.
- `RealtimeAuthorizationService`: WebSocket AUTH mesajındaki JWT'yi doğrular, kullanıcının erişebildiği fleet kapsamını üretir.
- `DroneWebSocketHandler`: 5 saniyede AUTH isteme, PING/heartbeat, yetki kapsamını yenileme ve uygun fleet'e `DRONE_STATE` yayınlama görevlerini üstlenir.

Event önce uygulama içi Spring event olarak yayımlanır; doğrudan socket gönderimi transaction içinde yapılmaz. Handler'daki `@TransactionalEventListener(AFTER_COMMIT)`, veritabanı commit'i başarılı olduktan sonra çalışır. Commit başarısız olursa istemciye hiç kaydedilmemiş bir state gönderilmez.

## 4. Yeni drone kaydı ve ilk uçuş

Yeni drone kaydında iki farklı API kimliği vardır. Geçici yönetim CLI'sı admin JWT kullanır; sonrasında sürekli çalışan simulator yalnız her drone'a ait cihaz anahtarını kullanır.

```mermaid
sequenceDiagram
  participant U as Geliştirici / Makefile
  participant C as SimulatorCommands (tek seferlik CLI)
  participant A as Backend API
  participant D as PostgreSQL
  participant S as LocalDroneStore / volume
  participant T as TelemetrySimulationService

  U->>C: make simulator-seed FLEET=IST-01 COUNT=1 PREFIX=ONE-DRONE
  C->>A: POST /auth/login (admin bilgileri)
  A-->>C: Admin JWT
  C->>A: GET /fleets, GET fleet/drone snapshot'ları
  C->>A: POST /fleets/{id}/drones/bulk (Bearer JWT)
  A->>D: Drone + cihaz anahtarı hash'ini transaction ile kaydet
  A-->>C: Drone ID + ham cihaz anahtarı (yalnız ilk kez)
  C->>S: UUID, fleet, isim, başlangıç durumu ve anahtarı atomik kaydet
  T->>S: Son state'i tick'te tekrar oku
  T->>A: Telemetry POST + X-Device-Key
  A->>D: Doğrula, geçmiş/snapshot kaydet, commit
```

`SimulatorCommands` seed sırasında fleet adını backend'den bulur, backend'in bulk provisioning endpoint'ini çağırır ve yalnız dönen anahtarı simulator state'ine yazar. Bir kere gösterilen anahtarın hash'i backend DB'de bulunur; backend aynı ham anahtarı tekrar okuyamaz. Anahtar local state volume'ünden silinirse `restore` anahtarı döndürüp yeni değeri yazar; eski anahtar geçersiz olur.

**Neden simulator doğrudan DB'ye yazmıyor?** API kuralları (fleet varlığı, isim eşsizliği, anahtar üretimi/hash'i ve atomiklik) tek yerde uygulanır. Simulator SQL şemasına bağlansaydı backend migration'larına sıkı bağlanır, güvenlik sırları çoğalır ve üretilen her yeni istemci aynı DB erişimini isterdi.

**Sınır:** Backend bulk transaction'ı ile simulator volume dosya yazımı ortak bir dağıtık transaction değildir. Çok nadir bir disk yazma hatasında backend kaydı oluşup yerel sim kaydı yazılmamış olabilir. `restore` backend'de anahtarı döndürerek bu durumu kurtarır.

## 5. Telemetry isteğinin backend içindeki tam akışı

```mermaid
flowchart TD
  S[Simulator: tick ve payload üretimi] --> C[BackendTelemetryClient: HTTP POST]
  C --> F[RequestCorrelationFilter: correlation ID + response header]
  F --> V[Spring MVC: JSON parse ve Bean Validation]
  V --> CT[TelemetryIngestController]
  CT --> TX[TelemetryIngestService: @Transactional başlat]
  TX --> TS{ts, server now + 2 dk'dan ileride mi?}
  TS -->|Evet| E400[400 BAD_REQUEST]
  TS -->|Hayır| AUTH[DeviceKeyAuthenticator: key hash lookup]
  AUTH -->|bulunamadı| E401[401 UNAUTHORIZED]
  AUTH --> RL[TelemetryRateLimiter]
  RL --> LOCK[SELECT drone FOR UPDATE + hash'i tekrar doğrula]
  LOCK --> DUP{Aynı drone + ts zaten var mı?}
  DUP -->|Evet| DEDUPE[Geçmişi çoğaltma; lastSeen/connectivity güncelle]
  DUP -->|Hayır| HIST[TelemetryRecord geçmiş satırını ekle]
  HIST --> NEWEST{ts mevcut snapshot'tan yeni mi?}
  NEWEST -->|Evet| SNAP[Drone anlık alanlarını ilerlet; status değişimini event yap]
  NEWEST -->|Hayır| KEEP[Anlık snapshot eski zamana dönmez]
  SNAP --> SAVE[Drone/Event kaydet ve flush]
  KEEP --> SAVE
  DEDUPE --> SAVE
  SAVE --> COMMIT{Transaction commit başarılı mı?}
  COMMIT -->|Hayır| ROLLBACK[Rollback; WebSocket event'i yayınlanmaz]
  COMMIT -->|Evet| AFTER[AFTER_COMMIT DroneStateChangedEvent listener]
  AFTER --> SCOPE{JWT kapsamı ilgili fleet'e erişiyor mu?}
  SCOPE -->|Evet| WS[DRONE_STATE WebSocket mesajı]
  SCOPE -->|Hayır| FILTER[Bu istemciye yayın yok]
  AFTER --> HTTP[Controller HTTP 202; duplicate ise 200]
  HTTP --> S
```

### Akıştaki kritik kararlar

1. **Cihaz anahtarını hash ederek arama:** DB'de ham anahtar saklanmaz; eşleşme için aynı SHA-256 hex hash hesaplanır. DB yedeği sızarsa anahtar doğrudan kullanılabilir halde olmaz.
2. **Önce anahtarla bulup ardından ID ile kilitleme:** İlk sorgu `identifiedDrone` döndürür. `FOR UPDATE` satır kilidi aynı drone'da eşzamanlı ingest'leri sıraya koyar. Kilitten sonra cihaz hash'i yeniden kontrol edilir; arada anahtar döndürülmüşse eski credential ile devam edilmez. İkinci sorgu gereksiz gibi görünse de yarış durumunu ve stale entity sorununu önler.
3. **Rate limit:** Flood veya yanlış yapılandırılmış simülatör DB'yi ve API'yi sınırsız yükleyemesin diye drone başına hız limiti var. Ölçüm/metrics sistemi eklenmemiştir.
4. **Duplicate idempotency:** Ağ cevabı kaybolup aynı timestamp tekrar yollanırsa geçmişe aynı ölçüm ikinci kez yazılmaz. Yine de last-seen zamanı güncellenir; varsa drone ONLINE'a döner.
5. **Eski telemetry geçmişte saklanır:** Ölçüm kronolojisini koruruz; snapshot'ı `ts` sıralamasına göre ileri taşırız. Bu kontrol olmasa geç ulaşmış paket haritadaki drone'u geçmiş konuma sıçratırdı.
6. **`version` snapshot sürümüdür:** Her drone state değişikliğinde JPA `@Version` artırır. İstemci snapshot ile WebSocket event'lerini birleştirirken hangisinin daha yeni olduğunu anlayabilir. `ts` ölçüm zamanıdır ve ingest sırasıyla her zaman artmayabilir; `version` backend'in kabul ettiği state sırasını ifade eder. Her telemetry'nin `version` artırması, mevcut entity dirty-checking ve `lastSeenAt`/snapshot değişikliklerinin sonucu olabilir; anlamı "ölçüm sayısı" değildir.
7. **Commit'ten sonra socket yayını:** Rollback halinde mobil uygulamaya hayali state gitmez. Mesajda ham cihaz anahtarı veya admin bilgisi bulunmaz.

## 6. Telemetry geçmişi, snapshot ve offline ayrımı

Backend `TelemetryRecord` ile her eşsiz ölçümü saklar; `Drone` ise harita/snapshot endpoint'lerinin hızlı döndürebileceği son kabul edilmiş state'i tutar. Her ekran açılışında geçmiş tablosundaki bütün kayıtları taramak pahalı olurdu. Snapshot geçmişin yerine geçmez; ikisi farklı okuma ihtiyacını karşılar.

`ConnectivityWatcher`, `lastSeenAt` yaşını belirli aralıkla tarar. Eşik aşılırsa satırı kilitleyip tekrar kontrol eder; böylece tam o sırada yeni ingest geldiyse yanlış OFFLINE kararı vermemeye çalışır. OFFLINE değişimi de domain event olarak yayınlanır. Yeni geçerli telemetry drone'u tekrar ONLINE yapar.

```mermaid
stateDiagram-v2
  [*] --> OFFLINE
  OFFLINE --> ONLINE: geçerli telemetry / lastSeenAt güncellenir
  ONLINE --> OFFLINE: eşik aşıldı + watcher tekrar kontrol eder
  state "Operasyonel status (ayrı alan)" as Ops {
    [*] --> IN_FLIGHT
    IN_FLIGHT --> RETURNING: yeni telemetry status'u
    RETURNING --> LANDED: yeni telemetry status'u
  }
```

Operasyonel status ve bağlantı durumu birbirinden bağımsızdır. `OFFLINE + IN_FLIGHT` "son bilinen durumda uçuşta idi, şimdi bağlantı yok" demektir.

## 7. WebSocket oturumunun çalışma mantığı

Mobil istemci `/ws/drones` bağlantısını açınca ilk 5 saniyede `AUTH` mesajıyla JWT gönderir. Backend token'ı doğrular, erişilebilir fleet ID'lerini session belleğinde tutar ve `AUTH_OK` döndürür. Yeni drone event'inde token/hesap yetkisi tekrar kontrol edilip yalnız ilgili fleet yetkisi olan oturuma `DRONE_STATE` gönderilir. 15 saniyede heartbeat çıkar; token süresi veya yetki geçersizliği durumunda socket kapatılır.

```mermaid
sequenceDiagram
  participant M as Mobil istemci
  participant W as DroneWebSocketHandler
  participant R as RealtimeAuthorizationService
  participant E as AFTER_COMMIT event
  M->>W: WebSocket connect
  W-->>M: AUTH için 5 saniye
  M->>W: {type: AUTH, token: JWT}
  W->>R: JWT doğrula + fleet erişimini yükle
  R-->>W: user/role/fleet scope
  W-->>M: AUTH_OK + expiresAt
  E->>W: yeni drone snapshot + correlationId
  W->>R: token ve güncel scope'u yenile
  W-->>M: DRONE_STATE, sadece izinli fleet için
  W-->>M: 15 sn aralıkla HEARTBEAT
```

**Mobil REST snapshot'ı neden ayrıca gerekli?** WebSocket geçmiş mesaj kuyruğu değildir; istemci kapalıyken event kaçabilir. Yeniden bağlanmada mobil REST'ten güncel fleet snapshot'ını alır, o sırada gelen WebSocket event'lerini geçici tamponlar ve snapshot'ın `version`'ı ile event `version`'larını kıyaslayıp eski olanları atar. Böylece snapshot HTTP isteği sürerken gelen değişiklik kaybolmaz. İş akışı `mobile/src/realtime/useFleetRealtime.ts` içinde uygulanmıştır; ayrıntılı mesaj sözleşmesi ve event açıklaması için [`websocket-event-architecture.md`](websocket-event-architecture.md) dosyasına bak.

## 8. Simulator domaini ve çalışma döngüsü

Simulator da Spring Boot uygulamasıdır ama backend'in domain tablolarını paylaşmaz. Temel class rolleri:

| Class | Görevi |
|---|---|
| `SimulatorApplication` | Spring uygulamasını başlatır; `seed`, `seed-demo`, `restore`, `list`, `set`, `remove` gibi tek seferlik CLI alt komutlarını ayırır. |
| `SimulatorCommands` | Admin JWT ile backend yönetim endpoint'lerini çağırır; konfigürasyonu oluşturur/listeleyip değiştirir. Uzun çalışan simulator container'ı admin parolası almaz. |
| `SimulatorProperties` | Backend adresi, tick süresi, HTTP timeout'u, pil tüketimi gibi ayarları verir. |
| `SimulatedDroneConfig` | Yerel simülasyon tanımı: backend drone UUID/fleet UUID, isim, cihaz anahtarı, koordinat, uçuş değerleri, status, mode ve enabled. |
| `FlightStatus` / `MotionMode` | Uçuş durumunu (`IN_FLIGHT`, `LANDED` vb.) ve otomatik hareket davranışını (`MOVING`, `STATIC`) ayırır. |
| `DroneRuntime` | Bir config'i çalışan simülasyon state'ine çevirir; `next(...)` her tick için bir sonraki telemetry değerini üretir. |
| `DroneRuntimeRegistry` | Config listesini runtime'larla eşler; eklenen config başlar, değişen config yeni runtime alır, kaldırılan/disabled config gönderimi keser. |
| `LocalDroneStore` | JSON state'i güvenli/atomik yazar; mümkünse dosya izinlerini sadece sahibi okuyup yazacak hale getirir. |
| `TelemetryPayload` | Backend'e yollanacak cihaz telemetry sözleşmesi. Backend kimliği `X-Device-Key` header'ından çözdüğü için drone ID gövdeye konmaz. |
| `TelemetrySimulationService` | Her tick state'i yeniden yükler, aktif drone'larda payload üretip async gönderir; aynı drone için paralel istek engeli ve retry/backoff uygular. |
| `BackendTelemetryClient` | HTTP endpoint, JSON, `X-Device-Key` ve `X-Correlation-ID` header'ını kurup isteği yollar. |

```mermaid
flowchart TD
  T[@Scheduled tick: varsayılan 2000 ms] --> LOAD[LocalDroneStore.load]
  LOAD -->|bozuk/okunamayan dosya| HOLD[Son geçerli runtime'ları koru, bu tick'i atla]
  LOAD --> REG[DroneRuntimeRegistry.synchronize]
  REG --> ACTIVE[enabled drone runtime'larını al]
  ACTIVE --> RETRY{retry zamanı gelmiş mi?}
  RETRY -->|Hayır| SKIP[Bu tick gönderme]
  RETRY -->|Evet| BUSY{Bu drone için istek uçuşta mı?}
  BUSY -->|Evet| SKIP
  BUSY -->|Hayır| NEXT[DroneRuntime.next: hareket/pil/status değerleri]
  NEXT --> SEND[BackendTelemetryClient.send async]
  SEND --> RESULT{HTTP 200/202 mi?}
  RESULT -->|Evet| OK[retry state temizle, başarıyı logla]
  RESULT -->|Hayır / exception| BACKOFF[2, 4, 8, 16, 30 sn'e kadar + jitter]
  BACKOFF --> RETRY
```

**Neden her tick dosya yeniden okunuyor?** `set` ve `remove` komutları çalışan container'ın özel state dosyasını değiştirir. Yeniden deploy/restart gerektirmeden bir sonraki tick'te yeni config görülür. Okuma başarısız olursa son geçerli drone set'i korunur; bozuk dosya yüzünden bütün çalışan dronelar yanlışlıkla boşaltılmaz.

**Neden HTTP async ve in-flight kilidi var?** İstek 2 saniyeden uzun sürerse senkron gönderim tick thread'ini bekletir, diğer droneların telemetry'si de gecikir. Async gönderim tick'i serbest bırakır; `inFlight` aynı drone'dan sınırsız paralel istek birikmesini önler. Backoff API kesintisinde her iki saniyede bir tekrar deneyerek backend'i daha da boğmayı azaltır.

**`MOVING` ve `STATIC`:** `MOVING` koordinatı/pili ilerletip uçuşu gösterir. `STATIC` sabit ölçümü düzenli göndermeye devam eder; bağlantı ONLINE kalır. Bir drone'u tamamen susturmak için `remove` gerekir, çünkü yalnızca STATIC yapmak offline anlamına gelmez.

## 9. Simulator komutları: backend kaydı ile yerel çalışma state'i

| Komut | Ne yapar | Backend'e etkisi |
|---|---|---|
| `make simulator-seed FLEET=IST-01 COUNT=1 PREFIX=ONE-DRONE` | Yeni drone yaratır, key'i özel state'e koyar, sim başlar | Backend'de yeni kayıt oluşur |
| `make simulator-seed-demo` | Backend'de önceden seed edilmiş 10 demo drone'un key'lerini env'den alıp sim state'e koyar | Yeni kayıt açmaz |
| `make simulator-list` | Yerel simulator state'ini listeler | Salt okunur |
| `make simulator-set NAME=... FIELD=... VALUE=...` | Konum, pil, irtifa, hız, yön, status veya mode değiştirir | Backend kayıt yaratmaz; değişiklik yeni telemetry ile ulaşır |
| `make simulator-remove NAME=...` | Yalnız simulator listesinden çıkarır | DB kaydı ve tarihçe kalır; telemetry kesilir, watcher offline yapar |
| `make simulator-restore FLEET=... NAME=...` | Mevcut backend drone'un key'ini döndürür, yerel state'e yeniden koyar | Eski key iptal, backend drone kaydı aynı kalır |

**`remove` neden fiziksel DB silme değil?** Geçmiş telemetry ve event kayıtları denetlenebilir kalmalıdır. Fiziksel silme geçmişi koparır ve audit davranışını belirsizleştirir. Geçici olarak simülasyonu durdurmak için local config'ten çıkarmak yeterlidir. Uygulamada ayrı bir backend drone-delete endpoint'i mevcut değildir.

## 10. Güvenlik ve sırların nerede durduğu

- Admin e-posta/parolası sadece seed/restore gibi tek seferlik provisioning komutuna aktarılır; uzun yaşayan simulator container'ına verilmez.
- Her drone farklı rastgele cihaz anahtarı alır. Backend yalnız hash saklar, simulator ham key'i private Docker volume'de kullanır.
- `simulator/local-drones.json`, `.env` ve kök `.docx` dosyaları Git tarafından ignore edilir. Bunlar public repository'ye eklenmemelidir.
- Loglar raw key, parola, JWT ve telemetry gövdesi içermez. Simulator `X-Correlation-ID: sim-<drone UUID>` gönderir; backend bunu response'a taşır ve logları ilişkilendirir.
- Container'lar root olmayan kullanıcılarla çalışır; host portları localhost'a bind edilir.
- `local` profili Swagger/demo seed gibi geliştirme kolaylıklarını açar. Bu profil üretim güvenlik varsayımı değildir.

## 11. Logları okuyarak bir isteği izleme

```sh
# Simulator'ın gönderme sonucu
make simulator-logs

# Backend'in tüm API logları
make backend-logs

# Tek drone/isteğin tüm backend aşamaları (UUID'yi list çıktısından al)
make backend-logs | grep 'sim-<DRONE_UUID>'

# Drone UUID'si biliniyorsa MDC drone alanına göre arama
docker compose --env-file .env -f backend/compose.yml logs -f dronewatch-backend-api | grep 'drone=<DRONE_UUID>'
```

Log satırı başındaki `corr` aynı HTTP isteğini, `drone` ilgili drone'u, `fleet` erişim grubunu, `ws` WebSocket session'ını tanımlar. Controller isteğin ilk anında henüz drone'u bilmediği için ilk satırda drone alanı `none` olabilir; correlation ID o satırı da akışa bağlar. Geçerli WebSocket client yoksa event logunda `connectedClients=0` görünür; bu DB commit'in başarılı ama mobil socket yayınının alıcısı olmadığını belirtir.

Bir istek log dizisi kabaca şöyledir:

```text
Telemetry controller entered
Telemetry ingest started
Device key authenticated (droneId/fleetId)
Telemetry device identified; acquiring drone row lock
Telemetry rate limit accepted; locking drone row
Drone row locked and device key revalidated
Telemetry history record staged for persistence
Telemetry snapshot and events flushed
After-commit drone state event received
Telemetry controller completed (HTTP 202, duplicate ise 200)
HTTP POST ... completed
```

## 12. Kod okuma rotası

1. `backend/compose.yml` ve `Makefile`: hangi servislerin nasıl çalıştığını gör.
2. `backend/.../drone/model/Drone.java`, `fleet/model/Fleet.java`, `history/model/*`: kalıcı domaini tanı.
3. `backend/.../drone/service/DroneProvisioningService.java`: backend drone oluşturma ve cihaz anahtarı yaşam döngüsü.
4. `simulator/.../command/SimulatorCommands.java`: seed komutunun CLI'dan backend'e ve local state'e gidişi.
5. `simulator/.../service/TelemetrySimulationService.java`, sonra `DroneRuntime.java`: tick ve payload üretimi.
6. `simulator/.../backend/BackendTelemetryClient.java`: HTTP sınırı.
7. `backend/.../ingest/controller/TelemetryIngestController.java`, sonra `TelemetryIngestService.java`: gelen telemetry'nin tam iş akışı.
8. `DeviceKeyAuthenticator`, repository'ler ve `TelemetryRecord`/`DroneEvent`: kimlik, kilit, kalıcılık.
9. `DroneStateChangedEvent`, `DroneWebSocketHandler`, `RealtimeAuthorizationService`: commit sonrası istemci yayını.
10. `ConnectivityWatcher`: telemetry kesilince ONLINE'dan OFFLINE'a geçiş.

Mobil istemci iki farklı kimliği birbirinden ayırır: kullanıcı REST/WebSocket için JWT taşır; drone cihaz anahtarı yalnız simulator/cihazdan ingest içindir. Mobil harita drone snapshot'ını REST'ten alır, güncellemeleri yetkilendirilmiş WebSocket `DRONE_STATE` mesajlarından işler. Drone geçmişi de REST telemetry ve event endpoint'lerinden okunur.
