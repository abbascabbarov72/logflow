# LogFlow — Artım 2: Tipli Kayıtlar ve İlk Gerçek Filtre

Pipeline artık `String` değil, değişmez bir alan modeli (`LogRecord`) taşır.
Access log satırları (Common Log Format / Combined) ayrıştırılır; hatalı satırlar
atlanır, sayılır ve toplam en sonda yazdırılır.

## Gereksinimler
- Java 17+ (JDK)
- Testler için: JUnit 5 (Maven `pom.xml` içinde tanımlı)

## Derleme ve Çalıştırma
Windows:
```
build.bat
logflow.bat data\access-small.log          :: 200 kayıt, 0 hatalı satır
logflow.bat data\access-with-errors.log    :: 6 kayıt, 4 hatalı satır
```
Linux / macOS: `./build.sh` ve `./logflow data/access-small.log`

Örnek çıktı:
```
2026-09-28T07:00:08Z 192.0.2.36 GET /products 200 24499B "Mozilla/5.0 (X11; Linux x86_64)"
...
--- Özet: 200 kayıt yazdırıldı, 0 hatalı satır atlandı ---
```

## Yapı
```
src/logflow/
  Main.java                 argüman oku -> pipeline kur -> run() -> özet
  core/                     Stage, Emitter, Source, Sink, Pipeline, istisnalar (DEĞİŞMEDİ)
  model/LogRecord.java      YENİ     değişmez alan kaydı (+ attributes genişleme noktası)
  stage/ParserStage.java    YENİ     CLF ayrıştırıcı; hatalı satırı atlar ve sayar
  io/FileLineSource.java    (değişmedi)
  io/ConsoleSink.java       DEĞİŞTİ  LogRecord'u tek satırda yazar
test/logflow/
  testing/CollectingEmitter.java   test dublörü (toplayıcı emitter)
  stage/ParserStageTest.java       12 test
  io/ConsoleSinkTest.java          2 test
  model/LogRecordTest.java         2 test
  core/PipelineTest.java           3 test
data/access-small.log, data/access-with-errors.log
```

## Hatalı satırlar
Bu hafta yalnızca **atlanır ve sayılır** (boş satır, eksik alan, geçersiz zaman damgası,
geçersiz durum kodu). Doğru ele alınmaları (hata kuyruğu, raporlama) **5. haftada** gelecek;
mimari katman katman inşa ediliyor.

## Testleri Çalıştırma
```
mvn test          # 19 test
mvn verify        # + JaCoCo kapsama raporu: target/site/jacoco/index.html
```
IntelliJ IDEA: `pom.xml`'i Maven projesi olarak açın, `test` klasörüne sağ tık > **Run 'All Tests'**.

Stage testleri dosya okumaz: aşama oluşturulur, ona bir dizgi verilir ve yaydığı çıktılar
`CollectingEmitter` ile yakalanır. Bu, `Stage` arayüzünün girdisini nereden aldığını
bilmemesi sayesinde mümkündür.

## Satır Kapsama (Line Coverage — JaCoCo)

| Paket | Satır kapsaması |
|---|---|
| `logflow.stage` (ParserStage) | **%92** |
| `logflow.model` (LogRecord) | **%100** |
| `logflow.core` | **%93** |
| `logflow.io` | %43 (FileLineSource dosyaya dokunduğu için birim testi yok) |
| `logflow` (Main) | %0 (yalnızca kurulum kodu) |
| **Tüm proje** | **%72** |

## Teslim
Etiket: `v2` — değişiklikler için [CHANGELOG.md](CHANGELOG.md).
