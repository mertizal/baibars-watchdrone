# Test ve doğrulama rehberi

Bu rehber backend, mobil ve simulator otomatik testlerini ve manuel demo doğrulamasını kapsar.

## Ön koşullar

- Java 21 (host üzerinde Maven kullanacaksanız)
- Docker Desktop/Compose v2; PostgreSQL entegrasyon testleri Testcontainers kullanır
- Node.js/npm (mobil kontroller için)
- İlk bağımlılık/imaj indirmeleri için internet

## Backend testleri

Repo kökünden:

```sh
make backend-test
```

Eşdeğeri:

```sh
cd backend
./mvnw test
```

Bu test takımı auth/JWT, fleet ve drone servisleri, offline watcher, telemetry doğrulama ve rate limit, device key doğrulama, demo seed ve WebSocket davranışlarını kapsıyor. `TelemetryIngestPersistenceIntegrationTest` ve `DroneWebSocketIntegrationTest` gerçek Spring uygulaması/PostgreSQL entegrasyonunu Testcontainers ile doğrular. Docker çalışmıyorsa Testcontainers entegrasyon testleri başlatılamaz.

Sonuç raporları `backend/target/surefire-reports/` altında oluşur. Yalnız bir sınıfı çalıştırmak için:

```sh
cd backend
./mvnw -Dtest=DroneWebSocketIntegrationTest test
```

## Mobil kontrol ve testler

TypeScript derleme kontrolü:

```sh
cd mobile
npm ci
npm run typecheck
```

Jest komutu yapılandırılmıştır:

```sh
cd mobile
npm test -- --runInBand
```

`src/network/__tests__/api.test.ts`, başarılı JSON ve Bearer header'ını, login 401 mesajını, oturum 401 mesajını ve 403 cevabının aktarılmasını test eder. Jest `jest-expo` preset'i ile çalışır.

## Simulator otomatik testleri

```sh
cd simulator
./mvnw test
```

`DroneRuntimeTest` hareketli drone'un koordinat/yön/pil değişimini ve STATIC modda telemetry'nin sabit alanlarla üretilmesini kontrol eder. `DroneRuntimeRegistryTest` enabled drone'ların aktif olmasını, disabled/silinmiş drone'ların kaldırılmasını ve yinelenen isimlerin reddedilmesini test eder.

## Simulator uçtan uca doğrulaması

Demo üzerinden HTTP telemetry hattını doğrulayın:

```sh
make backend-up
make simulator-seed-demo
make simulator-logs
```

Loglarda başarılı telemetry gönderimini izleyin. Ardından mobilde harita konumunu ve bağlantı durumunu görün. Bir drone'u sabitleyip değişikliği backend'e gönderin:

```sh
make simulator-set NAME=IST-01-DR-01 FIELD=mode VALUE=STATIC
make simulator-set NAME=IST-01-DR-01 FIELD=lat VALUE=36.81
make simulator-set NAME=IST-01-DR-01 FIELD=lng VALUE=34.58
```

Mobilde marker/snapshot değişmeli; drone detayında telemetry geçmişinde yeni ölçümler görülmeli. Sonra `MOVING` ile hareketi tekrar açabilirsiniz. `STATIC`, konumu otomatik ilerletmez ama telemetri göndermeyi sürdürür.

## Uçtan uca kontrol listesi

1. Backend ve simulator container'larının sağlıklı olduğunu `docker compose --env-file .env -f backend/compose.yml ps` ile kontrol edin.
2. Admin hesabıyla giriş yapıp tüm erişilebilir filoları ve drone'ları görüntüleyin.
3. Operator hesabıyla giriş yapıp yalnız atanmış filonun göründüğünü doğrulayın.
4. Bir drone seçip anlık değerleri ve geçmiş ekranını açın.
5. `simulator-set` ile koordinat veya status değiştirin; WebSocket güncellemesini bekleyin.
6. Drone geçmişinde yeni telemetri/event kaydını doğrulayın.
7. `make backend-down` ve `make backend-up` ile backend'i yeniden başlatın; PostgreSQL volume korunduğu için kayıtların kaldığını doğrulayın.
8. Simulator gönderimini durdurursanız offline eşiğinden sonra drone'un OFFLINE olmasını gözlemleyin.

## Otomatik testin dışında kalanlar

Bu ortamda simulator `./mvnw test` Maven'ın `~/.m2/repository/.locks` altındaki kilit dosyasını açamaması; mobil `npm test -- --runInBand` ise `npm` komutu bulunmaması nedeniyle çalıştırılamadı. Gerçek iPhone/Android ekran boyutları, Expo Go sürüm uyumu, Wi-Fi ve native harita görünümü de manuel kontrol ister. Mobil testler API yardımcı fonksiyonunu kapsar; uygulama ekranlarının cihaz üstü uçtan uca testinin yerini tutmaz.
