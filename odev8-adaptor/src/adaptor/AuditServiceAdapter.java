package adaptor;

import adaptor.legacy.AuditRecord;
import adaptor.legacy.LegacyAuditService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * ADAPTÖR (Adapter): {@link LegacyAuditService}'i {@link LogSource} arayüzüne uydurur.
 *
 * <p>Nesne adaptörüdür (object adapter): uyarlanan nesneyi kalıtımla değil, BİLEŞİMLE (alan olarak)
 * tutar. Böylece ne istemci ({@link LogReport}) ne de uyarlanan servis değiştirilir.
 *
 * <p>Yaptığı çeviriler:
 * <ul>
 *   <li>çağrı biçimi: {@code read()} → {@code connect()} + {@code fetchSince(0)} + {@code disconnect()}
 *       (bağlantı, hata olsa bile kapatılır);</li>
 *   <li>zaman: epoch milisaniye → {@link Instant};</li>
 *   <li>önem: 1/2/3/4 → {@link LogLevel} DEBUG/INFO/WARN/ERROR;</li>
 *   <li>mesaj: işlemi yapan kişi mesajın başına eklenir: {@code [kişi] açıklama}.</li>
 * </ul>
 */
public final class AuditServiceAdapter implements LogSource {

    private final LegacyAuditService service;

    public AuditServiceAdapter(LegacyAuditService service) {
        this.service = Objects.requireNonNull(service, "service");
    }

    @Override
    public String name() {
        return "denetim";
    }

    /** @throws IllegalArgumentException servis bilinmeyen bir önem kodu döndürürse */
    @Override
    public List<LogEntry> read() {
        service.connect();
        try {
            List<LogEntry> entries = new ArrayList<>();
            for (AuditRecord r : service.fetchSince(0L)) {
                entries.add(toEntry(r));
            }
            return entries;
        } finally {
            service.disconnect();
        }
    }

    private LogEntry toEntry(AuditRecord r) {
        String actor = r.getActor() == null || r.getActor().isBlank() ? "?" : r.getActor();
        String text = r.getText() == null ? "" : r.getText();
        return new LogEntry(Instant.ofEpochMilli(r.getEpochMillis()), level(r.getSeverityCode()), name(),
                "[" + actor + "] " + text);
    }

    static LogLevel level(int severityCode) {
        return switch (severityCode) {
            case 1 -> LogLevel.DEBUG;
            case 2 -> LogLevel.INFO;
            case 3 -> LogLevel.WARN;
            case 4 -> LogLevel.ERROR;
            default -> throw new IllegalArgumentException(
                    "denetim servisi bilinmeyen bir önem kodu döndürdü: " + severityCode + " (beklenen 1..4)");
        };
    }
}
