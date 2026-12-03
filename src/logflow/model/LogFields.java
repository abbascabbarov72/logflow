package logflow.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * LogRecord alanlarına ADLA erişim. Projeksiyon, filtre ve toplama aşamaları ile
 * yapılandırma dosyası alan adlarını buradan çözer; tek doğruluk kaynağıdır.
 */
public final class LogFields {

    private static final Map<String, Function<LogRecord, Object>> ACCESSORS = new LinkedHashMap<>();

    static {
        ACCESSORS.put("timestamp", LogRecord::timestamp);
        ACCESSORS.put("clientIp", LogRecord::clientIp);
        ACCESSORS.put("method", LogRecord::method);
        ACCESSORS.put("path", LogRecord::path);
        ACCESSORS.put("status", LogRecord::status);
        ACCESSORS.put("bytes", LogRecord::bytes);
        ACCESSORS.put("userAgent", LogRecord::userAgent);
    }

    /** Sayısal (tamsayı) alanlar. */
    public static final Set<String> NUMERIC = Set.of("status", "bytes");

    /** Metin alanları. */
    public static final Set<String> TEXT = Set.of("clientIp", "method", "path", "userAgent");

    private LogFields() {}

    public static Set<String> names() {
        return ACCESSORS.keySet();
    }

    public static boolean exists(String field) {
        return ACCESSORS.containsKey(field);
    }

    /** Alan değerini döndürür; bilinmeyen alanda IllegalArgumentException. */
    public static Function<LogRecord, Object> accessor(String field) {
        Function<LogRecord, Object> f = ACCESSORS.get(field);
        if (f == null) {
            throw new IllegalArgumentException("Bilinmeyen alan: '" + field + "' (geçerli: "
                    + String.join(", ", names()) + ")");
        }
        return f;
    }
}
