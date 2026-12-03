package logflow.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

/**
 * ProjectionStage çıktısı: yalnızca seçilen alanları, seçilen sırayla taşır.
 * Değişmezdir; alan sırası korunur.
 */
public record ProjectedRecord(Map<String, String> fields) {

    public ProjectedRecord {
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public String get(String field) {
        return fields.get(field);
    }

    /** Örn: timestamp=2026-09-28T07:00:08Z clientIp=192.0.2.36 status=404 */
    @Override
    public String toString() {
        StringJoiner line = new StringJoiner(" ");
        fields.forEach((k, v) -> line.add(k + "=" + (v.contains(" ") ? "\"" + v + "\"" : v)));
        return line.toString();
    }
}
