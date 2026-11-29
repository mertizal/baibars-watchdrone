# DroneWatch CLI Komut Rehberi

Bu dosya kök `Makefile` içindeki komutları ve simulator'ın tek seferlik yönetim komutlarını açıklar. Komutlar proje kök dizininde (`baibars-case`) çalıştırılır. Örneğin:

```sh
cd /Users/mertizal/Developer/baibars-case
make backend-up
```

## Yeni bir drone eklemek için CLI yeterli mi?

**Bu yerel simulator senaryosunda evet:** tek `make simulator-seed` komutu hem backend’de drone kaydı açar hem dönen cihaz anahtarını simulator’ın özel state volume’üne kaydeder. Uzun çalışan simulator açıksa bir sonraki tick’te drone telemetry göndermeye başlar.

```sh
make simulator-seed FLEET=IST-01 COUNT=1 PREFIX=TOROSLAR
```

İşlem kabaca şu adımları yapar:

1. `.env` içindeki demo admin bilgileriyle backend’e login olur.
2. `IST-01` adlı fleet’i bulur. Fleet daha önce oluşturulmuş olmalıdır.
3. Backend’in bulk drone provisioning API’sine bir drone kaydı isteği gönderir.
4. Backend drone ID ve **yalnız bu işlemde dönen** ham device key’i verir. Backend veritabanında ham anahtar yerine hash saklanır.
5. CLI device key’i, adı, başlangıç konumu ve simülasyon ayarlarıyla simulator volume’üne yazar.
6. Çalışan simulator bu state dosyasını düzenli okur ve telemetry gönderir.

Sonuç drone adı `TOROSLAR-01` olur. Fleet, backend, `.env`, Docker ve simulator container’ı zaten hazırsa ek bir manuel backend kaydı veya SQL müdahalesi gerekmez.

### Ön koşullar ve dikkat edilecekler

- Kök `.env` bulunmalı ve gerekli DB/JWT/demo admin ayarları tanımlı olmalı. Gerçek `.env` Git’e eklenmemelidir.
- Backend’in erişebildiği bir fleet adı kullanmalısın. Yeni fleet CLI’de bu komutla oluşturulmuyor; admin Swagger UI veya `POST /api/v1/fleets` endpoint’iyle önce fleet oluşturulur.
- `COUNT` 1–100 aralığındadır. `PREFIX` harf, sayı, `_` ve `-` içerebilir; boşluk kullanma.
- Aynı simulator state içinde aynı isimli drone varsa komut durur. Yeni bir prefix seç.
- Admin hesabının yetkisi gerekir. Operator hesabı drone/fleet provisioning yapamaz.
- Cihaz anahtarının tek kopyası private simulator volume’e yazılır. Volume silinirse anahtar kaybolur; backend’den aynı key geri okunamaz. Bu durumda `simulator-restore` anahtarı döndürür ve eski key’i geçersiz kılar.
- `make simulator-seed` tek seferlik CLI container’ını çalıştırır. Compose dependency’leri olan backend ve PostgreSQL’i başlatabilir; **uzun çalışan simulator servisi ayrıca çalışmıyorsa** kayıt state’e yazılır ama telemetry gönderimi başlamaz. Gerekirse `make simulator-up` çalıştır.

## Komutların kısa özeti

| Komut | Ne yapar? | Backend verisine etkisi |
|---|---|---|
| `make db-up` | PostgreSQL container’ını başlatır. | Tablo/veri silmez. |
| `make db-down` | Compose projesindeki container ve ağı durdurup kaldırır. | Named volume’ler korunur. |
| `make backend-up` | Backend, PostgreSQL ve simulator dahil compose servislerini build edip başlatır. | Mevcut volume’leri kullanır. |
| `make backend-down` | Compose container ve ağını kaldırır. | Named DB/simulator volume’leri korunur. |
| `make backend-logs` | Backend loglarını takip eder. | Değişiklik yapmaz. |
| `make backend-run` | Backend’i Maven ile host üzerinde local profilde çalıştırır. | API çalışır; DB ayrıca erişilebilir olmalıdır. |
| `make backend-test` | Backend Maven testlerini çalıştırır. | Test kapsamına göre test DB/container kullanır. |
| `make mobile-up` | Expo/Metro mobil container’ını build edip başlatır. | Backend verisine dokunmaz. |
| `make mobile-down` | Yalnız mobil servisini durdurur. | Backend verisine dokunmaz. |
| `make mobile-logs` | Expo/Metro loglarını takip eder. | Değişiklik yapmaz. |
| `make simulator-up` | Uzun çalışan telemetry simulator servisini build edip başlatır. | State’teki enabled drone’lar telemetry gönderir. |
| `make simulator-down` | Uzun çalışan simulator servisini durdurur. | Drone kayıtları ve state korunur; telemetry kesilir. |
| `make simulator-logs` | Simulator’ın tick ve HTTP gönderim loglarını takip eder. | Değişiklik yapmaz. |
| `make simulator-seed ...` | Yeni backend drone kaydı oluşturur, simulator state’e ekler. | Yeni backend drone kayıtları oluşur. |
| `make simulator-seed-demo` | Backend’de önceden bulunan 10 demo drone’u simulator state’e ekler. | Yeni backend drone kaydı açmaz. |
| `make simulator-restore ...` | Var olan drone’un device key’ini döndürüp simulator state’i yeniler. | Eski key’i geçersiz kılar. |
| `make simulator-list` | Simulator state’teki drone konfigürasyonlarını listeler. | Backend verisine dokunmaz. |
| `make simulator-set ...` | Simulator state’te bir drone’un bir alanını günceller. | Yeni değer sonraki telemetry ile backend snapshot’ına geçer. |
| `make simulator-remove ...` | Drone’u yalnız simulator state’inden çıkarır. | Backend drone ve tarihçe kayıtları silinmez; drone zamanla OFFLINE olur. |

