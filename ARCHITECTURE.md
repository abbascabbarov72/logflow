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
