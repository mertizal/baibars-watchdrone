# DroneWatch Simulator

Simulator, gerçek bir cihaz gibi davranır: kendi cihaz anahtarıyla her iki saniyede bir backend ingest API'sine HTTP isteği gönderir. Backend veritabanına doğrudan bağlanmaz; drone kaydı, yetki, geçmiş ve canlı WebSocket yayını backend'in sorumluluğundadır.

## Domain sınırları

- **Simulated drone config:** backend drone/fleet ID'leri, ad, yalnızca yerel state dosyasında bulunan cihaz anahtarı, başlangıç telemetrisi, uçuş durumu ve `MOVING` / `STATIC` modu.
- **Drone runtime:** config dosyasını izler, hareket/batarya değişimini üretir. Dosyaya eklenen kayıt en geç bir sonraki tikte çalışmaya başlar; dosyadan çıkarılan drone telemetri göndermeyi bırakır.
- **Backend telemetry adapter:** `POST /api/v1/ingest/telemetry` çağrısı yapar. Drone ID payload'a konmaz; `X-Device-Key` ile backend cihazı kendisi bulur. Her drone için aynı anda en fazla bir istek açıktır; ağ hatası/ret olursa 2 saniyeden başlayıp en fazla 30 saniyeye çıkan jitter'lı tekrar deneme uygular.
- **Management CLI:** yalnız kısa ömürlü `seed` komutunda admin girişi yapar. Sürekli çalışan simülatör sürecine admin parolası verilmez.

Simülatör user, auth, fleet veya history domain'lerini kopyalamaz. Fleet ve drone oluşturma backend'de yapılır; simülatör yalnız bu kaydın cihaz kimliğiyle telemetri gönderir.

## Başlatma

```sh
make backend-up
make simulator-seed-demo
```

İkinci komut, backend'in `IST-01` fleet'inde zaten bulunan on demo drone'u `DEVICE_KEY_IST_01..10` değerleriyle yerel simülatör state'ine alır. Simülatör container'ı bu dosyayı okuyup telemetri göndermeye başlar. Çalışmayı `make simulator-logs` ile izleyebilirsin.

Yeni bir drone oluşturup simülatöre eklemek için:

```sh
make simulator-seed FLEET=IST-01 COUNT=3 PREFIX=SIM-A
```

Komut admin olarak backend'e giriş yapar, fleet'i bulur, `/api/v1/fleets/{fleetId}/drones/bulk` ile yeni drone kayıtlarını oluşturur ve bir kez dönen cihaz anahtarlarını simülatör state volume'üne yazar. Backend toplu kayıt işlemi atomiktir; backend kaydı ile yerel dosya tek bir dağıtık transaction değildir. Çok nadir bir yerel dosya yazma hatasında backend kayıtları oluşmuş ama simulator'a eklenmemiş olabilir; cihaz anahtarını backend rotate endpoint'iyle yenileyip `make simulator-restore FLEET=IST-01 NAME=...` komutuyla geri alabilirsin. `COUNT` 1–100 aralığında olmalı; tekrar çalıştırırken daha önce kullanılmamış bir `PREFIX` seç.

## Yerel kontrol

```sh
make simulator-list
make simulator-set NAME=SIM-A-01 FIELD=lat VALUE=41.02
make simulator-set NAME=SIM-A-01 FIELD=batteryPct VALUE=63
make simulator-set NAME=SIM-A-01 FIELD=status VALUE=RETURNING
make simulator-set NAME=SIM-A-01 FIELD=mode VALUE=STATIC
make simulator-set NAME=SIM-A-01 FIELD=mode VALUE=MOVING
make simulator-remove NAME=SIM-A-01
make simulator-restore FLEET=IST-01 NAME=SIM-A-01
```

Konum, batarya, irtifa, hız, yön, status ve hareket modu elle değiştirilebilir. `STATIC`, konum/batarya değerlerinin otomatik ilerlemesini durdurur ama sabit değeri backend'e göndermeye devam eder. State değişiklikleri container volume'ünde atomik olarak saklanır ve çalışan simülatörce otomatik okunur.

`remove`, drone'u **simülasyondan çıkarır**; backend'den silmez. Telemetri kesilince backend offline watcher drone'u OFFLINE yapar ve geçmiş kayıtlarını korur. Bu kasıtlıdır: fiziksel silme history/audit verisini bozabilir. `restore`, backend kaydının cihaz anahtarını döndürür ve drone'u simülatör state'ine geri ekler; eski anahtar hemen geçersiz olur.

Raw device key'ler `simulator/local-drones.json` dosyasına (yerel çalıştırmada) veya `dronewatch-simulator-state` Docker volume'üne yazılır; dosya Git tarafından yok sayılır ve mümkün olduğunda owner-only izinle oluşturulur. State volume'ünü silersen cihaz anahtarlarını geri okumak mümkün olmaz; backend rotate endpoint'iyle yeni anahtar üretip simülatöre geri yükle. Yedeği gerekiyorsa şifreli ve erişimi sınırlı tut.
