# LogFlow — Artım 5: Hata Yönetimi, Doğrulama ve Dead-Letter Kanalı

Gerçek veri kirlidir. Artım 5 ile pipeline, kasıtlı olarak bozulmuş bir günlük dosyasını
**çökmeden** sonuna kadar işler: geçerli kayıtlar ana hedefe, bozuk kayıtların **her biri** neden
reddedildiğini söyleyen tanılama bilgisiyle **dead-letter** hedefine gider ve her çalışmanın sonunda
yazdırılan **çalışma özeti** bu sayıları kuruşu kuruşuna denkleştirir.

```
logflow --config configs/dirty-data.yaml
```

- Bileşen başına seçilen **hata politikası**: `fail_fast`, `skip`, `dead_letter`, `retry(n)` / `retry(n, sonra)`
- İkinci ve bağımsız çıkış yolu: **dead-letter kanalı** (`FailedRecord(rawInput, stageName, exception, timestamp)`)
- Bildirimsel kurallı **`validate` aşaması**: zorunlu alanlar, sayısal aralıklar, zaman damgası aralığı, IP biçimi
- **`RunSummary`**: okunan / yazılan / aşama başına elenen, atlanan, dead-letter'a giden kayıtlar, süre, metrikler
- Kirli girdiye dayanıklı kaynak: geçersiz UTF-8, aşırı uzun satır, boş dosya, BOM, CRLF, yorum satırları

## Gereksinimler
- Java 17+ (JDK)
- Testler için: Maven + JUnit 5 (`pom.xml`). Çalışma zamanında harici kütüphane YOKTUR.

## Derleme
Windows: `build.bat` — Linux / macOS: `./build.sh`
(Derleme, `resources/META-INF/services` kayıt dosyalarını da `out/` içine kopyalar.)

## Kaos testi: `data/access-dirty.log`

Hocanın verdiği dosya (`access_dirty_fixture.zip`) `data/access-dirty.log` ve `data/access-empty.log`
olarak depoya eklendi. İçeriği: 1 yorum satırı, 3 geçerli kayıt ve 7 bozuk kayıt (kesik satırlar,
negatif bayt, 1970 ve 2099 zaman damgaları, user-agent'ta `0xFF 0xFE 0xFA` baytları, 100 KiB'lık tek satır).

```
logflow.bat --config configs\dirty-data.yaml
```
```
--- dirty-data ---
    kaynak data\access-dirty.log: 11 satır okundu (1 boş/yorum satırı yok sayıldı, 2 satır reddedildi)
    doğrulama: 6 kayıt denetlendi, 3 reddedildi (range bytes: 1, timestamp: 2)
    3 kayıt output\dirty-data.txt dosyasına yazıldı
    7 kayıt output\dirty-data.dead-letter.txt dosyasına yazıldı
    çalışma özeti (tamamlandı, 0.067 sn)
      source [dead_letter]: okunan 10, çıkış 8, atlanan 0, dead-letter 2
      parse [dead_letter]: giriş 8, çıkış 6, elenen 0, atlanan 0, dead-letter 2
      validate [dead_letter]: giriş 6, çıkış 3, elenen 0, atlanan 0, dead-letter 3
      project [fail_fast]: giriş 3, çıkış 3, elenen 0, atlanan 0, dead-letter 0
      hedefe yazılan 3, dead-letter'a yazılan 7
      denklem: okunan 10 = yazılan 3 + elenen 0 + atlanan 0 + dead-letter 7  [tutarlı]
```

`output/dirty-data.txt` (ana hedef — yalnızca geçerli kayıtlar):
```
timestamp=2026-10-15T10:15:32Z clientIp=192.0.2.10 method=GET path=/index.html status=200 bytes=1234
timestamp=2026-10-15T10:16:05Z clientIp=198.51.100.22 method=POST path=/api/login status=401 bytes=287
timestamp=2026-10-15T10:17:41Z clientIp=203.0.113.7 method=GET path=/images/logo.png status=304 bytes=0
```