## Container ve servis komutları

### PostgreSQL

```sh
make db-up
make db-down
```

`db-up` yalnız veritabanını açar. `db-down` compose projesinin container’larını ve network’ünü kaldırır; named volume verilerini silmez. Veriyi de silecek `down -v` komutu bu Makefile’da yoktur.

### Backend

```sh
make backend-up
make backend-logs
make backend-down
```

`backend-up` servisleri yeniden build ederek başlatır. Backend API `http://localhost:8091` üzerinden erişilir. `backend-logs` Ctrl-C ile izlemeyi bitirir; servis çalışmaya devam eder. `backend-down` tüm compose servislerini durdurur.

Backend’i Docker dışında çalıştırmak için önce DB’yi açıp ardından:

```sh
make db-up
make backend-run
```

`backend-run` terminali açık kaldığı sürece backend’i host JVM’de çalıştırır; durdurmak için Ctrl-C kullanılır.

Test komutu:

```sh
make backend-test
```

Bu komut `cd backend && ./mvnw test` çalıştırır.

### Mobil uygulama

```sh
make mobile-up
make mobile-logs
make mobile-down
```

Expo/Metro container’ı `8092` portunda yayınlanır. `mobile-down` yalnız mobil geliştirme sunucusunu durdurur; API, database ve simulator’a dokunmaz.

### Simulator

```sh
make simulator-up
make simulator-logs
make simulator-down
```

Uzun çalışan simulator, state volume’ündeki `enabled=true` konfigürasyonları tick başına okur ve telemetry yollar. Simulator’ı kapatmak backend drone kaydını silmez; son telemetry eskidikçe backend `ConnectivityWatcher` drone’u OFFLINE işaretler.

## Drone yönetim komutları

### Yeni drone veya drone grubu oluşturma

```sh
make simulator-seed FLEET=IST-01 COUNT=1 PREFIX=DEMO
make simulator-seed FLEET=IST-01 COUNT=3 PREFIX=TOROSLAR
```

İkinci örnek `TOROSLAR-01`, `TOROSLAR-02`, `TOROSLAR-03` adlarını verir. `PREFIX` verilmezse zaman damgalı bir `SIM-...` prefix üretilir:

```sh
make simulator-seed FLEET=IST-01 COUNT=2
```

Bu komut **hem backend kaydını hem simulator konfigürasyonunu** yapar; sonradan `seed-demo` çalıştırmak gerekmez.

### Önceden seed edilmiş 10 demo drone’u çalıştırma

```sh
make simulator-seed-demo
```

Bu komut `IST-01-DR-01` … `IST-01-DR-10` kayıtlarının backend’de zaten bulunduğunu varsayar. Ham device key’leri kök `.env` içindeki `DEVICE_KEY_IST_01` … `DEVICE_KEY_IST_10` değerlerinden alıp simulator state’e yazar. Yeni backend drone yaratmaz. Fleet argümanı gerekirse verilebilir:

```sh
make simulator-seed-demo FLEET=IST-01
```

### Simulator state’i listeleme

```sh
make simulator-list
```

State dosyasındaki drone adı, enabled/mode/status, koordinat ve pil yüzdesini listeler. Ham device key’i göstermez. Backend’in güncel snapshot’ını veya bağlantı durumunu sorgulamaz; bunun için uygulama, Swagger veya backend API kullanılır.

### Bir drone’un davranışını/konumunu ayarlama

Makefile arayüzü her çalıştırmada tek alan değiştirir:

