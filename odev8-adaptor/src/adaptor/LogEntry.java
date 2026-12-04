package adaptor;

import java.time.Instant;
import java.util.Objects;

/**
 * Rapor kodunun beklediği tek tip kayıt.
 *
 * @param time    olayın zamanı (UTC)
 * @param level   önem seviyesi
 * @param source  kaydın geldiği kaynağın adı
 * @param message açıklama
 */
public record LogEntry(Instant time, LogLevel level, String source, String message) {

    public LogEntry {
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(message, "message");
    }
}
