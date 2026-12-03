package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.model.LogFields;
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

    private final List<String> fields;
    private final List<Function<LogRecord, Object>> accessors;

    public ProjectionStage(String... fields) {
        this.fields = List.of(fields);
        if (this.fields.isEmpty() || this.fields.stream().distinct().count() != fields.length) {
            throw new IllegalArgumentException("Alan listesi boş olamaz ve tekrar içeremez: " + this.fields);
        }
        this.accessors = this.fields.stream().map(LogFields::accessor).toList();
    }

    @Override
    public void process(LogRecord record, Emitter<ProjectedRecord> out) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < fields.size(); i++) {
            values.put(fields.get(i), String.valueOf(accessors.get(i).apply(record)));
        }
        out.emit(new ProjectedRecord(values));
    }
}
