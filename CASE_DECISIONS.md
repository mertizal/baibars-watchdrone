# Case için teknik kararlarımız

Bu belgeyi case'i okuyan ürün/operasyon ekibiyle konuşurken kullanabiliriz. Bazı cevaplar henüz ürün tarafından doğrulanmış değil; bu nedenle “varsayım” diye işaretledim. Case'in süresi içinde çalışan bir demo çıkarabilmek için şu an bu varsayımlarla ilerledik.

## Önce soracağımız sorular

| Soru | Şu anki varsayımımız | Bu cevaba göre seçtiğimiz yaklaşım |
|---|---|---|
| Haritada hangi araçlar ve hangi operasyon verileri görünmeli? | Case'in drone odaklı bağlamında konum, bağlantı durumu, uçuş durumu, pil ve temel telemetri yeterli. | Drone snapshot'ı harita/listede; ayrıntılı ölçümler geçmiş ekranında gösteriliyor. |
| Konum ne sıklıkla güncellenmeli ve ne kadar gecikme kabul edilir? | Demo için birkaç saniye içinde güncelleme yeterli. | Simulator 2 saniyelik aralıkla HTTP telemetri gönderiyor; backend kabul ettiği değişiklikleri WebSocket ile iletiyor. |
| Drone bağlantısı kesilince operasyon ekibine ne göstermeliyiz? | Son bilinen uçuş durumu korunmalı, bağlantı ayrıca OFFLINE görünmeli. | `status` ve `connectivity` ayrı alanlar. Yeni telemetri gelmezse backend eşik sonrası OFFLINE yapıyor. |
| Operatörler hangi filolara erişmeli? Erişim değişince açık oturum ne yapmalı? | Operatör yalnız kendisine atanmış filoları, admin tüm filoları görebilir. | Yetki backend'de her REST/WebSocket erişiminde uygulanıyor; mobildeki rol kontrolü güvenlik sınırı değil. |
| Telemetri geçmişi ne kadar saklanmalı, kim silebilir? | Case için geçmiş tutulur; silme/retention politikası verilmemiş. | Eşsiz telemetry kayıtları ve anlamlı durum event'leri saklanıyor. Otomatik arşiv/silme politikası eklenmedi. |
| Drone cihazı nasıl sisteme katılır ve credential nasıl döndürülür? | Yeni drone önce backend'de kayıt edilir; cihaz başına ayrı, iptal edilebilir key gerekir. | Admin endpoint/CLI provisioning yapıyor; backend yalnız key hash'ini saklıyor; simulator ham key'i özel state'te tutuyor. |
| İnternet/bağlantı kesintisinde mobil ne yapmalı? | Son görüntülenen veri korunabilir; yeniden bağlanınca güncel sunucu durumu esas alınır. | Mobil WebSocket'i yeniden açar, REST snapshot alır ve snapshot sırasındaki event'leri `version` ile birleştirir. |
| Case dışında uçuş komutu veya emniyet-kritik kontrol gerekiyor mu? | Hayır; istenen izleme ve değişen bilgiyi gösterme. | Simulator yalnız telemetry üretir. Uçuş komutu, geofence, alarm eskalasyonu ve gerçek drone protokolü kapsam dışı. |

## Bileşenler ve sınırları

- **Mobil uygulama:** Expo/React Native istemcisi. Kullanıcı girişini, erişilebilir filo seçimini, harita ve drone listesini, canlı durumu ve drone geçmişini sunar. Mobil uygulama kullanıcıya ait JWT taşır; drone cihaz anahtarına erişmez.
- **Backend:** Spring Boot MVC uygulaması. Kullanıcı/fleet/drone kayıtlarının ve geçmişin tek otoritesidir. REST isteklerinde JWT ve filo erişimini doğrular; drone ingest isteğinde cihaz anahtarını doğrular.
- **PostgreSQL:** Drone'un son snapshot'ını ve telemetri/event geçmişini kalıcı tutar. Compose named volume'ü backend container'ı yeniden yaratılsa da yerel demo verisini korur.
- **Simulator:** Gerçek cihaz gibi backend ingest endpoint'ine HTTP isteği yollar. DB'ye doğrudan erişmez. Yönetim CLI'sı yeni backend drone kaydı oluşturabilir, simülasyon state'ini değiştirebilir veya cihaz anahtarını döndürebilir.
- **WebSocket:** Backend transaction commit edildikten sonra değişen drone snapshot'ını yetkili mobil bağlantılara yollar. REST ilk/reconnect snapshot'ı için; socket değişiklikleri düşük gecikmeyle almak için kullanılır.

Akış şeması ve sınıf bazında detaylar [backend + simulator rehberinde](docs/backend-simulator-guide.md) ve [WebSocket rehberinde](docs/websocket-event-architecture.md) bulunuyor.

## Önemli kararlar ve nedenleri

### Simulator veritabanına değil API'ye yazar

Drone kayıt ve telemetry doğrulama kuralları backend'de kalır. Simulator DB'ye bağlansaydı şema ve migration ayrıntılarına bağlanır, DB erişim sırrı taşır ve API'den geçen güvenlik/iş kurallarını atlayabilirdi. Aynı HTTP sözleşmesi daha sonra gerçek cihaz adaptörüyle de kullanılabilir.

### İnsan ve cihaz için ayrı kimlik bilgileri

