package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.core.Summarizable;
import logflow.model.LogFields;
import logflow.model.LogRecord;
import logflow.model.ProjectedRecord;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Kayıtları bir alana göre gruplar, istek sayısını ve sayısal bir alanın toplamını tutar.
 * Ör. groupBy=clientIp, sum=bytes → istemci başına bant genişliği.
 * Sonuçları akış sonunda (flush) toplam büyükten küçüğe sıralı yayar.
 */
public final class AggregateStage implements Stage<LogRecord, ProjectedRecord>, Summarizable {

    private final String groupBy;
    private final String sum;
    private final Function<LogRecord, Object> key;
    private final Function<LogRecord, Object> amount;
    private final Map<String, long[]> totals = new LinkedHashMap<>();

    public AggregateStage(String groupBy, String sum) {
        this.key = LogFields.accessor(groupBy);
        this.amount = LogFields.accessor(sum);
        if (!LogFields.NUMERIC.contains(sum)) {
            throw new IllegalArgumentException("'sum' sayısal bir alan olmalı (" + String.join(", ", LogFields.NUMERIC)
                    + "), '" + sum + "' verildi");
        }
        this.groupBy = groupBy;
        this.sum = sum;
    }

    @Override
    public void process(LogRecord record, Emitter<ProjectedRecord> out) {
        long[] t = totals.computeIfAbsent(String.valueOf(key.apply(record)), k -> new long[2]);
        t[0]++;
        t[1] += ((Number) amount.apply(record)).longValue();
    }

    @Override
    public void flush(Emitter<ProjectedRecord> out) {
        List<Map.Entry<String, long[]>> rows = new ArrayList<>(totals.entrySet());
        rows.sort((a, b) -> b.getValue()[1] != a.getValue()[1]
                ? Long.compare(b.getValue()[1], a.getValue()[1]) : a.getKey().compareTo(b.getKey()));
        for (Map.Entry<String, long[]> e : rows) {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put(groupBy, e.getKey());
            fields.put("requests", String.valueOf(e.getValue()[0]));
            fields.put(sum, String.valueOf(e.getValue()[1]));
            out.emit(new ProjectedRecord(fields));
        }
    }

    @Override
    public String summary() {
        return "toplama: " + totals.size() + " farklı " + groupBy + " değeri";
    }
}
