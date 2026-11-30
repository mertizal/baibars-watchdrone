# DroneWatch

DroneWatch, birden fazla filodaki drone'ları telefondan izlemek için hazırlanmış çalışan bir case uygulaması. Telefon drone'a doğrudan bağlanmaz. Drone simülatörü telemetriyi backend'e yollar; backend veriyi saklar, yetkiyi kontrol eder ve değişiklikleri mobil uygulamaya iletir.

Bu repo bir prod dağıtımı değil. Case'te istenen ana akışları gösterecek kadar gerçek bir backend, mobil uygulama ve simülatör içeriyor. Varsayımlar ve teknik kararların gerekçeleri için [Case Teknik Kararları](CASE_DECISIONS.md), backend ve simülatör akışı için [mimari rehber](docs/backend-simulator-guide.md), WebSocket ayrıntıları için [WebSocket rehberi](docs/websocket-event-architecture.md) var.

## Case teslim dosyaları

- [Case Teknik Kararları](CASE_DECISIONS.md): açıklığa kavuşturulacak sorular, cevap beklerken kullandığımız varsayımlar, mimari kararlar ve sadeleştirmeler.
- [Test ve doğrulama rehberi](TESTING.md): test kapsamı, her test takımını çalıştırma adımları ve manuel demo kontrolü.


- [Demo videosu](demo/demo-drone.mp4): login, filo izinleri, canlı drone güncellemesi ve geçmiş ekranı.

## Uygulama nasıl çalışıyor?

```mermaid
flowchart LR
  Phone[Mobil uygulama] -->|JWT ile REST ve WebSocket| API[Spring Boot backend]
  Sim[Drone simülatörü] -->|Telemetri + X-Device-Key| API
  API --> DB[(PostgreSQL kalıcı volume)]
  API -->|Commit sonrası drone durum mesajı| Phone
```

Backend kullanıcı, fleet, drone, cihaz anahtarı ve telemetri geçmişinin sahibidir. Simulator DB'ye bağlanmaz; gerçek cihaz gibi HTTP isteği yapar. Admin/operator girişleri, filo erişim denetimi, drone ve fleet yönetimi, geçmiş endpoint'leri ve canlı WebSocket backend'dedir. Mobil uygulamada giriş, erişilebilir filo seçimi, harita, çevrimiçi drone listesi, drone detayı ve telemetri/event geçmişi bulunur.

### Demo videosu ve canlı veri

[Demo videosunu izle](demo/demo-drone.mp4). Haritadaki konumlar hardcoded mobil örnekleri değildir. Simulator telemetri üretip backend ingest API'sine yollar. Backend isteği doğrular, snapshot ve geçmişi PostgreSQL'e yazar; commit sonrasında drone durumu WebSocket ile mobil uygulamaya ulaşır. İlk ekran verisi de REST snapshot'ından gelir. Değerler gerçek drone'dan değil simulator'dan üretilir; uygulamadaki canlı akış backend üzerinden gelir.

| Bileşen | Teknoloji | Sorumluluk |
|---|---|---|
| `backend/` | Java 21, Spring Boot, Spring Security, JPA, PostgreSQL | REST API, JWT, yetki, veri saklama, telemetry ingest, WebSocket |
| `simulator/` | Java 21, Spring Boot | Drone hareketi üretme, telemetri gönderme, yerel drone yönetim CLI'sı |
| `mobile/` | Expo SDK 58, React Native, TypeScript | Login, fleet haritası/liste, canlı durum, drone geçmişi |
| `backend/compose.yml` | Docker Compose | Backend, PostgreSQL, simülatör ve mobil geliştirme sunucusu |

## Gerekenler

- Docker Desktop (Compose v2 ile)
- Git
- Node.js ve npm, yalnız mobil uygulamayı Mac'te Docker dışında çalıştıracaksanız
- Java 21, yalnız backend veya simulator'ı Docker dışında çalıştıracaksanız (Maven wrapper repoda)
- iPhone'da Expo Go veya Android cihaz/emülatör

İlk çalıştırmada Docker imajları ve Maven/npm bağımlılıkları indirilir; internet bağlantısı gerekir.

## İlk kurulum

Repo kökünde çalışın:

