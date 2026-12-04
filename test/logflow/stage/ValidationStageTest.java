package logflow.stage;

import logflow.core.StageException;
import logflow.model.LogRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationStageTest {

    private static LogRecord kayit(String ip, String zaman, int status, long bytes, String ua) {
        return new LogRecord(Instant.parse(zaman), ip, "GET", "/", status, bytes, ua, Map.of(), "ham satır");
    }

    private static LogRecord iyi() {
        return kayit("192.0.2.1", "2026-10-15T10:00:00Z", 200, 10, "curl/8.0");
    }

    private final ValidationStage v = new ValidationStage(List.of(
            ValidationStage.required("userAgent"),
            ValidationStage.range("status", 100, 599),
            ValidationStage.range("bytes", 0, 1_000),
            ValidationStage.timestampBetween(Instant.parse("2000-01-01T00:00:00Z"), Instant.parse("2030-01-01T00:00:00Z")),
            ValidationStage.ipFormat()));

    private String reddet(LogRecord r) {
        CollectingEmitter<LogRecord> out = new CollectingEmitter<>();
        StageException e = assertThrows(StageException.class, () -> v.process(r, out));
        assertEquals(0, out.size());
        return e.getMessage();
    }

    @Test
    void gecerliKayitDegismedenGecer() throws StageException {
        CollectingEmitter<LogRecord> out = new CollectingEmitter<>();
        LogRecord r = iyi();
        v.process(r, out);
        assertSame(r, out.only());
    }

    @Test
    void herKuralAyriAyriReddeder() {
        assertEquals("doğrulama: bytes=-45 izin verilen aralığın dışında (0..1000)",
                reddet(kayit("192.0.2.1", "2026-10-15T10:00:00Z", 200, -45, "ua")));
        assertEquals("doğrulama: status=99 izin verilen aralığın dışında (100..599)",
                reddet(kayit("192.0.2.1", "2026-10-15T10:00:00Z", 99, 1, "ua")));
        assertEquals("doğrulama: timestamp=1970-01-01T00:00:00Z çok eski (en erken 2000-01-01T00:00:00Z)",
                reddet(kayit("192.0.2.1", "1970-01-01T00:00:00Z", 200, 1, "ua")));
        assertEquals("doğrulama: timestamp=2099-12-31T23:59:59Z çok ileri (en geç 2030-01-01T00:00:00Z)",
                reddet(kayit("192.0.2.1", "2099-12-31T23:59:59Z", 200, 1, "ua")));
        assertEquals("doğrulama: clientIp='999.1.1.1' geçerli bir IPv4/IPv6 adresi değil",
                reddet(kayit("999.1.1.1", "2026-10-15T10:00:00Z", 200, 1, "ua")));
        assertEquals("doğrulama: userAgent zorunlu ama boş",
                reddet(kayit("192.0.2.1", "2026-10-15T10:00:00Z", 200, 1, "-")));
    }

    @Test
    void tumIhlallerTekMesajdaVeSayaclarda() {
        String m = reddet(kayit("bozuk", "1970-01-01T00:00:00Z", 999, -1, "-"));
        assertEquals(5, m.split("; ").length, m);
        assertEquals(1, v.rejectedCount());
        assertEquals(1L, v.violationCounts().get("ip clientIp"));
        assertTrue(v.summary().startsWith("doğrulama: 1 kayıt denetlendi, 1 reddedildi ("), v.summary());
    }

    @Test
    void sinirDegerleriDahildir() throws StageException {
        CollectingEmitter<LogRecord> out = new CollectingEmitter<>();
        v.process(kayit("::1", "2000-01-01T00:00:00Z", 100, 0, "a"), out);
        v.process(kayit("2001:db8::7", "2030-01-01T00:00:00Z", 599, 1000, "a"), out);
        assertEquals(2, out.size());
    }

    @Test
    void varsayilanKurallar() throws StageException {
        ValidationStage d = ValidationStage.defaults();
        CollectingEmitter<LogRecord> out = new CollectingEmitter<>();
        d.process(kayit("192.0.2.1", "1970-01-01T00:00:00Z", 200, Long.MAX_VALUE, "-"), out);
        assertEquals(1, out.size(), "varsayılanlarda zaman ve user-agent kuralı yok");
        assertThrows(StageException.class, () -> d.process(kayit("192.0.2.1", "2026-10-15T10:00:00Z", 200, -1, "a"), out));
        assertThrows(StageException.class, () -> d.process(kayit("192.0.2.1", "2026-10-15T10:00:00Z", 600, 1, "a"), out));
    }

    @Test
    void gecersizKuralTanimlari() {
        assertThrows(IllegalArgumentException.class, () -> new ValidationStage(List.of()));
        assertThrows(IllegalArgumentException.class, () -> ValidationStage.required("status"));
        assertThrows(IllegalArgumentException.class, () -> ValidationStage.range("path", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> ValidationStage.range("status", 5, 1));
        assertThrows(IllegalArgumentException.class, () -> ValidationStage.timestampBetween(null, null));
        assertFalse(ValidationStage.timestampBetween(null, Instant.EPOCH).name().isEmpty());
    }
}
