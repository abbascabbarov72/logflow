# ARCHITECTURE — Artım 1

**Mimari odak:** bileşenler (components) ve konnektörler (connectors);
arayüz (interface) ile gerçekleme (implementation) arasındaki fark.

## İki kutulu diyagram

```
                         Pipeline
   +---------------------------------------------------------+
   |                                                         |
   |  +------------------+    Emitter<String>   +-----------+|
   |  |  FileLineSource  | -------------------> |ConsoleSink||
   |  | (Source<String>) |   [ Stage* — boş ]   |  (Sink)   ||
   |  +------------------+                      +-----------+|
   +---------------------------------------------------------+
                ^
                |  from(...).to(...)  +  run()
              Main
```

## Kelime dağarcığı
| Terim | Anlamı |
|---|---|
| **Record** | Pipeline'da akan tek veri birimi. Bu hafta: bir `String` satır. |
| **Source** | Kayıt üretir (`produce`). |
| **Stage** | Kaydı işler; 0..N çıktı yayar (`process`). |
| **Sink** | Kaydı tüketir (`consume`). |
| **Pipeline** | Bileşenleri sırayla bağlar ve `run()` ile çalıştırır. |
| **Emitter** | Konnektör — bileşenler birbirini yalnızca bu arayüzle tanır. |

## Arayüz ve gerçekleme
`Source`, `Stage`, `Sink`, `Emitter` **sözleşmedir**; `FileLineSource` ve
`ConsoleSink` bu sözleşmelerin **değiştirilebilir gerçeklemeleridir**.
`Pipeline` somut sınıfları tanımaz, yalnızca arayüzlere bağlıdır. Bu sayede ileride
yeni kaynaklar, sink'ler ve stage'ler mevcut kod değiştirilmeden eklenebilir.

## Tasarım kararları
1. **Neden `process` değer döndürmüyor da `Emitter` kullanıyor?**
   Bir filtre bir girdi için 0 çıktı, bir ayrıştırıcı 1 çıktı, bir bölücü N çıktı
   üretebilir. Dönüş değeri 1:1 ilişkiyi zorlar; `Emitter` zorlamaz.
2. **Push modeli:** Source kayıtları Emitter zinciri boyunca sink'e iter.
3. **Main'de iş mantığı yok:** yalnızca argüman → kurulum → `run()`.
4. **Yaşam döngüsü:** `open()/close()` kancaları şimdiden var; bu hafta boş,
   ama `Pipeline` yine de çağırır (açılış sırasıyla aç, ters sırayla kapat).
5. **Hata:** `StageException` (checked) Pipeline içinde `PipelineException`'a sarılır.

## Değer henüz görünmüyor — bu normal
Bu hafta sistem `cat` komutundan farklı bir şey yapmıyor. Pipeline'ın değeri,
sonraki artımlarda stage eklendikçe (ayrıştırma, filtreleme, toplama) ortaya çıkacak;
iskelet önce kurulur.

---

# Artım 2 — Tipli kayıtlar

**Mimari odak:** sorumlulukların ayrılması; veri soyutlama; test disiplininin başlangıcı.

```
FileLineSource --String--> ParserStage --LogRecord--> ConsoleSink
  (Source)                   (Stage)                     (Sink)
```

## Ne değişti, ne değişmedi
- Yeni aşama (`ParserStage`) pipeline'ın **ortasına** eklendi; komşu bileşenlerden
  `FileLineSource` ve `core/` paketi **hiç değişmedi**.
- Yalnızca `ConsoleSink` (artık `LogRecord` yazıyor) ve `Main` (kurulum) değişti.

## Sorumluluklar
| Bileşen | Tek sorumluluğu |
|---|---|
| `FileLineSource` | Satırları okumak |
| `ParserStage` | Metni alan modeline çevirmek |
| `LogRecord` | Veriyi değişmez biçimde taşımak |
| `ConsoleSink` | Kaydı göstermek |

