package logflow.core;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FailedRecordTest {

    private static final Instant T = Instant.parse("2026-10-15T10:00:00Z");

    @Test
    void herKayitTekSatirdirOzelKarakterlerKacislanir() {
        FailedRecord f = new FailedRecord("a \"b\" \\ c\td\ne\u0001", "parse", new StageException("neden \"x\""), T);
        assertEquals("2026-10-15T10:00:00Z stage=parse reason=\"neden \\\"x\\\"\" raw=\"a \\\"b\\\" \\\\ c\\td\\ne\\u0001\"",
                f.toString());
        assertEquals(1, f.toString().lines().count());
    }

    @Test
    void mesajsizIstisnaVeBosGirdi() {
        FailedRecord f = new FailedRecord(null, "s", new StageException(null), T);
        assertEquals("", f.rawInput());
        assertEquals("StageException", f.reason());
        assertThrows(NullPointerException.class, () -> new FailedRecord("x", null, new StageException("m"), T));
    }
}
