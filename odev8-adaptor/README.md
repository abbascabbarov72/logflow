# Ödev 8 — Adaptör (Adapter) Tasarım Kalıbı

**ABBAS JABBARLI · 2304040426 · Yazılım Mimarisi (YZM6303) · Beykoz Üniversitesi**

> Ödev: *Adaptör tasarım kalıbını gösteren küçük bir program yazınız ve bu programın class diyagramını çiziniz.*

Sınıf diyagramı ve açıklaması: [`Odev8_Adaptor_Kalibi_Sinif_Diyagrami.pdf`](Odev8_Adaptor_Kalibi_Sinif_Diyagrami.pdf)

## Program ne yapıyor?

İki günlük (log) kaynağının kayıtları tek bir zaman sıralı raporda birleştirilir:

| Rol | Sınıf | Açıklama |
|---|---|---|
| Target | `LogSource` | İstemcinin tanıdığı arayüz: `name()`, `read(): List<LogEntry>` |
| Client | `LogReport` | Kaynakları yalnızca `LogSource` olarak görür, kayıtları birleştirir ve raporu yazar |
| Adaptee | `legacy.LegacyAuditService`, `legacy.AuditRecord` | Eski denetim servisi (değiştirilmez): `connect()` → `fetchSince(long)` → `disconnect()`, epoch milisaniye zaman, 1–4 önem kodu |
| Adapter | `AuditServiceAdapter` | `LogSource`'u gerçekler, eski servisi alan olarak tutar (nesne adaptörü), çağrıları ve kayıtları çevirir |
| — | `TextFileLogSource` | Arayüze zaten uyan kaynak (uygulamanın kendi metin günlüğü), adaptöre gerek yok |

## Derleme ve çalıştırma (Java 17+)

Windows:

```
build.bat
adaptor.bat
```

Linux / macOS:

```
./build.sh
./adaptor
```

Argüman verilmezse `data/app.log` kullanılır; başka bir günlük dosyası da verilebilir: `adaptor.bat baska.log`.
Hatalı satır ya da eksik dosyada `HATA: ...` yazılır (çıkış kodu 1), fazla argümanda kullanım mesajı yazılır (çıkış kodu 2).

Günlük satırı biçimi: `<ISO-8601 zaman> <SEVİYE> <mesaj>`, ör. `2026-12-04T09:00:00Z INFO Uygulama başlatıldı`.
Boş satırlar ve `#` ile başlayan satırlar atlanır.

## Testler

```
mvn test
```

18 JUnit 5 testi (`test/adaptor/`): adaptörün dönüşümleri, önem kodları, bağlantının her durumda kapanması,
metin günlüğünün ayrıştırılması ve raporun birleştirme/sıralama/sayma davranışı.

## Klasör yapısı

```
src/adaptor/            LogSource, LogEntry, LogLevel, TextFileLogSource, AuditServiceAdapter, LogReport, Main
src/adaptor/legacy/     LegacyAuditService, AuditRecord   (uyarlanan "eski" kod)
test/adaptor/           JUnit 5 testleri
data/app.log            örnek günlük
```