Repo kökündeki `.env.example` dosyasının adını `.env` olarak değiştirip doğrudan kullanın. Case demosu için OpenSSL ile anahtar üretmek gerekmez; örnek dosya gerekli demo değerlerini içerir. Fiziksel iPhone'da deneyecekseniz `EXPO_PUBLIC_API_URL`, `EXPO_PACKAGER_PROXY_URL` ve `CORS_ALLOWED_ORIGINS` satırlarındaki Mac IP'sini kendi LAN IP'nizle değiştirin.



`.env.example` demo için gerekli her şeyi içerir. Adını `.env` olarak değiştirip doğrudan kullanın. Bu değerler yalnızca yerel case demosu içindir; gerçek sistemlerde ortama özel güçlü sırlar kullanılmalıdır. Yerel `.env` dosyasını repoya eklemeyin.

Mac'in ağ IP'sini öğrenin (örnek: `192.168.1.25`) ve telefondan test edecekseniz `.env` içinde `EXPO_PUBLIC_API_URL` ile `EXPO_PACKAGER_PROXY_URL` değerlerini bu IP'ye göre düzenleyin. Portlar sırasıyla `8091` ve `8092`'dir.

Servisleri başlatın:

```sh
make backend-up
```

Bu komut PostgreSQL, backend API, simulator ve Expo Metro container'larını build edip başlatır. Durum ve loglar:

```sh
docker compose --env-file .env -f backend/compose.yml ps
make backend-logs
make simulator-logs
make mobile-logs
```

Yerel servis adresleri:

- Backend: `http://localhost:8091`
- Swagger UI: `http://localhost:8091/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8091/v3/api-docs`
- Expo Metro: `http://localhost:8092`

İlk `make backend-up` açılışında local backend seed'i demo admin/operator hesaplarını, **2 filo (`IST-01`, `IST-02`)** ve **10 drone (filo başına 5)** oluşturur. Operator yalnız `IST-01`'e atanır; admin ikisini de görebilir. Compose içindeki tek seferlik `dronewatch-simulator-seed` servisi API sağlıklı olduktan sonra bu 10 drone'u simulator state'ine otomatik yazar; uzun çalışan simulator da telemetri göndermeye başlar. **İlk kurulumda ayrıca kullanıcı, filo veya drone oluşturmanız ya da `make simulator-seed-demo` çalıştırmanız gerekmez.** Drone adları `IST-01-DR-01` … `IST-01-DR-05` ve `IST-02-DR-01` … `IST-02-DR-05` şeklindedir.

### Demo test kullanıcıları

| Rol | Kullanıcı adı (e-posta) | Şifre                                           |
|---|---|-------------------------------------------------|
| Admin | `admin@example.test` (veya `.env` içindeki `DEMO_ADMIN_EMAIL`) | password                                        |
| Operator | `operator@example.test` (veya `.env` içindeki `DEMO_OPERATOR_EMAIL`) | password |

Bu iki hesap ilk açılışta otomatik oluşturulur. Repo herkese açık olduğundan çalışan ortak parolaları kaynak koda yazmıyoruz; `.env.example` bilerek yer tutucu içerir. Kurulum sırasında belirlediğiniz parolayı kullanın. Admin tüm filoları, operator kendisine atanmış filoyu görür.

Demo verileri tekrarlanabilir şekilde hazırlanmıştır. Seed komutu veritabanını sıfırlamaz. Container'lardan çıkmak için `make backend-down` kullanın; Postgres ve simulator state volume'leri korunur.

## iPhone'da çalıştırma

1. Telefon ve Mac aynı Wi-Fi ağına bağlı olsun. Mac'te VPN veya istemci izolasyonu açıksa kapatın.
2. `.env` içindeki `EXPO_PUBLIC_API_URL` değerini `http://<MAC_LAN_IP>:8091`, `EXPO_PACKAGER_PROXY_URL` değerini `http://<MAC_LAN_IP>:8092` yapın. Örneğin `http://192.168.1.25:8091` ve `http://192.168.1.25:8092`.
3. `CORS_ALLOWED_ORIGINS` Expo adresini içerecek şekilde ayarlı olmalı. Varsayılan örnek `http://localhost:8092`; fiziksel telefonda gerekirse Mac LAN adresini ekleyin.
4. `make mobile-up` ile Expo'yu başlatın, `make mobile-logs` ile Metro QR/link bilgisini görün.
5. iPhone'da **Expo Go** ile Metro'nun gösterdiği QR kodu okutun. Expo Go uygulamasının SDK sürümü projeye uygun olmalı (bu repo SDK 58 kullanıyor).
6. Giriş ekranında `.env`'de tanımladığınız demo kullanıcı hesabını kullanın. Admin tüm filoları, operator ise kendisine atanmış filoları görür.

