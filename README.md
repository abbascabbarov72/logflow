# LogFlow — Artım 4: Yapılandırma Odaklı Birleştirme ve Aşama Kaydı

İşlem hattının topolojisi artık **bildirimsel bir YAML dosyasında** tanımlanır. Aşama türü adları
bir **kayıt defteri (registry)** üzerinden gerçekleştirimlere eşlenir. **Yeni bir işlem hattı
oluşturmak için kodu yeniden derlemek gerekmez** — yalnızca yeni bir yapılandırma dosyası yazılır.

```
logflow --config configs/error-report.yaml
```

## Gereksinimler
- Java 17+ (JDK)
- Testler için: Maven + JUnit 5 (`pom.xml`). Çalışma zamanında harici kütüphane YOKTUR
  (YAML okuyucu projenin içindedir: `config/MiniYaml.java`).

## Derleme
Windows: `build.bat` — Linux / macOS: `./build.sh`
(Derleme, `resources/META-INF/services` kayıt dosyalarını da `out/` içine kopyalar.)

## Aynı program, üç yapılandırma, üç farklı çıktı

```
logflow.bat --config configs\error-report.yaml
logflow.bat --config configs\api-traffic.yaml
logflow.bat --config configs\bandwidth-by-client.yaml
```

| Yapılandırma | Ne yapar | Aşamalar | Çıktı (`data/access-small.log` ile) |
|---|---|---|---|
| `error-report.yaml` | 4xx/5xx yanıt veren istekler | parse → filter(status ≥ 400) → project | `output/error-report.txt` — 62 satır |
| `api-traffic.yaml` | Yalnızca `/api` trafiği, istemci kimliği çıkarılmış | parse → filter(path startsWith /api) → project | `output/api-traffic.txt` — 24 satır |
| `bandwidth-by-client.yaml` | İstemci (IP) başına istek sayısı ve toplam bayt | parse → aggregate(clientIp, bytes) | `output/bandwidth-by-client.txt` — 78 satır |

Örnek çıktılar:
```
# output/error-report.txt
timestamp=2026-09-28T07:00:15Z clientIp=198.51.100.11 status=500 path=/static/app.js

# output/api-traffic.txt
timestamp=2026-09-28T07:00:18Z method=GET path=/api/items/7 status=200 bytes=3270

# output/bandwidth-by-client.txt
clientIp=192.0.2.32 requests=5 bytes=109001
```

Konsolda özet:
```
--- error-report ---
    ayrıştırıcı: 0 hatalı satır atlandı
    filtre status >= 400: 200 kayıt değerlendirildi, 62 geçti
    62 kayıt output\error-report.txt dosyasına yazıldı
```

Yapılandırma şeması, aşama türleri ve parametreleri: [ARCHITECTURE.md](ARCHITECTURE.md) → "Yapılandırma şeması".

## Hata mesajı örnekleri

Yapılandırma hataları **hiçbir veri işlenmeden**, yükleme sırasında yakalanır; mesaj hatanın
**yerini** (dosya, aşama sırası, parametre) ve **ne beklendiğini** söyler. Çıkış kodu **2**'dir.
Aşağıdaki çıktılar `configs/invalid/` altındaki örnek dosyalardan alınmıştır.

**Bilinmeyen aşama türü** (`unknown-stage.yaml`):
```
Yapılandırma hatası: configs\invalid\unknown-stage.yaml: stages[1]: bilinmeyen aşama türü 'filtre' (kayıtlı türler: aggregate, filter, parse, project)
(Hiçbir veri işlenmedi.)
```

**Eksik zorunlu parametre** (`missing-param.yaml`):
```
Yapılandırma hatası: configs\invalid\missing-param.yaml: stages[1] (filter): zorunlu parametre 'op' eksik
(Hiçbir veri işlenmedi.)
```

**Yanlış türde parametre** (`wrong-type.yaml`):
```
Yapılandırma hatası: configs\invalid\wrong-type.yaml: stages[1] (filter): 'status' sayısal bir alan; 'value' tamsayı olmalı, metin "dört yüz" verildi
(Hiçbir veri işlenmedi.)
```

**Boş işlem hattı** (`empty-pipeline.yaml`):
```
Yapılandırma hatası: configs\invalid\empty-pipeline.yaml: pipeline: işlem hattı boş — 'stages' en az bir aşama içermeli (kayıtlı türler: aggregate, filter, parse, project)
(Hiçbir veri işlenmedi.)
```

**Aşama sırası tip uyumsuz** (`wrong-order.yaml` — filtre ayrıştırmadan önce):
```
Yapılandırma hatası: configs\invalid\wrong-order.yaml: stages[0] (filter): bu aşama LogRecord bekliyor ama önceki adım String üretiyor — öncesine şu aşamalardan biri gerekli: parse
(Hiçbir veri işlenmedi.)
```

Diğer örnekler (testlerde doğrulanır):
```
stages[0] (parse): bilinmeyen parametre 'formt' (geçerli parametreler: format)
stages[1] (project): 'fields' parametresi boş olmayan bir metin listesi (ör. [a, b]) olmalı, metin "timestamp" verildi
stages[1] (filter): 'path' alanı için geçersiz işleç '>=' (geçerli: ==, !=, startsWith, contains)
source (file): kaynak dosyası bulunamadı veya okunamıyor: data\olmayan.log (çalışma klasörü: ...)
sink: bilinmeyen hedef türü 'email' (kayıtlı türler: console, file)
YAML satır 2: girinti için sekme (tab) kullanılamaz, boşluk kullanın
```

