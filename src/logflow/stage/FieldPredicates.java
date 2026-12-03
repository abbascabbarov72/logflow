package logflow.stage;

import logflow.model.LogFields;
import logflow.model.LogRecord;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * "alan, işleç, değer" üçlüsünden tip denetimli bir koşul üretir
 * (yapılandırmadaki {@code filter: { field: status, op: ">=", value: 400 }}).
 * Geçersiz girdide, nedenini ve geçerli seçenekleri söyleyen IllegalArgumentException fırlatır.
 */
public final class FieldPredicates {

    public static final List<String> NUMERIC_OPS = List.of("==", "!=", ">", ">=", "<", "<=");
    public static final List<String> TEXT_OPS = List.of("==", "!=", "startsWith", "contains");
    public static final List<String> TIME_OPS = List.of("==", ">", ">=", "<", "<=");

    private FieldPredicates() {}

    public static Predicate<LogRecord> of(String field, String op, Object value) {
        Function<LogRecord, Object> get = LogFields.accessor(field);
        if (LogFields.NUMERIC.contains(field)) {
            checkOp(field, op, NUMERIC_OPS);
            if (!(value instanceof Long || value instanceof Integer)) {
                throw new IllegalArgumentException("'" + field + "' sayısal bir alan; 'value' tamsayı olmalı, "
                        + describe(value) + " verildi");
            }
            long v = ((Number) value).longValue();
            return r -> compare(((Number) get.apply(r)).longValue(), v, op);
        }
        if (LogFields.TEXT.contains(field)) {
            checkOp(field, op, TEXT_OPS);
            if (!(value instanceof String s)) {
                throw new IllegalArgumentException("'" + field + "' bir metin alanı; 'value' metin olmalı, "
                        + describe(value) + " verildi");
            }
            return switch (op) {
                case "==" -> r -> get.apply(r).equals(s);
                case "!=" -> r -> !get.apply(r).equals(s);
                case "startsWith" -> r -> ((String) get.apply(r)).startsWith(s);
                default -> r -> ((String) get.apply(r)).contains(s);
            };
        }
        checkOp(field, op, TIME_OPS);
        Instant t;
        try {
            t = Instant.parse(String.valueOf(value));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'timestamp' için 'value' ISO-8601 zaman olmalı "
                    + "(ör. 2026-09-28T07:30:00Z), " + describe(value) + " verildi");
        }
        return r -> compare(r.timestamp().compareTo(t), 0, op);
    }

    private static boolean compare(long a, long b, String op) {
        return switch (op) {
            case "==" -> a == b;
            case "!=" -> a != b;
            case ">" -> a > b;
            case ">=" -> a >= b;
            case "<" -> a < b;
            default -> a <= b;
        };
    }

    private static void checkOp(String field, String op, List<String> allowed) {
        if (!allowed.contains(op)) {
            throw new IllegalArgumentException("'" + field + "' alanı için geçersiz işleç '" + op
                    + "' (geçerli: " + String.join(", ", allowed) + ")");
        }
    }

    static String describe(Object value) {
        if (value == null) {
            return "boş değer";
        }
        if (value instanceof String) {
            return "metin \"" + value + "\"";
        }
        if (value instanceof Number) {
            return "sayı " + value;
        }
        return value.getClass().getSimpleName() + " " + value;
    }
}