İnsan kullanıcı kısa ömürlü JWT ile login olur; drone yalnız kendisine ait `X-Device-Key` ile telemetry yollar. Key backend'de hash'li saklanır ve rotate edilebilir. Bir key'in sızması yine o cihaz gibi istek atılabilmesi demektir; bu yüzden her drone için ayrı key, TLS (gerçek dağıtımda), rate limit ve key rotation gerekir. Case demosunda simulator key'i gizli local volume'de durur.

### Son durum ile geçmişi ayrı tut

Harita hızlı bir güncel snapshot ister; geçmiş ekranı ise tüm ölçümlerin sıralı kaydını. Bu yüzden `Drone` son bilinen durumu, `TelemetryRecord` ölçüm geçmişini, `DroneEvent` anlamlı durum/bağlantı değişikliklerini taşır. Eski timestamp'li paket geçmişe eklenebilir, ama mevcut konumu geçmişe döndürmez.

### WebSocket ile REST birlikte kullanılır

Sadece polling seçilseydi uygulama değişiklik olmasa da tekrar tekrar istek atar ve güncelleme aralığı kadar gecikirdi. Yalnız WebSocket kullanılsaydı bağlantı koptuğunda kaçan değişikliklerin güvenilir bir başlangıç noktası olmazdı. Bu yüzden REST snapshot başlangıç/yeniden bağlanmada, WebSocket canlı değişiklikte kullanılır. `version` iki kaynaktan gelen veriyi doğru sırada birleştirmeye yarar.

### Yayın commit sonrasına bırakılır

DB transaction'ı başarısız olan bir ölçümü mobilde olmuş gibi göstermemek için Spring event'i `AFTER_COMMIT` aşamasında socket'e aktarılır. Bu uygulama içi event kalıcı kuyruk değildir. Tek backend örneği ve case demosu için yeterli; çoklu instance veya garantili tekrar teslimi gerekirse transactional outbox ve broker (ör. RabbitMQ/Kafka) değerlendirilmelidir.

### Basit role dayalı filo kapsamı

Admin tüm filoları, operator atanmış filoları görebilir. Her listeleme, geçmiş erişimi ve WebSocket yayını backend'de kapsamlanır. Mobil taraf yalnız görünümü düzenler; yetkiyi belirlemez. Case'in izin ihtiyacını karşılayacak yalın model budur.

## Veri tutarlılığı ve çevrimdışı kullanım

`ts` cihazın ölçüm zamanıdır; `receivedAt` backend'in aldığı andır. Tekrarlanan aynı drone/timestamp ölçümü çoğaltılmaz. Geç ulaşan eski ölçüm geçmişe girebilir ama snapshot'ı geriye götürmez. `version`, backend snapshot değişikliklerinin sırasıdır; ölçüm timestamp'inin yerine geçmez.

Mobil yeniden bağlandığında socket açılıp doğrulanır, snapshot isteği sürerken gelen socket mesajları geçici tutulur, REST snapshot uygulanır ve daha yüksek sürümlü event'ler üstüne işlenir. Böylece snapshot isteği sırasında gerçekleşen değişiklik arada kaybolmaz. Daha ayrıntılı akış WebSocket rehberindedir.

## Bilerek sadeleştirdiklerimiz

- **Gerçek drone entegrasyonu yok:** Simulator, uçuş cihazı/protokolü değil; backend akışını göstermek için telemetry üreticisi.
- **Tek API instance ve süreç içi event:** Broker/Outbox, çok instance koordinasyonu ve garantili event replay eklenmedi.
- **Yerel demo kimlikleri:** Refresh token, parola sıfırlama, davet ve gelişmiş kullanıcı yaşam döngüsü yok.
- **Basit filo yetkisi:** Organizasyon hiyerarşisi, proje bazlı politikalar ve ayrıntılı aksiyon izinleri yok.
- **Veri saklama politikası:** Telemetry retention, arşivleme, export ve audit raporlama politikası tanımlanmadı.
- **Operasyonel kapsam:** Drone'a uzaktan komut, alarm/escalation, geofence, offline harita cache'i ve üretim monitoring/metrics kurulmadı.
- **Schema değişimi:** Yerel demo şeması Hibernate `ddl-auto=update` ile oluşuyor. Üretim dağıtımından önce Flyway/Liquibase gibi version'lı migration gerekir; case'in yerel kurulumu için ayrıca migration servisi eklemedik.

Bu tercihler işleyen ana akışı küçük ve anlaşılır tutuyor. Kapsam büyürse önce ürünün saklama/erişim kurallarını, ardından event güvenilirliğini ve gerçek cihaz entegrasyonunu netleştirmek gerekir.

## Daha fazla zaman olsaydı sıradaki adımlar

1. Demo verisini tek komutla ve idempotent biçimde baştan kuran bir seed akışı tamamlar; kullanıcı, roller, iki filo, drone'lar, simülatör cihaz anahtarları ve örnek geçmişin aynı başlangıç durumunda geldiğini doğrulardım.
2. Mobil ekran/hook testlerini ve simulator hareket/yeniden deneme testlerini ekler; gerçek iPhone ve Android cihazlarda bağlantı kesilmesi, yeniden bağlanma ve küçük ekran kontrollerini otomatikleştirirdim.
3. DB şeması için Flyway migration'ları, telemetry saklama/temizleme politikası ve cihaz anahtarı rotasyonu için daha görünür yönetim akışı eklerdim.
4. Birden çok backend örneğine çıkmadan önce WebSocket event teslimini transactional outbox ve broker ile dayanıklı hale getirirdim.
5. Gerçek cihaz protokolü, alarm kuralları, geofence ve operasyon ekibinin belirleyeceği erişim/retention gereksinimlerini ürün ekibiyle netleştirirdim.