Telefon uygulamayı açıyor ama API'ye ulaşamıyorsa önce iPhone Safari'de `http://<MAC_LAN_IP>:8091/actuator/health` adresini deneyin. Erişilemiyorsa IP, Wi-Fi, firewall ve Docker'ın host port yayınını kontrol edin. Harita için iOS native harita sağlayıcısı/anahtarı gerekebilen cihazlarda harita görünümünü ayrıca doğrulayın.

## Drone ekleme ve simülatör komutları

Yeni drone eklemek için yerel demo akışında CLI yeterlidir; kayıt backend API'sinden yapılır ve tek sefer gösterilen cihaz anahtarı simulator'ın özel volume'üne yazılır:

```sh
make simulator-seed FLEET=IST-01 COUNT=1 PREFIX=TOROSLAR
```

Fleet daha önce backend'de oluşturulmuş olmalı. Fleet oluşturmak veya operator'a fleet atamak için admin Swagger/API akışını kullanın. Drone eklemek ve yönetmek için bütün komutlar ve etkileri [CLI rehberinde](docs/cli-command-guide.md) anlatılıyor. En çok kullanılanlar:

```sh
make simulator-list
make simulator-set NAME=TOROSLAR-01 FIELD=mode VALUE=STATIC
make simulator-set NAME=TOROSLAR-01 FIELD=lat VALUE=36.81
make simulator-remove NAME=TOROSLAR-01
make simulator-restore FLEET=IST-01 NAME=TOROSLAR-01
```

`remove` backend kaydını silmez; telemetriyi durdurur ve drone zamanla OFFLINE olur. `restore` cihaz anahtarını döndürür, eski anahtar geçersiz hale gelir. Simulator hareketi, key güvenliği ve ingest akışı için [backend + simulator rehberine](docs/backend-simulator-guide.md) bakın.

## Testler ve doğrulama

Testleri çalıştırmadan önce Docker Desktop açık olsun. Backend test komutu:

```sh
make backend-test
```

Bu komut `backend/` Maven test takımını çalıştırır. Bir kısım entegrasyon testi Testcontainers ile gerçek PostgreSQL container'ı açar; ilk çalıştırma imaj indirebilir. Ayrıntılı test sınıfları, mobil typecheck/test komutları ve uçtan uca manuel kontrol listesi [TESTING.md](TESTING.md) dosyasında.

API isteklerini Swagger UI üzerinden deneyebilir veya [demo videosunu](demo/demo-drone.mp4) izleyebilirsiniz. Videodaki telemetry simulator'dan gelir, backend API tarafından kaydedilir ve WebSocket ile mobil uygulamaya aktarılır; mobilde hardcoded örnek veri gösterilmez. Simulator logları için `make simulator-logs`, backend istek zinciri için `make backend-logs` kullanın. Ham key/token değerleri loglanmaz.

## Dokümanlar


- [Test ve doğrulama rehberi](TESTING.md)
- [Backend ve simulator mimarisi](docs/backend-simulator-guide.md)
- [Make/Simulator CLI komutları](docs/cli-command-guide.md)
- [Backend API ve güvenlik özeti](backend/README.md)
- [Mobil uygulama rehberi](mobile/README.md)
- [Simulator rehberi](simulator/README.md)

## Kapsam sınırı

Bu uygulama case demosu içindir. Simülatör gerçek uçuş kontrolü yapmaz; konum ve sensör verisi üretir. Yerel demo sırları ve geliştirme profili prod güvenlik yapılandırması sayılmaz. Mimari kararlar ve bilinen sınırlar [CASE_DECISIONS.md](CASE_DECISIONS.md) içinde açıklanmıştır.