## `attributes` neden var?
`LogRecord.attributes` bir **genişleme noktasıdır**. 5–7. haftalarda eklenecek aşamalar,
bugünkü ayrıştırıcının hiçbir şey bilmediği verileri (zenginleştirme, etiketler vb.)
kayda ekleyecek. Kayıt tipini her seferinde değiştirmek yerine bu eşleme kullanılır;
`withAttribute(...)` kaydı değiştirmez, yeni bir kopya döndürür.

## Demo soruları
- *Ayrıştırıcıyı eklemek için hangi dosyaları değiştirdiniz?* Yalnızca `ConsoleSink.java`
  ve `Main.java`. Pipeline çekirdeği ve kaynak aynı kaldı.
- *Ayrıştırıcı testi dosya okumuyor — nasıl?* `Stage` girdisini nereden aldığını bilmez;
  testte ona doğrudan bir `String` verilir ve çıktılar `CollectingEmitter` ile toplanır.
  Böylece testler hızlı, tekrarlanabilir ve dosya sisteminden bağımsızdır.

---

# Artım 3 — Bileşim: Filtreleme, Projeksiyon ve Pipeline Builder

**Mimari odak:** modülerlik; bileşilebilirlik; aşama düzeyinde tek sorumluluk.

```
FileLineSource -> ParserStage -> PredicateFilterStage* -> [ProjectionStage] -> FileSink | ConsoleSink
   String           LogRecord          LogRecord              ProjectedRecord
```

## Yeni bileşenler
| Bileşen | Tek sorumluluğu |
|---|---|
| `PredicateFilterStage` | `Predicate<LogRecord>` sağlanırsa kaydı iletir, sağlanmazsa eler |
| `Filters` | Hazır koşullar: `minStatus`, `pathPrefix`, `between` (zaman aralığı) |
| `ProjectionStage` | Kaydı seçilen alanlara indirger → `ProjectedRecord` |
| `FileSink` | Dosyaya yazar; `open()`'da açar, `close()`'da kapatır |
| `PipelineBuilder` | Akıcı kurulum: `from(...).via(...).via(...).to(...)` |
| `CliOptions` | Komut satırı argümanlarını ayrıştırır ve doğrular (pipeline kurmaz) |

**Filtre ile dönüştürücü aynı mimari öğedir:** `PredicateFilterStage` (0 veya 1 çıktı) ve
`ProjectionStage` (her zaman 1, ama farklı tipte çıktı) aynı `Stage<I,O>` arayüzünü uygular.
Pipeline ikisini ayırt etmez; Artım 1'deki "`process` değer döndürmez, `Emitter`'a yayar"
kararı burada karşılığını verir.

## Yaşam döngüsü kancaları artık süs değil
`Sink` arayüzüne `open()/close()` varsayılan metotları eklendi (mevcut sink'ler değişmeden
derlenir). `Pipeline.run()` sırası: sink açılır → stage'ler açılır → kayıtlar itilir →
stage'ler ters sırada kapanır → sink kapanır. Kapatma `finally` içindedir, yani hata olsa da yapılır.

`FileSink` arabellekli yazar. `FileSinkTest.closeCagrilmadanArabellektekiVeriDosyadaYoktur`
testi bu dersi gösterir: `close()` çağrılmadan önce dosya boyutu **0 bayt**tır; veri ancak
`close()` ile diske iner. Yazma akışını hiç kapatmayan bir sink çıktıyı sessizce kaybeder.

## Veri minimizasyonu
`ProjectionStage` yalnızca istenen alanları aşağı akıtır. Örneğin hata raporu için
`--fields timestamp,status,path` seçilirse `clientIp` ve `userAgent` (kişisel veri sayılabilir)
çıktı dosyasına hiç ulaşmaz. Çıktı küçülür, gizlilik riski azalır.

## Builder: neden ve nasıl
- `via()` her çağrıda **yeni** bir builder döndürür (değişmez), ara adımlar güvenle dallandırılabilir.
- Tip parametresi `T`, zincirin o noktasındaki kayıt tipidir: `ProjectionStage`'den sonra
  `PredicateFilterStage` eklemek **derleme hatasıdır** (çünkü artık `LogRecord` değil `ProjectedRecord` akıyor).
