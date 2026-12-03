package logflow.stage;

import logflow.model.LogRecord;
import org.junit.jupiter.api.Test;

import java.util.function.Predicate;

import static logflow.testing.Records.kayit;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldPredicatesTest {

    private static final LogRecord R = kayit(404, "/api/items", "2026-09-28T07:30:00Z");

    private static boolean test(String field, String op, Object value) {
        Predicate<LogRecord> p = FieldPredicates.of(field, op, value);
        return p.test(R);
    }

    @Test
    void sayisalIslecler() {
        assertTrue(test("status", ">=", 400L));
        assertTrue(test("status", ">", 403L));
        assertFalse(test("status", ">", 404L));
        assertTrue(test("status", "==", 404L));
        assertTrue(test("status", "!=", 200L));
        assertTrue(test("status", "<", 500L));
        assertTrue(test("status", "<=", 404L));
        assertTrue(test("bytes", "==", 100L));
    }

    @Test
    void metinIslecleri() {
        assertTrue(test("path", "startsWith", "/api"));
        assertTrue(test("path", "contains", "items"));
        assertTrue(test("path", "==", "/api/items"));
        assertTrue(test("method", "!=", "POST"));
        assertFalse(test("path", "startsWith", "/static"));
    }

    @Test
    void zamanIslecleri() {
        assertTrue(test("timestamp", ">=", "2026-09-28T07:30:00Z"));
        assertTrue(test("timestamp", "<", "2026-09-28T08:00:00Z"));
        assertFalse(test("timestamp", ">", "2026-09-28T07:30:00Z"));
    }

    @Test
    void tipVeIslecHatalari() {
        assertThrows(IllegalArgumentException.class, () -> FieldPredicates.of("status", ">=", "400"));
        assertThrows(IllegalArgumentException.class, () -> FieldPredicates.of("path", "==", 5L));
        assertThrows(IllegalArgumentException.class, () -> FieldPredicates.of("path", ">=", "/a"));
        assertThrows(IllegalArgumentException.class, () -> FieldPredicates.of("status", "startsWith", 4L));
        assertThrows(IllegalArgumentException.class, () -> FieldPredicates.of("timestamp", ">=", "dün"));
        assertThrows(IllegalArgumentException.class, () -> FieldPredicates.of("renk", "==", "x"));
    }
}