`output/dirty-data.dead-letter.txt` (her satır bir `FailedRecord`; zaman damgaları kısaltıldı):
```
... stage=parse reason="CLF biçimine uymuyor (eksik alan ya da kesik satır)" raw="192.0.2.44 - - [15/Oct/2026:10:18:"
... stage=validate reason="doğrulama: bytes=-45 izin verilen aralığın dışında (0..1073741824)" raw="192.0.2.55 ... 200 -45 ..."
... stage=validate reason="doğrulama: timestamp=1970-01-01T00:00:00Z çok eski (en erken 2000-01-01T00:00:00Z)" raw="..."
... stage=validate reason="doğrulama: timestamp=2099-12-31T23:59:59Z çok ileri (en geç 2030-01-01T00:00:00Z)" raw="..."
... stage=parse reason="CLF biçimine uymuyor (eksik alan ya da kesik satır)" raw="198.51.100.9 ... \"GET /broken HTTP/1.1\" 200"
... stage=source reason="satır 10: geçersiz UTF-8 bayt dizisi (ilk bayt konumu 86; geçersiz baytlar: 0xFF 0xFE 0xFA)" raw="... \"\\xFF\\xFE\\xFA\""
... stage=source reason="satır 11: satır çok uzun (102400 bayt; sınır maxLineBytes=8192)" raw="192.0.2.100 ... AAAA...[toplam 102400 bayt, ilk 200 bayt gösteriliyor]"
```

Boş dosya: `logflow.bat --config configs\empty-input.yaml` → çökmeden, tüm sayaçlar 0, denklem tutarlı.

Hangi hata türünü hangi bileşenin, hangi politikayla yakaladığı: [ARCHITECTURE.md](ARCHITECTURE.md) → "Artım 5".

## Hata politikaları (yapılandırmada)

```yaml
pipeline:
  onError: dead_letter              # varsayılan (verilmezse: fail_fast)
  source: { type: file, params: { path: data/access-dirty.log, maxLineBytes: 8192 }, onError: skip }
  stages:
    - type: parse                   # pipeline varsayılanını kullanır
    - type: validate
      params: { ranges: { bytes: [0, 1073741824] }, ipFormat: true }
      onError: 'retry(2, dead_letter)'
  sink:       { type: file, params: { path: output/out.txt } }
  deadLetter: { type: file, params: { path: output/dead-letter.txt } }
```

| Politika | Ne yapar |
|---|---|
| `fail_fast` (varsayılan) | Pipeline'ı durdurur (`PipelineException`, çıkış kodu 1). Hedefler yine de kapatılır, özet yine de yazdırılır. |
| `skip` | Kaydı atar ve **sayar** (özette "atlanan"). |
| `dead_letter` | Kaydı ham hâli, aşama adı, neden ve zamanla dead-letter hedefine yazar. `deadLetter:` tanımlı değilse **yapılandırma hatası**. |
| `retry(n)`, `retry(n, sonra)` | Aynı kaydı n kez daha dener (1..10), olmazsa `sonra` politikası (varsayılan `fail_fast`). Geçici G/Ç hataları içindir; kaynakta kullanılamaz. |

## Hata mesajı örnekleri

Yapılandırma hataları **hiçbir veri işlenmeden**, yükleme sırasında yakalanır; çıkış kodu **2**'dir.
Örnekler `configs/invalid/` altındaki dosyalardandır:

```
Yapılandırma hatası: configs\invalid\unknown-stage.yaml: stages[1]: bilinmeyen aşama türü 'filtre' (kayıtlı türler: aggregate, filter, parse, project, validate)
Yapılandırma hatası: configs\invalid\missing-param.yaml: stages[1] (filter): zorunlu parametre 'op' eksik
Yapılandırma hatası: configs\invalid\wrong-type.yaml: stages[1] (filter): 'status' sayısal bir alan; 'value' tamsayı olmalı, metin "dört yüz" verildi
Yapılandırma hatası: configs\invalid\empty-pipeline.yaml: pipeline: işlem hattı boş — 'stages' en az bir aşama içermeli (kayıtlı türler: aggregate, filter, parse, project, validate)
Yapılandırma hatası: configs\invalid\wrong-order.yaml: stages[0] (filter): bu aşama LogRecord bekliyor ama önceki adım String üretiyor — öncesine şu aşamalardan biri gerekli: parse
Yapılandırma hatası: configs\invalid\dead-letter-missing.yaml: stages[0] (parse): dead_letter politikası kullanılıyor ama 'deadLetter' hedefi tanımlı değil (ör. deadLetter: { type: file, params: { path: output/dead-letter.txt } })
Yapılandırma hatası: configs\invalid\bad-policy.yaml: stages[0] (parse).onError: geçersiz hata politikası 'ignore' (geçerli: fail_fast, skip, dead_letter, retry(n), retry(n, skip|dead_letter|fail_fast))
(Hiçbir veri işlenmedi.)
```

