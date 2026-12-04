# Değişiklik Günlüğü

## Ödev 8 — Adaptör Tasarım Kalıbı (LogFlow kodunda değişiklik yok)
- `odev8-adaptor/` — bağımsız Java programı (paketler `adaptor`, `adaptor.legacy`), 18 JUnit testi, kendi `pom.xml`'i ve betikleri
- `odev8-adaptor/Odev8_Adaptor_Kalibi_Sinif_Diyagrami.pdf` — sınıf diyagramı + açıklama; README'de "Adaptör Tasarım Kalıbı" bölümü
- `.gitattributes` — `odev8-adaptor/adaptor` betiği LF satır sonuyla

## Dokümantasyon — Ödev 7: Tasarım Kalıpları (kod değişikliği yok)
- `docs/tasarim-kaliplari/LogFlow_Odev7_Tasarim_Kaliplari.pdf` — v1–v5 kodunda kullanılan tasarım kalıpları; README'de özet tablo

## Dokümantasyon — UML Sınıf Diyagramları (kod değişikliği yok)
- `docs/uml/LogFlow_UML_Sinif_Diyagramlari.pdf` — kapak + Ödev 1–5 için 5 sınıf diyagramı (`v1`–`v5` etiketlerinden)
- `docs/uml/diyagram-N-vN.png` — her diyagramın önizlemesi; README'de "UML Sınıf Diyagramları" bölümü

## v5 — Artım 5: Hata Yönetimi, Doğrulama ve Dead-Letter Kanalı

**Eklenen dosyalar**
- `src/logflow/core/` — `ErrorPolicy` (fail_fast, skip, dead_letter, retry(n[, sonra])), `FailedRecord`,
  `RunSummary`, `ComponentStats`, `RecordRejects`, `HasRawInput`