**Çalışma zamanı veri hataları** (bozuk log satırı) ise yapılandırma hatası DEĞİLDİR: pipeline
çalışmaya devam eder, satır atlanır ve sayılır (`ayrıştırıcı: N hatalı satır atlandı`). Bunların
doğru ele alınması 5. haftanın konusudur.

## Komut satırı bayrakları (Artım 3, hâlâ çalışır)
```
logflow <log-dosyası> [--out dosya] [--min-status N] [--path-prefix P] [--since ISO] [--until ISO] [--fields a,b,c]
```
> **Git Bash notu:** Git Bash `/api` gibi argümanları Windows yoluna çevirir;
> `MSYS_NO_PATHCONV=1 ./logflow ...` kullanın. PowerShell ve cmd'de sorun yoktur.

## Yeni bir aşama türü eklemek (kod yeniden derlenmeden yeni pipeline; yeni TÜR için yalnızca eklenti)
1. `StageFactory` arayüzünü uygulayan bir sınıf yazın (`type()`, `inputType()`, `outputType()`, `create(Params)`).
2. Sınıf adını `resources/META-INF/services/logflow.config.StageFactory` dosyasına bir satır olarak ekleyin.
3. Artık yapılandırmada `- type: <yeni-ad>` kullanılabilir. `PipelineLoader`, `StageRegistry` ve
   `Main` **değişmez** (bkz. `StageRegistryTest.yeniAsamaYukleyiciDegismedenEklenir`).

## Yapı
```
src/logflow/
  Main.java                    --config → PipelineLoader | bayraklar → CliPipeline; run(); özet
  config/                      YENİ
    MiniYaml.java              YAML alt kümesi okuyucu (harici bağımlılık yok)
    PipelineLoader.java        yapılandırma → doğrulama → tip denetimi → Pipeline
    StageRegistry.java         tür adı → fabrika (ServiceLoader ile keşif)
    StageFactory / SourceFactory / SinkFactory.java   eklenti arayüzleri
    Params.java                tip denetimli parametre erişimi, bilinmeyen parametre tespiti
    ConfigException.java       yapılandırma zamanı hatası
    LoadedPipeline.java        pipeline + özet veren bileşenler
  plugins/                     YENİ  parse, filter, project, aggregate, file (kaynak), file/console (hedef)
  stage/
    AggregateStage.java        YENİ  gruplama + toplam (flush'ta yayar)
    FieldPredicates.java       YENİ  "alan işleç değer" → tip denetimli koşul
    ProjectionStage.java       DEĞİŞTİ  alan erişimi LogFields'tan
    ParserStage, PredicateFilterStage   DEĞİŞTİ  Summarizable (özet satırı)
  model/LogFields.java         YENİ  alan adı → erişimci (tek doğruluk kaynağı)
  core/
    Stage.java                 DEĞİŞTİ  flush(Emitter) akış sonu kancası
    Pipeline.java              DEĞİŞTİ  flush çağrısı, Pipeline.assemble(...)
    Summarizable.java          YENİ
  io/FileSink, ConsoleSink     DEĞİŞTİ  Summarizable; FileSink üst klasörü oluşturur
  cli/CliPipeline.java         YENİ  Artım 3 bayraklarından pipeline (Main'den taşındı)
resources/META-INF/services/   YENİ  logflow.config.{Stage,Source,Sink}Factory kayıt dosyaları
configs/                       YENİ  error-report.yaml, api-traffic.yaml, bandwidth-by-client.yaml
configs/invalid/               YENİ  5 hatalı örnek (README'deki hata mesajları)
```

## Testleri Çalıştırma
```
mvn test          # 89 test
mvn verify        # + JaCoCo kapsama raporu: target/site/jacoco/index.html
```

| Test sınıfı | Test | Ne doğrular |
|---|---:|---|
| `PipelineLoaderTest` | 17 | **geçerli yapılandırma, bilinmeyen aşama türü, eksik parametre, yanlış türde parametre, boş işlem hattı** + tip uyumsuz sıra, bilinmeyen parametre, eksik kaynak dosyası, YAML sözdizimi; her hatada çıktı dosyasının OLUŞMADIĞI |
| `ConfigsIntegrationTest` | 5 | depodaki 3 yapılandırma → 3 farklı çıktı; `configs/invalid/*` hepsi reddedilir |
| `MiniYamlTest` | 7 | ödevdeki örnek biçim, skaler tipler, listeler, yorumlar, kelime içi kesme işareti, Windows yolları, satır numaralı hatalar |
| `StageRegistryTest` | 4 | ServiceLoader keşfi, tekrar kayıt reddi, **yükleyici değişmeden yeni aşama** |
| `FieldPredicatesTest`, `AggregateStageTest` | 4 + 2 | işleçler, tip hataları, gruplama/sıralama |
| Önceki artımlar | 50 | Parser, filtre, projeksiyon, FileSink, Pipeline (flush dahil), CLI |
| **Toplam** | **89** | |

## Satır Kapsama (Line Coverage — JaCoCo)

| Paket | Satır kapsaması |
|---|---|
| `logflow.config` | **%87** (PipelineLoader %89, MiniYaml %88, StageRegistry %97) |
| `logflow.plugins` | **%90** |
| `logflow.stage` | **%96** |
| `logflow.core` | **%93** |
| `logflow.model` | **%97** |
| `logflow.io` | **%84** |
| `logflow.cli` | %75 (CliPipeline yalnızca elle denendi) |
| `logflow` (Main) | %0 — yalnızca kurulum kodu, elle denendi |
| **Tüm proje (deney programı hariç)** | **%86** |

## Teslim
Etiket: `v4` — değişiklikler: `CHANGELOG.md`; yapılandırma şeması ve mimari: `ARCHITECTURE.md`.
