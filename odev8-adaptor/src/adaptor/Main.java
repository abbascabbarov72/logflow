package adaptor;

import adaptor.legacy.AuditRecord;
import adaptor.legacy.LegacyAuditService;

import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Adaptör kalıbı örneği: uygulamanın kendi günlük dosyası ({@link TextFileLogSource}, arayüze zaten uyar)
 * ile eski denetim servisi ({@link LegacyAuditService}, arayüze uymaz → {@link AuditServiceAdapter})
 * tek bir raporda birleştirilir. Rapor kodu ikisini de yalnızca {@link LogSource} olarak görür.
 *
 * <p>Kullanım: {@code adaptor [günlük-dosyası]} (varsayılan: data/app.log)
 */
public final class Main {

    private Main() {}

    public static void main(String[] args) {
        // System.out/err konsolun kodlamasını kullanır (JDK 18+: stdout.encoding); Türkçe karakterler doğru görünür.
        PrintStream out = System.out;
        PrintStream err = System.err;
        if (args.length > 1) {
            err.println("Kullanım: adaptor [günlük-dosyası]   (varsayılan: data/app.log)");
            System.exit(2);
        }
        Path logFile = Path.of(args.length == 1 ? args[0] : "data/app.log");

        LegacyAuditService legacy = new LegacyAuditService(sampleAuditRecords());
        List<LogSource> sources = List.of(
                new TextFileLogSource("uygulama", logFile),   // arayüze zaten uyar
                new AuditServiceAdapter(legacy));              // eski servis, adaptörle uyarlandı

        try {
            out.print(new LogReport(sources).render());
        } catch (UncheckedIOException | IllegalArgumentException e) {
            err.println("HATA: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Eski servisin "döndürdüğü" örnek kayıtlar (gerçekte ağdan gelirdi). */
    static List<AuditRecord> sampleAuditRecords() {
        return List.of(
                record("2026-12-04T09:01:30Z", 2, "admin", "Kullanıcı oturum açtı"),
                record("2026-12-04T09:05:00Z", 3, "admin", "Şifre değiştirme denemesi başarısız"),
                record("2026-12-04T09:12:45Z", 2, "ayse", "Rapor dışa aktarıldı"),
                record("2026-12-04T09:20:10Z", 4, "sistem", "Yedekleme işi zaman aşımına uğradı"),
                record("2026-12-04T09:31:00Z", 1, "sistem", "Önbellek temizlendi"));
    }

    private static AuditRecord record(String isoTime, int severity, String actor, String text) {
        return new AuditRecord(Instant.parse(isoTime).toEpochMilli(), severity, actor, text);
    }
}
