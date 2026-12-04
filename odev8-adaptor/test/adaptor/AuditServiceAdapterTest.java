package adaptor;

import adaptor.legacy.AuditRecord;
import adaptor.legacy.LegacyAuditService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditServiceAdapterTest {

    private static final Instant T = Instant.parse("2026-12-04T09:05:00Z");

    @Test
    void convertsTimeLevelAndMessage() {
        LegacyAuditService service = new LegacyAuditService(List.of(
                new AuditRecord(T.toEpochMilli(), 3, "admin", "Şifre değiştirme denemesi başarısız")));

        List<LogEntry> entries = new AuditServiceAdapter(service).read();

        assertEquals(List.of(new LogEntry(T, LogLevel.WARN, "denetim", "[admin] Şifre değiştirme denemesi başarısız")),
                entries);
    }

    @Test
    void mapsAllFourSeverityCodes() {
        assertEquals(LogLevel.DEBUG, AuditServiceAdapter.level(1));
        assertEquals(LogLevel.INFO, AuditServiceAdapter.level(2));
        assertEquals(LogLevel.WARN, AuditServiceAdapter.level(3));
        assertEquals(LogLevel.ERROR, AuditServiceAdapter.level(4));
    }

    @Test
    void unknownSeverityCodeIsReportedClearly() {
        for (int bad : new int[] {0, 5, -1}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> AuditServiceAdapter.level(bad));
            assertTrue(e.getMessage().contains("önem kodu döndürdü: " + bad + " (beklenen 1..4)"), e.getMessage());
        }
    }

    @Test
    void missingActorAndTextDoNotBreakConversion() {
        LegacyAuditService service = new LegacyAuditService(List.of(
                new AuditRecord(T.toEpochMilli(), 2, null, null),
                new AuditRecord(T.toEpochMilli(), 2, "  ", "x")));

        List<LogEntry> entries = new AuditServiceAdapter(service).read();

        assertEquals("[?] ", entries.get(0).message());
        assertEquals("[?] x", entries.get(1).message());
    }

    @Test
    void connectsForEachReadAndAlwaysDisconnects() {
        LegacyAuditService service = new LegacyAuditService(List.of(new AuditRecord(T.toEpochMilli(), 2, "a", "b")));
        AuditServiceAdapter adapter = new AuditServiceAdapter(service);

        adapter.read();
        adapter.read();

        assertEquals(2, service.getConnectCount());
        assertFalse(service.isConnected());
    }

    @Test
    void disconnectsEvenWhenConversionFails() {
        LegacyAuditService service = new LegacyAuditService(List.of(new AuditRecord(T.toEpochMilli(), 9, "a", "b")));

        assertThrows(IllegalArgumentException.class, () -> new AuditServiceAdapter(service).read());
        assertFalse(service.isConnected(), "hata olsa bile bağlantı kapatılmalı");
    }

    @Test
    void adapteeCannotBeUsedWithoutConnecting() {
        // Adaptörün neden gerekli olduğunu gösterir: servisin kendi çağrı sırası vardır.
        LegacyAuditService service = new LegacyAuditService(List.of());
        assertThrows(IllegalStateException.class, () -> service.fetchSince(0L));
    }

    @Test
    void emptyServiceGivesNoEntries() {
        assertEquals(List.of(), new AuditServiceAdapter(new LegacyAuditService(List.of())).read());
    }
}
