package logflow.core;

import java.time.Instant;
import java.util.Objects;

/**
 * Dead-letter kanalında akan kayıt: işlenemeyen girdi + tanılama bağlamı.
 *
 * @param rawInput  kaydın ham hâli (kaynak satırı); yeniden işlemek için saklanır
 * @param stageName hatanın oluştuğu bileşen (ör. "source", "parse", "validate")
 * @param exception hatanın kendisi (mesajı nedeni anlatır)
 * @param timestamp hatanın oluştuğu an
 */
public record FailedRecord(String rawInput, String stageName, StageException exception, Instant timestamp) {

    public FailedRecord {
        rawInput = rawInput == null ? "" : rawInput;
        Objects.requireNonNull(stageName, "stageName");
        Objects.requireNonNull(exception, "exception");
        Objects.requireNonNull(timestamp, "timestamp");
    }

    /** Hatanın okunabilir nedeni. */
    public String reason() {
        String m = exception.getMessage();
        return m == null ? exception.getClass().getSimpleName() : m;
    }

    /**
     * Tek satırlık, makinece de okunabilir biçim. Ham girdideki tırnak, ters bölü ve kontrol
     * karakterleri kaçışlanır; böylece her başarısız kayıt dead-letter dosyasında TAM BİR satırdır.
     *
     * <pre>2026-12-04T10:00:00Z stage=parse reason="..." raw="..."</pre>
     */
    @Override
    public String toString() {
        return timestamp + " stage=" + stageName + " reason=\"" + escape(reason()) + "\" raw=\"" + escape(rawInput) + "\"";
    }

    static String escape(String s) {
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.toString();
    }
}
