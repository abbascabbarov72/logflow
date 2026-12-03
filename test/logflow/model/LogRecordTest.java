package logflow.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogRecordTest {

    private static LogRecord kayit(Map<String, String> attrs) {
        return new LogRecord(Instant.EPOCH, "1.2.3.4", "GET", "/", 200, 1, "ua", attrs, "raw");
    }

    @Test
    void attributesDisaridanDegistirilemez() {
        Map<String, String> m = new HashMap<>();
        LogRecord r = kayit(m);
        m.put("x", "y");
        assertTrue(r.attributes().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> r.attributes().put("a", "b"));
    }

    @Test
    void withAttributeYeniKopyaDondurur() {
        LogRecord r = kayit(null);
        LogRecord r2 = r.withAttribute("ulke", "TR");
        assertTrue(r.attributes().isEmpty());
        assertEquals("TR", r2.attributes().get("ulke"));
    }
}