- Builder, 4. haftada yerini yapılandırma dosyasına bırakacak; şimdilik pipeline'ı
  komut satırı argümanlarına göre `Main` kuruyor.

## Sıralama deneyi

**Soru:** İki filtrenin sırası değişirse sonuç ve performans değişir mi?

**Yöntem:** `logflow.experiment.OrderingExperiment` — `data/access-small.log` 5000 kez
tekrarlanarak **1.000.000 satır** elde edildi. Her sıra için 3 ısınma + 7 ölçüm turu yapıldı,
medyan süre alındı. Her filtre kaç kez değerlendirildiğini sayar (`evaluatedCount`).
Ortam: JDK 26, Windows 11, tek iş parçacığı.

```
java -cp out logflow.experiment.OrderingExperiment data/access-small.log 5000
```

**Sonuçlar:**

| Deney | Sıra | 1. filtre | 2. filtre | Toplam değerlendirme | Medyan süre | Çıktı |
|---|---|---:|---:|---:|---:|---|
| 1) Ham satır + Parser | A: status>=400 → /api | 1.000.000 | 310.000 | 1.310.000 | 1831 ms | 45.000 kayıt |
| | B: /api → status>=400 | 1.000.000 | 120.000 | 1.120.000 | 1816 ms | **aynı** |
| 2) Ayrıştırılmış, iki ucuz filtre | A: status>=400 → /api | 1.000.000 | 310.000 | 1.310.000 | 42 ms | 45.000 kayıt |
| | B: /api → status>=400 | 1.000.000 | 120.000 | 1.120.000 | 46 ms | **aynı** |
| 3) Ayrıştırılmış, ucuz + pahalı (regex) | A: status>=400 → bot-regex | 1.000.000 | 310.000 | 1.310.000 | **381 ms** | 100.000 kayıt |
| | B: bot-regex → status>=400 | 1.000.000 | 370.000 | 1.370.000 | **1023 ms** | **aynı** |

**Gözlemler:**
1. **Sonuçlar her durumda birebir aynı** (filtreler birbirinden bağımsız koşullardır; sıralama
   değişmeli/commutative). Bu, aşamaların gerçekten bileşilebilir olduğunu gösterir.
2. **Maliyet sıraya bağlıdır.** Daha seçici filtre önce gelirse ikinci filtreye daha az kayıt
   ulaşır: `/api` filtresi kayıtların %12'sini, `status>=400` ise %31'ini geçirir; bu yüzden B
   sırası %15 daha az değerlendirme yapar.
3. **Ancak süre farkı, filtrenin maliyetine bağlıdır.** İki ucuz filtrede (deney 2) fark ölçüm
   gürültüsü içinde kalır. Tam pipeline'da (deney 1) sürenin **~%97'si ayrıştırmaya** gider,
   filtre sırası neredeyse fark etmez. Pahalı bir filtre (regex) söz konusu olduğunda ise
   (deney 3) ucuz filtreyi öne almak süreyi **~2,7 kat** kısaltır.
4. **Kural:** ucuz ve seçici filtreleri öne, pahalı filtreleri arkaya koy.

**Ayrıştırmadan önce filtreleme mümkün değil:** filtreler `LogRecord` alanlarına (status, path)
bakar; bu alanlar ancak `ParserStage`'den sonra vardır. Builder'ın tip parametresi bunu
derleme zamanında zorlar: `PipelineBuilder<String>`'e `PredicateFilterStage` eklenemez.

**Projeksiyondan önce mi sonra mı filtrelemek — gerçek bir ödünleşim:**
- *Önce filtrele, sonra projekte et* (bizim tercihimiz): filtre kaydın tüm alanlarını görebilir
  (ör. `userAgent` ile bot elemek mümkün) ve elenen kayıtlar için projeksiyon hiç yapılmaz.
- *Önce projekte et, sonra filtrele*: aşağı akan kayıt küçülür (bellek, ağ, gizlilik açısından
  daha iyi), ama filtre yalnızca projeksiyonda **kalan** alanlara bakabilir; atılan bir alanla
  filtrelemek artık imkânsızdır. Bizim tasarımımızda bu hata derleme zamanında yakalanır.

