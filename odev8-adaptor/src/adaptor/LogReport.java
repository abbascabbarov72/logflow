package adaptor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * İSTEMCİ (Client): yalnızca {@link LogSource} arayüzünü tanır. Kaynakların hangi sınıf olduğunu,
 * bir adaptörün arkasında eski bir servis olup olmadığını bilmez.
 * Tüm kaynakların kayıtlarını tek bir zaman sıralı rapora birleştirir.
 */
public final class LogReport {

    private final List<LogSource> sources;

    public LogReport(List<LogSource> sources) {
        this.sources = List.copyOf(Objects.requireNonNull(sources, "sources"));
    }

    /** Tüm kaynakların kayıtları, zamana göre sıralı (aynı anda olanlar kaynak sırasıyla). */
    public List<LogEntry> collect() {
        List<LogEntry> all = new ArrayList<>();
        for (LogSource s : sources) {
            all.addAll(s.read());
        }
        all.sort(Comparator.comparing(LogEntry::time)); // List.sort kararlıdır: eşitlerde sıra korunur
        return all;
    }

    /** Seviye → kayıt sayısı (her seviye, sayısı 0 olsa da yer alır). */
    public static Map<LogLevel, Integer> countByLevel(List<LogEntry> entries) {
        Map<LogLevel, Integer> counts = new EnumMap<>(LogLevel.class);
        for (LogLevel l : LogLevel.values()) {
            counts.put(l, 0);
        }
        for (LogEntry e : entries) {
            counts.merge(e.level(), 1, Integer::sum);
        }
        return counts;
    }

    /** Yazdırılabilir rapor metni. */
    public String render() {
        List<LogEntry> entries = collect();
        StringBuilder b = new StringBuilder();
        b.append("Birleşik log raporu: ").append(sources.size()).append(" kaynak, ")
                .append(entries.size()).append(" kayıt").append(System.lineSeparator());
        for (LogEntry e : entries) {
            b.append(String.format("%s  %-5s  %-10s  %s%n", e.time(), e.level(), e.source(), e.message()));
        }
        StringBuilder counts = new StringBuilder();
        countByLevel(entries).forEach((level, n) -> {
            if (counts.length() > 0) {
                counts.append(", ");
            }
            counts.append(level).append('=').append(n);
        });
        b.append("Seviyeye göre: ").append(counts).append(System.lineSeparator());
        return b.toString();
    }
}
