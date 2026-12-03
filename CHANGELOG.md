# Değişiklik Günlüğü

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
