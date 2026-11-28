# DroneWatch

Drone filo izleme case'i için monorepo. Backend ve simulator geliştirme aşamasındadır.

## Yapı

- `backend/`: REST, telemetri ingest, PostgreSQL, kimlik/yetki ve WebSocket
- `simulator/`: Backend'e HTTP ile telemetri gönderen bağımsız cihaz simülatörü ve yerel yönetim komutları
- `mobile/`: Expo / React Native izleme istemcisi
- `backend/compose.yml`: Yerel backend + simülatör + PostgreSQL + Expo geliştirme sunucusu Compose yığını
- `docs/`: Backend ve simulator mimari rehberi, ekran görüntüleri ve demo teslimleri

Backend ve simulator domainlerini, istek akışlarını ve teknik kararları öğrenmek için [Backend + Simulator Mimari Rehberi](docs/backend-simulator-guide.md) dokümanını okuyun.

## Backend geliştirme

Önce `.env.example` dosyasını `.env` olarak kopyalayıp yerel değerleri doldur. `.env` Git tarafından yok sayılır.

- `make db-up`: `dronewatch-postgres` container'ını başlatır.
- `make backend-up`: `dronewatch-backend-api`, `dronewatch-simulator` ve Postgres'i başlatır.
- `make backend-down`: Compose container'larını durdurur; veritabanı volume'ünü korur.
- `make backend-test`: Backend testlerini çalıştırır.
- `make backend-logs`: API loglarını izler.
- `make mobile-up`: Expo/Metro geliştirme sunucusunu container olarak başlatır.
- `make mobile-logs`: Expo geliştirme sunucusu loglarını izler.

Yerel profilde Swagger UI `http://localhost:8091/swagger-ui.html`, OpenAPI JSON `http://localhost:8091/v3/api-docs` adresindedir. Swagger UI API container'ının içinde sunulur; ayrı bir container değildir. Demo fleet için `make simulator-seed-demo` çalıştırıp simülatör kayıt dosyasını oluşturun. Yeni drone'ları `make simulator-seed FLEET=IST-01 COUNT=5` ile backend'e kaydedip simülatöre ekleyebilirsiniz.

Simülatör komutları: `make simulator-list`, `make simulator-set NAME=... FIELD=... VALUE=...`, `make simulator-remove NAME=...` ve `make simulator-restore FLEET=... NAME=...`. `remove` backend geçmişini silmez; telemetriyi keserek drone'un OFFLINE olmasını sağlar. Komutların ayrıntısı [simulator/README.md](simulator/README.md) içindedir.
