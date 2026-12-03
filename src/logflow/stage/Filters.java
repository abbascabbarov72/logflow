package logflow.stage;

import logflow.model.LogRecord;

import java.time.Instant;
import java.util.Objects;
import java.util.function.Predicate;

/** PredicateFilterStage için hazır koşullar. */
public final class Filters {

    private Filters() {}

    /** status &gt;= min (ör. 400: yalnızca hatalar). */
    public static Predicate<LogRecord> minStatus(int min) {
        return r -> r.status() >= min;
    }

    /** path verilen önekle başlıyorsa (ör. "/api"). */
    public static Predicate<LogRecord> pathPrefix(String prefix) {
        Objects.requireNonNull(prefix, "prefix");
        return r -> r.path().startsWith(prefix);
    }

    /** from &lt;= timestamp &lt; to. Sınırlardan biri null ise o taraf açıktır. */
    public static Predicate<LogRecord> between(Instant from, Instant to) {
        return r -> (from == null || !r.timestamp().isBefore(from))
                && (to == null || r.timestamp().isBefore(to));
    }
}
