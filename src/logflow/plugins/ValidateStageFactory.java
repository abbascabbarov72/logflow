package logflow.plugins;

import logflow.config.Params;
import logflow.config.StageFactory;
import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.stage.ValidationStage;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bildirimsel doğrulama kuralları (LogRecord → LogRecord):
 *
 * <pre>
 * - type: validate
 *   params:
 *     required: [clientIp, method, path]                  # metin alanı boş ya da "-" olamaz
 *     ranges: { status: [100, 599], bytes: [0, 1073741824] }
 *     timestamp: { notBefore: "2000-01-01T00:00:00Z", notAfter: "2030-01-01T00:00:00Z" }
 *     ipFormat: true                                       # clientIp IPv4/IPv6 olmalı
 *   onError: dead_letter
 * </pre>
 * En az bir kural verilmelidir. Tüm kurallar yüklemede doğrulanır (alan adı, tip, aralık).
 */
public final class ValidateStageFactory implements StageFactory {

    private static final Set<String> TIMESTAMP_KEYS = Set.of("notBefore", "notAfter");

    @Override
    public String type() {
        return "validate";
    }

    @Override
    public Class<?> inputType() {
        return LogRecord.class;
    }

    @Override
    public Class<?> outputType() {
        return LogRecord.class;
    }

    @Override
    public Stage<?, ?> create(Params params) {
        List<ValidationStage.Rule> rules = new ArrayList<>();
        try {
            for (String field : params.optionalStringList("required")) {
                rules.add(ValidationStage.required(field));
            }
            for (Map.Entry<String, Object> e : params.optionalMap("ranges").entrySet()) {
                if (!(e.getValue() instanceof List<?> l) || l.size() != 2
                        || !(l.get(0) instanceof Long min) || !(l.get(1) instanceof Long max)) {
                    throw params.error("ranges." + e.getKey() + " [en az, en çok] biçiminde iki tamsayı olmalı (ör. [100, 599]), "
                            + e.getValue() + " verildi");
                }
                rules.add(ValidationStage.range(e.getKey(), min, max));
            }
            Map<String, Object> ts = params.optionalMap("timestamp");
            if (!ts.isEmpty()) {
                for (String k : ts.keySet()) {
                    if (!TIMESTAMP_KEYS.contains(k)) {
                        throw params.error("timestamp: bilinmeyen anahtar '" + k + "' (geçerli: notAfter, notBefore)");
                    }
                }
                rules.add(ValidationStage.timestampBetween(instant(params, ts, "notBefore"), instant(params, ts, "notAfter")));
            }
            if (params.optionalBoolean("ipFormat", false)) {
                rules.add(ValidationStage.ipFormat());
            }
        } catch (IllegalArgumentException e) {
            throw params.error(e.getMessage());
        }
        if (rules.isEmpty()) {
            throw params.error("en az bir doğrulama kuralı gerekli (required, ranges, timestamp, ipFormat)");
        }
        return new ValidationStage(rules);
    }

    private static Instant instant(Params params, Map<String, Object> ts, String key) {
        Object v = ts.get(key);
        if (v == null) {
            return null;
        }
        if (!(v instanceof String s)) {
            throw params.error("timestamp." + key + " ISO-8601 zaman metni olmalı (ör. \"2000-01-01T00:00:00Z\"), " + v + " verildi");
        }
        try {
            return Instant.parse(s);
        } catch (DateTimeParseException e) {
            throw params.error("timestamp." + key + " ISO-8601 zaman olmalı (ör. \"2000-01-01T00:00:00Z\"), \"" + s + "\" verildi");
        }
    }
}