```sh
make simulator-set NAME=TOROSLAR-01 FIELD=lat VALUE=36.81
make simulator-set NAME=TOROSLAR-01 FIELD=lng VALUE=34.58
make simulator-set NAME=TOROSLAR-01 FIELD=batteryPct VALUE=63
make simulator-set NAME=TOROSLAR-01 FIELD=altitudeM VALUE=120
make simulator-set NAME=TOROSLAR-01 FIELD=speedMs VALUE=6.5
make simulator-set NAME=TOROSLAR-01 FIELD=headingDeg VALUE=90
make simulator-set NAME=TOROSLAR-01 FIELD=status VALUE=RETURNING
make simulator-set NAME=TOROSLAR-01 FIELD=mode VALUE=STATIC
```

Desteklenen alanlar:

| Alan | Geçerli değer |
|---|---|
| `lat` | `-90` … `90` |
| `lng` | `-180` … `180` |
| `batteryPct` | `0` … `100` |
| `altitudeM` | `0` … `100000` |
| `speedMs` | `0` … `1000` |
| `headingDeg` | `0` … `359.999` |
| `status` | `GROUNDED`, `TAKING_OFF`, `IN_FLIGHT`, `RETURNING`, `LANDING`, `CHARGING` enum değerleri |
| `mode` | `MOVING` veya `STATIC` |

`MOVING` uçuş durumunda konumu ve pili ilerletir. `STATIC` konumu sabit tutar ama telemetry göndermeyi sürdürür; bağlantıyı kesmek için `remove` veya `enabled=false` gerekir. `set` backend kaydını doğrudan güncellemez: yeni değerler simulator’ın sonraki telemetry isteğiyle ulaşır.

### Simülasyondan çıkarma

```sh
make simulator-remove NAME=TOROSLAR-01
```

Bu işlem drone’u local simulator state’inden kaldırır ve telemetry’yi durdurur. Backend drone kaydı, telemetry geçmişi ve event geçmişi korunur. Backend’in offline watcher’ı zaman aşımından sonra bağlantıyı OFFLINE yapar. Drone kaydını tekrar uçurmak için aşağıdaki restore akışını kullan.

### Mevcut backend drone’unu geri yükleme / key döndürme

```sh
make simulator-restore FLEET=IST-01 NAME=TOROSLAR-01
```

Backend’deki mevcut drone kaydını bulur, yeni bir device key üretip döndürür ve simulator state’ine yazar. **Bu işlem key rotation’dır:** eski key hemen geçersiz olur. Ham key kaybolduğunda veya simulator state silindiğinde kullanılır; normal yeni drone ekleme akışı değildir.

## Sırlar ve erişim sınırı

- `DEMO_ADMIN_EMAIL` ve `DEMO_ADMIN_PASSWORD` provisioning/restore CLI’sı için kullanılır. Bunları komut satırına doğrudan yazarak shell history’ye koyma; `.env` içinden okunur.
- `simulator-seed-demo` ayrıca demo device key env değişkenlerini okur.
- `simulator/local-drones.json` ve simulator volume’ü cihaz başına ham key içerir; özel tutulmalı, Git’e eklenmemelidir.
- `simulator-seed` device key’i bir kez döndürür ve özel volume’e kaydeder. Uygulama key’i loglamaz.
- Admin bilgileri uzun yaşayan simulator servisine değil, tek seferlik provisioning komut container’ına aktarılır.

## Tipik günlük akışlar

### Her şeyi başlatıp demo droneları uçur

```sh
make backend-up
make simulator-seed-demo
make simulator-logs
```

### Yeni, tek drone ekle ve gönderimini kontrol et

```sh
make simulator-seed FLEET=TOROSLAR-02 COUNT=1 PREFIX=FIELD
make simulator-list
make simulator-logs
```

### Drone’u statik tutup tekrar hareket ettir

```sh
make simulator-set NAME=FIELD-01 FIELD=mode VALUE=STATIC
make simulator-set NAME=FIELD-01 FIELD=mode VALUE=MOVING
```

### Telemetry akışını durdur, sonra anahtarı döndürüp tekrar başlat

```sh
make simulator-remove NAME=FIELD-01
make simulator-restore FLEET=TOROSLAR-02 NAME=FIELD-01
```

## Kök Makefile komutlarının tam listesi

```text
db-up
db-down
backend-up
backend-down
backend-logs
backend-run
backend-test
mobile-up
mobile-down
mobile-logs
simulator-up
simulator-down
simulator-logs
simulator-seed
simulator-seed-demo
simulator-restore
simulator-list
simulator-remove
simulator-set
```

Makefile’da ayrı `make help` komutu yoktur. Bu rehberdeki komut adları ve argümanlar mevcut kök `Makefile` ile simulator’ın `SimulatorCommands` sınıfından alınmıştır.
