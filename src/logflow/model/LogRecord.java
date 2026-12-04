package logflow.model;

import logflow.core.HasRawInput;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Pipeline'da akan değişmez alan kaydı (domain record).
 *
 * <p>{@code attributes} genişleme noktasıdır: sonraki aşamalar, bugünkü ayrıştırıcının
 * hiçbir şey bilmediği verileri (ör. coğrafi konum, oturum, etiketler) kaydın tipini
 * değiştirmeden buraya ekleyebilir. Kayıt biçimi genişletmeye açık, değiştirmeye kapalıdır.
 */
public record LogRecord(
        Instant timestamp,
        String clientIp,
        String method,
        String path,
        int status,
        long bytes,
        String userAgent,
        Map<String, String> attributes,
        String raw) implements HasRawInput {

    public LogRecord {
        Objects.requireNonNull(timestamp, "timestamp");
        Objects.requireNonNull(clientIp, "clientIp");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        userAgent = userAgent == null ? "-" : userAgent;
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
        raw = raw == null ? "" : raw;
    }

    /** Aynı kaydın bir ek özellikle yeni kopyasını döndürür (kayıt değişmez kalır). */
    public LogRecord withAttribute(String key, String value) {
        Map<String, String> copy = new HashMap<>(attributes);
        copy.put(key, value);
        return new LogRecord(timestamp, clientIp, method, path, status, bytes, userAgent, copy, raw);
    }
}
