package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.model.ProjectedRecord;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Her kaydı seçilen alanların alt kümesine indirger (veri minimizasyonu):
 * çıktı küçülür ve gerekmeyen kişisel veri (ör. clientIp, userAgent) aşağı akmaz.
 */
public final class ProjectionStage implements Stage<LogRecord, ProjectedRecord> {

    private static final Map<String, Function<LogRecord, Object>> FIELDS = Map.of(
            "timestamp", LogRecord::timestamp, "clientIp", LogRecord::clientIp,
            "method", LogRecord::method, "path", LogRecord::path, "status", LogRecord::status,
            "bytes", LogRecord::bytes, "userAgent", LogRecord::userAgent);

    private final List<String> fields;

    public ProjectionStage(String... fields) {
        this.fields = List.of(fields);
        if (this.fields.isEmpty() || this.fields.stream().distinct().count() != fields.length) {
            throw new IllegalArgumentException("Alan listesi boş olamaz ve tekrar içeremez: " + this.fields);
        }
        for (String f : this.fields) {
            if (!FIELDS.containsKey(f)) {
                throw new IllegalArgumentException("Bilinmeyen alan: " + f
                        + " (geçerli: timestamp, clientIp, method, path, status, bytes, userAgent)");
            }
        }
    }

    @Override
    public void process(LogRecord record, Emitter<ProjectedRecord> out) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String f : fields) {
            values.put(f, String.valueOf(FIELDS.get(f).apply(record)));
        }
        out.emit(new ProjectedRecord(values));
    }
}
