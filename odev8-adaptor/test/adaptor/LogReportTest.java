package adaptor;

import adaptor.legacy.AuditRecord;
import adaptor.legacy.LegacyAuditService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogReportTest {

    private static Instant t(String hhmm) {
        return Instant.parse("2026-12-04T" + hhmm + ":00Z");
    }

    /** Arayüze doğrudan uyan basit bir kaynak (adaptörsüz). */
    private static LogSource fixed(String name, LogEntry... entries) {
        return new LogSource() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public List<LogEntry> read() {
                return List.of(entries);
            }
        };
    }

    @Test
    void mergesDirectAndAdaptedSourcesInTimeOrder() {
        LogSource app = fixed("uygulama",
                new LogEntry(t("09:00"), LogLevel.INFO, "uygulama", "başladı"),
                new LogEntry(t("09:20"), LogLevel.ERROR, "uygulama", "bağlanılamadı"));
        LogSource audit = new AuditServiceAdapter(new LegacyAuditService(List.of(
                new AuditRecord(t("09:10").toEpochMilli(), 3, "admin", "deneme başarısız"))));

        List<LogEntry> all = new LogReport(List.of(app, audit)).collect();

        assertEquals(List.of("başladı", "[admin] deneme başarısız", "bağlanılamadı"),
                all.stream().map(LogEntry::message).toList());
    }

    @Test
    void entriesAtSameTimeKeepSourceOrder() {
        LogSource first = fixed("a", new LogEntry(t("09:00"), LogLevel.INFO, "a", "1"));
        LogSource second = fixed("b", new LogEntry(t("09:00"), LogLevel.INFO, "b", "2"));

        assertEquals(List.of("a", "b"),
                new LogReport(List.of(first, second)).collect().stream().map(LogEntry::source).toList());
    }

    @Test
    void countsEveryLevelIncludingZero() {
        Map<LogLevel, Integer> counts = LogReport.countByLevel(List.of(
                new LogEntry(t("09:00"), LogLevel.INFO, "a", "x"),
                new LogEntry(t("09:01"), LogLevel.INFO, "a", "y"),
                new LogEntry(t("09:02"), LogLevel.ERROR, "a", "z")));

        assertEquals(Map.of(LogLevel.DEBUG, 0, LogLevel.INFO, 2, LogLevel.WARN, 0, LogLevel.ERROR, 1), counts);
    }

    @Test
    void renderShowsHeaderEntriesAndCounts() {
        String text = new LogReport(List.of(fixed("uygulama",
                new LogEntry(t("09:00"), LogLevel.WARN, "uygulama", "Disk doluluk oranı %85")))).render();

        assertTrue(text.startsWith("Birleşik log raporu: 1 kaynak, 1 kayıt"), text);
        assertTrue(text.contains("2026-12-04T09:00:00Z  WARN   uygulama    Disk doluluk oranı %85"), text);
        assertTrue(text.contains("Seviyeye göre: DEBUG=0, INFO=0, WARN=1, ERROR=0"), text);
    }

    @Test
    void noSourcesGivesEmptyReport() {
        assertTrue(new LogReport(List.of()).render().startsWith("Birleşik log raporu: 0 kaynak, 0 kayıt"));
    }

    @Test
    void sampleDataFromMainIsValid() {
        // Main'deki örnek servis kayıtları adaptörden hatasız geçmeli.
        List<LogEntry> entries = new AuditServiceAdapter(new LegacyAuditService(Main.sampleAuditRecords())).read();
        assertEquals(5, entries.size());
    }
}