Diğer örnekler (testlerde doğrulanır):
```
source.onError: kaynak için retry kullanılamaz (aynı baytları yeniden okumak sonucu değiştirmez); skip, dead_letter ya da fail_fast seçin
stages[1] (validate): ranges.status [en az, en çok] biçiminde iki tamsayı olmalı (ör. [100, 599]), [100] verildi
stages[1] (validate): timestamp.notBefore ISO-8601 zaman olmalı (ör. "2000-01-01T00:00:00Z"), "dün" verildi
source (file): 'maxLineBytes' 1..16777216 aralığında olmalı, 0 verildi
sink: bilinmeyen anahtar 'onError' (geçerli: params, type)
```

## Artım 4 yapılandırmaları (hâlâ çalışır)

| Yapılandırma | Ne yapar | Çıktı (`data/access-small.log` ile) |
|---|---|---|
| `error-report.yaml` | 4xx/5xx yanıt veren istekler | `output/error-report.txt` — 62 satır |
| `api-traffic.yaml` | Yalnızca `/api` trafiği | `output/api-traffic.txt` — 24 satır |
| `bandwidth-by-client.yaml` | İstemci (IP) başına istek sayısı ve toplam bayt | `output/bandwidth-by-client.txt` — 78 satır |

Bu üç dosyadaki `parse` aşamasına `onError: skip` eklendi (bozuk satırlar Artım 4'teki gibi
atlanır, artık özette sayılır). Toplama aşamasında "elenen" toplanan girdileri, "üretilen" flush'ta
yayılan grupları gösterir: `okunan 200 + üretilen 78 = yazılan 78 + elenen 200 + ...`.

## Komut satırı bayrakları (Artım 3, hâlâ çalışır)
```
logflow <log-dosyası> [--out dosya] [--min-status N] [--path-prefix P] [--since ISO] [--until ISO] [--fields a,b,c]
```
Bu yolda dead-letter hedefi yoktur: kaynak, ayrıştırma ve varsayılan doğrulama (durum 100..599,
bayt ≥ 0, IP biçimi) hataları **atlanır ve sayılır**; özet her çalışmada yazdırılır.
> **Git Bash notu:** Git Bash `/api` gibi argümanları Windows yoluna çevirir;
> `MSYS_NO_PATHCONV=1 ./logflow ...` kullanın. PowerShell ve cmd'de sorun yoktur.

## Çıkış kodları
`0` başarı · `1` çalışma zamanı hatası (fail_fast tetiklendi, dosya okunamadı, hedefe yazılamadı) ·
`2` yapılandırma / kullanım hatası (hiçbir veri işlenmez)

