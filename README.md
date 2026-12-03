# LogFlow — Artım 3: Filtreleme, Projeksiyon ve Pipeline Builder

Okuyan, ayrıştıran, filtreleyen, projeksiyon uygulayan ve yazan, **yapılandırılabilir bir
komut satırı log filtresi**. Pipeline akıcı bir `PipelineBuilder` ile kurulur:

```java
Pipeline p = PipelineBuilder.from(new FileLineSource(in))
        .via(new ParserStage())
        .via(new PredicateFilterStage(r -> r.status() >= 400))
        .via(new ProjectionStage("timestamp", "clientIp", "status", "path"))
        .to(new FileSink(out));
```

## Gereksinimler
- Java 17+ (JDK)
- Testler için: Maven + JUnit 5 (`pom.xml` içinde tanımlı)

## Derleme
Windows: `build.bat` — Linux / macOS: `./build.sh`

## Kullanım
```
logflow <log-dosyası> [seçenekler]
  --out <dosya>          çıktıyı konsol yerine dosyaya yaz
  --min-status <N>       yalnızca status >= N olan kayıtlar (ör. 400)
  --path-prefix <önek>   yalnızca path bu önekle başlayanlar (ör. /api)
  --since <ISO-zaman>    bu andan itibaren (dahil), ör. 2026-09-28T07:30:00Z
  --until <ISO-zaman>    bu andan öncesi (hariç)
  --fields <a,b,c>       yalnızca bu alanları yaz: timestamp, clientIp, method,
                         path, status, bytes, userAgent
```

Örnekler (Windows):
```
logflow.bat data\access-small.log
logflow.bat data\access-small.log --min-status 400 --path-prefix /api --fields timestamp,clientIp,status
logflow.bat data\access-small.log --min-status 400 --fields timestamp,clientIp,status,path --out hatalar.txt
logflow.bat data\access-small.log --since 2026-09-28T07:30:00Z --until 2026-09-28T08:00:00Z
```

Örnek çıktı (2. komut):
```
timestamp=2026-09-28T07:02:06Z clientIp=192.0.2.49 status=401
...
--- Filtre min-status: 200 kayıt değerlendirildi, 62 geçti ---
--- Filtre path-prefix: 62 kayıt değerlendirildi, 9 geçti ---
--- Özet: 9 kayıt yazdırıldı, 0 hatalı satır atlandı ---
```

> **Git Bash notu:** Git Bash, `/api` gibi `/` ile başlayan argümanları Windows yoluna
> çevirir (`C:/Program Files/Git/api`). Git Bash'te `MSYS_NO_PATHCONV=1 ./logflow ...`
> şeklinde çalıştırın. PowerShell, cmd, Linux ve macOS'ta sorun yoktur.

Hatalı argüman → kullanım mesajı ve çıkış kodu 2; okunamayan dosya → çıkış kodu 1.

## Sıralama deneyi
```
java -cp out logflow.experiment.OrderingExperiment data/access-small.log 5000
```
Aynı iki filtre iki sırada 1.000.000 satır üzerinde çalıştırılır: **sonuçlar aynı,
maliyet farklı**. Ayrıntılar ve tablo: `ARCHITECTURE.md` → "Sıralama deneyi".

## Yapı
```
src/logflow/
  Main.java                       argümanları oku -> pipeline kur -> run() -> özet
  cli/CliOptions.java             YENİ     argüman ayrıştırma ve doğrulama
  core/
    Stage, Emitter, Source        (değişmedi)
    Sink.java                     DEĞİŞTİ  open()/close() varsayılan kancaları
    Pipeline.java                 DEĞİŞTİ  sink yaşam döngüsü; kurulum builder'a taşındı
    PipelineBuilder.java          YENİ     akıcı from/via/to
  model/
    LogRecord.java                (değişmedi)
    ProjectedRecord.java          YENİ     projeksiyon çıktısı (sıralı alanlar)
  stage/
    ParserStage.java              (değişmedi)
    PredicateFilterStage.java     YENİ     koşula göre eler
    Filters.java                  YENİ     minStatus, pathPrefix, between
    ProjectionStage.java          YENİ     alan alt kümesi
  io/
    FileLineSource.java           (değişmedi)
    ConsoleSink.java              DEĞİŞTİ  Sink<Object>, ortak LineFormat
    FileSink.java                 YENİ     dosyaya yazar, open/close
    LineFormat.java               YENİ     sink'lerin ortak satır biçimi
  experiment/OrderingExperiment.java  YENİ  filtre sıralama deneyi
test/
  fixtures/access-mini.log        entegrasyon testi verisi (7 satır, 1 bozuk)
  logflow/PipelineIntegrationTest.java   3 aşamalı pipeline -> çıktı dosyası doğrulanır
  logflow/stage/  PredicateFilterStageTest, ProjectionStageTest, ParserStageTest
  logflow/io/     FileSinkTest, ConsoleSinkTest
  logflow/core/   PipelineTest     logflow/cli/ CliOptionsTest     logflow/model/ LogRecordTest
```

## Testleri Çalıştırma
```
mvn test          # 47 test
mvn verify        # + JaCoCo kapsama raporu: target/site/jacoco/index.html
```
IntelliJ IDEA: `pom.xml`'i Maven projesi olarak açın, `test` klasörüne sağ tık > **Run 'All Tests'**.

| Test sınıfı | Test sayısı |
|---|---:|
| `ParserStageTest` | 12 |
| `PredicateFilterStageTest` | 8 |
| `ProjectionStageTest` | 6 |
| `PipelineTest` (builder + yaşam döngüsü) | 6 |
| `FileSinkTest` | 5 |
| `CliOptionsTest` | 4 |
| `PipelineIntegrationTest` | 2 |
| `ConsoleSinkTest`, `LogRecordTest` | 2 + 2 |
| **Toplam** | **47** |

## Satır Kapsama (Line Coverage — JaCoCo)

| Paket | Satır kapsaması |
|---|---|
| `logflow.stage` | **%96** (PredicateFilterStage %100, ProjectionStage %100, ParserStage %92) |
| `logflow.core` | **%96** (PipelineBuilder %100) |
| `logflow.cli` | **%100** |
| `logflow.model` | **%100** |
| `logflow.io` | **%80** (FileSink %84) |
| `logflow` (Main) | %0 — yalnızca kurulum kodu, elle denendi |
| `logflow.experiment` | %0 — deney programı, test kodu değil |
| **Tüm proje (deney hariç)** | **%78** |

## Teslim
Etiket: `v3` — değişiklikler için `CHANGELOG.md`, mimari ve sıralama deneyi için `ARCHITECTURE.md`.
