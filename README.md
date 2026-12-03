# LogFlow — Artım 1: İskelet Pipeline

Bir metin dosyasını okuyup konsola yazan sistem — ama bunu `main` içinde değil,
**Source → Stage* → Sink** pipeline'ı üzerinden yapar.

## Gereksinimler
- Java 17+ (JDK)

## Derleme ve Çalıştırma
Windows:
```
build.bat
logflow.bat data\access-small.log
```
Linux / macOS:
```
./build.sh
./logflow data/access-small.log
```
Çıktı: `data/access-small.log` dosyasının 200 satırının tamamı konsola yazılır.

## Yapı
```
src/logflow/
  Main.java                  argüman oku -> pipeline kur -> run()
  core/
    Stage.java               Stage<I,O>: process(input, Emitter<O>) + open()/close()
    Emitter.java             Emitter<T>: emit(item) — konnektör
    Source.java              Source<O>: produce(Emitter<O>)
    Sink.java                Sink<I>:   consume(item)
    Pipeline.java            sıralı Stage listesi + run()
    StageException.java      stage hatası
    PipelineException.java   run() sırasında sarılmış hata
  io/
    FileLineSource.java      dosyadan satır satır String üretir
    ConsoleSink.java         her kaydı konsola yazar
data/access-small.log        ~200 satırlık örnek access log (Combined Log Format)
```

## Teslim
Etiket: `v1`. Mimari açıklama: [ARCHITECTURE.md](ARCHITECTURE.md).