## Yeni bir aşama türü eklemek
1. `StageFactory` arayüzünü uygulayan bir sınıf yazın (`type()`, `inputType()`, `outputType()`, `create(Params)`).
2. Sınıf adını `resources/META-INF/services/logflow.config.StageFactory` dosyasına bir satır olarak ekleyin.
3. Kayıt düzeyindeki hatalarda `StageException` fırlatın — ne olacağına aşama değil, yapılandırmadaki
   `onError` karar verir. `PipelineLoader`, `StageRegistry` ve `Main` **değişmez**
   (Artım 5'teki `validate` aşaması tam olarak böyle eklendi).

## Yapı
```
src/logflow/
  Main.java                    --config | bayraklar; run(); bileşen özetleri + çalışma özeti (hata olsa bile)
  core/
    ErrorPolicy.java           YENİ  fail_fast | skip | dead_letter | retry(n[, sonra])
    FailedRecord.java          YENİ  dead-letter kaydı (rawInput, stageName, exception, timestamp)
    RunSummary.java            YENİ  çalışma özeti, denklem denetimi, metrikler
    ComponentStats.java        YENİ  bileşen başına sayaçlar
    RecordRejects.java         YENİ  kaynağın tek bir girdiyi reddetme kanalı
    HasRawInput.java           YENİ  ham girdisini taşıyan kayıtlar (LogRecord)
    Pipeline.java              DEĞİŞTİ  politika uygulama, dead-letter yolu, sayaçlar, Pipeline.Step
    PipelineBuilder.java       DEĞİŞTİ  via(ad, aşama, politika), onSourceError, deadLetterTo
    Source.java                DEĞİŞTİ  produce(out, rejects) (varsayılan metot, geriye uyumlu)
    StageException / PipelineException   DEĞİŞTİ  belgelenen ayrım (kayıt vs. pipeline)
  io/FileLineSource.java       DEĞİŞTİ  katı UTF-8, maxLineBytes (sınırlı bellek), BOM, CRLF, yorum satırları
  stage/
    ValidationStage.java       YENİ  bildirimsel kurallar (required, range, timestamp, ip)
    IpAddresses.java           YENİ  IPv4/IPv6 biçim denetimi (DNS sorgusu YAPMAZ)
    ParserStage.java           DEĞİŞTİ  yalnızca sözdizimi; bozuk satırda nedenli StageException
  plugins/ValidateStageFactory.java   YENİ  - type: validate
  plugins/FileSourceFactory.java      DEĞİŞTİ  maxLineBytes, commentPrefix
  config/PipelineLoader.java   DEĞİŞTİ  onError (pipeline / kaynak / aşama), name, deadLetter
  config/Params.java           DEĞİŞTİ  optionalLong/Boolean/Map/StringList
  cli/CliPipeline.java         DEĞİŞTİ  skip politikası + varsayılan doğrulama, adlı aşamalar
configs/dirty-data.yaml        YENİ  kaos testi yapılandırması
configs/empty-input.yaml       YENİ  boş girdi
configs/invalid/               +2   dead-letter-missing.yaml, bad-policy.yaml
data/access-dirty.log, data/access-empty.log   YENİ  hocanın verdiği fixture (değiştirilmeden)
```

## Testleri Çalıştırma
```
mvn test          # 147 test
mvn verify        # + JaCoCo kapsama raporu: target/site/jacoco/index.html
```

| Test sınıfı | Test | Ne doğrular |
|---|---:|---|
| `DirtyDataChaosTest` | 5 | **kaos testi:** gerçek `dirty-data.yaml` + `access-dirty.log`; 3 geçerli kayıt, 7 dead-letter (her birinin aşaması ve nedeni), denklem; aynı dosya `skip` ve `fail_fast` ile; satır sınırı yükseltilince; boş dosya |
| `PipelineErrorHandlingTest` | 14 | skip, dead-letter (yaşam döngüsü dahil), fail_fast (kısmi özet), retry (başarı, tükenme, yarım çıktıda tekrar denememe), kaynak reddi, program hatası, disk dolu, ad benzersizliği, metrikler, tutarsızlık yakalama |
| `FileLineSourceTest` | 12 | CRLF, BOM, yorum/boş satır, geçersiz ve yarım UTF-8, 100 KiB satır (sınırlı önizleme), sınır değeri, boş dosya |
| `ValidationStageTest`, `IpAddressesTest` | 6 + 2 | her kural, sınır değerleri, tüm ihlaller tek mesajda, geçerli/geçersiz IPv4-IPv6 |
| `ErrorPolicyTest`, `FailedRecordTest` | 4 + 2 | politika metni çözme/geri yazma, geçersiz metinler; tek satır ve kaçışlama |
| `PipelineLoaderTest` | 26 | Artım 4 hataları + `onError`, `deadLetter`, politika hataları, kaynak parametreleri, doğrulama kuralı hataları |
| `CliPipelineTest` | 2 | komut satırı yolu: atla-ve-say, kirli dosya |
| Önceki artımlar | 74 | Parser (Artım 5'e göre güncellendi), filtre, projeksiyon, FileSink, Pipeline, yapılandırmalar, MiniYaml, kayıt defteri |
| **Toplam** | **147** | |

## Satır Kapsama (Line Coverage — JaCoCo)

| Paket | Satır kapsaması |
|---|---|
| `logflow.core` | **%93** (Pipeline %98, RunSummary %94, ErrorPolicy %98) |
| `logflow.io` | **%93** (FileLineSource %97) |
| `logflow.stage` | **%98** (ValidationStage %97, IpAddresses %98) |
| `logflow.config` | **%89** (PipelineLoader %90) |
| `logflow.plugins` | **%92** |
| `logflow.cli` | **%97** |
| `logflow.model` | **%97** |
| `logflow` (Main) | %0 — yalnızca kurulum/yazdırma kodu, elle denendi |
| **Tüm proje (deney programı hariç)** | **%91** |

## UML Sınıf Diyagramları
Her ödevin (artımın) sınıf diyagramı, o ödevin git etiketindeki (`v1`–`v5`) gerçek kaynak koddan çıkarıldı.
Tamamı tek dosyada (kapak + 5 diyagram): [`docs/uml/LogFlow_UML_Sinif_Diyagramlari.pdf`](docs/uml/LogFlow_UML_Sinif_Diyagramlari.pdf).
Renkler: yeşil = o ödevde yeni, sarı = değişti, mavi-gri = önceki ödevden aynen.

| Diyagram | Ödev | Odak |
|---|---|---|
| [1](docs/uml/diyagram-1-v1.png) | Ödev 1 — İskelet Pipeline (`v1`) | Source → Stage → Sink arayüzleri, Pipeline |
| [2](docs/uml/diyagram-2-v2.png) | Ödev 2 — Tipli Kayıtlar (`v2`) | LogRecord, ParserStage |
| [3](docs/uml/diyagram-3-v3.png) | Ödev 3 — Filtreleme, Projeksiyon, Builder (`v3`) | PipelineBuilder, filtre/projeksiyon aşamaları, FileSink, CLI |
| [4](docs/uml/diyagram-4-v4.png) | Ödev 4 — Yapılandırma ve Aşama Kaydı (`v4`) | PipelineLoader, StageRegistry, fabrikalar |
| [5](docs/uml/diyagram-5-v5.png) | Ödev 5 — Hata Yönetimi ve Dead-Letter (`v5`) | ErrorPolicy, FailedRecord, ValidationStage, RunSummary |

![Diyagram 1](docs/uml/diyagram-1-v1.png)
![Diyagram 2](docs/uml/diyagram-2-v2.png)
![Diyagram 3](docs/uml/diyagram-3-v3.png)
![Diyagram 4](docs/uml/diyagram-4-v4.png)
![Diyagram 5](docs/uml/diyagram-5-v5.png)

## Kullanılan Tasarım Kalıpları (Ödev 7)
İlk 5 ödevdeki kodda kullanılan kalıpların nerede ve nasıl kullanıldığı, koddan alıntılarla:
[`docs/tasarim-kaliplari/LogFlow_Odev7_Tasarim_Kaliplari.pdf`](docs/tasarim-kaliplari/LogFlow_Odev7_Tasarim_Kaliplari.pdf).

| Kalıp | Nerede |
|---|---|
| Boru ve Filtre (Pipes and Filters) | `Source` → `Stage` → `Sink`, borular `Emitter`, zinciri `Pipeline` kurar |
| Builder | `Pipeline.Builder` (v1), değişmez ve tip güvenli `PipelineBuilder` (v3+) |
| Strategy | `PredicateFilterStage` + `Filters`/`FieldPredicates`, `ValidationStage.Rule`, `LogFields` |
| Template Method (kanca biçimi) | `Pipeline.run` iskeleti; `Stage`/`Sink` `open`–`flush`–`close` kancaları |
| Factory Method | `StageFactory`/`SourceFactory`/`SinkFactory` ve `plugins` paketi |
| Registry + Eklenti (ServiceLoader) | `StageRegistry`, `META-INF/services` |
| Facade | `PipelineLoader`, `LoadedPipeline` |
| Decorator | `Pipeline.Run` içindeki sayan `Emitter` sarmalayıcıları (v5) |
| Dead Letter Channel, Retry | `FailedRecord`, `ErrorPolicy` (v5) |

## Adaptör Tasarım Kalıbı (Ödev 8)
LogFlow'dan bağımsız, küçük bir Java programı: [`odev8-adaptor/`](odev8-adaptor/).
Eski bir denetim servisi (`LegacyAuditService`, değiştirilmez) `AuditServiceAdapter` (nesne adaptörü) ile `LogSource`
arayüzüne uydurulur ve uygulamanın kendi günlüğüyle tek bir zaman sıralı raporda birleştirilir.
Sınıf diyagramı ve açıklaması: [`odev8-adaptor/Odev8_Adaptor_Kalibi_Sinif_Diyagrami.pdf`](odev8-adaptor/Odev8_Adaptor_Kalibi_Sinif_Diyagrami.pdf).
Kendi `pom.xml`'i ve 18 testi vardır; derleme ve çalıştırma için [`odev8-adaptor/README.md`](odev8-adaptor/README.md).

## Teslim
Etiket: `v5` — değişiklikler: `CHANGELOG.md`; hata modeli, politika tablosu ve diyagram: `ARCHITECTURE.md`.
