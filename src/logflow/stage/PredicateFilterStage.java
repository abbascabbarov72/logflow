package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.core.Summarizable;
import logflow.model.LogRecord;

import java.util.Objects;
import java.util.function.Predicate;

/** Bir kaydı yalnızca koşul sağlanıyorsa iletir; sağlamıyorsa sessizce eler. */
public final class PredicateFilterStage implements Stage<LogRecord, LogRecord>, Summarizable {

    private final String name;
    private final Predicate<LogRecord> predicate;
    private long evaluated;
    private long passed;

    public PredicateFilterStage(Predicate<LogRecord> predicate) {
        this("filtre", predicate);
    }

    public PredicateFilterStage(String name, Predicate<LogRecord> predicate) {
        this.name = Objects.requireNonNull(name, "name");
        this.predicate = Objects.requireNonNull(predicate, "predicate");
    }

    @Override
    public void process(LogRecord record, Emitter<LogRecord> out) {
        evaluated++;
        if (predicate.test(record)) {
            passed++;
            out.emit(record);
        }
    }

    public String name() { return name; }

    /** Koşulun kaç kez değerlendirildiği (sıralama deneyinde maliyet ölçüsü). */
    public long evaluatedCount() { return evaluated; }

    public long passedCount() { return passed; }

    @Override
    public String summary() {
        return "filtre " + name + ": " + evaluated + " kayıt değerlendirildi, " + passed + " geçti";
    }
}