- `src/logflow/stage/ValidationStage.java` (required, range, timestamp, ip kuralları), `stage/IpAddresses.java`
- `src/logflow/plugins/ValidateStageFactory.java` — `- type: validate` (META-INF/services'e kayıtlı)
- `configs/dirty-data.yaml` (kaos testi), `configs/empty-input.yaml`,
  `configs/invalid/dead-letter-missing.yaml`, `configs/invalid/bad-policy.yaml`
- `data/access-dirty.log`, `data/access-empty.log` — hocanın verdiği fixture, değiştirilmeden
- Testler: `DirtyDataChaosTest` (5), `PipelineErrorHandlingTest` (14), `FileLineSourceTest` (12),
  `ValidationStageTest` (6), `IpAddressesTest` (2), `ErrorPolicyTest` (4), `FailedRecordTest` (2),
  `CliPipelineTest` (2); `PipelineLoaderTest` 17 → 26 — toplam 147 test, satır kapsaması %91

**Değiştirilen dosyalar**
- `core/Pipeline.java` — bileşen başına politika uygular; dead-letter hedefini açar/kapatır ve
  `FailedRecord` yazar; sayaçları tutar; `run()` artık `RunSummary` döndürür, `lastRun()` hata
  durumunda da kısmi özeti verir; `Pipeline.Step(ad, aşama, politika)`; hedef yazma hatası, kaynak okuma
  hatası ve aşamadaki program hatası `PipelineException`'a sarılır
- `core/PipelineBuilder.java` — `via(ad, aşama, politika)`, `onSourceError(...)`, `deadLetterTo(...)`
- `core/Source.java` — `produce(out, rejects)` varsayılan metodu (eski kaynaklar değişmeden derlenir)
- `core/StageException.java`, `core/PipelineException.java` — kayıt vs. pipeline ayrımı belgelendi
- `io/FileLineSource.java` — katı UTF-8 (geçersiz bayt içeren satır reddedilir, bozulmaz),
  `maxLineBytes` (sınırlı bellek), UTF-8 BOM, CRLF, boş/yorum satırları; `Summarizable`
- `stage/ParserStage.java` — **davranış değişikliği:** bozuk satırı sessizce atlamak yerine nedeni
  söyleyen `StageException` fırlatır; durum kodu aralığı ve negatif bayt denetimi `ValidationStage`'e
  taşındı (sözdizimi ≠ anlam). `skippedCount()` ve özet satırı kaldırıldı (sayım artık `RunSummary`'de)
- `model/LogRecord.java` — `HasRawInput` (dead-letter'a kaydın ham satırı yazılır)
- `config/PipelineLoader.java` — `onError` (pipeline, kaynak, aşama düzeyinde), aşama `name`,
  `deadLetter` hedefi; dead_letter politikası hedefsizse, politika metni geçersizse, kaynakta retry
  varsa yükleme hatası
- `config/Params.java` — `optionalLong`, `optionalBoolean`, `optionalMap`, `optionalStringList`
- `plugins/FileSourceFactory.java` — `maxLineBytes`, `commentPrefix` parametreleri
- `cli/CliPipeline.java` — kaynak/parse/doğrulama hataları atlanır ve sayılır; varsayılan doğrulama
  (durum 100..599, bayt ≥ 0, IP biçimi); aşamalar adlandırıldı
- `Main.java` — her çalışmadan sonra (hata olsa bile) `RunSummary` yazdırılır
- `configs/{error-report,api-traffic,bandwidth-by-client}.yaml` — `parse` aşamasına `onError: skip`
  (varsayılan artık fail_fast olduğundan Artım 4 davranışı açıkça korunur)
- Testler: `ParserStageTest` (yeni davranış), `PipelineIntegrationTest`, `PipelineLoaderTest`,
  `StageRegistryTest`, `ConfigsIntegrationTest` (7 hatalı örnek)

## v4 — Artım 4: Yapılandırma Odaklı Birleştirme ve Aşama Kaydı

**Eklenen dosyalar**
- `src/logflow/config/` — `MiniYaml`, `PipelineLoader`, `StageRegistry`, `StageFactory`,
  `SourceFactory`, `SinkFactory`, `Params`, `ConfigException`, `LoadedPipeline`
- `src/logflow/plugins/` — `ParseStageFactory`, `FilterStageFactory`, `ProjectStageFactory`,
  `AggregateStageFactory`, `FileSourceFactory`, `FileSinkFactory`, `ConsoleSinkFactory`
- `resources/META-INF/services/logflow.config.{StageFactory,SourceFactory,SinkFactory}` — ServiceLoader kayıtları
- `src/logflow/stage/AggregateStage.java`, `src/logflow/stage/FieldPredicates.java`
- `src/logflow/model/LogFields.java`, `src/logflow/core/Summarizable.java`, `src/logflow/cli/CliPipeline.java`
- `configs/error-report.yaml`, `configs/api-traffic.yaml`, `configs/bandwidth-by-client.yaml`
- `configs/invalid/` — 5 hatalı örnek yapılandırma
- Testler: `PipelineLoaderTest` (17), `ConfigsIntegrationTest` (5), `MiniYamlTest` (7),
  `StageRegistryTest` (4), `FieldPredicatesTest` (4), `AggregateStageTest` (2) — toplam 89 test

**Değiştirilen dosyalar**
- `src/logflow/core/Stage.java` — `flush(Emitter)` akış sonu kancası (varsayılan, geriye uyumlu)
- `src/logflow/core/Pipeline.java` — kaynak bitince aşamaları flush eder; `Pipeline.assemble(...)`
- `src/logflow/Main.java` — `--config` desteği; yapılandırma/çalışma zamanı hatalarını ayırır
  (çıkış kodu 2 / 1); v3 bayrak kurulumu `CliPipeline`'a taşındı
- `src/logflow/stage/ProjectionStage.java` — alan erişimi `LogFields`'tan
- `src/logflow/stage/ParserStage.java`, `PredicateFilterStage.java`, `io/ConsoleSink.java`,
  `io/FileSink.java` — `Summarizable`; `FileSink` üst klasörü oluşturur
- `build.bat` — **hata düzeltmesi:** önceki sürüm tam yolları bir dosyaya yazıyordu; klasör adında
  boşluk veya Türkçe karakter (ör. `Masaüstü\yazilim mimarisi`) olunca `javac` başarısız oluyordu.
  Artık göreli yollar kullanılıyor ve `resources/` de kopyalanıyor. `build.sh` de `resources/`'ı kopyalar.
- `logflow.bat` — betiğin bulunduğu klasördeki `out/`'u kullanır
- `test/logflow/core/PipelineTest.java` (flush, assemble), `test/logflow/io/FileSinkTest.java` (üst klasör)
- `pom.xml` (`resources` dizini, sürüm 4.0), `.gitignore` (`output/`), `README.md`, `ARCHITECTURE.md`

**Değişmeyen dosyalar**
- `Emitter`, `Source`, `Sink`, `PipelineBuilder`, `LogRecord`, `ProjectedRecord`, `FileLineSource`, `Filters`

## v3 — Artım 3: Filtreleme, Projeksiyon ve Pipeline Builder

**Eklenen dosyalar**
- `src/logflow/stage/PredicateFilterStage.java` — `Predicate<LogRecord>` ile eleme, sayaçlar
- `src/logflow/stage/Filters.java` — `minStatus`, `pathPrefix`, `between` koşulları
- `src/logflow/stage/ProjectionStage.java` — alan alt kümesi (veri minimizasyonu)
- `src/logflow/model/ProjectedRecord.java` — projeksiyon çıktısı
- `src/logflow/io/FileSink.java` — dosyaya yazan, `open()/close()` uygulayan sink
- `src/logflow/io/LineFormat.java` — sink'lerin ortak satır biçimi
- `src/logflow/core/PipelineBuilder.java` — akıcı `from/via/to` kurucusu
- `src/logflow/cli/CliOptions.java` — `--min-status`, `--path-prefix`, `--fields`, `--since`, `--until`, `--out`
- `src/logflow/experiment/OrderingExperiment.java` — filtre sıralama deneyi
- Testler: `PredicateFilterStageTest` (8), `ProjectionStageTest` (6), `FileSinkTest` (5),
  `CliOptionsTest` (4), `PipelineIntegrationTest` (2), `testing/Records.java`, `test/fixtures/access-mini.log`

**Değiştirilen dosyalar**
- `src/logflow/core/Sink.java` — `open()/close()` varsayılan kancaları (geriye uyumlu)
- `src/logflow/core/Pipeline.java` — sink yaşam döngüsü (`finally` ile kapatma); iç `Builder`
  kaldırıldı, `Pipeline.from(...)` artık `PipelineBuilder` döndürür (`then` → `via`)
- `src/logflow/io/ConsoleSink.java` — `Sink<Object>`; biçim `LineFormat`'a taşındı
- `src/logflow/Main.java` — komut satırı seçeneklerine göre pipeline kurar, filtre özetleri
- `src/logflow/core/StageException.java`, `PipelineException.java` — `serialVersionUID`
- `test/logflow/core/PipelineTest.java` — `via`, yaşam döngüsü sırası ve builder testleri (6)
- `README.md`, `ARCHITECTURE.md` (sıralama deneyi), `pom.xml` (sürüm 3.0)

**Değişmeyen dosyalar**
- `Stage`, `Emitter`, `Source`, `ParserStage`, `LogRecord`, `FileLineSource`

## v2 — Artım 2: Tipli Kayıtlar ve İlk Gerçek Filtre

**Eklenen dosyalar**
- `src/logflow/model/LogRecord.java` — değişmez alan kaydı; `attributes` genişleme noktası
- `src/logflow/stage/ParserStage.java` — CLF/Combined ayrıştırıcı, hatalı satır sayacı
- `test/logflow/testing/CollectingEmitter.java` — toplayıcı emitter test dublörü
- `test/logflow/stage/ParserStageTest.java` — 12 test
- `test/logflow/io/ConsoleSinkTest.java`, `test/logflow/model/LogRecordTest.java`, `test/logflow/core/PipelineTest.java`
- `data/access-with-errors.log` — 4 hatalı satır içeren örnek
- `pom.xml` — JUnit 5 + JaCoCo, `CHANGELOG.md`

**Değiştirilen dosyalar**
- `src/logflow/io/ConsoleSink.java` — `Sink<LogRecord>`; kaydı okunabilir tek satırda yazar
- `src/logflow/Main.java` — pipeline'a `ParserStage` eklendi, sonda özet satırı
- `README.md`, `ARCHITECTURE.md`, `.gitignore`

**Değişmeyen dosyalar**
- `core/` paketinin tamamı (`Stage`, `Emitter`, `Source`, `Sink`, `Pipeline`, istisnalar)
- `io/FileLineSource.java`

## v1 — Artım 1: İskelet Pipeline
- Çekirdek arayüzler, `Pipeline`, `FileLineSource`, `ConsoleSink`, `Main`, örnek log.
