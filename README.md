# DroneWatch

Drone filo izleme case'i için monorepo. İlk geliştirme dilimi backend'de başlayacaktır.

## Yapı

- `backend/`: REST, telemetri ingest, PostgreSQL, kimlik/yetki ve WebSocket
- `simulator/`: Backend'e HTTP ile telemetri gönderen bağımsız cihaz simülatörü
- `mobile/`: Expo / React Native izleme istemcisi
- `infra/`: Compose ve demo seed verisi
- `docs/`: Ekran görüntüleri ve demo teslimleri

## Backend geliştirme

Java 21 ve Maven gerekir. `cd backend && mvn spring-boot:run` ile başlatılır. Testler `cd backend && mvn test` komutuyla çalıştırılır. Veritabanı bağlantısı ve uygulama yapılandırması eklenecek.