## Demo soruları
- *Yeni aşamaları eklemek için hangi mevcut dosyalar değişti?* `Sink` (geriye uyumlu
  `open/close`), `Pipeline` (sink yaşam döngüsü + builder'a taşındı), `ConsoleSink`
  (`Sink<Object>`), `Main` (CLI). `ParserStage`, `FileLineSource`, `LogRecord`, `Stage`,
  `Emitter`, `Source` **hiç değişmedi**.
- *Neden FileSink close() çağırmak zorunda?* `BufferedWriter` veriyi bellekte biriktirir;
  `close()` arabelleği boşaltıp dosyayı kapatır. Bkz. `FileSinkTest`.

---

# Artım 4 — Yapılandırma Odaklı Birleştirme ve Aşama Kaydı

**Mimari odak:** genişletilebilirlik; eklenti/kayıt defteri (plugin/registry) kalıbı;
mimari **tanımının** (YAML) mimari **gerçekleştiriminden** (Java sınıfları) ayrılması.

```
configs/*.yaml ──► MiniYaml ──► PipelineLoader ──► StageRegistry ──► *Factory.create(Params)
   (tanım)        (ağaç)        (doğrula, tip     (tür adı → fabrika,       (aşama örneği)
                                 denetimi, kur)     ServiceLoader keşfi)
                                      │
                                      ▼
                         Pipeline.assemble(source, stages, sink) ──► run()
```

## Yapılandırma şeması

```yaml
pipeline:
  name: <metin>                 # isteğe bağlı, varsayılan "pipeline"; özet başlığında görünür
  source:                       # ZORUNLU
    type: <kaynak türü>         # kayıtlı: file
    params: { ... }
  stages:                       # ZORUNLU, en az 1 öğe; sırayla uygulanır
    - type: <aşama türü>        # kayıtlı: parse, filter, project, aggregate
      params: { ... }           # isteğe bağlı (aşamanın zorunlu parametresi yoksa)
  sink:                         # ZORUNLU
    type: <hedef türü>          # kayıtlı: file, console
    params: { ... }
```
Her düzeyde yalnızca yukarıdaki anahtarlar kabul edilir; bilinmeyen anahtar (ör. `sinks`, `prams`)
bir yazım hatası olarak reddedilir.

### Bileşen türleri ve parametreleri

| Tür | Yer | Giriş → Çıkış | Parametreler (Z = zorunlu) |
|---|---|---|---|
| `file` | source | — → `String` | `path` (Z, metin): okunacak log dosyası; yükleme anında var olduğu denetlenir |
| `parse` | stage | `String` → `LogRecord` | `format` (metin, varsayılan `clf`; `clf` veya `combined`) |
| `filter` | stage | `LogRecord` → `LogRecord` | `field` (Z), `op` (Z), `value` (Z) — tablo aşağıda |
| `project` | stage | `LogRecord` → `ProjectedRecord` | `fields` (Z, metin listesi): `timestamp, clientIp, method, path, status, bytes, userAgent` |
| `aggregate` | stage | `LogRecord` → `ProjectedRecord` | `groupBy` (Z, alan adı), `sum` (Z, sayısal alan: `status`/`bytes`) |
| `file` | sink | her şey → dosya | `path` (Z, metin); üst klasör yoksa oluşturulur |
| `console` | sink | her şey → konsol | parametre yok |

`filter` için alan türüne göre geçerli işleçler ve `value` tipi:

| Alanlar | İşleçler | `value` tipi |
|---|---|---|
| `status`, `bytes` | `==` `!=` `>` `>=` `<` `<=` | tamsayı (ör. `400`) — tırnaklı `"400"` metindir, reddedilir |
| `clientIp`, `method`, `path`, `userAgent` | `==` `!=` `startsWith` `contains` | metin |
| `timestamp` | `==` `>` `>=` `<` `<=` | ISO-8601 zaman metni (ör. `2026-09-28T07:30:00Z`) |

### YAML alt kümesi
Harici kütüphane kullanılmaması için `MiniYaml` YAML'ın yapılandırmaya yeten alt kümesini okur:
girintili eşlemeler, `- ` listeleri, liste içinde eşleme, satır içi `{ }` ve `[ ]`, tek/çift tırnak,
`#` yorumları. Tamsayılar `Long`, tırnaklı değerler her zaman metin olur. Sekmeyle girinti,
çok satırlı metin (`|`, `>`), çapa/takma ad desteklenmez ve **satır numaralı** hata verir.

## Kayıt defteri: switch yok, veri odaklı
`StageRegistry` bir `Map<String, StageFactory>`'dir ve **`java.util.ServiceLoader`** ile doldurulur:

```
resources/META-INF/services/logflow.config.StageFactory
    logflow.plugins.ParseStageFactory
    logflow.plugins.FilterStageFactory
    logflow.plugins.ProjectStageFactory
    logflow.plugins.AggregateStageFactory
```
Yükleyici `registry.stage(type)` ile fabrikayı bulur; kodda tür adlarını sayan hiçbir `switch`/`if`
zinciri yoktur. Yeni bir aşama türü = yeni bir `StageFactory` sınıfı + bu dosyaya bir satır.
Aynı tür adı iki kez kaydedilirse başlangıçta hata verilir. Testler `register(...)` ile
programatik eklenti kaydeder (`StageRegistryTest`).

**Kilometre taşı:** *yeni bir işlem hattı* için kod derlenmez — yalnızca YAML yazılır.
*Yeni bir aşama türü* için yalnızca eklenti sınıfı derlenir; yükleyici/kayıt/`Main` değişmez.

## Yükleyici ne denetler (sırasıyla)
1. YAML sözdizimi (satır numarasıyla).
2. Yapı: `pipeline`, `source`, `stages`, `sink` var mı; bilinmeyen anahtar var mı; `stages` boş mu.
3. Her bileşen: tür kayıtlı mı (değilse kayıtlı türler listelenir).
4. **Tip zinciri:** her aşamanın `inputType()`'ı önceki adımın `outputType()`'ını kabul ediyor mu
   (ör. `filter` `parse`'tan önce gelemez; hata mesajı köprü olabilecek aşamayı önerir).
   Builder'da (Artım 3) derleyicinin yaptığı denetimi, yapılandırmada yükleyici yapar.
5. Parametreler: zorunlular var mı, tipleri doğru mu, anlamsal olarak geçerli mi
   (bilinmeyen alan, işleç), fazladan/yanlış yazılmış parametre var mı (`Params.rejectUnknown`).
6. Kaynak dosyası var ve okunabilir mi.

Ancak hepsi geçerse `Pipeline.assemble(...)` çağrılır ve döner — **`run()` henüz çağrılmamıştır.**

## Yapılandırma zamanı hatası vs. çalışma zamanı veri hatası

| | Yapılandırma zamanı | Çalışma zamanı (veri) |
|---|---|---|
| Örnek | bilinmeyen aşama, eksik/yanlış tipte parametre, yanlış sıra | bozuk log satırı, geçersiz tarih |
| Ne zaman | `PipelineLoader.load(...)` sırasında, **veri okunmadan önce** | `run()` sırasında, satır satır |
| Davranış | **fail fast, fail loudly:** `ConfigException`, açıklayıcı mesaj, çıkış kodu 2, hiçbir çıktı dosyası oluşmaz | satır atlanır ve sayılır, işlem devam eder (5. haftada hata kuyruğu) |
| Neden | Yanlış yapılandırma her kaydı yanlış işler; erken durmak ucuz ve güvenlidir | Tek bir bozuk satır milyonlarca doğru satırı durdurmamalı |

`PipelineLoaderTest`'teki her hata testi ayrıca çıktı dosyasının **oluşmadığını** doğrular.

## Yeni çekirdek kanca: `Stage.flush(Emitter)`
`bandwidth-by-client` gibi **biriktiren** bir aşama, sonucunu ancak tüm kayıtları gördükten sonra
bilebilir. `close()` bir `Emitter` almadığı için yayamaz. Bu yüzden `Stage` arayüzüne varsayılan
(boş) bir `flush(Emitter<O>)` eklendi; `Pipeline`, kaynak bitince aşamaları **yukarıdan aşağıya**
sırayla flush eder, böylece bir aşamanın flush'ta yaydığı kayıtlar sonraki aşamalardan normal
şekilde geçer. Mevcut aşamalar değişmeden derlenir (varsayılan metot).

## Demo soruları
- *Yeni bir pipeline için ne derlemek gerekir?* Hiçbir şey — `configs/` altına yeni bir YAML.
- *Yeni bir aşama türü için hangi dosyalar değişir?* Yalnızca yeni `XxxStageFactory` (ve aşamanın
  kendisi) eklenir, `META-INF/services` dosyasına bir satır yazılır. `PipelineLoader`,
  `StageRegistry`, `Main` değişmez.
- *Hata neden veri işlenmeden yakalanıyor?* Yükleyici tüm doğrulamaları `Pipeline` nesnesini
  kurmadan önce yapar; `run()` ancak yükleme başarılı olursa çağrılır.

---

# Artım 5 — Hata Yönetimi, Doğrulama ve Dead-Letter Kanalı

**Mimari odak:** dayanıklılık (resilience). Hata yönetimi sonradan eklenen bir yama değil,
ayrı bir **çıkış yolu** ve bileşen başına seçilen bir **politika** olarak mimarinin parçasıdır.

## Diyagram: iki bağımsız çıkış yolu

```
                    ┌───────────┐     ┌───────────┐     ┌────────────┐     ┌───────────┐     ┌──────────────┐
 access-dirty.log ─►│  Source   │────►│   parse   │────►│  validate  │────►│  project  │────►│  Sink (ana)  │──► dirty-data.txt
                    │ UTF-8 +   │     │ sözdizimi │     │ kurallar   │     │           │     └──────────────┘
                    │ satır     │     └─────┬─────┘     └─────┬──────┘     └─────┬─────┘
                    │ sınırı    │           │ StageException  │                  │
                    └─────┬─────┘           ▼                 ▼                  ▼
                          │        ┌─────────────────────────────────────────────────────┐
              reddet ────►└───────►│ ErrorPolicy (bileşen başına, yapılandırmadan)        │
              (RecordRejects)      │  fail_fast → PipelineException (dur)                 │
                                   │  skip      → say ve at                                │
                                   │  retry(n)  → aynı kaydı tekrar dene, sonra ...        │
                                   │  dead_letter ─┐                                       │
                                   └───────────────┼───────────────────────────────────────┘
                                                   ▼
                                   FailedRecord(rawInput, stageName, exception, timestamp)
                                                   │
                                                   ▼
                                        ┌─────────────────────┐
                                        │  Dead-letter Sink   │──► dirty-data.dead-letter.txt
                                        └─────────────────────┘

        her bileşenin sayaçları ──► RunSummary (okunan, yazılan, elenen, atlanan, dead-letter, süre) ──► konsol / metrikler
```

Ana akış ile dead-letter akışı **birbirinden bağımsızdır**: ayrı hedef nesneleri, ayrı açma/kapama
(dead-letter ana hedeften sonra açılır, ondan önce kapanır), ayrı sayaçlar. Dead-letter hedefi de
kayıt defterindeki sıradan bir hedef türüdür (`file`, `console`) — yeni bir altyapı gerekmedi.

## Hata modeli: StageException ve PipelineException

| | `StageException` (checked) | `PipelineException` (unchecked) |
|---|---|---|
| Anlamı | **Tek bir kayıt** işlenemedi; kurtarılabilir | **Pipeline devam edemez** |
| Örnek | kesik satır, geçersiz zaman, negatif bayt, çözülemeyen bayt, geçici ağ hatası | fail_fast politikası tetiklendi, kaynak dosyası okunamadı, hedefe yazılamadı (disk dolu), aşamada program hatası (NPE) |
| Kim fırlatır | aşama (`process`) veya kaynak (`RecordRejects.reject`) | yalnızca `Pipeline` (sarmalayarak) |
| Kim karar verir | aşama değil, **pipeline**, bileşenin `ErrorPolicy`'sine bakarak | — |
| Sonuç | atla / dead-letter / tekrar dene / (fail_fast ise) PipelineException'a dönüşür | çalışma durur; hedefler `finally` ile kapatılır; `lastRun()` kısmi özeti verir; çıkış kodu 1 |

Bu ayrım neden önemli: aşama **ne olduğunu** bilir (bu satır biçime uymuyor), ama **ne yapılacağını**
bilemez — aynı ayrıştırıcı bir raporda hatalı satırı atlamalı, bir faturalama hattında durmalıdır.
Karar bu yüzden yapılandırmaya, yani aşamanın dışına taşındı.

**Program hatası kayıt hatası değildir.** Aşama `StageException` dışında bir istisna (ör.
`NullPointerException`) fırlatırsa politika `skip` olsa bile pipeline durur: bir hatayı atlayarak
gizlemek, her kaydı sessizce bozan bir hatayı fark edilmez kılardı.

**Varsayılan politika `fail_fast`'tır.** Veri kaybı her zaman bilinçli bir seçim olmalı; Artım 4'teki
"sessizce atla" davranışı isteyenler `onError: skip` yazar (mevcut üç yapılandırmaya eklendi).

## Sözdizimi ve anlam ayrıldı: parse ≠ validate

`ParserStage` artık yalnızca "satır CLF biçimine uyuyor mu?" sorusunu yanıtlar. Durum kodu aralığı,
negatif bayt gibi denetimler `ValidationStage`'e taşındı. Böylece kurallar **yapılandırmadan** seçilir
(bir sistem için 2099 tarihli kayıt hatadır, bir test ortamı için değil) ve her ret, hangi kuralın
ihlal edildiğini söyler. Bir kayıt birden fazla kuralı ihlal ederse hepsi tek mesajda listelenir.

## Kirli dosyadaki her hata türü → yakalayan bileşen → politika

`configs/dirty-data.yaml` ile (`onError: dead_letter` pipeline varsayılanı):

| Satır | Hata türü (fixture README) | Yakalayan | Neden / kural | Politika → sonuç |
|---:|---|---|---|---|
| 1 | yorum satırı (`# ...`) | kaynak | `commentPrefix: "#"` — veri değil | yok sayılır, kayıt sayılmaz (kaynak özetinde "1 boş/yorum satırı") |
| 2, 3, 6 | geçerli kayıtlar (200, 401, 304) | — | — | ana hedefe yazılır |
| 4 | kesik kayıt — yarım zaman damgası | `parse` | CLF biçimine uymuyor | `dead_letter` |
| 9 | kesik kayıt — bayt ve sonraki alanlar eksik | `parse` | CLF biçimine uymuyor | `dead_letter` |
| 5 | negatif bayt sayısı (`-45`) | `validate` | `ranges: { bytes: [0, 1073741824] }` | `dead_letter` |
| 7 | 1970 zaman damgası | `validate` | `timestamp: { notBefore: 2000-01-01 }` | `dead_letter` |
| 8 | 2099 zaman damgası | `validate` | `timestamp: { notAfter: 2030-01-01 }` | `dead_letter` |
| 10 | user-agent'ta UTF-8 olmayan baytlar (`0xFF 0xFE 0xFA`) | kaynak | katı UTF-8 çözümü; satır U+FFFD ile **bozulmaz**, baytlar `\xFF` olarak görünür | `dead_letter` |
| 11 | 100 KiB'lık tek satır (102 400 bayt) | kaynak | `maxLineBytes: 8192`; yalnızca ilk 8 KiB bellekte tutulur, dead-letter'a 200 baytlık önizleme yazılır | `dead_letter` |
| — | boş dosya (`access-empty.log`) | — | — | çökmeden biter, tüm sayaçlar 0 (`empty-input.yaml`) |

Denklem: **okunan 10 = yazılan 3 + elenen 0 + atlanan 0 + dead-letter 7** (yorum satırı veri sayılmaz;
fixture README'si bu uyarlamaya izin verir). `DirtyDataChaosTest` aynı dosyayı `skip` (7 atlanan) ve
`fail_fast` (4. satırda durur, önceki 2 kayıt yazılmış ve dosya kapatılmış) ile de çalıştırır;
`maxLineBytes` yükseltilince 100 KiB'lık satır geçerli bir kayıt olarak ana hedefe ulaşır.

**Satır sınırı neden kaynakta?** Uzun satırı ayrıştırıcıya kadar taşımak, önce onu belleğe almak
demektir; 1 GB'lık tek "satır" programı çökertir. Kaynak sınırı aşan baytları saklamadan sayar —
bellek kullanımı satır uzunluğundan bağımsızdır.

## RETRY(n)
Aynı kaydı aynı aşamada n kez daha dener; hâlâ olmazsa `retry(n, sonra)` ile verilen politika
(varsayılan `fail_fast`) uygulanır. Geçici hatalar (6. haftanın ağ/G/Ç aşamaları) içindir; bugünkü
aşamaların hataları deterministik olduğundan yapılandırmalarda kullanılmaz, testlerde "iki kez
başarısız olup üçüncüde başaran" bir aşamayla doğrulanır. İki güvenlik kuralı:
- Çıktı yaydıktan **sonra** hata veren kayıt tekrar denenmez (aşağı akışta çift kayıt oluşurdu).
- Kaynakta `retry` yapılandırma hatasıdır: aynı baytları yeniden okumak sonucu değiştirmez.

## RunSummary: muhasebe ve metriklerin temeli
Sayaçlar **birbirinden bağımsız yerlerde** tutulur: kaynakta, her aşamanın girişinde/çıkışında ve
hedeflerde. Her girdi tam olarak bir sonuca varır — geçti, elendi (filtre/toplama), atlandı,
dead-letter'a gitti, durdurdu — bu yüzden şu denklem bir kaydın sessizce kaybolmadığının kanıtıdır:

```
okunan + üretilen = yazılan + elenen + atlanan + dead-letter (+ durduran)
```
(`üretilen`: bir girdiden birden fazla çıktı ya da toplamanın flush'ta yaydığı gruplar.)
`reconciles()` ayrıca her bileşenin kendi içinde dengeli olduğunu, ardışık bileşenlerde çıktının
sonraki girişe, dead-letter sayısının dead-letter hedefine yazılana eşit olduğunu denetler.
Fail-fast ile yarıda kalan çalışmada da özet (`lastRun()`) vardır ve `Main` onu yazdırır.

`RunSummary.metrics()` aynı verileri sabit anahtarlı düz bir eşleme olarak verir
(`records_read`, `records_dead_lettered`, `component.validate.dead_lettered`, `wall_clock_ms` ...).
8–9. haftalarda bu eşleme bir metrik dışa aktarıcıya (ör. Prometheus sayaçları) doğrudan bağlanabilir;
pipeline kodunun değişmesi gerekmez.

## Demo soruları
- *Bozuk bir satır pipeline'ı durdurur mu?* Bileşenin politikasına bağlı: `fail_fast` durdurur,
  `skip` atar ve sayar, `dead_letter` tanılamayla ayırır. Karar yapılandırmada, aşamada değil.
- *Dead-letter'daki bir kaydı nasıl yeniden işlerim?* `raw` alanı kaynaktaki ham satırdır;
  nedeni (`reason`) düzeltip aynı yapılandırmayla yeniden çalıştırılabilir.
- *Bir kaydın kaybolmadığını nasıl bilirim?* Özetteki denklem; `[TUTARSIZ]` görürseniz bir bileşen
  kaydı ne iletmiş ne de raporlamış demektir (`PipelineErrorHandlingTest.tutarsizSayaclarYakalanir`).
- *Yeni politika eklemek ne gerektirir?* `ErrorPolicy`'ye bir tür ve `Pipeline`'daki karar
  noktasına bir dal — aşamalar ve yükleyicinin geri kalanı değişmez.
